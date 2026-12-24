-- Conta de espectador: lê todos os grupos e a Cidade, nunca escreve e não vê conversas privadas.
alter table public.profiles add column if not exists is_spectator boolean not null default false;

create or replace function public._is_spectator() returns boolean
language sql stable security definer set search_path = public as
$$ select coalesce((select is_spectator from profiles where id = auth.uid()), false) $$;

create or replace function public._spectator_sees(cid uuid) returns boolean
language sql stable security definer set search_path = public as
$$ select public._is_spectator() and exists (select 1 from conversations where id = cid and type = 'group') $$;

drop policy if exists cv_sel_spec on public.conversations;
create policy cv_sel_spec on public.conversations for select to authenticated using (public._spectator_sees(id));
drop policy if exists m_sel_spec on public.conversation_members;
create policy m_sel_spec on public.conversation_members for select to authenticated using (public._spectator_sees(conversation_id));
drop policy if exists ms_sel_spec on public.messages;
create policy ms_sel_spec on public.messages for select to authenticated using (public._spectator_sees(conversation_id));

-- Gatilhos valem também dentro das funções do servidor.
create or replace function public._block_spectator() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if public._is_spectator() then raise exception 'conta de espectador: somente leitura'; end if;
  -- IF separado: o PL/pgSQL avalia a expressão inteira, e só esta tabela tem new.user_id.
  if tg_table_name = 'conversation_members' and tg_op = 'INSERT' then
    if exists (select 1 from profiles where id = new.user_id and is_spectator) then
      raise exception 'a conta de espectador não participa de conversas';
    end if;
  end if;
  if tg_op = 'DELETE' then return old; end if;
  return new;
end $$;

do $$
declare t text;
begin
  for t in select tablename from pg_tables where schemaname = 'public' and tablename <> 'push_tokens' loop
    execute format('drop trigger if exists zz_block_spectator on public.%I', t);
    execute format('create trigger zz_block_spectator before insert or update or delete on public.%I for each row execute function public._block_spectator()', t);
  end loop;
end $$;

drop policy if exists spec_no_upload on storage.objects;
create policy spec_no_upload on storage.objects as restrictive for insert to authenticated with check (not public._is_spectator());
drop policy if exists spec_no_update on storage.objects;
create policy spec_no_update on storage.objects as restrictive for update to authenticated using (not public._is_spectator());
drop policy if exists spec_no_delete on storage.objects;
create policy spec_no_delete on storage.objects as restrictive for delete to authenticated using (not public._is_spectator());

-- Só o Mestre cria; número e senha são gerados e devolvidos uma única vez.
create or replace function public.admin_create_spectator(dname text default null)
returns jsonb language plpgsql security definer set search_path = public as $$
declare r jsonb; uid uuid;
begin
  if not _i_am_admin() then raise exception 'apenas o admin'; end if;
  r := admin_create_user(null, null, coalesce(nullif(trim(dname), ''), 'Espectador'));
  select id into uid from profiles where username = r->>'phone';
  delete from conversation_members where user_id = uid;
  delete from contacts where owner = uid or contact = uid;
  update profiles set is_spectator = true where id = uid;
  return r;
end $$;
revoke execute on function public.admin_create_spectator(text) from public, anon;
grant execute on function public.admin_create_spectator(text) to authenticated;
