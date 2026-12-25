-- Avisos do Mestre: mensagens não lidas dele e de todos os NPCs (só leitura, só para o admin).
create or replace function public.admin_unread()
returns table(character_id uuid, conversation_id uuid, conv_type text, conv_name text, peer_id uuid,
              unread int, last_sender uuid, last_kind text, last_body text, last_at timestamptz)
language plpgsql stable security definer set search_path = public as $$
begin
  if not _i_am_admin() then raise exception 'apenas o admin'; end if;
  return query
  select cm.user_id, c.id, c.type::text, c.name::text,
         (select o.user_id from conversation_members o where o.conversation_id = c.id and o.user_id <> cm.user_id limit 1),
         n.total, n.sender_id, n.kind::text, case when n.kind::text in ('text','roll') then left(n.body, 120) end, n.created_at
  from conversation_members cm
  join profiles me on me.id = cm.user_id and (me.is_npc or me.id = auth.uid())
  join conversations c on c.id = cm.conversation_id
  join lateral (
    select m.sender_id, m.kind, m.body, m.created_at, (count(*) over ())::int as total
    from messages m join profiles s on s.id = m.sender_id
    where m.conversation_id = c.id and not m.deleted and m.kind::text <> 'system'
      and m.sender_id <> cm.user_id and m.sender_id <> auth.uid() and not s.is_npc
      and m.created_at > coalesce(cm.last_read_at, cm.joined_at)
    order by m.created_at desc limit 1
  ) n on true
  order by n.created_at desc;
end $$;
revoke execute on function public.admin_unread() from public, anon;
grant execute on function public.admin_unread() to authenticated;
