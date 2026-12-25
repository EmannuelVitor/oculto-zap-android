-- Cenas individuais com escolhas. O roteiro só o Mestre lê; o jogador vê apenas as opções do momento.
create table if not exists public.scenes (
  id uuid primary key default gen_random_uuid(),
  npc_id uuid not null references public.profiles(id) on delete cascade,
  title text not null,
  source text not null,
  script jsonb not null,
  created_at timestamptz not null default now()
);
create table if not exists public.scene_runs (
  id uuid primary key default gen_random_uuid(),
  scene_id uuid not null references public.scenes(id) on delete cascade,
  title text not null,
  player_id uuid not null references public.profiles(id) on delete cascade,
  npc_id uuid not null references public.profiles(id) on delete cascade,
  conversation_id uuid not null references public.conversations(id) on delete cascade,
  node text not null,
  message_id uuid,
  options text[] not null default '{}',
  history text[] not null default '{}',
  status text not null default 'active' check (status in ('active','done')),
  created_at timestamptz not null default now()
);
alter table public.scenes enable row level security;
alter table public.scene_runs enable row level security;
drop policy if exists sc_admin on public.scenes;
create policy sc_admin on public.scenes for all to authenticated using (public._i_am_admin()) with check (public._i_am_admin());
drop policy if exists sr_sel on public.scene_runs;
create policy sr_sel on public.scene_runs for select to authenticated using (player_id = auth.uid() or public._i_am_admin());
revoke all on public.scenes, public.scene_runs from anon, authenticated;
grant select, insert, update, delete on public.scenes to authenticated;
grant select on public.scene_runs to authenticated;

create or replace function public.admin_scene_unlock(p_scene uuid, p_player uuid)
returns uuid language plpgsql security definer set search_path = public as $$
declare s scenes; n jsonb; k text; cid uuid; mid uuid;
begin
  if not _i_am_admin() then raise exception 'apenas o admin'; end if;
  select * into s from scenes where id = p_scene;
  if s.id is null then raise exception 'cena inexistente'; end if;
  if not exists (select 1 from profiles where id = p_player and not is_npc and not is_spectator) then raise exception 'escolha um jogador'; end if;
  if exists (select 1 from scene_runs where scene_id = p_scene and player_id = p_player and status = 'active') then raise exception 'este jogador ja esta nesta cena'; end if;
  k := least(s.npc_id::text, p_player::text) || '_' || greatest(s.npc_id::text, p_player::text);
  select id into cid from conversations where dm_key = k;
  if cid is null then
    insert into conversations (type, dm_key, created_by) values ('dm', k, s.npc_id) returning id into cid;
    insert into conversation_members (conversation_id, user_id) values (cid, s.npc_id), (cid, p_player);
  end if;
  n := s.script->'nodes'->(s.script->>'start');
  insert into messages (conversation_id, sender_id, kind, body)
    values (cid, s.npc_id, 'text', 'Cena desbloqueada: ' || s.title || E'\n\n' || (n->>'text')) returning id into mid;
  insert into scene_runs (scene_id, title, player_id, npc_id, conversation_id, node, message_id, options, status)
    values (s.id, s.title, p_player, s.npc_id, cid, s.script->>'start', mid,
            array(select c->>'label' from jsonb_array_elements(n->'choices') c),
            case when jsonb_array_length(n->'choices') > 0 then 'active' else 'done' end);
  return cid;
end $$;

create or replace function public.scene_choose(p_run uuid, p_choice int)
returns void language plpgsql security definer set search_path = public as $$
declare r scene_runs; sc jsonb; c jsonb; n jsonb; mid uuid;
begin
  select * into r from scene_runs where id = p_run for update;
  if r.id is null or r.player_id is distinct from auth.uid() then raise exception 'cena de outro jogador'; end if;
  if r.status <> 'active' then raise exception 'essa cena ja terminou'; end if;
  select script into sc from scenes where id = r.scene_id;
  c := sc->'nodes'->r.node->'choices'->p_choice;
  if p_choice < 0 or c is null then raise exception 'escolha invalida'; end if;
  insert into messages (conversation_id, sender_id, kind, body, created_at)
    values (r.conversation_id, r.player_id, 'text', c->>'label', clock_timestamp());
  n := sc->'nodes'->(c->>'to');
  if n is not null then
    insert into messages (conversation_id, sender_id, kind, body, created_at)
      values (r.conversation_id, r.npc_id, 'text', n->>'text', clock_timestamp()) returning id into mid;
  end if;
  update scene_runs set history = history || (c->>'label'),
    node = coalesce(c->>'to', node), message_id = mid,
    options = case when n is null then '{}' else array(select x->>'label' from jsonb_array_elements(n->'choices') x) end,
    status = case when n is null or jsonb_array_length(n->'choices') = 0 then 'done' else 'active' end
    where id = r.id;
end $$;
revoke execute on function public.admin_scene_unlock(uuid, uuid), public.scene_choose(uuid, int) from public, anon;
grant execute on function public.admin_scene_unlock(uuid, uuid), public.scene_choose(uuid, int) to authenticated;
