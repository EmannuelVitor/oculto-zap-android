update public.news n set image_url = v.url from (values
('Jornais antigos somem do arquivo municipal', 'https://images.rawpixel.com/editor_1024/czNmcy1wcml2YXRlL3Jhd3BpeGVsX2ltYWdlcy93ZWJzaXRlX2NvbnRlbnQvbHIvcHgxMTczODYxLWltYWdlLWt3dnk0djVlLmpwZw.jpg'),
('A virada de 2016 para 2017 terá um segundo a mais', 'https://cdn.stocksnap.io/img-thumbs/960w/MKOQFDGJZW.jpg'),
('Lenda: o ônibus das 3h15', 'https://live.staticflickr.com/65535/55673057426_1c3bb5820d_b.jpg'),
('Quem era a loira do banco da praça?', 'https://cdn.stocksnap.io/img-thumbs/960w/GWU3K82LWX.jpg'),
('Portão do antigo Hospital João Antonio de Barbacena amanhece aberto', 'https://live.staticflickr.com/5323/8849273077_8c84a9536b_b.jpg'),
('Moradores reclamam de cheiro forte perto da represa', 'https://live.staticflickr.com/65535/54135167671_5dee37ee93_b.jpg'),
('Lenda: o assobio do canavial', 'https://pd.w.org/2025/07/642686391d7192591.57331847-2048x1536.jpg')
) as v(title, url) where n.title = v.title;
select title, image_url is not null as tem_imagem from public.news where created_at >= '2026-12-24' order by created_at;
