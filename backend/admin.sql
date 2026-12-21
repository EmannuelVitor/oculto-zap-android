-- =====================================================================
--  OCULTO-ZAP • Contas de administrador  (rode DEPOIS do schema.sql)
-- =====================================================================
alter table public.profiles add column if not exists is_admin boolean not null default false;
-- (usuários comuns não conseguem editar is_admin: a permissão de update é só por coluna)

-- O cadastro normal exige convite; contas criadas por funções de admin passam direto
create or replace function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = public as $$
declare code text; maxu int; uname text;
begin
  if coalesce(current_setting('oculto.admin_create', true), '') <> '1' then
    select value into code from app_settings where key = 'invite_code';
    if coalesce(new.raw_user_meta_data->>'invite','') is distinct from code then
      raise exception 'Convite invalido';
    end if;
    select value::int into maxu from app_settings where key = 'max_users';
    if (select count(*) from profiles) >= coalesce(maxu, 10) then
      raise exception 'Limite de usuarios atingido';
    end if;
  end if;
  uname := lower(coalesce(new.raw_user_meta_data->>'username',''));
  insert into profiles (id, username, display_name, color)
  values (
    new.id, uname,
    coalesce(nullif(trim(new.raw_user_meta_data->>'display_name'),''), uname),
    (array['#7c3aed','#db2777','#0891b2','#16a34a','#ea580c','#ca8a04','#4f46e5'])[1 + floor(random()*7)::int]
  );
  return new;
end $$;

-- Função interna (ninguém chama pelo app; só o SQL Editor e as funções de admin)
create or replace function public._create_user(phone text, pw text, dname text, make_admin boolean default false)
returns uuid language plpgsql security definer set search_path = public, extensions, auth as $$
declare uid uuid := gen_random_uuid(); mail text;
begin
  phone := regexp_replace(coalesce(phone,''), '\D', '', 'g');
  if phone !~ '^\d{8,15}$' then raise exception 'numero invalido (8 a 15 digitos)'; end if;
  if length(coalesce(pw,'')) < 6 then raise exception 'senha muito curta (minimo 6)'; end if;
  if exists (select 1 from profiles where username = phone) then raise exception 'numero ja cadastrado'; end if;
  mail := phone || '@oculto-zap.app';
  perform set_config('oculto.admin_create', '1', true);
  insert into auth.users (instance_id, id, aud, role, email, encrypted_password, email_confirmed_at,
    raw_app_meta_data, raw_user_meta_data, created_at, updated_at,
    confirmation_token, recovery_token, email_change, email_change_token_new)
  values ('00000000-0000-0000-0000-000000000000', uid, 'authenticated', 'authenticated', mail,
    crypt(pw, gen_salt('bf')), now(),
    '{"provider":"email","providers":["email"]}'::jsonb,
    jsonb_build_object('username', phone, 'display_name', coalesce(nullif(trim(dname),''), 'Jogador ' || right(phone,4))),
    now(), now(), '', '', '', '');
  insert into auth.identities (id, user_id, provider_id, identity_data, provider, last_sign_in_at, created_at, updated_at)
  values (gen_random_uuid(), uid, uid::text,
    jsonb_build_object('sub', uid::text, 'email', mail, 'email_verified', true), 'email', now(), now(), now());
  if make_admin then update profiles set is_admin = true where id = uid; end if;
  return uid;
end $$;
revoke execute on function public._create_user(text,text,text,boolean) from public, anon, authenticated;

create or replace function public._i_am_admin() returns boolean
language sql security definer stable set search_path = public as $$
  select coalesce((select is_admin from profiles where id = auth.uid()), false);
$$;

-- Criar perfil (número/senha vazios = gerados aleatoriamente). Devolve as credenciais.
create or replace function public.admin_create_user(phone text default null, pw text default null, dname text default null)
returns jsonb language plpgsql security definer set search_path = public, extensions, auth as $$
declare p text := regexp_replace(coalesce(phone,''), '\D', '', 'g'); w text := coalesce(pw,''); tries int := 0;
begin
  if not _i_am_admin() then raise exception 'apenas o admin'; end if;
  if p = '' then
    loop
      p := '119' || lpad(floor(random()*100000000)::bigint::text, 8, '0');
      exit when not exists (select 1 from profiles where username = p);
      tries := tries + 1; if tries > 20 then raise exception 'nao foi possivel gerar numero'; end if;
    end loop;
  end if;
  if w = '' then
    w := substr(translate(encode(gen_random_bytes(12), 'base64'), '+/=Il0O1', 'xyzabcd'), 1, 10);
  end if;
  perform _create_user(p, w, dname, false);
  return jsonb_build_object('phone', p, 'password', w);
end $$;

create or replace function public.admin_set_password(target uuid, pw text default null)
returns text language plpgsql security definer set search_path = public, extensions, auth as $$
declare w text := coalesce(pw,'');
begin
  if not _i_am_admin() then raise exception 'apenas o admin'; end if;
  if w = '' then w := substr(translate(encode(gen_random_bytes(12), 'base64'), '+/=Il0O1', 'xyzabcd'), 1, 10); end if;
  if length(w) < 6 then raise exception 'senha muito curta (minimo 6)'; end if;
  update auth.users set encrypted_password = crypt(w, gen_salt('bf')), updated_at = now() where id = target;
  return w;
end $$;

create or replace function public.admin_delete_user(target uuid)
returns void language plpgsql security definer set search_path = public, auth as $$
begin
  if not _i_am_admin() then raise exception 'apenas o admin'; end if;
  if target = auth.uid() then raise exception 'voce nao pode apagar a si mesmo'; end if;
  delete from auth.users where id = target;
end $$;

revoke execute on function public._i_am_admin() from public, anon;
revoke execute on function public.admin_create_user(text,text,text) from public, anon;
revoke execute on function public.admin_set_password(uuid,text) from public, anon;
revoke execute on function public.admin_delete_user(uuid) from public, anon;
grant execute on function public._i_am_admin() to authenticated;
grant execute on function public.admin_create_user(text,text,text) to authenticated;
grant execute on function public.admin_set_password(uuid,text) to authenticated;
grant execute on function public.admin_delete_user(uuid) to authenticated;
