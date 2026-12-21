-- =====================================================================
--  OCULTO-ZAP  •  Schema do Supabase
--  Cole TUDO no "SQL Editor" do Supabase e clique em RUN (uma vez só).
--  IMPORTANTE: troque o código de convite na linha marcada abaixo!
-- =====================================================================

-- ---------- Configurações (inacessível pelo app, só pelo SQL Editor) ----------
create table if not exists public.app_settings (
  key   text primary key,
  value text not null
);
alter table public.app_settings enable row level security;   -- sem policies = ninguém lê

insert into public.app_settings (key, value) values
  ('invite_code', 'TROQUE-ESTE-CODIGO'),   -- <<< MUDE AQUI: código que os 7 jogadores usam para criar conta
  ('max_users',   '10')                    -- limite de contas
on conflict (key) do nothing;

-- ---------- Perfis ----------
create table if not exists public.profiles (
  id           uuid primary key references auth.users(id) on delete cascade,
  username     text unique not null check (username ~ '^[a-z0-9_]{3,20}$'),
  display_name text not null,
  bio          text not null default '',
  color        text not null default '#7c3aed',
  avatar_path  text,
  last_seen    timestamptz not null default now(),
  created_at   timestamptz not null default now()
);

-- ---------- Contatos (cada um tem a sua agenda) ----------
create table if not exists public.contacts (
  owner      uuid not null references public.profiles(id) on delete cascade,
  contact    uuid not null references public.profiles(id) on delete cascade,
  nickname   text,
  created_at timestamptz not null default now(),
  primary key (owner, contact),
  check (owner <> contact)
);

-- ---------- Conversas (DM e grupos) ----------
create table if not exists public.conversations (
  id         uuid primary key default gen_random_uuid(),
  type       text not null check (type in ('dm','group')),
  name       text,
  color      text not null default '#7c3aed',
  dm_key     text unique,
  created_by uuid references public.profiles(id) on delete set null,
  created_at timestamptz not null default now()
);

create table if not exists public.conversation_members (
  conversation_id uuid not null references public.conversations(id) on delete cascade,
  user_id         uuid not null references public.profiles(id) on delete cascade,
  role            text not null default 'member' check (role in ('admin','member')),
  last_read_at    timestamptz not null default now(),
  joined_at       timestamptz not null default now(),
  primary key (conversation_id, user_id)
);
create index if not exists idx_members_user on public.conversation_members(user_id);

-- ---------- Mensagens ----------
create table if not exists public.messages (
  id              uuid primary key default gen_random_uuid(),
  conversation_id uuid not null references public.conversations(id) on delete cascade,
  sender_id       uuid references public.profiles(id) on delete set null default auth.uid(),
  kind            text not null default 'text' check (kind in ('text','image','roll','system')),
  body            text,
  media_path      text,
  deleted         boolean not null default false,
  created_at      timestamptz not null default now()
);
create index if not exists idx_messages_conv on public.messages(conversation_id, created_at desc);

-- ---------- Stories (somem em 24h) ----------
create table if not exists public.stories (
  id         uuid primary key default gen_random_uuid(),
  user_id    uuid not null default auth.uid() references public.profiles(id) on delete cascade,
  kind       text not null check (kind in ('text','image')),
  body       text,
  bg         text,
  media_path text,
  created_at timestamptz not null default now()
);
create index if not exists idx_stories_user on public.stories(user_id, created_at desc);

create table if not exists public.story_views (
  story_id  uuid not null references public.stories(id) on delete cascade,
  viewer_id uuid not null default auth.uid() references public.profiles(id) on delete cascade,
  viewed_at timestamptz not null default now(),
  primary key (story_id, viewer_id)
);

-- =====================================================================
--  Funções auxiliares
-- =====================================================================
create or replace function public.is_member(cid uuid) returns boolean
language sql security definer stable set search_path = public as $$
  select exists (select 1 from conversation_members where conversation_id = cid and user_id = auth.uid());
$$;

create or replace function public.is_admin(cid uuid) returns boolean
language sql security definer stable set search_path = public as $$
  select exists (select 1 from conversation_members
                 where conversation_id = cid and user_id = auth.uid() and role = 'admin');
$$;

-- ---------- Cadastro: exige convite e cria o perfil ----------
create or replace function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = public as $$
declare
  code text; maxu int; uname text;
begin
  select value into code from app_settings where key = 'invite_code';
  if coalesce(new.raw_user_meta_data->>'invite','') is distinct from code then
    raise exception 'Convite invalido';
  end if;
  select value::int into maxu from app_settings where key = 'max_users';
  if (select count(*) from profiles) >= coalesce(maxu, 10) then
    raise exception 'Limite de usuarios atingido';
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

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created after insert on auth.users
  for each row execute function public.handle_new_user();

-- ---------- Apagar mensagem = limpar conteúdo ----------
create or replace function public.blank_deleted() returns trigger
language plpgsql as $$
begin
  if new.deleted then new.body := null; new.media_path := null; end if;
  return new;
