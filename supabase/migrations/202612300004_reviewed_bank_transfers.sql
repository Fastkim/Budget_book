create or replace function chagok_private.receive_event(secret text, event jsonb) returns boolean language plpgsql security definer set search_path='' as $$
declare uid uuid; eid uuid; item jsonb; kind text; cat text; day date; amount bigint; previous jsonb; cancelled boolean;
begin
 select owner_id into uid from chagok_private.devices where fingerprint=sha256(convert_to(secret,'UTF8')) and expires>now() for share;
 if uid is null then raise exception 'Denied'; end if;
 eid:=(event->>'id')::uuid;
 kind:=event->>'type'; cat:=event->>'category';
 day:=(event->>'date')::date;
 amount:=(event->>'amount')::bigint;
 if (eid is not null and amount between 1 and 999999999999 and day between date '1900-01-01' and (now() at time zone 'Asia/Seoul')::date+1
 and ((kind='income' and cat in ('salary','other-income')) or (kind='expense' and cat in ('food','cafe','transport','health','shopping','other')))) is not true then raise exception 'Invalid entry'; end if;
 item:=jsonb_build_object('id',eid,'type',kind,'category',cat,'amount',amount,'date',day,
 'payment',case when kind='income' or event->>'payment'='transfer' then 'transfer' else 'card' end,
 'note',case when cat='salary' then '급여 입금' when kind='income' then '계좌 입금' when event->>'payment'='transfer' then '계좌 출금' else coalesce(nullif(left(event->>'note',100),''),'카드 승인') end);
 cancelled:=coalesce(event->>'cancelled','false')='true' and kind='expense' and item->>'payment'='card';
 insert into chagok_private.receipts(owner_id,event_id,original,voided)
 values(uid,eid,item,cancelled) on conflict do nothing;
 if not found then
   if cancelled then
     update chagok_private.receipts set voided=true
      where owner_id=uid and event_id=eid and original=item and not voided returning original into previous;
     if found then
       update public.chagok_books b set entries=(
         select coalesce(jsonb_agg(x order by pos),'[]'::jsonb)
         from jsonb_array_elements(b.entries) with ordinality as t(x,pos) where x<>previous
       ) where b.owner_id=uid and b.entries @> jsonb_build_array(previous);
     end if;
   end if;
   return true;
 end if;
 if cancelled then return true; end if;
 update public.chagok_books set entries=entries||jsonb_build_array(item)
 where owner_id=uid and not entries @> jsonb_build_array(jsonb_build_object('id',eid));
 return true;
end $$;
