-- Responder mensagem e marcar pessoas com @
alter table public.messages add column if not exists reply_to uuid references public.messages(id) on delete set null;
alter table public.messages add column if not exists mentions uuid[] not null default '{}';
