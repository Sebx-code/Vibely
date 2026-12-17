package com.sebxcode.vibely.server.repository

import java.util.UUID
import com.sebxcode.vibely.api.CircleMember
import com.sebxcode.vibely.api.CircleDto

// Serialize membership changes for one circle, including the two writes needed to transfer ownership.
internal fun CampusQueries.lockCircle(id: UUID) =
    value("select id from private.circles where id=? for update",id) != null

internal fun CampusQueries.circleRole(id: UUID, user: UUID) =
    value("select role from private.circle_members where circle_id=? and user_id=? for update",id,user)

internal fun CampusQueries.circleMembers(id: UUID, includeInvitations: Boolean) = rows("""
    select m.user_id,m.role,
        case when private.connected(?,p.id) and (p.active or p.id=?) then p.name end
    from private.circle_members m join private.profiles p on p.id=m.user_id
    where m.circle_id=? and (? or (m.role<>'INVITED' and private.connected(?,m.user_id) and (p.active or m.user_id=?)))
    order by case m.role when 'OWNER' then 1 when 'ADMIN' then 2 when 'MEMBER' then 3 else 4 end,3,m.user_id
""",uid,uid,id,includeInvitations,uid,uid) {
    CircleMember(getString(1),getString(2),getString(3))
}

internal fun CampusQueries.removeMembership(id: UUID, user: UUID) =
    write("delete from private.circle_members where circle_id=? and user_id=?",id,user)

internal fun CampusQueries.removePendingInvitations(id: UUID, inviter: UUID) =
    write("delete from private.circle_members where circle_id=? and role='INVITED' and invited_by=?",id,inviter)

internal fun CampusQueries.assignRole(id: UUID, user: UUID, role: String) =
    write("update private.circle_members set role=? where circle_id=? and user_id=?",role,id,user)

internal fun CampusQueries.circles() = rows("""
    select c.id,c.name,c.description,m.role from private.circles c join private.circle_members m on c.id=m.circle_id
    where m.user_id=? and (m.role<>'INVITED' or (m.invited_by is null and m.invitation_id is null) or
      (private.connected(m.user_id,m.invited_by) and private.age_state(m.invited_by)='VERIFIED'))
    order by c.created_at desc
""",uid) { CircleDto(getString(1),getString(2),getString(3),getString(4)) }

internal fun CampusQueries.createCircle(id: UUID, name: String, description: String) {
    write("insert into private.circles(id,name,description) values(?,?,?)",id,name,description)
    write("insert into private.circle_members(circle_id,user_id,role) values(?,?,'OWNER')",id,uid)
}
internal fun CampusQueries.invite(id: UUID, user: UUID) =
    write("""
        insert into private.circle_members(circle_id,user_id,role,invited_by,invitation_id,invited_at)
        values(?,?,'INVITED',?,gen_random_uuid(),now())
    """,id,user,uid)
internal fun CampusQueries.accept(id: UUID) =
    write("""
        update private.circle_members m set role='MEMBER'
        where m.circle_id=? and m.user_id=? and m.role='INVITED'
          and ((m.invited_by is null and m.invitation_id is null) or
               (private.connected(m.user_id,m.invited_by) and private.age_state(m.invited_by)='VERIFIED'
                and exists(select 1 from private.circle_members a where a.circle_id=m.circle_id
                           and a.user_id=m.invited_by and a.role in ('OWNER','ADMIN'))))
    """,id,uid)
