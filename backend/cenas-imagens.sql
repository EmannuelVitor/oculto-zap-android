-- Permite trechos só com imagem (sequências de entrada).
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
    if coalesce(n->>'text', '') <> '' then   -- trecho só com imagem não manda fala
      insert into messages (conversation_id, sender_id, kind, body, created_at)
        values (r.conversation_id, r.npc_id, 'text', pre || (n->>'text'), clock_timestamp()) returning id into mid;
      pre := '';
    end if;
    exit when coalesce(n->>'next', '') = '';
    cur := n->>'next';
  end loop;
  update scene_runs set node = cur, message_id = mid,
    options = array(select c->>'label' from jsonb_array_elements(coalesce(n->'choices', '[]')) c),
    status = case when jsonb_array_length(coalesce(n->'choices', '[]')) > 0 then 'active' else 'done' end
    where id = r.id;
end $$;
revoke execute on function public._scene_play(uuid, text, text) from public, anon, authenticated;
