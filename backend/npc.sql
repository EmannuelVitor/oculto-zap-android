-- =====================================================================
--  OCULTO-ZAP • Contas de NPC (o Mestre pode "vestir" essas contas)
--  Rode DEPOIS de admin.sql e grants.sql.
-- =====================================================================
alter table public.profiles add column if not exists is_npc boolean not null default false;

-- Cria uma conta de NPC (número e senha aleatórios; ninguém precisa saber a senha)
create or replace function public.admin_create_npc(dname text)
returns uuid language plpgsql security definer set search_path = public, extensions, auth as $$
declare p text; w text; uid uuid; tries int := 0;
begin
  if not _i_am_admin() then raise exception 'apenas o admin'; end if;
  loop
    p := '119' || lpad(floor(random()*100000000)::bigint::text, 8, '0');
    exit when not exists (select 1 from profiles where username = p);
    tries := tries + 1; if tries > 20 then raise exception 'nao foi possivel gerar numero'; end if;
  end loop;
  w := substr(translate(encode(gen_random_bytes(16), 'base64'), '+/=Il0O1', 'xyzabcd'), 1, 14);
  uid := _create_user(p, w, coalesce(nullif(trim(dname), ''), 'NPC'), false);
  update profiles set is_npc = true where id = uid;
  return uid;
end $$;

-- Dá ao Mestre uma senha nova e descartável para entrar na conta do NPC.
-- Só funciona para contas marcadas como NPC: jogadores de verdade nunca são afetados.
create or replace function public.admin_npc_login(target uuid)
returns jsonb language plpgsql security definer set search_path = public, extensions, auth as $$
declare w text; u text;
begin
  if not _i_am_admin() then raise exception 'apenas o admin'; end if;
  select username into u from profiles where id = target and is_npc;
  if u is null then raise exception 'essa conta nao e um NPC'; end if;
  w := substr(translate(encode(gen_random_bytes(16), 'base64'), '+/=Il0O1', 'xyzabcd'), 1, 14);
  update auth.users set encrypted_password = crypt(w, gen_salt('bf')), updated_at = now() where id = target;
  return jsonb_build_object('phone', u, 'password', w);
end $$;

revoke execute on function public.admin_create_npc(text) from public, anon;
revoke execute on function public.admin_npc_login(uuid)  from public, anon;
grant  execute on function public.admin_create_npc(text) to authenticated;
grant  execute on function public.admin_npc_login(uuid)  to authenticated;
