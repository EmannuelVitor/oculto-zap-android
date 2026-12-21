-- Aba "Mesa": Noticias, Calendario e Missoes. Rode uma vez no SQL Editor do Supabase.
-- Todos os jogadores leem; so o Mestre (admin) cria, edita e apaga.

create table if not exists public.news (
  id         uuid primary key default gen_random_uuid(),
  title      text not null check (char_length(title) between 1 and 120),
  body       text not null default '' check (char_length(body) <= 4000),
  author     uuid default auth.uid() references public.profiles(id) on delete set null,
  created_at timestamptz not null default now()
);

create table if not exists public.events (
  id          uuid primary key default gen_random_uuid(),
  title       text not null check (char_length(title) between 1 and 120),
  description text not null default '' check (char_length(description) <= 2000),
  starts_at   timestamptz not null,
  created_at  timestamptz not null default now()
);

create table if not exists public.quests (
  id          uuid primary key default gen_random_uuid(),
  title       text not null check (char_length(title) between 1 and 120),
  description text not null default '' check (char_length(description) <= 4000),
  reward      text not null default '' check (char_length(reward) <= 300),
  status      text not null default 'ativa' check (status in ('ativa', 'concluida', 'falhou')),
  created_at  timestamptz not null default now()
);

do $$
declare t text;
begin
  foreach t in array array['news', 'events', 'quests'] loop
    execute format('alter table public.%I enable row level security', t);
    execute format('drop policy if exists %I on public.%I', t || '_sel', t);
    execute format('drop policy if exists %I on public.%I', t || '_adm', t);
    execute format('create policy %I on public.%I for select to authenticated using (true)', t || '_sel', t);
    execute format('create policy %I on public.%I for all to authenticated using (public._i_am_admin()) with check (public._i_am_admin())', t || '_adm', t);
    execute format('grant select, insert, update, delete on public.%I to authenticated', t);
    execute format('grant select, insert, update, delete on public.%I to service_role', t);
  end loop;
end $$;
