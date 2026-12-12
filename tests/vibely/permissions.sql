begin;
insert into auth.users(id) select ('00000000-0000-4000-8000-00000000000'||i)::uuid from generate_series(1,4) i;
insert into private.profiles(id,name,birth_date) select id,'Test','2000-01-01' from auth.users where id::text like '00000000-0000-4000-8000-00000000000_';
insert into private.student_verifications(user_id,status) select id,'VERIFIED' from private.profiles where name='Test' and right(id::text,1)<>'4';
insert into private.circles(id,name) values('11111111-1111-4111-8111-111111111111','Album');
insert into private.circle_members select '11111111-1111-4111-8111-111111111111',id,case right(id::text,1) when '1' then 'OWNER' when '2' then 'MEMBER' else 'INVITED' end from private.profiles where name='Test';
insert into public.posts(author_id,body,circle_id) values('00000000-0000-4000-8000-000000000001','secret','11111111-1111-4111-8111-111111111111');
insert into public.posts(author_id,body) values('00000000-0000-4000-8000-000000000001','campus');
insert into private.connections(id,sender,recipient,accepted_at) values('11111111-1111-4111-8111-111111111112','00000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000002',now());
insert into public.messages(conversation_id,sender_id,content,client_id) values ('11111111-1111-4111-8111-111111111112','00000000-0000-4000-8000-000000000001','secret','1');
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
do $$begin assert (select count(*)=0 from public.posts); end$$;
reset role;
insert into private.blocked_users values('00000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000002');
set local role authenticated;
set local request.jwt.claim.sub='00000000-0000-4000-8000-000000000002';
do $$begin
 assert (select count(*)=0 from public.posts);
 assert (select count(*)=0 from public.messages);
end$$;
rollback;