end $$;
drop trigger if exists trg_blank_deleted on public.messages;
create trigger trg_blank_deleted before update on public.messages
  for each row execute function public.blank_deleted();

-- ---------- DM: pega ou cria ----------
create or replace function public.get_or_create_dm(other uuid) returns uuid
language plpgsql security definer set search_path = public as $$
declare me uuid := auth.uid(); k text; cid uuid;
begin
  if me is null then raise exception 'not authenticated'; end if;
  if other = me then raise exception 'nao pode conversar consigo mesmo'; end if;
  if not exists (select 1 from profiles where id = other) then raise exception 'usuario inexistente'; end if;
  k := least(me::text, other::text) || '_' || greatest(me::text, other::text);
  select id into cid from conversations where dm_key = k;
  if cid is null then
    insert into conversations (type, dm_key, created_by) values ('dm', k, me) returning id into cid;
    insert into conversation_members (conversation_id, user_id) values (cid, me), (cid, other);
  end if;
  return cid;
end $$;

-- ---------- Criar grupo ----------
create or replace function public.create_group(gname text, member_ids uuid[]) returns uuid
language plpgsql security definer set search_path = public as $$
declare me uuid := auth.uid(); cid uuid; mid uuid; nm text;
begin
  if me is null then raise exception 'not authenticated'; end if;
  if coalesce(trim(gname),'') = '' then raise exception 'nome obrigatorio'; end if;
  insert into conversations (type, name, created_by, color)
  values ('group', left(trim(gname), 40), me,
          (array['#7c3aed','#db2777','#0891b2','#16a34a','#ea580c','#ca8a04','#4f46e5'])[1 + floor(random()*7)::int])
  returning id into cid;
  insert into conversation_members (conversation_id, user_id, role) values (cid, me, 'admin');
  foreach mid in array coalesce(member_ids, '{}') loop
    if mid <> me and exists (select 1 from profiles where id = mid) then
      insert into conversation_members (conversation_id, user_id) values (cid, mid) on conflict do nothing;
    end if;
  end loop;
  select display_name into nm from profiles where id = me;
  insert into messages (conversation_id, sender_id, kind, body)
  values (cid, null, 'system', nm || ' criou o grupo "' || left(trim(gname), 40) || '"');
  return cid;
end $$;

-- ---------- Adicionar membros (admin) ----------
create or replace function public.add_members(cid uuid, ids uuid[]) returns void
language plpgsql security definer set search_path = public as $$
declare me uuid := auth.uid(); mid uuid; added text[] := '{}'; nm text; mynm text;
begin
  if not is_admin(cid) then raise exception 'apenas admins'; end if;
  if (select type from conversations where id = cid) <> 'group' then raise exception 'nao e grupo'; end if;
  foreach mid in array coalesce(ids, '{}') loop
    if exists (select 1 from profiles where id = mid)
       and not exists (select 1 from conversation_members where conversation_id = cid and user_id = mid) then
      insert into conversation_members (conversation_id, user_id) values (cid, mid);
      select display_name into nm from profiles where id = mid;
      added := added || nm;
    end if;
  end loop;
  if array_length(added, 1) > 0 then
    select display_name into mynm from profiles where id = me;
    insert into messages (conversation_id, sender_id, kind, body)
    values (cid, null, 'system', mynm || ' adicionou ' || array_to_string(added, ', '));
  end if;
end $$;

-- ---------- Remover membro / sair do grupo ----------
create or replace function public.remove_member(cid uuid, uid uuid) returns void
language plpgsql security definer set search_path = public as $$
declare me uuid := auth.uid(); nm text;
begin
  if (select type from conversations where id = cid) is distinct from 'group' then raise exception 'nao e grupo'; end if;
  if not is_member(cid) then raise exception 'proibido'; end if;
  if uid <> me and not is_admin(cid) then raise exception 'apenas admins'; end if;
  delete from conversation_members where conversation_id = cid and user_id = uid;
  select display_name into nm from profiles where id = uid;
  if not exists (select 1 from conversation_members where conversation_id = cid) then
    delete from conversations where id = cid;
    return;
  end if;
  if not exists (select 1 from conversation_members where conversation_id = cid and role = 'admin') then
    update conversation_members set role = 'admin'
     where conversation_id = cid
       and user_id = (select user_id from conversation_members where conversation_id = cid order by joined_at limit 1);
  end if;
  insert into messages (conversation_id, sender_id, kind, body)
  values (cid, null, 'system', case when uid = me then nm || ' saiu do grupo' else nm || ' foi removido do grupo' end);
end $$;

-- ---------- Promover a admin ----------
create or replace function public.make_admin(cid uuid, uid uuid) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not is_admin(cid) then raise exception 'apenas admins'; end if;
  update conversation_members set role = 'admin' where conversation_id = cid and user_id = uid;
end $$;

