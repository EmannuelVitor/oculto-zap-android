-- Barra de vínculo: pontos do app (escolhas nas cenas) e da história (dados pelo Mestre).
create table if not exists public.bond_log (
  id uuid primary key default gen_random_uuid(),
  player_id uuid not null references public.profiles(id) on delete cascade,
  npc_id uuid not null references public.profiles(id) on delete cascade,
  source text not null check (source in ('app','story')),
  points int not null check (points between -100 and 100),
  note text,
  seen boolean not null default false,
  created_at timestamptz not null default now()
);
alter table public.bond_log enable row level security;
drop policy if exists bl_admin on public.bond_log;
create policy bl_admin on public.bond_log for all to authenticated using (public._i_am_admin()) with check (public._i_am_admin());
revoke all on public.bond_log from anon, authenticated;
grant select, insert, update, delete on public.bond_log to authenticated;

-- O jogador só recebe os próprios totais, nunca os pontos de cada escolha.
create or replace function public.my_bond(p_npc uuid)
returns table(app int, story int) language sql stable security definer set search_path = public as $$
  select coalesce(sum(points) filter (where source = 'app'), 0)::int, coalesce(sum(points) filter (where source = 'story'), 0)::int
  from bond_log where player_id = auth.uid() and npc_id = p_npc
$$;

-- Envia um trecho da cena (imagem e fala) e segue os encadeados até parar numa escolha ou no fim.
create or replace function public._scene_play(p_run uuid, p_node text, p_prefix text default '')
returns void language plpgsql security definer set search_path = public as $$
declare r scene_runs; sc jsonb; n jsonb; cur text := p_node; mid uuid; i int := 0; pre text := p_prefix;
begin
  select * into r from scene_runs where id = p_run;
  select script into sc from scenes where id = r.scene_id;
  loop
    n := sc->'nodes'->cur;
    exit when n is null or i >= 20;
    i := i + 1;
    if coalesce(n->>'image', '') <> '' then
      insert into messages (conversation_id, sender_id, kind, media_path, created_at)
        values (r.conversation_id, r.npc_id, 'image', n->>'image', clock_timestamp());
    end if;
    insert into messages (conversation_id, sender_id, kind, body, created_at)
      values (r.conversation_id, r.npc_id, 'text', pre || (n->>'text'), clock_timestamp()) returning id into mid;
    pre := '';
    exit when coalesce(n->>'next', '') = '';
    cur := n->>'next';
  end loop;
  update scene_runs set node = cur, message_id = mid,
    options = array(select c->>'label' from jsonb_array_elements(coalesce(n->'choices', '[]')) c),
    status = case when jsonb_array_length(coalesce(n->'choices', '[]')) > 0 then 'active' else 'done' end
    where id = r.id;
end $$;
revoke execute on function public._scene_play(uuid, text, text) from public, anon, authenticated;

create or replace function public.admin_scene_unlock(p_scene uuid, p_player uuid)
returns uuid language plpgsql security definer set search_path = public as $$
declare s scenes; k text; cid uuid; rid uuid;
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
  insert into scene_runs (scene_id, title, player_id, npc_id, conversation_id, node)
    values (s.id, s.title, p_player, s.npc_id, cid, s.script->>'start') returning id into rid;
  perform _scene_play(rid, s.script->>'start', 'Cena desbloqueada: ' || s.title || E'\n\n');
  return cid;
end $$;

create or replace function public.scene_choose(p_run uuid, p_choice int)
returns void language plpgsql security definer set search_path = public as $$
declare r scene_runs; sc jsonb; c jsonb; pts int;
begin
  select * into r from scene_runs where id = p_run for update;
  if r.id is null or r.player_id is distinct from auth.uid() then raise exception 'cena de outro jogador'; end if;
  if r.status <> 'active' then raise exception 'essa cena ja terminou'; end if;
  select script into sc from scenes where id = r.scene_id;
  c := sc->'nodes'->r.node->'choices'->p_choice;
  if p_choice < 0 or c is null then raise exception 'escolha invalida'; end if;
  insert into messages (conversation_id, sender_id, kind, body, created_at)
    values (r.conversation_id, r.player_id, 'text', c->>'label', clock_timestamp());
  pts := coalesce((c->>'points')::int, 0);
  -- repetir a mesma cena não soma de novo
  if pts <> 0 and not exists (select 1 from scene_runs o where o.scene_id = r.scene_id and o.player_id = r.player_id and o.id <> r.id and o.created_at < r.created_at) then
    insert into bond_log (player_id, npc_id, source, points, note)
      values (r.player_id, r.npc_id, 'app', pts, r.title || ': ' || (c->>'label'));
  end if;
  update scene_runs set history = history || (c->>'label'), options = '{}', message_id = null, status = 'done' where id = r.id;
  if coalesce(c->>'to', '') <> '' then perform _scene_play(r.id, c->>'to'); end if;
end $$;
revoke execute on function public.my_bond(uuid), public.admin_scene_unlock(uuid, uuid), public.scene_choose(uuid, int) from public, anon;
grant execute on function public.my_bond(uuid), public.admin_scene_unlock(uuid, uuid), public.scene_choose(uuid, int) to authenticated;
