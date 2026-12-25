-- Rank social (1 a 10) de cada cena; vazio = cena avulsa.
alter table public.scenes add column if not exists rank int check (rank between 1 and 10);
