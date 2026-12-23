// Edge Function: recebe o webhook de "nova mensagem" e envia a notificação (Firebase FCM) para o APK dos outros membros.
import { createClient } from "npm:@supabase/supabase-js@2";
import { SignJWT, importPKCS8 } from "npm:jose@5";

const sb = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
const sa = JSON.parse(Deno.env.get("FCM_SERVICE_ACCOUNT")!); // JSON da conta de serviço do Firebase

let cached: { token: string; exp: number } | null = null;
async function accessToken(): Promise<string> {
  if (cached && cached.exp > Date.now() + 60_000) return cached.token;
  const key = await importPKCS8(sa.private_key, "RS256");
  const now = Math.floor(Date.now() / 1000);
  const jwt = await new SignJWT({ scope: "https://www.googleapis.com/auth/firebase.messaging" })
    .setProtectedHeader({ alg: "RS256", typ: "JWT" })
    .setIssuer(sa.client_email).setSubject(sa.client_email)
    .setAudience("https://oauth2.googleapis.com/token")
    .setIssuedAt(now).setExpirationTime(now + 3600).sign(key);
  const r = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: jwt }),
  });
  const j = await r.json();
  if (!j.access_token) throw new Error("token FCM: " + JSON.stringify(j));
  cached = { token: j.access_token, exp: Date.now() + (j.expires_in ?? 3600) * 1000 };
  return cached.token;
}

Deno.serve(async (req) => {
  if (req.headers.get("x-webhook-secret") !== Deno.env.get("WEBHOOK_SECRET")) return new Response("forbidden", { status: 403 });
  const { record: m } = await req.json();
  if (!m || m.kind === "system" || m.deleted || !m.sender_id) return new Response("skip");

  const [{ data: conv }, { data: sender }, { data: mem }] = await Promise.all([
    sb.from("conversations").select("type,name").eq("id", m.conversation_id).single(),
    sb.from("profiles").select("display_name, username, is_npc").eq("id", m.sender_id).single(),
    sb.from("conversation_members").select("user_id").eq("conversation_id", m.conversation_id),
  ]);
  let ids = (mem ?? []).map((x) => x.user_id).filter((id) => id !== m.sender_id);
  // fala de NPC é escrita pelo Mestre: não notificar o próprio Mestre
  if (sender?.is_npc && ids.length) {
    const { data: adm } = await sb.from("profiles").select("id").eq("is_admin", true).in("id", ids);
    ids = ids.filter((id) => !(adm ?? []).some((x) => x.id === id));
  }
  if (!ids.length) return new Response("nobody");
  const { data: toks } = await sb.from("push_tokens").select("token, user_id").in("user_id", ids);
  if (!toks?.length) return new Response("no tokens");

  const text = m.kind === "image" ? "📷 Foto" : m.kind === "audio" ? "🎤 Áudio" : (m.body ?? "");
  const d = String(sender?.username ?? "").replace(/\D/g, "");
  const shown = sender?.is_npc
    ? (d.length === 11 ? `(${d.slice(0, 2)}) ${d.slice(2, 7)}-${d.slice(7)}` : d)
    : sender?.display_name;
  const title = conv?.type === "group" ? conv.name : shown;
  const body = conv?.type === "group" ? `${shown}: ${text}` : text;
  const at = await accessToken();

  const results: string[] = [];
  const mentioned = new Set<string>(m.mentions ?? []);
  await Promise.all(toks.map(async ({ token, user_id }) => {
    const marked = mentioned.has(user_id);
    const r = await fetch(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
      method: "POST",
      headers: { Authorization: `Bearer ${at}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        message: {
          token,
          notification: { title: marked ? `${shown} mencionou você` : title, body: marked && conv?.type === "group" ? `${conv.name}: ${text}` : body },
          data: { conversation_id: String(m.conversation_id) },
          android: { priority: "HIGH", notification: { channel_id: "mensagens", tag: String(m.conversation_id) } },
        },
      }),
    });
    const e = r.ok ? "" : await r.text();
    results.push(String(r.status));
    console.log("FCM resposta", r.status, e || "ok", "projeto", sa.project_id);
    if (r.status === 404 || r.status === 400) {
      if (/UNREGISTERED|NOT_FOUND|INVALID_ARGUMENT/.test(e)) await sb.from("push_tokens").delete().eq("token", token);
    }
  }));
  return new Response("enviado: " + results.join(","));
});
