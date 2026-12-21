-- =====================================================================
--  Permissões (rode DEPOIS de schema.sql e admin.sql; pode rodar de novo quando quiser)
--  Projetos novos do Supabase não concedem nada sozinhos. Este arquivo concede o
--  mínimo necessário; quem decide as LINHAS que cada um vê é o RLS de cada tabela.
-- =====================================================================
grant usage on schema public to authenticated;

-- Tabelas: começa do zero e concede só o necessário
revoke all on all tables in schema public from authenticated, anon;
grant select, insert, delete on all tables in schema public to authenticated;

-- Update só nas colunas que o app realmente edita (is_admin etc. ficam bloqueadas)
grant update (display_name, bio, color, avatar_path, last_seen) on public.profiles to authenticated;
grant update (name, color)  on public.conversations to authenticated;
grant update (last_read_at) on public.conversation_members to authenticated;
grant update (deleted)      on public.messages to authenticated;
grant update on public.push_tokens to authenticated; -- o app registra o aparelho com upsert (a RLS limita as linhas ao próprio usuário)
grant usage on schema public to service_role; grant select, insert, update, delete on all tables in schema public to service_role; -- a funcao push (chave de servico) le as tabelas

grant usage, select on all sequences in schema public to authenticated;

-- Funções: ninguém executa nada por padrão; libera só as que o app chama
revoke execute on all functions in schema public from public, anon, authenticated;

grant execute on function public.is_member(uuid)               to authenticated;  -- usada pelo RLS
grant execute on function public.is_admin(uuid)                to authenticated;  -- usada pelo RLS
grant execute on function public.get_or_create_dm(uuid)        to authenticated;
grant execute on function public.create_group(text, uuid[])    to authenticated;
grant execute on function public.add_members(uuid, uuid[])     to authenticated;
grant execute on function public.remove_member(uuid, uuid)     to authenticated;
grant execute on function public.make_admin(uuid, uuid)        to authenticated;
grant execute on function public._i_am_admin()                 to authenticated;
grant execute on function public.admin_create_user(text, text, text) to authenticated;
grant execute on function public.admin_set_password(uuid, text) to authenticated;
grant execute on function public.admin_delete_user(uuid)       to authenticated;
-- _create_user continua SEM permissão para o app (só o SQL Editor usa)

-- Funções de NPC (só se o npc.sql já foi rodado)
do $$ begin
  if to_regprocedure('public.admin_create_npc(text)') is not null then
    grant execute on function public.admin_create_npc(text) to authenticated;
  end if;
  if to_regprocedure('public.admin_npc_login(uuid)') is not null then
    grant execute on function public.admin_npc_login(uuid) to authenticated;
  end if;
end $$;
