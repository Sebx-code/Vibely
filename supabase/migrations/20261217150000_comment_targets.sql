alter table private.comments
    add column reply_to uuid references private.comments(id) on delete set null,
    add column mention_of uuid references private.comments(id) on delete set null,
    add constraint single_comment_target check (num_nonnulls(reply_to,mention_of) <= 1);
create index comment_replies on private.comments(reply_to) where reply_to is not null;
create index comment_mentions on private.comments(mention_of) where mention_of is not null;

-- Preserve existing read markers and suppress the generic event when the post
-- author is also the recipient of a reply or mention.
alter function private.activity_notices(uuid,uuid[]) rename to base_activity_notices;
create function private.activity_notices(recipient_id uuid, notice_ids uuid[] default null)
returns table(id uuid, kind text, target_id uuid, actor_name text, created_at timestamptz)
language sql stable security invoker set search_path='' as $$
    with directed as (
        select c.id, case when c.reply_to is null then 'MENTION' else 'REPLY' end as kind,
               p.id as target_id, a.name as actor_name, c.created_at
        from private.comments parent
        join private.comments c on (c.reply_to=parent.id or c.mention_of=parent.id) and c.post_id=parent.post_id
        join public.posts p on p.id=c.post_id and not p.hidden and p.circle_id is null
        join private.profiles a on a.id=c.author_id and a.active
        join private.profiles r on r.id=parent.author_id and r.active
        where parent.author_id=recipient_id and c.author_id<>recipient_id
          and private.connected(recipient_id,c.author_id) and private.connected(recipient_id,p.author_id)
          and private.age_state(recipient_id)='VERIFIED' and private.age_state(c.author_id)='VERIFIED'
          and (notice_ids is null or c.id=any(notice_ids))
        order by c.created_at desc,c.id desc limit 50
    )
    select * from directed
    union all
    select b.* from private.base_activity_notices(recipient_id,notice_ids) b
    where not exists(select 1 from directed d where d.id=b.id)
    order by created_at desc,id desc limit 50
$$;
revoke all on function private.activity_notices(uuid,uuid[]) from public,anon,authenticated,service_role;
grant execute on function private.activity_notices(uuid,uuid[]) to vibely_api;
