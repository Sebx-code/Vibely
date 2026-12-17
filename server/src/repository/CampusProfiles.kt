package com.sebxcode.vibely.server.repository

import com.sebxcode.vibely.api.*
import java.time.LocalDate
import java.util.UUID

internal fun CampusQueries.profile(): UserProfileResponse? {
    val photos = rows("select id,position,primary_photo from private.photos where user_id=? order by position",uid) {
        PhotoResponse(getString(1),"/api/photos/avatar/"+getString(1),getInt(2),getBoolean(3))
    }
    val interests = rows("select label from private.interests where user_id=? order by label",uid) { getString(1) }
    return rows("select name,birth_date,bio,active,private.age_state(id) from private.profiles where id=?",uid) {
        UserProfileResponse(uid.toString(),getString(1),getString(2),null,getString(3),null,null,emptyList(),
            18,35,50,getBoolean(4),getString(5)=="VERIFIED",photos,interests)
    }.firstOrNull()
}

internal fun CampusQueries.create(name: String, date: LocalDate, bio: String?) =
    write("insert into private.profiles(id,name,birth_date,bio) values(?,?,?,?)",uid,name,date,bio)

internal fun CampusQueries.update(request: UpdateUserRequest) =
    write("update private.profiles set name=coalesce(?,name),bio=coalesce(?,bio),active=coalesce(?,active) where id=?",
        request.displayName?.trim(),request.bio,request.isActive,uid)

internal fun CampusQueries.replaceInterests(values: Set<String>) {
    write("delete from private.interests where user_id=?",uid)
    values.forEach { write("insert into private.interests values(?,?)",uid,it) }
}

internal fun CampusQueries.people(requests: Boolean, cursor: UUID?, interest: String?) = rows("""
    select p.id,p.name,p.bio,ph.id,array(select label from private.interests where user_id=p.id order by label)
    from private.profiles p
    left join private.photos ph on ph.user_id=p.id and ph.primary_photo
    where p.active and p.id<>? and private.age_state(p.id)='VERIFIED' and private.connected(?,p.id)
    and (?::uuid is null or p.id>?) and (?::text is null or exists(select 1 from private.interests i where i.user_id=p.id and lower(i.label)=lower(?)))
    and case when ? then exists(select 1 from private.connections where recipient=? and sender=p.id and accepted_at is null)
        else not exists(select 1 from private.connections where (recipient=? and sender=p.id) or (sender=? and recipient=p.id)) end
    order by p.id limit 31
""",uid,uid,cursor,cursor,interest,interest,requests,uid,uid,uid) {
    val photos = getString(4)?.let { listOf(PhotoResponse(it,"/api/photos/avatar/$it",0,true)) }.orEmpty()
    UserResponse(getString(1),getString(2),0,null,getString(3),photos,(getArray(5).array as Array<*>).map { it.toString() },true)
}

internal fun CampusQueries.verification(): VerificationState {
    val status = when(val effective = state()) {
        "VERIFIED" -> VerificationStatus.APPROVED
        else -> VerificationStatus.valueOf(requireNotNull(effective))
    }
    val restriction = if (status == VerificationStatus.SUSPENDED) value("""
        select case when expires_at is null then 'BAN' else 'SUSPEND' end
        from private.account_sanctions where user_id=? and (expires_at is null or expires_at>now())
    """,uid) else null
    val reason = if (status == VerificationStatus.REJECTED)
        value("select reason from private.verifications where kind='AGE' and user_id=? order by submitted_at desc,id desc limit 1",uid)
    else null
    return VerificationState(status,reason,restriction)
}
internal fun CampusQueries.pending() = rows("""
    select v.user_id,v.id,v.submitted_at,p.name from private.verifications v join private.profiles p on v.user_id=p.id
    where v.kind='AGE' and v.status='PENDING' and private.age_state(p.id)='PENDING' order by submitted_at limit 100
""") { ReviewItem(getString(1),getString(2),getTimestamp(3).time,getString(4)) }

internal fun CampusQueries.proof(user: UUID, id: UUID) =
    value("select proof_path from private.verifications where kind='AGE' and user_id=? and id=? and status='PENDING' and private.age_state(user_id)='PENDING'",user,id)

internal fun CampusQueries.submit(id: UUID,path: String) =
    write("insert into private.verifications(id,user_id,proof_path,kind) values(?,?,?,'AGE')",id,uid,path)

internal fun CampusQueries.birthDate(user: UUID) =
    value("select birth_date from private.profiles where id=?",user)

internal fun CampusQueries.decision(user: UUID,id: UUID,decision: ReviewDecision) =
    value("""update private.verifications set status=?, reviewer=?,reason=?,decided_at=now(),
        expires_at=case when ? then (select (birth_date + interval '36 years') at time zone 'Africa/Douala'
            from private.profiles where id=user_id) end
        where kind='AGE' and user_id=? and id=? and status='PENDING' returning proof_path""",
        if(decision.approve) "VERIFIED" else "REJECTED",uid,decision.reason.trim().takeUnless { decision.approve },decision.approve,user,id)

internal fun CampusQueries.scheduleRemoval(path: String) =
    write("insert into private.purge_queue(path) values(?) on conflict do nothing",path)
internal fun CampusQueries.removals() = rows("select path from private.purge_queue order by queued_at limit 30") { getString(1) }
internal fun CampusQueries.removed(path: String) {
    write("update private.verifications set proof_path=null where proof_path=? and status<>'PENDING'",path)
    write("delete from private.purge_queue where path=?",path)
}
internal fun CampusQueries.profileLock(user: UUID = uid) = value("select id from private.profiles where id=? for update",user)
internal fun CampusQueries.avatarPath(id: UUID) = value("""select path from private.photos
    where id=? and (user_id=? or (private.age_state(?)='VERIFIED' and private.connected(?,user_id)
    and private.age_state(user_id)='VERIFIED' and exists(select 1 from private.profiles where id=user_id and active)))""",id,uid,uid,uid)
internal fun CampusQueries.avatar(id: UUID, path: String, order: Int, primary: Boolean) {
    if(primary) write("update private.photos set primary_photo=false where user_id=?",uid)
    write("insert into private.photos values(?,?,?,?,?)",id,uid,path,order,primary)
}
internal fun CampusQueries.makePrimary(id: UUID): Int {
    write("update private.photos set primary_photo=false where user_id=?",uid)
    return write("update private.photos set primary_photo=true where id=? and user_id=?",id,uid)
}
internal fun CampusQueries.removePhoto(id: UUID) = value("delete from private.photos where id=? and user_id=? returning path",id,uid)
internal fun CampusQueries.expireProofs() =
    write("""with expired as (update private.verifications set status='EXPIRED'
        where status='PENDING' and submitted_at<now()-interval '30 days' returning proof_path)
        insert into private.purge_queue(path) select proof_path from expired where proof_path is not null on conflict do nothing""")
internal fun CampusQueries.allowedPair(other: UUID) = value("select private.connected(?,?)",uid,other)=="t"
