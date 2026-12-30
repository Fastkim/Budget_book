create schema if not exists chagok_private;
revoke all on schema chagok_private from public;
grant usage on schema chagok_private to anon, authenticated;
create table chagok_private.devices(
 owner_id uuid primary key references public.chagok_books(owner_id) on delete cascade,
 fingerprint bytea not null unique, expires timestamptz not null
);
create table chagok_private.receipts(
 owner_id uuid references public.chagok_books(owner_id) on delete cascade,
 event_id uuid, primary key(owner_id,event_id)
);
alter table chagok_private.devices enable row level security;
alter table chagok_private.receipts enable row level security;
revoke all on chagok_private.devices,chagok_private.receipts from anon,authenticated,public;

create function chagok_private.pair_device(secret text) returns boolean language plpgsql security definer set search_path='' as $$
begin
 if not exists(select 1 from public.chagok_books where owner_id=auth.uid()) then raise exception 'Denied'; end if;
 if secret='' then
    delete from chagok_private.devices where owner_id=auth.uid();
 elsif secret ~ '^[A-Za-z0-9_-]{43}$' then
    insert into chagok_private.devices values(auth.uid(),sha256(convert_to(secret,'UTF8')),now()+interval '90 days')
    on conflict(owner_id) do update set fingerprint=excluded.fingerprint, expires=excluded.expires;
 else raise exception 'Invalid key'; end if;
 return true;
end $$;
create function public.chagok_pair(secret text) returns boolean language sql security invoker set search_path='' as $$
 select chagok_private.pair_device(secret)
$$;
revoke all on function chagok_private.pair_device(text), public.chagok_pair(text) from public,anon,authenticated;
grant execute on function chagok_private.pair_device(text), public.chagok_pair(text) to authenticated;

create function chagok_private.receive_event(secret text, event jsonb) returns boolean language plpgsql security definer set search_path='' as $$
declare uid uuid; eid uuid; item jsonb; kind text; cat text; day date; amount bigint;
begin
 select owner_id into uid from chagok_private.devices where fingerprint=sha256(convert_to(secret,'UTF8')) and expires>now() for share;
 if uid is null then raise exception 'Denied'; end if;
 eid:=(event->>'id')::uuid;
 kind:=event->>'type'; cat:=event->>'category';
 day:=(event->>'date')::date;
 amount:=(event->>'amount')::bigint;
 if (eid is not null and amount between 1 and 999999999999 and day between date '1900-01-01' and (now() at time zone 'Asia/Seoul')::date+1
 and ((kind='income' and cat='salary') or (kind='expense' and cat in ('food','cafe','transport','health','shopping','other')))) is not true then raise exception 'Invalid entry'; end if;
 insert into chagok_private.receipts values(uid,eid) on conflict do nothing;
 if not found then return true; end if;
 item:=jsonb_build_object('id',eid,'type',kind,'category',cat,'amount',amount,'date',day,
 'payment',case when kind='income' then 'transfer' else 'card' end,
 'note',case when kind='income' then '급여 입금' else '카드 승인' end);
 update public.chagok_books set entries=entries||jsonb_build_array(item)
 where owner_id=uid and not entries @> jsonb_build_array(jsonb_build_object('id',eid));
 return true;
end $$;
create function public.chagok_receive(secret text,event jsonb) returns boolean language sql security invoker set search_path='' as $$
 select chagok_private.receive_event(secret,event)
$$;
revoke all on function chagok_private.receive_event(text,jsonb),public.chagok_receive(text,jsonb) from public,anon,authenticated;
grant execute on function chagok_private.receive_event(text,jsonb),public.chagok_receive(text,jsonb) to anon;