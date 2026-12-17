-- The first image remains on the post for existing clients.
create table private.post_photos (
    post_id uuid not null references public.posts on delete cascade,
    position smallint not null check (position between 2 and 4),
    path text unique not null,
    alt text check (length(alt) <= 300),
    primary key (post_id,position)
);
revoke all on private.post_photos from public, anon, authenticated, service_role;
alter table private.post_photos enable row level security;
grant select,insert on private.post_photos to vibely_api;
create policy post_photos_api on private.post_photos to vibely_api using (true) with check (true);

create function private.queue_album_removal() returns trigger
language plpgsql security definer set search_path='' as $$
begin
    insert into private.purge_queue(path) values(old.path) on conflict do nothing;
    return old;
end $$;
revoke all on function private.queue_album_removal() from public;
create trigger remove_album_photo after delete on private.post_photos
    for each row execute function private.queue_album_removal();
