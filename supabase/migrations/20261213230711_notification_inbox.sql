-- Earlier invitations and reactions have no event time. The new fields only capture future activity.
alter table private.circle_members
  add column invited_by uuid references private.profiles on delete set null,
  add column invitation_id uuid unique,
  add column invited_at timestamptz,
  add constraint circle_invitation_event check (num_nonnulls(invitation_id,invited_at) in (0,2));

alter table private.post_reactions
  add column notice_id uuid unique,
  add column created_at timestamptz,
  add constraint reaction_notice_event check (num_nonnulls(notice_id,created_at) in (0,2));
alter table private.post_reactions
  alter column notice_id set default gen_random_uuid(),
  alter column created_at set default now();

create index circle_members_by_inviter on private.circle_members(invited_by) where invited_by is not null;
create index messages_by_sender on public.messages(conversation_id,sender_id,sent_at desc,id desc);

create table private.activity_notice_reads (
  user_id uuid references private.profiles on delete cascade,
  notice_id uuid,
  primary key(user_id,notice_id)
);
revoke all on private.activity_notice_reads from public,anon,authenticated,service_role;
alter table private.activity_notice_reads enable row level security;
grant select,insert on private.activity_notice_reads to vibely_api;
create policy server_activity_notice_reads on private.activity_notice_reads
  for all to vibely_api using(true) with check(true);

create function private.activity_notices(recipient_id uuid, notice_ids uuid[] default null)
returns table(id uuid, kind text, target_id uuid, actor_name text, created_at timestamptz)
language sql stable security invoker set search_path='' as $$
  with own_public_posts as (
    select p.id from public.posts p
    where p.author_id=recipient_id and p.circle_id is null and not p.hidden
  ),
  events(notice_id,kind,target_id,actor_id,created_at,circle_name) as (
    select m.id,'MESSAGE',c.id,m.sender_id,m.sent_at,null::text
    from private.connections c
    cross join lateral (
      select m.id,m.sender_id,m.sent_at,m.read_at
      from public.messages m
      where m.conversation_id=c.id
        and m.sender_id=case when c.sender=recipient_id then c.recipient else c.sender end
      order by m.sent_at desc,m.id desc
      limit 1
    ) m
    where recipient_id in(c.sender,c.recipient) and c.accepted_at is not null and m.read_at is null

    union all
    select c.id,'FRIEND',c.sender,c.sender,c.created_at,null
    from private.connections c
    where c.recipient=recipient_id and c.accepted_at is null

    union all
    select m.invitation_id,'CIRCLE',c.id,m.invited_by,m.invited_at,c.name
    from private.circle_members m
    join private.circles c on c.id=m.circle_id
    join private.circle_members inviter on inviter.circle_id=c.id and inviter.user_id=m.invited_by
      and inviter.role in ('OWNER','ADMIN')
    where m.user_id=recipient_id and m.role='INVITED' and m.invitation_id is not null

    union all
    select r.notice_id,'REACTION',p.id,r.user_id,r.created_at,null
    from own_public_posts p join private.post_reactions r on r.post_id=p.id
    where r.notice_id is not null

    union all
    select c.id,'COMMENT',p.id,c.author_id,c.created_at,null
    from own_public_posts p join private.comments c on c.post_id=p.id
  )
  select e.notice_id,e.kind,e.target_id,coalesce(e.circle_name,a.name),e.created_at
  from events e join private.profiles a on a.id=e.actor_id and a.active
  where exists (
    select 1 from private.profiles p
    where p.id=recipient_id and p.active and private.age_state(p.id)='VERIFIED'
  )
    and e.actor_id<>recipient_id and private.connected(recipient_id,e.actor_id)
    and private.age_state(e.actor_id)='VERIFIED'
    and (notice_ids is null or e.notice_id=any(notice_ids))
  order by e.created_at desc,e.notice_id desc
  limit 50
$$;
revoke all on function private.activity_notices(uuid,uuid[]) from public,anon,authenticated,service_role;
grant execute on function private.activity_notices(uuid,uuid[]) to vibely_api;
