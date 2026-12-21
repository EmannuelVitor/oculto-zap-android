-- Correcao: permite o app registrar o aparelho para receber notificacoes.
-- A RLS da tabela ja limita cada usuario as proprias linhas.
grant update on public.push_tokens to authenticated;
