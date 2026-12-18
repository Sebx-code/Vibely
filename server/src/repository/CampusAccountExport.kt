package com.sebxcode.vibely.server.repository

import com.sebxcode.vibely.server.exception.BusinessException
import com.sebxcode.vibely.server.exception.ResourceNotFoundException

private const val MAX_EXPORT_BYTES = 8 * 1024 * 1024
private const val MAX_SECTION_ROWS = 5000

/**
 * Project each section explicitly. Ktor authenticated [CampusQueries.uid] before opening
 * this transaction. IDs in related records are references, with no joined private profile data.
 */
internal fun CampusQueries.accountExport(): String {
    val sections = listOf(
        "interests" to "select label from private.interests where user_id=owner.id order by label",
        "profile_photos" to """
            select id,position,primary_photo from private.photos where user_id=owner.id order by position
        """,
        "age_verifications" to """
            select id,status,submitted_at,decided_at,expires_at,reason
            from private.verifications where user_id=owner.id and kind='AGE' order by submitted_at,id
        """,
        "posts" to """
            select id,circle_id,body,created_at,sensitive,hidden,image_alt,
                case when media_path like '%.mp4' then 'VIDEO' when media_path is not null then 'IMAGE' end as media_type
            from public.posts where author_id=owner.id order by created_at,id
        """,
        "album_photos" to """
            select pp.post_id,pp.position,pp.alt from private.post_photos pp
            join public.posts p on pp.post_id=p.id where p.author_id=owner.id order by pp.post_id,pp.position
        """,
        "comments" to """
            select id,post_id,body,reply_to,mention_of,created_at
            from private.comments where author_id=owner.id order by created_at,id
        """,
        "sent_messages" to """
            select m.id,m.conversation_id,m.content,m.message_type,m.audio_duration_millis,m.sent_at,m.read_at
            from private.connections c join public.messages m on m.conversation_id=c.id
            where owner.id in (c.sender,c.recipient) and m.sender_id=owner.id order by m.sent_at,m.id
        """,
        "connections" to """
            select id,sender,recipient,created_at,accepted_at from private.connections
            where owner.id in (sender,recipient) order by created_at,id
        """,
        "circles" to """
            select circle_id,role,invited_at from private.circle_members
            where user_id=owner.id order by circle_id
        """,
        "blocks" to "select target from private.blocked_users where owner_id=owner.id order by target",
        "saved_posts" to "select post_id from private.saved_posts where user_id=owner.id order by post_id",
        "reactions" to "select post_id,created_at from private.post_reactions where user_id=owner.id order by post_id",
        "reported_content" to """
            select id,post_id,target,reason,created_at,resolved_at
            from private.reports where reporter=owner.id order by created_at,id
        """,
        "notification_reads" to """
            select notice_id from private.activity_notice_reads where user_id=owner.id order by notice_id
        """,
        "push_registrations" to """
            select platform,renewed_at from private.activity_push_devices
            where user_id=owner.id order by platform,renewed_at
        """,
        "account_restrictions" to """
            select imposed_at,expires_at from private.account_sanctions where user_id=owner.id order by imposed_at
        """,
    )
    // One SQL statement gives every section the same MVCC snapshot.
    val joins = sections.joinToString("\n") { (name, query) ->
        """
        cross join lateral (
            select coalesce(jsonb_agg(item),'[]'::jsonb) as data, count(*) as size
            from ($query limit ${MAX_SECTION_ROWS + 1}) item
        ) $name
        """.trimIndent()
    }
    val arrays = sections.joinToString(",\n") { (name, _) -> "'$name',$name.data" }
    val withinBounds = sections.joinToString(" and ") { (name, _) -> "$name.size <= $MAX_SECTION_ROWS" }
    return rows("""
        with exported as materialized (
            select jsonb_build_object(
                'schema_version',1,
                'exported_at',statement_timestamp(),
                'account',owner.identity,
                'profile',(select to_jsonb(p) from (
                    select name,birth_date,bio,active,created_at from private.profiles where id=owner.id
                ) p),
                $arrays
            )::text as document,
            $withinBounds as within_bounds
            from (
                select cast(? as uuid) as id,private.account_export_identity(?) as identity
            ) owner
            $joins
            where owner.identity is not null
        )
        select case when within_bounds and octet_length(document) <= $MAX_EXPORT_BYTES then document end
        from exported
    """.trimIndent(), uid, uid) {
        getString(1) ?: throw BusinessException(422,"export_too_large","Cet export dépasse la taille disponible dans l’application.")
    }.singleOrNull() ?: throw ResourceNotFoundException("Compte introuvable.")
}
