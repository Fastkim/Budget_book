create table public.chagok_books (
  owner_id uuid primary key references auth.users(id) on delete cascade,
  revision bigint not null default 0 check (revision >= 0),
  entries jsonb not null default '[]'::jsonb check (jsonb_typeof(entries)='array' and jsonb_array_length(entries)<=100000)
);
alter table public.chagok_books enable row level security;
revoke all on public.chagok_books from public, anon, authenticated;
grant select, update(entries) on public.chagok_books to authenticated;
create policy read_book on public.chagok_books for select to authenticated using ((select auth.uid())=owner_id);
create policy edit_book on public.chagok_books for update to authenticated using ((select auth.uid())=owner_id) with check ((select auth.uid())=owner_id);
create function public.chagok_revision() returns trigger language plpgsql security invoker set search_path='' as $$
begin
  new.revision := old.revision+1;
  return new;
end $$;
revoke execute on function public.chagok_revision() from public, anon, authenticated;
create trigger chagok_change before update on public.chagok_books for each row execute function public.chagok_revision();