-- O jogador recebe só o rank e o andamento de cada lado em terços, nunca os pontos.
create or replace function public.my_rank(p_npc uuid)
returns table(rank int, app int, story int) language sql stable security definer set search_path = public as $$
  with p as (
    select coalesce(sum(points) filter (where source = 'app'), 0)::int as a,
           coalesce(sum(points) filter (where source = 'story'), 0)::int as s
    from bond_log where player_id = auth.uid() and npc_id = p_npc),
  r as (select p.*, greatest(0, least(10, floor(least(a, s) / 6.0)))::int as k from p)
  select k,
    case when k = 10 then 3 else greatest(0, least(3, floor((a - k * 6) / 2.0)))::int end,
    case when k = 10 then 3 else greatest(0, least(3, floor((s - k * 6) / 2.0)))::int end
  from r
$$;
revoke execute on function public.my_rank(uuid) from public, anon;
grant execute on function public.my_rank(uuid) to authenticated;
revoke execute on function public.my_bond(uuid) from authenticated;
