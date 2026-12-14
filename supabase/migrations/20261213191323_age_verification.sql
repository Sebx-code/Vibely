-- Keep the history, audit IDs and purge queue. School proofs never establish age.
alter table private.student_verifications rename to verifications;
alter table private.verifications add column kind text not null default 'STUDENT'
  check (kind in ('STUDENT','AGE'));
alter table private.verifications alter column kind drop default;
alter table private.verifications add constraint verified_age_expires
  check (kind <> 'AGE' or status <> 'VERIFIED' or expires_at is not null);
drop index private.one_pending;
create unique index one_pending on private.verifications(user_id,kind) where status='PENDING';

insert into storage.buckets(id,name,public,file_size_limit,allowed_mime_types)
  values ('age-verifications','age-verifications',false,1000000,array['image/jpeg']);

create function private.age_eligible(born date) returns boolean
language sql stable set search_path='' as $$
 select born > (now() at time zone 'Africa/Douala')::date - interval '36 years'
    and born <= (now() at time zone 'Africa/Douala')::date - interval '18 years'
$$;
revoke execute on function private.age_eligible(date) from public,anon,authenticated;
grant execute on function private.age_eligible(date) to vibely_api;

alter function private.student_state(uuid) rename to age_state;
create or replace function private.age_state(who uuid) returns text
language sql stable set search_path='' as $$
 select case
   when not exists (select 1 from private.profiles where id=who and private.age_eligible(birth_date))
     then 'OUT_OF_RANGE'
   else coalesce((select case
      when status='SUSPENDED' then 'SUSPENDED'
      when kind<>'AGE' then 'UNVERIFIED'
      when status='VERIFIED' and expires_at<=now() then 'EXPIRED'
      else status end
     from private.verifications where user_id=who order by submitted_at desc,id desc limit 1),'UNVERIFIED')
   end
$$;

-- SQL function bodies are stored as text. Replace all references to renamed objects.
create or replace function private.can_see_post(author uuid, circle uuid) returns boolean
language sql stable security definer set search_path='' as $$
 select auth.uid() is not null
   and exists (select 1 from private.profiles where id = auth.uid())
   and private.connected(auth.uid(), author)
   and case when circle is null then private.age_state(auth.uid()) not in ('SUSPENDED','OUT_OF_RANGE')
            else private.age_state(auth.uid()) = 'VERIFIED'
              and exists (select 1 from private.circle_members
                          where circle_id = circle and user_id = auth.uid() and role <> 'INVITED')
       end
$$;
create or replace function private.can_chat(thread uuid) returns boolean
language sql stable security definer set search_path='' as $$
 select auth.uid() is not null and exists(select 1 from private.connections
  where id=thread and auth.uid() in(sender,recipient) and accepted_at is not null
  and private.connected(sender,recipient) and private.age_state(sender)='VERIFIED'
  and private.age_state(recipient)='VERIFIED')
$$;
create or replace function private.on_profile_removal() returns trigger
language plpgsql security definer set search_path='' as $$
begin
  insert into private.purge_queue(path)
    select path from private.photos where user_id=old.id
    union all select proof_path from private.verifications where user_id=old.id and proof_path is not null
    union all select media_path from public.posts where author_id=old.id and media_path is not null
    on conflict do nothing;
  return old;
end $$;
