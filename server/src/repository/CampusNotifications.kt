package com.sebxcode.vibely.server.repository

import java.util.UUID
import com.sebxcode.vibely.api.ActivityNotice

internal fun CampusQueries.inboxActive() =
    value("select id from private.profiles where id=? and active", uid) != null

internal fun CampusQueries.notifications() = rows("""
    select n.id,n.kind,n.target_id,n.actor_name,n.created_at,r.notice_id is not null
    from private.activity_notices(?) n
    left join private.activity_notice_reads r on r.user_id=? and r.notice_id=n.id
    order by n.created_at desc,n.id desc
""",uid,uid) {
    ActivityNotice(getString(1),getString(2),getString(3),getString(4),getTimestamp(5).time,getBoolean(6))
}

internal fun CampusQueries.markNoticesRead(ids: Set<UUID>) {
    val placeholders = ids.joinToString(",") { "?" }
    write("""
        insert into private.activity_notice_reads(user_id,notice_id)
        select ?,n.id from private.activity_notices(?,array[$placeholders]::uuid[]) n
        on conflict do nothing
    """,uid,uid,*ids.toTypedArray())
}
