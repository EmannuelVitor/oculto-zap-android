-- Permissões das tabelas para usuários logados (projetos novos do Supabase não concedem sozinhos).
-- A segurança continua sendo feita pelas regras RLS de cada tabela.

grant usage on schema public to authenticated;

grant select, insert, update, delete on all tables in schema public to authenticated;
grant usage, select on all sequences in schema public to authenticated;
grant execute on all functions in schema public to authenticated;

-- vale também para o que for criado depois
alter default privileges in schema public grant select, insert, update, delete on tables to authenticated;
alter default privileges in schema public grant usage, select on sequences to authenticated;
alter default privileges in schema public grant execute on functions to authenticated;
