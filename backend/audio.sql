-- Permite mensagens de áudio (rode uma vez no SQL Editor)
alter table public.messages drop constraint if exists messages_kind_check;
alter table public.messages add constraint messages_kind_check
  check (kind in ('text','image','roll','system','audio'));
