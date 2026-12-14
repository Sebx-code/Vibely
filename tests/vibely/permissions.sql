begin;
insert into auth.users(id) select ('00000000-0000-4000-8000-00000000000'||i)::uuid from generate_series(1,4) i;
insert into private.profiles(id,name,birth_date) select id,'Test','2000-01-01' from auth.users where id::text like '00000000-0000-4000-8000-00000000000_';
do $$
declare today date := (now() at time zone 'Africa/Douala')::date;
begin
 assert private.age_eligible((today - interval '18 years')::date);
 assert not private.age_eligible((today - interval '18 years')::date+1);
 assert private.age_eligible((today - interval '36 years')::date+1);
 assert not private.age_eligible((today - interval '36 years')::date);
end $$;
insert into private.verifications(user_id,status,kind,submitted_at)
 values('00000000-0000-4000-8000-000000000004','VERIFIED','STUDENT',now()-interval '1 day');
do $$begin assert private.age_state('00000000-0000-4000-8000-000000000004')='UNVERIFIED'; end$$;
insert into private.verifications(user_id,status,kind,expires_at) select id,'VERIFIED','AGE',now()+interval '1 year' from private.profiles where name='Test' and right(id::text,1)<>'4';
insert into private.circles(id,name) values('11111111-1111-4111-8111-111111111111','Album');
insert into private.circle_members(circle_id,user_id,role)
 select '11111111-1111-4111-8111-111111111111',id,case right(id::text,1) when '1' then 'OWNER' when '2' then 'MEMBER' else 'INVITED' end from private.profiles where name='Test';
insert into public.posts(author_id,body,circle_id) values('00000000-0000-4000-8000-000000000001','secret','11111111-1111-4111-8111-111111111111');
insert into public.posts(author_id,body) values('00000000-0000-4000-8000-000000000001','campus');
insert into private.connections(id,sender,recipient,accepted_at) values('11111111-1111-4111-8111-111111111112','00000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000002',now());
insert into public.messages(conversation_id,sender_id,content,client_id) values ('11111111-1111-4111-8111-111111111112','00000000-0000-4000-8000-000000000001','secret','1');
insert into private.comments(post_id,author_id,body)
 select p.id,'00000000-0000-4000-8000-000000000002','activité'
 from public.posts p cross join generate_series(1,51) where p.body='campus';
do $$begin
 assert (select relrowsecurity from pg_class where oid='private.saved_posts'::regclass);
 assert not has_table_privilege('anon','private.saved_posts','select, insert, update, delete');
 assert not has_table_privilege('authenticated','private.saved_posts','select, insert, update, delete');
 assert not has_table_privilege('service_role','private.saved_posts','select, insert, update, delete');
 assert not has_table_privilege('vibely_api','private.saved_posts','update');
 assert (select relrowsecurity from pg_class where oid='private.activity_notice_reads'::regclass);
 assert not has_table_privilege('anon','private.activity_notice_reads','select, insert, update, delete');
 assert not has_table_privilege('authenticated','private.activity_notice_reads','select, insert, update, delete');
 assert not has_table_privilege('service_role','private.activity_notice_reads','select, insert, update, delete');
 assert not has_function_privilege('anon','private.activity_notices(uuid,uuid[])','execute');
 assert not has_function_privilege('authenticated','private.activity_notices(uuid,uuid[])','execute');
 assert not has_function_privilege('service_role','private.activity_notices(uuid,uuid[])','execute');
end$$;
set local role vibely_api;
insert into private.saved_posts(user_id,post_id)
 select '00000000-0000-4000-8000-000000000002',id from public.posts where body='campus';
do $$begin assert (select count(*)=1 from private.saved_posts); end$$;
delete from private.saved_posts where user_id='00000000-0000-4000-8000-000000000002';
do $$
declare
 owner uuid := '00000000-0000-4000-8000-000000000001';
 viewer uuid := '00000000-0000-4000-8000-000000000002';
 outsider uuid := '00000000-0000-4000-8000-000000000003';
 reader uuid := '00000000-0000-4000-8000-000000000004';
 message_notice uuid;
begin
 assert (select count(*)=50 and bool_and(kind='COMMENT') from private.activity_notices(owner));
 select id into strict message_notice from private.activity_notices(viewer) where kind='MESSAGE';
 assert (select count(*)=0 from private.activity_notices(outsider));
 assert (select count(*)=0 from private.activity_notices(reader));
 assert (select count(*)=0 from private.activity_notices(owner,array[message_notice]));
 insert into private.activity_notice_reads(user_id,notice_id)
   select viewer,n.id from private.activity_notices(viewer,array[message_notice]) n cross join generate_series(1,2)
   on conflict do nothing;
 assert (select count(*)=1 and bool_and(user_id=viewer) from private.activity_notice_reads);
