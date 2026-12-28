-- Tarot: a sorte que o Mestre tira para cada personagem e a carta diária (rank 3 com a Bella).
-- Rodar depois de rank-jogador.sql e espectador.sql. Pode rodar de novo sem erro.
create table if not exists public.luck (
  player_id uuid primary key references public.profiles(id) on delete cascade,
  result text not null check (result in ('azar', 'neutro', 'sorte')),
  drawn_at timestamptz not null default now()
);
alter table public.luck enable row level security;
drop policy if exists luck_admin on public.luck;
create policy luck_admin on public.luck for select to authenticated using (public._i_am_admin());
revoke all on public.luck from anon, authenticated;
grant select on public.luck to authenticated;

-- Só a última carta de cada jogador; o acesso é apenas pelas funções.
create table if not exists public.tarot_draws (
  player_id uuid primary key references public.profiles(id) on delete cascade,
  card int not null check (card between 0 and 21),
  drawn_at timestamptz not null default now()
);
alter table public.tarot_draws enable row level security;
revoke all on public.tarot_draws from anon, authenticated;

do $$
declare t text;
begin
  foreach t in array array['luck', 'tarot_draws'] loop
    execute format('drop trigger if exists zz_block_spectator on public.%I', t);
    execute format('create trigger zz_block_spectator before insert or update or delete on public.%I for each row execute function public._block_spectator()', t);
  end loop;
end $$;

create or replace function public.admin_luck_draw(p_player uuid)
returns text language plpgsql security definer set search_path = public as $$
declare r text := (array['azar', 'neutro', 'sorte'])[1 + floor(random() * 3)::int];
begin
  if not _i_am_admin() then raise exception 'apenas o admin'; end if;
  if not exists (select 1 from profiles where id = p_player and not is_npc and not is_spectator and not is_admin) then
    raise exception 'escolha um jogador';
  end if;
  insert into luck (player_id, result) values (p_player, r)
    on conflict (player_id) do update set result = excluded.result, drawn_at = now();
  return r;
end $$;

create or replace function public.admin_luck_clear(p_player uuid)
returns void language plpgsql security definer set search_path = public as $$
begin
  if not _i_am_admin() then raise exception 'apenas o admin'; end if;
  update luck set result = 'neutro' where player_id = p_player and result = 'azar';
end $$;

-- wait = segundos até poder tirar outra carta (relógio do servidor).
create or replace function public.tarot_status(p_npc uuid)
returns table(unlocked boolean, card int, wait int) language plpgsql stable security definer set search_path = public as $$
declare ok boolean; d tarot_draws;
begin
  ok := exists (select 1 from profiles where id = p_npc and is_npc and display_name ilike 'bella%')
    and exists (select 1 from profiles where id = auth.uid() and not is_npc and not is_spectator and not is_admin)
    and (select m.rank from my_rank(p_npc) m) >= 3;
  if ok then select * into d from tarot_draws where player_id = auth.uid(); end if;
  return query select ok, d.card,
    case when d.drawn_at is null then 0 else greatest(0, ceil(extract(epoch from d.drawn_at + interval '24 hours' - now())))::int end;
end $$;

create or replace function public.tarot_draw(p_npc uuid)
returns table(unlocked boolean, card int, wait int) language plpgsql security definer set search_path = public as $$
declare s record;
begin
  perform pg_advisory_xact_lock(hashtext('tarot:' || auth.uid()::text));
  select * into s from tarot_status(p_npc);
  if not s.unlocked then raise exception 'tarot bloqueado'; end if;
  if s.wait = 0 then
    insert into tarot_draws (player_id, card) values (auth.uid(), floor(random() * 22)::int)
      on conflict (player_id) do update set card = excluded.card, drawn_at = now();
  end if;
  return query select * from tarot_status(p_npc);
end $$;

revoke execute on function public.admin_luck_draw(uuid), public.admin_luck_clear(uuid), public.tarot_status(uuid), public.tarot_draw(uuid) from public, anon;
grant execute on function public.admin_luck_draw(uuid), public.admin_luck_clear(uuid), public.tarot_status(uuid), public.tarot_draw(uuid) to authenticated;
