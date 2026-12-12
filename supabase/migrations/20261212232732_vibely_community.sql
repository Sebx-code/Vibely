-- Local baseline. No historical tables, users or files are overwritten.
create schema if not exists private;
revoke all on schema private from public, anon, authenticated;
create role vibely_api nologin noinherit nobypassrls;
grant vibely_api to postgres;
grant usage on schema private, public to vibely_api;
create table private.legacy_identities (
  firebase_uid text primary key, user_id uuid unique not null references auth.users on delete cascade
);
create table private.reviewers (user_id uuid primary key references auth.users on delete cascade);
create table private.profiles (
  id uuid primary key references auth.users on delete cascade,
  name text not null check(length(trim(name)) between 2 and 60),
  birth_date date not null, bio text check(length(bio)<=500),
  active boolean not null default true, created_at timestamptz not null default now()
);
create table private.interests (
  user_id uuid references private.profiles on delete cascade, label text check(length(label) between 1 and 48),
  primary key(user_id,label)
);
create index interests_label on private.interests(label,user_id);
create table private.student_verifications (
  id uuid primary key default gen_random_uuid(), user_id uuid not null references private.profiles on delete cascade,
  status text not null default 'PENDING' check(status in ('PENDING','VERIFIED','REJECTED','SUSPENDED','EXPIRED')),
  submitted_at timestamptz not null default now(), decided_at timestamptz, expires_at timestamptz,
  reviewer uuid references auth.users on delete set null, reason text check(length(reason)<=240),
  proof_path text unique, check(status <> 'REJECTED' or length(trim(coalesce(reason,'')))>0)
);
create index student_history on private.student_verifications(user_id,submitted_at desc,id desc);
create unique index one_pending on private.student_verifications(user_id) where status='PENDING';
create index pending_queue on private.student_verifications(submitted_at) where status='PENDING';
create index reviewer_history on private.student_verifications(reviewer);
create table private.audit_logs (
  id uuid primary key default gen_random_uuid(), actor uuid not null, action text not null, subject uuid not null,
  created_at timestamptz not null default now()
);
create index audit_recent on private.audit_logs(created_at desc);
create table private.blocked_users (
  owner_id uuid references private.profiles on delete cascade, target uuid references private.profiles on delete cascade,
  primary key(owner_id,target), check(owner_id<>target)
);
create index blocked_target on private.blocked_users(target,owner_id);
create table private.connections (
  id uuid primary key default gen_random_uuid(), sender uuid not null references private.profiles on delete cascade,
  recipient uuid not null references private.profiles on delete cascade, check(sender<>recipient),
  accepted_at timestamptz, created_at timestamptz not null default now()
);
create unique index connection_pair on private.connections(least(sender,recipient),greatest(sender,recipient));
create index outgoing on private.connections(sender);
create index incoming on private.connections(recipient);
create table private.circles (
  id uuid primary key default gen_random_uuid(), name text not null check(length(trim(name)) between 2 and 64),
  description text not null default '' check(length(description)<=300), created_at timestamptz not null default now()
);
create table private.circle_members (
  circle_id uuid references private.circles on delete cascade, user_id uuid references private.profiles on delete cascade,
  role text not null check(role in ('OWNER','ADMIN','MEMBER','INVITED')), primary key(circle_id,user_id)
);
create unique index one_owner on private.circle_members(circle_id) where role='OWNER';
create index circles_by_user on private.circle_members(user_id,circle_id);
create table public.posts (
  id uuid primary key default gen_random_uuid(), author_id uuid not null references private.profiles on delete cascade,
  circle_id uuid references private.circles on delete cascade, body text not null check(length(body)<=500),
  media_path text unique, hidden boolean not null default false, created_at timestamptz not null default now(),
  check(length(trim(body))>0 or media_path is not null)
);
create index feed_page on public.posts(circle_id,created_at desc,id desc) where not hidden;
create index author_posts on public.posts(author_id);
create index posts_by_circle on public.posts(circle_id);
create table private.post_reactions (
  post_id uuid references public.posts on delete cascade, user_id uuid references private.profiles on delete cascade,
  primary key(post_id,user_id)
);
create index reactions_by_user on private.post_reactions(user_id);
create table private.comments (
  id uuid primary key default gen_random_uuid(), post_id uuid not null references public.posts on delete cascade,
  author_id uuid not null references private.profiles on delete cascade, body text not null check(length(trim(body)) between 1 and 500),
  created_at timestamptz not null default now()
);
create index thread_page on private.comments(post_id,created_at desc,id desc);
create index comment_author on private.comments(author_id);
create table public.messages (
  id uuid primary key default gen_random_uuid(), conversation_id uuid not null references private.connections on delete cascade,
  sender_id uuid not null references private.profiles on delete cascade, content text not null check(length(trim(content)) between 1 and 2000),
  client_id text not null check(length(client_id) between 1 and 100), sent_at timestamptz not null default now(), read_at timestamptz,
  unique(sender_id,conversation_id,client_id)
);
create index message_page on public.messages(conversation_id,sent_at desc,id desc);
create table private.reports (
  id uuid primary key default gen_random_uuid(), reporter uuid not null references private.profiles on delete cascade,
  post_id uuid references public.posts on delete cascade, target uuid references private.profiles on delete cascade,
  reason text not null check(length(trim(reason)) between 1 and 500), created_at timestamptz not null default now(),
  resolved_at timestamptz, check(num_nonnulls(post_id,target)=1)
);
create index report_author on private.reports(reporter);
create index reported_post on private.reports(post_id);
create index reported_user on private.reports(target);
create index reports_pending on private.reports(created_at) where resolved_at is null;

