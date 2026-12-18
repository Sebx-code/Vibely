-- The API obtains identity details for the same Auth user that authorized the export.
create function private.account_export_identity(who uuid) returns jsonb
language sql stable security definer set search_path='' as $$
  select jsonb_build_object('id',id,'email',email,'created_at',created_at,
                            'email_confirmed_at',email_confirmed_at)
  from auth.users where id=who
$$;
revoke all on function private.account_export_identity(uuid) from public,anon,authenticated,service_role;
grant execute on function private.account_export_identity(uuid) to vibely_api;

-- Queue media for every post deletion, including posts removed with a circle.
create function private.queue_post_removal() returns trigger
language plpgsql security definer set search_path='' as $$
begin
  insert into private.purge_queue(path) values(old.media_path) on conflict do nothing;
  return old;
end $$;
revoke all on function private.queue_post_removal() from public,anon,authenticated,service_role;
create trigger post_removal after delete on public.posts for each row
  when (old.media_path is not null) execute function private.queue_post_removal();

create or replace function private.on_profile_removal() returns trigger
language plpgsql security definer set search_path='' as $$
declare
  owned uuid;
  successor uuid;
begin
  insert into private.purge_queue(path)
    select path from private.photos where user_id=old.id
    union all select proof_path from private.verifications where user_id=old.id and proof_path is not null
    on conflict do nothing;

  -- Use the same circle row lock as the API's membership operations.
  for owned in
    select c.id from private.circles c join private.circle_members m on m.circle_id=c.id
    where m.user_id=old.id and m.role='OWNER'
    order by c.id for update of c
  loop
    if not exists (select 1 from private.circle_members
                   where circle_id=owned and user_id=old.id and role='OWNER') then
      continue;
    end if;

    select user_id into successor from private.circle_members
    where circle_id=owned and user_id<>old.id and role in ('ADMIN','MEMBER')
    order by case when private.age_state(user_id)='VERIFIED' then 0 else 1 end,
             case when role='ADMIN' then 0 else 1 end, user_id
    limit 1 for update;

    if successor is null then
      delete from private.circles where id=owned;
    else
      delete from private.circle_members where circle_id=owned and user_id=old.id;
      update private.circle_members set role='OWNER' where circle_id=owned and user_id=successor;
    end if;
  end loop;

  -- Remove pending invitations whose inviter can no longer authorize them.
  delete from private.circle_members where invited_by=old.id and role='INVITED';

  -- Keep the decision and its date without directly identifying the deleted account.
  update private.audit_logs set
    subject=case when subject=old.id then '00000000-0000-0000-0000-000000000000'::uuid else subject end,
    actor=case when actor=old.id then '00000000-0000-0000-0000-000000000000'::uuid else actor end
  where subject=old.id or actor=old.id;
  return old;
end $$;
