alter table public.news add column if not exists source text not null default 'Jornal da Cidade' check (char_length(source) between 1 and 60);
alter table public.news add column if not exists image_url text check (image_url is null or image_url like 'https://%');
insert into public.news (source, title, body, created_at, author)
select v.source, v.title, v.body, v.quando::timestamptz, null::uuid
from (values
('Babado do Coreto', 'Quem era a loira do banco da praça?', 'Três leitoras juram que viram o filho do dono da farmácia de papo com uma moça de vestido branco, perto da meia-noite. O detalhe: ele diz que estava sozinho. A gente só conta o que ouve, hein.', '2026-12-24 18:00:00-03'),
('Rio Preto em Foco', 'Portão do antigo Hospital João Antonio de Barbacena amanhece aberto', 'Fechado desde 1989, o hospital da estrada de terra apareceu com o cadeado no chão nesta manhã. A prefeitura diz que foi vandalismo. O vigia de uma chácara vizinha afirma que ninguém passou por lá a noite inteira.', '2026-12-25 12:00:00-03'),
('Causos do Noroeste', 'Lenda: a enfermeira da ala 3', 'Os antigos contam que uma enfermeira do Barbacena nunca soube que o hospital fechou em 1989. Quem passa a pé pela estrada ouve um carrinho de remédios e uma voz chamando pelo nome. Regra da roça: não responda.', '2026-12-26 20:00:00-03'),
('Rio Preto em Foco', 'Moradores reclamam de cheiro forte perto da represa', 'O incômodo começou depois da chuva. Pescadores dizem que os peixes sumiram da margem de cima e que os cachorros da região se recusam a descer até a água.', '2026-12-27 09:00:00-03'),
('Causos do Noroeste', 'Lenda: o assobio do canavial', 'Quem volta tarde pela vicinal conhece: um assobio de três notas vindo da cana. Se parecer longe, está perto. Seu avô mandaria andar sem olhar para trás e entrar em casa de costas.', '2026-12-27 22:00:00-03'),
('Babado do Coreto', 'Ex-funcionário do Barbacena quebra o silêncio na fila do mercado', 'Um senhor que diz ter trabalhado no arquivo do hospital soltou que nem todo paciente saiu de lá em 1989. Depois pagou o pão, ficou pálido e foi embora sem o troco.', '2026-12-28 14:00:00-03'),
('Causos do Noroeste', 'Lenda: o ônibus das 3h15', 'Não existe linha nesse horário, mas há quem jure ter visto um ônibus antigo, de luz amarela, parado no ponto da saída da cidade. O letreiro diz Barbacena. Quem sobe só é visto de novo na outra semana, sem lembrar de nada.', '2026-12-30 09:00:00-03'),
('Rio Preto em Foco', 'Telefone público toca de madrugada no centro', 'Comerciantes relatam que o orelhão em frente à rodoviária toca todos os dias no mesmo horário. A operadora informa que o aparelho está desligado há meses.', '2026-12-30 23:00:00-03')
) as v(source, title, body, quando)
where not exists (select 1 from public.news n where n.title = v.title);
select to_char(created_at at time zone 'America/Sao_Paulo','DD/MM HH24:MI') as libera, source, title from public.news where created_at > now() order by created_at;
