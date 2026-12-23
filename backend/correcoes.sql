-- Correcoes (rode uma vez no SQL Editor do Supabase)

-- 1) Erro "permission denied for table contacts" ao adicionar contato ou dar apelido.
--    A regra de acesso (RLS) continua limitando cada pessoa aos proprios contatos.
grant update on public.contacts to authenticated;

-- 2) NPC com numero desconhecido: numero escolhido ou aleatorio, nome opcional (so o Mestre cria).
create or replace function public.admin_create_npc_numero(dname text, phone text)
returns uuid language plpgsql security definer set search_path = public, extensions, auth as $$
declare p text := regexp_replace(coalesce(phone, ''), '\D', '', 'g'); w text; uid uuid; tries int := 0; n text;
begin
  if not _i_am_admin() then raise exception 'apenas o admin'; end if;
  if p = '' then
    loop
      p := '119' || lpad(floor(random()*100000000)::bigint::text, 8, '0');
      exit when not exists (select 1 from profiles where username = p);
      tries := tries + 1; if tries > 20 then raise exception 'nao foi possivel gerar numero'; end if;
    end loop;
  else
    if length(p) < 8 or length(p) > 15 then raise exception 'numero deve ter de 8 a 15 digitos'; end if;
    if exists (select 1 from profiles where username = p) then raise exception 'esse numero ja esta em uso'; end if;
  end if;
  n := coalesce(nullif(trim(dname), ''), regexp_replace(p, '^(\d{2})(\d{4,5})(\d{4})$', '(\1) \2-\3'));
  w := substr(translate(encode(gen_random_bytes(16), 'base64'), '+/=Il0O1', 'xyzabcd'), 1, 14);
  uid := _create_user(p, w, n, false);
  update profiles set is_npc = true where id = uid;
  return uid;
end $$;
revoke execute on function public.admin_create_npc_numero(text, text) from public, anon;
grant  execute on function public.admin_create_npc_numero(text, text) to authenticated;
