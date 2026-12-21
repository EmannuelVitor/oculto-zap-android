-- Guia visual: Cidade (jornal + calendario pessoal) e Central do Mestre. Rode depois do mesa.sql.
-- 1) Calendario pessoal: cada pessoa escolhe os eventos que quer acompanhar (so ela ve a propria lista).
-- 2) O Mestre tambem publica enquanto esta vestindo um NPC (contas NPC so o Mestre usa).

create table if not exists public.event_follows (
  user_id  uuid not null default auth.uid() references public.profiles(id) on delete cascade,
  event_id uuid not null references public.events(id) on delete cascade,
  primary key (user_id, event_id)
);

alter table public.event_follows enable row level security;
drop policy if exists event_follows_sel on public.event_follows;
drop policy if exists event_follows_ins on public.event_follows;
drop policy if exists event_follows_del on public.event_follows;
create policy event_follows_sel on public.event_follows for select to authenticated using (user_id = auth.uid());
create policy event_follows_ins on public.event_follows for insert to authenticated with check (user_id = auth.uid());
create policy event_follows_del on public.event_follows for delete to authenticated using (user_id = auth.uid());
grant select, insert, delete on public.event_follows to authenticated;
grant select, insert, update, delete on public.event_follows to service_role;

-- Quem pode publicar: o Mestre (admin) ou uma conta NPC (usada so pelo Mestre).
create or replace function public._can_publish() returns boolean
language sql security definer stable set search_path = public as $$
  select coalesce((select is_admin or is_npc from profiles where id = auth.uid()), false);
$$;
revoke execute on function public._can_publish() from public, anon;
grant execute on function public._can_publish() to authenticated;

do $$
declare t text;
begin
  foreach t in array array['news', 'events', 'quests'] loop
    execute format('drop policy if exists %I on public.%I', t || '_adm', t);
    execute format('create policy %I on public.%I for all to authenticated using (public._can_publish()) with check (public._can_publish())', t || '_adm', t);
  end loop;
end $$;
