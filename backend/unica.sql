-- Foto de visualizacao unica: arquivo em bucket privado, liberado uma vez por pessoa
alter table public.messages drop constraint if exists messages_kind_check;
alter table public.messages add constraint messages_kind_check check (kind in ('text','image','audio','roll','system','once'));

create table if not exists public.message_views (
  message_id uuid not null references public.messages(id) on delete cascade,
  user_id    uuid not null references public.profiles(id) on delete cascade,
  opened_at  timestamptz not null default now(),
  primary key (message_id, user_id)
);
alter table public.message_views enable row level security;
drop policy if exists mv_sel on public.message_views;
create policy mv_sel on public.message_views for select to authenticated using (
  user_id = auth.uid() or exists (select 1 from public.messages m where m.id = message_id and m.sender_id = auth.uid()));
revoke all on public.message_views from anon, authenticated;
grant select on public.message_views to authenticated;

create or replace function public.open_once(mid uuid) returns text
language plpgsql security definer set search_path = public as $$
declare p text; n int;
begin
  select media_path into p from messages
   where id = mid and kind = 'once' and not deleted and sender_id <> auth.uid()
     and media_path like sender_id::text || '/%' and is_member(conversation_id);
  if p is null then raise exception 'Foto indisponivel'; end if;
  insert into message_views (message_id, user_id) values (mid, auth.uid()) on conflict do nothing;
  get diagnostics n = row_count;
  if n = 0 then raise exception 'Voce ja abriu esta foto'; end if;
  return p;
end $$;
revoke execute on function public.open_once(uuid) from public, anon;
grant execute on function public.open_once(uuid) to authenticated;

insert into storage.buckets (id, name, public) values ('once', 'once', false) on conflict (id) do update set public = false;
drop policy if exists once_ins on storage.objects;
create policy once_ins on storage.objects for insert to authenticated
  with check (bucket_id = 'once' and (storage.foldername(name))[1] = auth.uid()::text);
drop policy if exists once_sel on storage.objects;
create policy once_sel on storage.objects for select to authenticated using (
  bucket_id = 'once' and exists (
    select 1 from public.message_views v join public.messages m on m.id = v.message_id
     where m.media_path = objects.name and m.media_path like m.sender_id::text || '/%'
       and v.user_id = auth.uid() and v.opened_at > now() - interval '1 minute'));
select (select public from storage.buckets where id = 'once') as bucket_publico,
       (select count(*) from pg_policies where policyname in ('once_ins','once_sel','mv_sel')) as regras;