-- Helpers in a non-exposed schema. Only the two predicates tied to auth.uid() are client callable.
create function private.student_state(who uuid) returns text language sql stable set search_path='' as $$
 select coalesce((select case when status='VERIFIED' and expires_at<=now() then 'EXPIRED' else status end
  from private.student_verifications where user_id=who order by submitted_at desc,id desc limit 1),'UNVERIFIED')
$$;
create function private.connected(a uuid,b uuid) returns boolean language sql stable set search_path='' as $$
 select not exists(select 1 from private.blocked_users where (owner_id=a and target=b) or (owner_id=b and target=a))
$$;
create function private.can_see_post(author uuid, circle uuid) returns boolean
language sql stable security definer set search_path='' as $$
 select auth.uid() is not null and private.student_state(auth.uid())='VERIFIED'
  and private.connected(auth.uid(),author) and (circle is null or exists(
    select 1 from private.circle_members where circle_id=circle and user_id=auth.uid() and role<>'INVITED'))
$$;
create function private.can_chat(thread uuid) returns boolean
language sql stable security definer set search_path='' as $$
 select auth.uid() is not null and exists(select 1 from private.connections
  where id=thread and auth.uid() in(sender,recipient) and accepted_at is not null
  and private.connected(sender,recipient) and private.student_state(sender)='VERIFIED'
  and private.student_state(recipient)='VERIFIED')
$$;
revoke execute on function private.student_state(uuid),private.connected(uuid,uuid),private.can_see_post(uuid,uuid),private.can_chat(uuid) from public,anon,authenticated;
grant execute on function private.can_see_post(uuid,uuid),private.can_chat(uuid) to authenticated;
grant execute on function private.student_state(uuid),private.connected(uuid,uuid) to vibely_api;
revoke all on public.posts,public.messages from public,anon,authenticated,service_role;
alter table public.posts enable row level security;
alter table public.messages enable row level security;
grant select on public.posts,public.messages to authenticated;
create policy visible_posts on public.posts for select to authenticated using(not hidden and private.can_see_post(author_id,circle_id));
create policy my_messages on public.messages for select to authenticated using(private.can_chat(conversation_id));
-- Ktor is the only writer. Its role cannot manage reviewers, change the mapping or rewrite audit logs.
grant select,insert,update,delete on private.profiles,private.interests,private.student_verifications,private.connections,
 private.blocked_users,private.circles,private.circle_members,private.comments,private.post_reactions,private.reports,
 public.posts,public.messages to vibely_api;
grant select on private.reviewers to vibely_api;
grant select,insert on private.audit_logs to vibely_api;
create policy server_posts on public.posts for all to vibely_api using(true) with check(true);
create policy server_messages on public.messages for all to vibely_api using(true) with check(true);
create function private.log_decision() returns trigger language plpgsql set search_path='' as $$
begin
 if new.status<>old.status and new.reviewer is not null then
   insert into private.audit_logs(actor,action,subject) values(new.reviewer,new.status,new.id);
 end if;
 return new;
end $$;
revoke execute on function private.log_decision() from public,anon,authenticated;
create trigger review_audit after update of status on private.student_verifications for each row execute function private.log_decision();
insert into storage.buckets(id,name,public,file_size_limit,allowed_mime_types)
 select b,b,false,1000000,array['image/jpeg'] from unnest(array['student-verifications','post-media','avatars']) b;
-- No client Storage grants. Private objects are served through authorized Ktor routes only.
alter publication supabase_realtime add table public.messages;

create table private.photos (
 id uuid primary key, user_id uuid not null references private.profiles on delete cascade, path text not null unique,
 position int not null check(position between 0 and 8), primary_photo boolean not null default false,
 unique(user_id,position)
);
create unique index main_photo on private.photos(user_id) where primary_photo;
grant select,insert,update,delete on private.photos to vibely_api;
create table private.purge_queue(path text primary key, queued_at timestamptz not null default now());
grant select,insert,delete on private.purge_queue to vibely_api;

-- Capture object names in the same transaction as the Auth user deletion.
-- Only this trigger can queue the former owner's objects on behalf of Auth.
create function private.on_profile_removal() returns trigger
language plpgsql security definer set search_path='' as $$
begin
  insert into private.purge_queue(path)
    select path from private.photos where user_id=old.id
    union all select proof_path from private.student_verifications where user_id=old.id and proof_path is not null
    union all select media_path from public.posts where author_id=old.id and media_path is not null
    on conflict do nothing;
  return old;
end $$;
revoke execute on function private.on_profile_removal() from public,anon,authenticated;
create trigger profile_removal before delete on private.profiles for each row execute function private.on_profile_removal();
