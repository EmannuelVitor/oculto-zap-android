-- Correcao: a funcao push (chave de servico) precisa ler as tabelas para achar quem recebe o aviso.
-- Nao afeta o app dos jogadores: a chave de servico so existe dentro do Supabase.
grant usage on schema public to service_role;
grant select, insert, update, delete on all tables in schema public to service_role;
grant usage, select on all sequences in schema public to service_role;