-- =====================================================================
--  Permissões (RLS)
-- =====================================================================
alter table public.profiles             enable row level security;
alter table public.contacts             enable row level security;
alter table public.conversations        enable row level security;
alter table public.conversation_members enable row level security;
alter table public.messages             enable row level security;
alter table public.stories              enable row level security;
alter table public.story_views          enable row level security;

-- profiles
drop policy if exists p_sel on public.profiles;
drop policy if exists p_upd on public.profiles;
create policy p_sel on public.profiles for select to authenticated using (true);
create policy p_upd on public.profiles for update to authenticated using (id = auth.uid()) with check (id = auth.uid());
revoke update on public.profiles from authenticated;
grant update (display_name, bio, color, avatar_path, last_seen) on public.profiles to authenticated;

-- contacts
drop policy if exists c_all on public.contacts;
create policy c_all on public.contacts for all to authenticated
  using (owner = auth.uid()) with check (owner = auth.uid());

-- conversations
drop policy if exists cv_sel on public.conversations;
drop policy if exists cv_upd on public.conversations;
create policy cv_sel on public.conversations for select to authenticated using (public.is_member(id));
create policy cv_upd on public.conversations for update to authenticated
  using (public.is_admin(id) and type = 'group') with check (public.is_admin(id) and type = 'group');
revoke update on public.conversations from authenticated;
grant update (name, color) on public.conversations to authenticated;

-- members
drop policy if exists m_sel on public.conversation_members;
drop policy if exists m_upd on public.conversation_members;
create policy m_sel on public.conversation_members for select to authenticated using (public.is_member(conversation_id));
create policy m_upd on public.conversation_members for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke update on public.conversation_members from authenticated;
grant update (last_read_at) on public.conversation_members to authenticated;

-- messages
drop policy if exists ms_sel on public.messages;
drop policy if exists ms_ins on public.messages;
drop policy if exists ms_upd on public.messages;
create policy ms_sel on public.messages for select to authenticated using (public.is_member(conversation_id));
create policy ms_ins on public.messages for insert to authenticated
  with check (sender_id = auth.uid() and kind <> 'system' and public.is_member(conversation_id));
create policy ms_upd on public.messages for update to authenticated
  using (sender_id = auth.uid()) with check (sender_id = auth.uid());
revoke update on public.messages from authenticated;
grant update (deleted) on public.messages to authenticated;

-- stories: eu vejo os meus e os de quem EU adicionei como contato (últimas 24h)
drop policy if exists s_sel on public.stories;
drop policy if exists s_ins on public.stories;
drop policy if exists s_del on public.stories;
create policy s_sel on public.stories for select to authenticated using (
  created_at > now() - interval '24 hours'
  and (user_id = auth.uid()
       or exists (select 1 from public.contacts c where c.owner = auth.uid() and c.contact = stories.user_id))
);
create policy s_ins on public.stories for insert to authenticated with check (user_id = auth.uid());
create policy s_del on public.stories for delete to authenticated using (user_id = auth.uid());

drop policy if exists sv_sel on public.story_views;
drop policy if exists sv_ins on public.story_views;
create policy sv_sel on public.story_views for select to authenticated using (
  viewer_id = auth.uid()
  or exists (select 1 from public.stories s where s.id = story_id and s.user_id = auth.uid())
);
create policy sv_ins on public.story_views for insert to authenticated with check (
  viewer_id = auth.uid()
  and exists (select 1 from public.stories s where s.id = story_id)
);

-- funções: só usuários logados
revoke execute on function public.get_or_create_dm(uuid)   from public, anon;
revoke execute on function public.create_group(text, uuid[]) from public, anon;
revoke execute on function public.add_members(uuid, uuid[]) from public, anon;
revoke execute on function public.remove_member(uuid, uuid) from public, anon;
revoke execute on function public.make_admin(uuid, uuid)    from public, anon;
grant  execute on function public.get_or_create_dm(uuid)   to authenticated;
grant  execute on function public.create_group(text, uuid[]) to authenticated;
grant  execute on function public.add_members(uuid, uuid[]) to authenticated;
grant  execute on function public.remove_member(uuid, uuid) to authenticated;
grant  execute on function public.make_admin(uuid, uuid)    to authenticated;

-- =====================================================================
--  Arquivos (fotos de chat, stories e avatares)
-- =====================================================================
insert into storage.buckets (id, name, public) values ('media', 'media', true)
on conflict (id) do nothing;

drop policy if exists "media_upload_own" on storage.objects;
drop policy if exists "media_delete_own" on storage.objects;
create policy "media_upload_own" on storage.objects for insert to authenticated
  with check (bucket_id = 'media' and (storage.foldername(name))[1] = auth.uid()::text);
create policy "media_delete_own" on storage.objects for delete to authenticated
  using (bucket_id = 'media' and (storage.foldername(name))[1] = auth.uid()::text);

-- =====================================================================
--  Tempo real
-- =====================================================================
alter publication supabase_realtime add table
  public.messages, public.conversation_members, public.conversations,
  public.stories, public.story_views, public.profiles;
