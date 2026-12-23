-- Noticias agendadas: jogadores so veem quando chega a data (created_at); o Mestre ve todas na Central.
drop policy if exists news_sel on public.news;
create policy news_sel on public.news for select to authenticated using (created_at <= now());

insert into public.news (title, body, created_at, author)
select v.title, v.body, v.quando::timestamptz, null::uuid
from (values
  ('Centro fica às escuras na véspera de Natal', 'Um apagão atingiu a Rua do Porto e as quadras vizinhas na noite de ontem. Moradores contam que os rádios continuaram ligados mesmo sem energia, repetindo uma contagem. A companhia elétrica fala em falha no transformador e não comenta os relatos.', '2026-12-24 09:00:00-03'),
  ('Sessão de Rogue One é interrompida no cinema do Centro', 'O novo filme de Star Wars lotou as salas neste fim de ano. Na sessão das 21h, a tela exibiu por alguns segundos imagens da Praça da Estação vazia. A gerência devolveu os ingressos e atribuiu o problema ao projetor.', '2026-12-26 09:00:00-03'),
  ('Jornais antigos somem do arquivo municipal', 'Funcionários deram pela falta de várias edições guardadas no arquivo da Rua das Flores. Não há sinal de arrombamento. No livro de visitas, a última assinatura tem a data de um dia que ainda não chegou.', '2026-12-29 09:00:00-03'),
  ('A virada de 2016 para 2017 terá um segundo a mais', 'Os relógios do mundo vão ganhar um segundo extra antes do Ano-Novo. A prefeitura confirma os fogos na Praça da Estação e pede que ninguém siga sozinho para a Rua do Porto depois da meia-noite, sem explicar o motivo.', '2026-12-31 09:00:00-03')
) as v(title, body, quando)
where not exists (select 1 from public.news n where n.title = v.title);
