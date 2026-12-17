package com.sebxcode.vibely.server.repository

import java.util.UUID

internal data class PushTarget(val platform: String, val token: String, val revision: UUID)

internal fun CampusQueries.registerPush(platform: String, token: String) {
    write("""
        insert into private.activity_push_devices(platform,token,user_id)
        values (?,?,?)
        on conflict (platform,token) do update
        set user_id=excluded.user_id, renewed_at=excluded.renewed_at,
            checked_at=case
              when activity_push_devices.user_id=excluded.user_id
               and activity_push_devices.renewed_at > statement_timestamp()-interval '30 days'
              then activity_push_devices.checked_at else excluded.checked_at end,
            revision=excluded.revision
    """,platform,token,uid)
}

internal fun CampusQueries.unregisterPush(platform: String, token: String) {
    write("delete from private.activity_push_devices where platform=? and token=?",platform,token)
}

internal fun CampusQueries.expirePush() {
    write("delete from private.activity_push_devices where renewed_at <= statement_timestamp()-interval '30 days'")
}

internal fun CampusQueries.claimPush(platform: String): List<PushTarget> = rows("""
    with devices as (
        select d.* from private.activity_push_devices d
        where d.platform=? and d.renewed_at>statement_timestamp()-interval '30 days'
          and d.checked_at<=statement_timestamp()-interval '15 seconds'
        order by d.checked_at
        limit 32 for update skip locked
    ),
    advanced as (
        update private.activity_push_devices d set checked_at=statement_timestamp()
        from devices old where d.platform=old.platform and d.token=old.token
        returning d.platform,d.token
    )
    select old.platform,old.token,old.revision
    from devices old
    join advanced a using (platform,token)
    where exists (
        select 1 from private.activity_notices(old.user_id) n
        where n.created_at>greatest(old.checked_at,statement_timestamp()-interval '2 minutes')
          and not exists (
            select 1 from private.activity_notice_reads r where r.user_id=old.user_id and r.notice_id=n.id
          )
    )
""",platform) { PushTarget(getString(1),getString(2),getObject(3,UUID::class.java)) }

internal fun CampusQueries.invalidatePush(target: PushTarget) {
    write("""
        delete from private.activity_push_devices where platform=? and token=? and revision=?
    """,target.platform,target.token,target.revision)
}

internal fun CampusQueries.stillEligibleForPush(target: PushTarget) = value("""
    select 1 from private.activity_push_devices d
    where d.platform=? and d.token=? and d.revision=?
      and exists (
        select 1 from private.activity_notices(d.user_id) n
        where n.created_at>statement_timestamp()-interval '2 minutes'
          and not exists (
            select 1 from private.activity_notice_reads r where r.user_id=d.user_id and r.notice_id=n.id
          )
      )
""",target.platform,target.token,target.revision) != null