end$$;
reset role;
set local role authenticated;
set local request.jwt.claim.sub='00000000-0000-4000-8000-000000000002';
do $$begin
 assert (select count(*)=2 from public.posts);
 assert (select count(*)=1 from public.messages);
 assert not has_table_privilege('authenticated','public.messages','insert');
 assert not has_table_privilege('anon','public.posts','select');
 assert not has_schema_privilege('authenticated','private','usage');
end$$;
set local request.jwt.claim.sub='00000000-0000-4000-8000-000000000003';
do $$begin
 assert (select count(*)=1 from public.posts);
 assert (select count(*)=0 from public.messages);
end$$;
set local request.jwt.claim.sub='00000000-0000-4000-8000-000000000004';
do $$begin
 assert (select count(*)=1 and bool_and(circle_id is null) from public.posts);
 assert not has_table_privilege('authenticated','public.posts','insert');
end$$;
reset role;
update private.circle_members set role='MEMBER' where user_id='00000000-0000-4000-8000-000000000004';
set local role authenticated;
do $$begin assert (select count(*)=1 from public.posts); end$$;
reset role;
update private.profiles set birth_date='1970-01-01' where id='00000000-0000-4000-8000-000000000004';
set local role authenticated;
do $$begin assert (select count(*)=0 from public.posts); end$$;
reset role;
update private.profiles set birth_date='2000-01-01' where id='00000000-0000-4000-8000-000000000004';
insert into private.verifications(user_id,status,kind) values('00000000-0000-4000-8000-000000000004','SUSPENDED','STUDENT');
set local role authenticated;
do $$begin assert (select count(*)=0 from public.posts); end$$;
reset role;
-- Membership revocation keeps public posts readable with the same JWT.
delete from private.circle_members where user_id='00000000-0000-4000-8000-000000000002';
set local role authenticated;
set local request.jwt.claim.sub='00000000-0000-4000-8000-000000000002';
do $$begin assert (select count(*)=1 and bool_and(circle_id is null) from public.posts); end$$;
reset role;
-- A live token cannot outlast a moderation decision. Expiry restores the original proof.
insert into private.account_sanctions(user_id,report_id)
 values ('00000000-0000-4000-8000-000000000002',gen_random_uuid());
do $$begin
 assert not has_table_privilege('authenticated','private.account_sanctions','select, insert, update, delete');
 assert not has_table_privilege('vibely_api','private.reviewers','update');
end$$;
set local role authenticated;
set local request.jwt.claim.sub='00000000-0000-4000-8000-000000000002';
do $$begin
 assert (select count(*)=0 from public.posts);
 assert (select count(*)=0 from public.messages);
end$$;
reset role;
update private.account_sanctions set imposed_at=now()-interval '8 days',expires_at=now()-interval '1 day';
do $$begin assert private.age_state('00000000-0000-4000-8000-000000000002')='VERIFIED'; end$$;
-- Ageing out takes priority even over a still-approved record and an existing chat.
update private.profiles set birth_date=((now() at time zone 'Africa/Douala')::date - interval '36 years')::date
 where id='00000000-0000-4000-8000-000000000002';
do $$begin assert private.age_state('00000000-0000-4000-8000-000000000002')='OUT_OF_RANGE'; end$$;
set local role authenticated;
set local request.jwt.claim.sub='00000000-0000-4000-8000-000000000002';
do $$begin
 assert (select count(*)=0 from public.posts);
 assert (select count(*)=0 from public.messages);
end$$;
set local request.jwt.claim.sub='00000000-0000-4000-8000-000000000001';
do $$begin assert (select count(*)=0 from public.messages); end$$;
reset role;
update private.profiles set birth_date='2000-01-01' where id='00000000-0000-4000-8000-000000000002';
insert into private.blocked_users values('00000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000002');
set local role vibely_api;
do $$begin
 assert (select count(*)=0 from private.activity_notices('00000000-0000-4000-8000-000000000001'));
 assert (select count(*)=0 from private.activity_notices('00000000-0000-4000-8000-000000000002'));
end$$;
reset role;
set local role authenticated;
set local request.jwt.claim.sub='00000000-0000-4000-8000-000000000002';
do $$begin
 assert (select count(*)=0 from public.posts);
 assert (select count(*)=0 from public.messages);
end$$;
rollback;
