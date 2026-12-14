-- Keep the existing private RLS predicate and its grants. Public posts are readable
-- by signed-in profiles. Circle membership still requires a current verification.
create or replace function private.can_see_post(author uuid, circle uuid) returns boolean
language sql stable security definer set search_path='' as $$
 select auth.uid() is not null
   and exists (select 1 from private.profiles where id = auth.uid())
   and private.connected(auth.uid(), author)
   and case when circle is null then private.student_state(auth.uid()) <> 'SUSPENDED'
            else private.student_state(auth.uid()) = 'VERIFIED'
              and exists (select 1 from private.circle_members
                          where circle_id = circle and user_id = auth.uid() and role <> 'INVITED')
       end
$$;
