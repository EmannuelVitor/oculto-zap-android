-- Tokens de notificação dos celulares (APK). Rode uma vez no SQL Editor.
create table if not exists public.push_tokens (
  token      text primary key,
  user_id    uuid not null default auth.uid() references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now()
);
alter table public.push_tokens enable row level security;
drop policy if exists pt_all on public.push_tokens;
create policy pt_all on public.push_tokens for all to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
