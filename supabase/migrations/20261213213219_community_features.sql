alter table public.posts
  add column image_alt text,
  add column sensitive boolean not null default false,
  add constraint post_image_alt check (
    image_alt is null or (media_path is not null and length(trim(image_alt)) between 1 and 300)
  );

create table private.saved_posts (
  user_id uuid references private.profiles on delete cascade,
  post_id uuid references public.posts on delete cascade,
  primary key(user_id,post_id)
);
create index saved_posts_by_post on private.saved_posts(post_id);
revoke all on private.saved_posts from public,anon,authenticated,service_role;
alter table private.saved_posts enable row level security;
grant select,insert,delete on private.saved_posts to vibely_api;
create policy server_saved_posts on private.saved_posts for all to vibely_api using(true) with check(true);
