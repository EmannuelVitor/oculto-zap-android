-- Mestre: falar como NPC dentro da conversa e remover de vez os registros de mensagens apagadas
grant delete on public.messages to authenticated;
drop policy if exists ms_del on public.messages;
create policy ms_del on public.messages for delete to authenticated
  using (deleted and public._can_publish() and public.is_member(conversation_id));

drop policy if exists ms_upd_npc on public.messages;
create policy ms_upd_npc on public.messages for update to authenticated
  using (public._can_publish() and public.is_member(conversation_id) and exists (select 1 from public.profiles p where p.id = sender_id and p.is_npc))
  with check (public._can_publish() and public.is_member(conversation_id));

create or replace function public.send_as(p_npc uuid, p_cid uuid, p_kind text, p_body text default null, p_media text default null, p_reply uuid default null, p_mentions uuid[] default '{}')
returns public.messages language plpgsql security definer set search_path = public as $$
declare r public.messages;
begin
  if not public._can_publish() or not public.is_member(p_cid)
     or not exists (select 1 from profiles where id = p_npc and is_npc)
     or p_kind not in ('text','image','audio','roll','once')
     or (p_media is not null and p_media not like auth.uid()::text || '/%')
  then raise exception 'Nao permitido'; end if;
  insert into messages (conversation_id, sender_id, kind, body, media_path, reply_to, mentions)
  values (p_cid, p_npc, p_kind, p_body, p_media, p_reply, coalesce(p_mentions, '{}')) returning * into r;
  return r;
end $$;
revoke execute on function public.send_as(uuid, uuid, text, text, text, uuid, uuid[]) from public, anon;
grant execute on function public.send_as(uuid, uuid, text, text, text, uuid, uuid[]) to authenticated;

-- foto de visualizacao unica enviada como NPC: o arquivo fica na pasta do Mestre
create or replace function public.open_once(mid uuid) returns text
language plpgsql security definer set search_path = public as $$
declare p text; n int;
begin
  select m.media_path into p from messages m
   where m.id = mid and m.kind = 'once' and not m.deleted and m.sender_id <> auth.uid() and is_member(m.conversation_id)
     and (m.media_path like m.sender_id::text || '/%' or exists (select 1 from profiles s where s.id = m.sender_id and s.is_npc));
  if p is null then raise exception 'Foto indisponivel'; end if;
  insert into message_views (message_id, user_id) values (mid, auth.uid()) on conflict do nothing;
  get diagnostics n = row_count;
  if n = 0 then raise exception 'Voce ja abriu esta foto'; end if;
  return p;
end $$;
drop policy if exists once_sel on storage.objects;
create policy once_sel on storage.objects for select to authenticated using (
  bucket_id = 'once' and exists (
    select 1 from public.message_views v join public.messages m on m.id = v.message_id
     where m.media_path = objects.name
       and (m.media_path like m.sender_id::text || '/%' or exists (select 1 from public.profiles s where s.id = m.sender_id and s.is_npc))
       and v.user_id = auth.uid() and v.opened_at > now() - interval '1 minute'));
select (select count(*) from pg_policies where policyname in ('ms_del','ms_upd_npc','once_sel')) as regras,
       has_function_privilege('authenticated', 'public.send_as(uuid,uuid,text,text,text,uuid,uuid[])', 'execute') as envio_como_npc;
