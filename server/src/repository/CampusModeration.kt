package com.sebxcode.vibely.server.repository

import java.util.UUID
import com.sebxcode.vibely.api.AccountSanction
import com.sebxcode.vibely.api.ModerationReport

internal fun CampusQueries.moderator() =
    value("select user_id from private.reviewers where user_id=? and can_moderate", uid) != null

internal fun CampusQueries.audit() = rows("""
    select action,subject,created_at,actor,report_id from private.audit_logs order by created_at desc,id limit 100
""") {
    mapOf("action" to getString(1), "subject" to getString(2), "createdAt" to getTimestamp(3).toInstant().toString(),
        "actor" to getString(4), "reportId" to getString(5).orEmpty())
}

internal fun CampusQueries.reports(canModerate: Boolean) = rows("""
    select r.id,coalesce(r.post_id,r.target),r.reason,r.created_at,r.post_id is not null,
           author.name,coalesce(post.body,author.bio,''),
           r.target is not null and r.target<>? and not exists(select 1 from private.reviewers where user_id=r.target)
             and not exists(select 1 from private.account_sanctions where user_id=r.target
                            and (expires_at is null or expires_at>now()))
    from private.reports r left join public.posts post on post.id=r.post_id
    join private.profiles author on author.id=coalesce(r.target,post.author_id)
    where r.resolved_at is null and (r.post_id is not null or ?) order by r.created_at,r.id limit 100
""",uid,canModerate) {
    ModerationReport(getString(1),getString(2),getString(3),getTimestamp(4).toInstant().toString(),
        if(getBoolean(5)) "POST" else "ACCOUNT",getString(6),getString(7),canModerate && getBoolean(8))
}

internal data class ReportTarget(val post: UUID?,val account: UUID?)

internal fun CampusQueries.lockReport(id: UUID) = rows("""
    select post_id,target from private.reports where id=? and resolved_at is null for update
""",id) { ReportTarget(getObject(1,UUID::class.java),getObject(2,UUID::class.java)) }.singleOrNull()

internal fun CampusQueries.closeReport(id: UUID) =
    write("update private.reports set resolved_at=now() where id=?",id)

internal fun CampusQueries.hidePost(id: UUID) = write("update public.posts set hidden=true where id=?",id)

internal fun CampusQueries.recordDecision(action: String, subject: UUID, report: UUID) =
    write("insert into private.audit_logs(actor,action,subject,report_id) values(?,?,?,?)",uid,action,subject,report)

internal fun CampusQueries.isStaff(user: UUID) =
    value("select user_id from private.reviewers where user_id=?",user)!=null

internal fun CampusQueries.restrictAccount(target: UUID, report: UUID, days: Int?) {
    write("delete from private.account_sanctions where user_id=? and expires_at<=now()",target)
    write("""insert into private.account_sanctions(user_id,report_id,expires_at)
             values(?,?,now()+make_interval(days=>?::integer))""",target,report,days)
}

internal fun CampusQueries.sanctions() = rows("""
    select s.id,s.user_id,p.name,s.imposed_at,s.expires_at from private.account_sanctions s
    join private.profiles p on p.id=s.user_id
    where s.expires_at is null or s.expires_at>now() order by s.imposed_at desc,s.id
""") { AccountSanction(getString(1),getString(2),getString(3),getTimestamp(4).toInstant().toString(),
    getTimestamp(5)?.toInstant()?.toString()) }

internal fun CampusQueries.liftSanction(id: UUID) = rows("""
    delete from private.account_sanctions where id=? and user_id<>? and (expires_at is null or expires_at>now())
    returning user_id,report_id
""",id,uid) { getObject(1,UUID::class.java) to getObject(2,UUID::class.java) }.singleOrNull()
