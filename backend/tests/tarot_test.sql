-- Teste local do tarot.sql num PostgreSQL descartável (NÃO rodar no Supabase).
--   cd backend/tests && psql -v ON_ERROR_STOP=1 -d banco_vazio -f tarot_test.sql
\set QUIET on
set client_min_messages = warning;
drop schema if exists public cascade; create schema public;
drop schema if exists auth cascade; create schema auth;
do $$ begin create role anon; exception when duplicate_object then null; end $$;
do $$ begin create role authenticated; exception when duplicate_object then null; end $$;
grant usage on schema public, auth to anon, authenticated;
create function auth.uid() returns uuid language sql stable as $$ select nullif(current_setting('test.uid', true), '')::uuid $$;
create table public.profiles (id uuid primary key, display_name text not null, is_npc bool not null default false,
  is_admin bool not null default false, is_spectator bool not null default false);
create table public.scenes (id uuid primary key default gen_random_uuid());
create table public.bond_log (player_id uuid, npc_id uuid, source text, points int);
create function public.my_bond(p_npc uuid) returns int language sql as $$ select 0 $$;
create function public._i_am_admin() returns boolean language sql stable security definer set search_path = public as
$$ select coalesce((select is_admin from profiles where id = auth.uid()), false) $$;
create function public._block_spectator() returns trigger language plpgsql as
$$ begin if tg_op = 'DELETE' then return old; end if; return new; end $$;

insert into profiles (id, display_name, is_npc, is_admin, is_spectator) values
  ('00000000-0000-0000-0000-00000000000a', 'Mestre', false, true, false),
  ('00000000-0000-0000-0000-000000000001', 'Tobias', false, false, false),
  ('00000000-0000-0000-0000-000000000002', 'Milton', false, false, false),
  ('00000000-0000-0000-0000-00000000000e', 'Espectador', false, false, true),
  ('00000000-0000-0000-0000-0000000000b1', 'Bella Rossi', true, false, false),
  ('00000000-0000-0000-0000-0000000000c1', 'Nagisa', true, false, false);
-- Tobias: rank 3 com Bella e com Nagisa. Milton: rank 2 com Bella.
insert into bond_log select p::uuid, n::uuid, s, v from (values
  ('00000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-0000000000b1', 18),
  ('00000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-0000000000c1', 18),
  ('00000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-0000000000b1', 12)) x(p, n, v),
  (values ('app'), ('story')) y(s);

\i ../rank-jogador.sql
\i ../tarot.sql
\i ../tarot.sql

-- Mestre
set role authenticated;
set test.uid = '00000000-0000-0000-0000-00000000000a';
do $$
declare t uuid := '00000000-0000-0000-0000-000000000001'; r text; seen text[] := '{}'; alvo uuid;
begin
  for i in 1..300 loop
    r := admin_luck_draw(t);
    assert r in ('azar', 'neutro', 'sorte'), 'resultado fora da lista: ' || r;
    if not r = any(seen) then seen := seen || r; end if;
  end loop;
  assert array_length(seen, 1) = 3, 'nao saiu tudo: ' || seen::text;
  assert (select count(*) from luck) = 1, 'nova tiragem deve substituir';
  while admin_luck_draw(t) <> 'azar' loop end loop;
  perform admin_luck_clear(t);
  assert (select result from luck where player_id = t) = 'neutro', 'azar nao foi removido';
  while admin_luck_draw(t) <> 'sorte' loop end loop;
  perform admin_luck_clear(t);
  assert (select result from luck where player_id = t) = 'sorte', 'remover azar nao pode tirar a sorte';
  foreach alvo in array array['00000000-0000-0000-0000-0000000000b1', '00000000-0000-0000-0000-00000000000e', '00000000-0000-0000-0000-00000000000a']::uuid[] loop
    begin perform admin_luck_draw(alvo); raise exception 'aceitou alvo invalido %', alvo;
    exception when others then assert sqlerrm = 'escolha um jogador', sqlerrm; end;
  end loop;
end $$;

-- Jogador com rank 3
set test.uid = '00000000-0000-0000-0000-000000000001';
do $$
declare bella uuid := '00000000-0000-0000-0000-0000000000b1'; a record; b record;
begin
  begin perform admin_luck_draw(auth.uid()); raise exception 'jogador tirou sorte';
  exception when others then assert sqlerrm = 'apenas o admin', sqlerrm; end;
  begin perform admin_luck_clear(auth.uid()); raise exception 'jogador removeu azar';
  exception when others then assert sqlerrm = 'apenas o admin', sqlerrm; end;
  assert (select count(*) from luck) = 0, 'jogador leu a sorte';
  begin perform * from tarot_draws; raise exception 'jogador leu tarot_draws';
  exception when insufficient_privilege then null; end;
  select * into a from tarot_status(bella);
  assert a.unlocked and a.card is null and a.wait = 0, 'estado inicial: ' || a::text;
  select * into a from tarot_draw(bella);
  assert a.card between 0 and 21 and a.wait between 86390 and 86400, 'primeira carta: ' || a::text;
  select * into b from tarot_draw(bella);
  assert b.card = a.card and b.wait > 0, 'segunda tiragem deve repetir: ' || b::text;
  select * into b from tarot_status('00000000-0000-0000-0000-0000000000c1');
  assert not b.unlocked and b.card is null, 'outro NPC liberou';
  begin perform tarot_draw('00000000-0000-0000-0000-0000000000c1'); raise exception 'tirou com outro NPC';
  exception when others then assert sqlerrm = 'tarot bloqueado', sqlerrm; end;
end $$;

-- 25 horas depois
reset role;
update tarot_draws set drawn_at = now() - interval '25 hours';
set role authenticated;
do $$
declare bella uuid := '00000000-0000-0000-0000-0000000000b1'; a record;
begin
  select * into a from tarot_status(bella);
  assert a.wait = 0 and a.card is not null, 'depois de 25h: ' || a::text;
  select * into a from tarot_draw(bella);
  assert a.wait between 86390 and 86400, 'nao gravou nova tiragem: ' || a::text;
end $$;

-- Rank 2 e espectador
set test.uid = '00000000-0000-0000-0000-000000000002';
do $$
declare bella uuid := '00000000-0000-0000-0000-0000000000b1'; a record;
begin
  select * into a from tarot_status(bella);
  assert not a.unlocked and a.card is null, 'rank 2 liberou';
  begin perform tarot_draw(bella); raise exception 'rank 2 tirou';
  exception when others then assert sqlerrm = 'tarot bloqueado', sqlerrm; end;
end $$;
set test.uid = '00000000-0000-0000-0000-00000000000e';
do $$
begin
  begin perform tarot_draw('00000000-0000-0000-0000-0000000000b1'); raise exception 'espectador tirou';
  exception when others then assert sqlerrm = 'tarot bloqueado', sqlerrm; end;
end $$;
reset role;
do $$ begin
  assert (select count(*) from pg_trigger where tgname = 'zz_block_spectator' and tgrelid in ('luck'::regclass, 'tarot_draws'::regclass)) = 2, 'faltou gatilho de espectador';
end $$;
\echo TAROT OK
