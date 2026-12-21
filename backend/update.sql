-- Canal de atualizacao do app. Rode uma vez no SQL Editor do Supabase.
-- O app le a tabela app_update; se version_code for maior que o do APK instalado, mostra um aviso com o link de download.
-- Os APKs ficam no bucket publico "updates" (qualquer pessoa com o link baixa, sem login no GitHub).

create table if not exists public.app_update (
  id           int primary key default 1 check (id = 1),
  version_code int  not null,
  version_name text not null,
  url          text not null,
  notes        text not null default '',
  updated_at   timestamptz not null default now()
);

alter table public.app_update enable row level security;
drop policy if exists app_update_sel on public.app_update;
drop policy if exists app_update_adm on public.app_update;
create policy app_update_sel on public.app_update for select to authenticated using (true);
create policy app_update_adm on public.app_update for all to authenticated
  using (public._i_am_admin()) with check (public._i_am_admin());
grant select, insert, update, delete on public.app_update to authenticated;
grant select, insert, update, delete on public.app_update to service_role;

-- Bucket publico para os APKs (so o Mestre envia)
insert into storage.buckets (id, name, public) values ('updates', 'updates', true)
  on conflict (id) do update set public = true;

drop policy if exists updates_sel on storage.objects;
drop policy if exists updates_ins on storage.objects;
drop policy if exists updates_upd on storage.objects;
drop policy if exists updates_del on storage.objects;
create policy updates_sel on storage.objects for select to authenticated using (bucket_id = 'updates');
create policy updates_ins on storage.objects for insert to authenticated with check (bucket_id = 'updates' and public._i_am_admin());
create policy updates_upd on storage.objects for update to authenticated using (bucket_id = 'updates' and public._i_am_admin());
create policy updates_del on storage.objects for delete to authenticated using (bucket_id = 'updates' and public._i_am_admin());
