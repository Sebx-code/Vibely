package com.sebxcode.vibely.server.repository

import java.util.UUID
import java.sql.ResultSet
import kotlinx.serialization.json.*
import com.sebxcode.vibely.api.*

internal fun CampusQueries.feed(
    circle: UUID?, before: UUID?, single: UUID? = null, includeSaved: Boolean = true, savedOnly: Boolean = false
) = rows("""
    select p.id,a.name,p.body,p.created_at,p.media_path,
        (select count(*) from private.post_reactions where post_id=p.id),
        exists(select 1 from private.post_reactions where post_id=p.id and user_id=?),
        p.image_alt,p.sensitive,s.post_id is not null,
        (select json_agg(json_build_object('path','/api/photos/post/'||p.id||'/'||f.position,'alt',f.alt)
            order by f.position) from private.post_photos f where f.post_id=p.id)
    from public.posts p join private.profiles a on p.author_id=a.id
    left join private.saved_posts s on s.post_id=p.id and s.user_id=? and p.circle_id is null and ?::boolean
    where not p.hidden and p.circle_id is not distinct from ?::uuid and private.connected(?,p.author_id)
    and (not ?::boolean or s.post_id is not null)
    and (?::uuid is null or (p.created_at,p.id)<(select created_at,id from public.posts where id=?))
    and (?::uuid is null or p.id=?) order by p.created_at desc,p.id desc limit 20
""",uid,uid,includeSaved,circle,uid,savedOnly,before,before,single,single) {
    CommunityPost(getString(1),getString(2),getString(3),getTimestamp(4).time,
        getString(5)?.takeUnless { it.endsWith(".mp4") }?.let { "/api/photos/post/"+getString(1) },getInt(6),getBoolean(7),
        getString(8),getBoolean(9),getBoolean(10),
        getString(11)?.let { Json.decodeFromString<List<PostPhoto>>(it) }.orEmpty(),
        getString(5)?.takeIf { it.endsWith(".mp4") }?.let { "/api/feed/${getString(1)}/video" })
}
internal fun CampusQueries.lockPublicPost(id: UUID) = value("""
    select p.id from public.posts p
    where p.id=? and p.circle_id is null and not p.hidden and private.connected(?,p.author_id)
    for share
""",id,uid) != null
internal fun CampusQueries.savePost(id: UUID) =
    write("insert into private.saved_posts(user_id,post_id) values(?,?) on conflict do nothing",uid,id)
internal fun CampusQueries.removeSavedPost(id: UUID) =
    write("delete from private.saved_posts where user_id=? and post_id=?",uid,id)
internal fun CampusQueries.post(id: UUID) = rows("""
    select circle_id,media_path from public.posts p where id=? and not hidden and private.connected(?,author_id)
    and (circle_id is null or exists(select 1 from private.circle_members m where m.circle_id=p.circle_id and m.user_id=? and role<>'INVITED'))
""",id,uid,uid) { getObject(1,UUID::class.java) to getString(2) }.firstOrNull()
internal fun CampusQueries.publish(id: UUID, circle: UUID?, text: String, image: String?, imageAlt: String?, sensitive: Boolean) {
    write("""
        insert into public.posts(id,author_id,circle_id,body,media_path,image_alt,sensitive) values(?,?,?,?,?,?,?)
    """,id,uid,circle,text,image,imageAlt,sensitive)
}
internal fun CampusQueries.reaction(id: UUID) {
    if (write("delete from private.post_reactions where post_id=? and user_id=?",id,uid)==0)
        write("insert into private.post_reactions(post_id,user_id) values(?,?)",id,uid)
}
internal fun CampusQueries.comments(id: UUID) = rows("""
    select c.id,a.name,c.body,c.created_at,parent.id,original.name,
        case when c.reply_to is not null then left(parent.body,120) end
    from private.comments c join private.profiles a on a.id=c.author_id
    left join private.comments parent on parent.id=coalesce(c.reply_to,c.mention_of)
        and parent.post_id=c.post_id and private.connected(?,parent.author_id)
    left join private.profiles original on original.id=parent.author_id
    where c.post_id=? and private.connected(?,c.author_id) order by c.created_at desc,c.id desc limit 50
""",uid,id,uid) {
    CommunityPost(getString(1),getString(2),getString(3),getTimestamp(4).time,
        target=getString(5)?.let { CommentTarget(it,getString(6),getString(7)) })
}
internal fun CampusQueries.comment(id: UUID,text: String,reply: UUID?,mention: UUID?) =
    write("insert into private.comments(post_id,author_id,body,reply_to,mention_of) values(?,?,?,?,?)",id,uid,text,reply,mention)
internal fun CampusQueries.report(post: UUID?,target: UUID?,reason: String) =
    write("insert into private.reports(reporter,post_id,target,reason) values(?,?,?,?)",uid,post,target,reason)

internal fun CampusQueries.friends(other: UUID) =
    write("insert into private.connections(sender,recipient) values(?,?)",uid,other)
internal fun CampusQueries.confirm(other: UUID) =
    write("update private.connections set accepted_at=now() where recipient=? and sender=? and accepted_at is null",uid,other)
internal fun CampusQueries.block(other: UUID) =
    write("insert into private.blocked_users values(?,?) on conflict do nothing",uid,other)
internal fun CampusQueries.lockConnection(id: UUID) =
    value("""select case when sender=? then recipient else sender end from private.connections
        where id=? and ? in(sender,recipient) and accepted_at is not null for update""",uid,id,uid)?.let(UUID::fromString)
internal fun CampusQueries.disconnect(id: UUID) =
    write("delete from private.connections where id=? and ? in(sender,recipient)",id,uid)
internal fun CampusQueries.conversations() = rows("""
    select c.id,p.id,p.name,last_message.content,last_message.sent_at,ph.id,last_message.message_type
    from private.connections c join private.profiles p on p.id=case when sender=? then recipient else sender end
    left join private.photos ph on ph.user_id=p.id and ph.primary_photo
    left join lateral (select content,sent_at,message_type from public.messages where conversation_id=c.id order by sent_at desc,id desc limit 1) last_message on true
    where ? in(sender,recipient) and accepted_at is not null and private.connected(sender,recipient)
    and private.age_state(p.id)='VERIFIED' order by coalesce(last_message.sent_at,c.accepted_at) desc limit 80
""",uid,uid) {
    ConversationResponse(getString(1),getString(1),ConversationUserSummary(getString(2),getString(3),
        getString(6)?.let { "/api/photos/avatar/$it" }),getString(4),getTimestamp(5)?.toInstant()?.toString(),getString(7))
}
private fun ResultSet.message() = MessageResponse(getString(1),getString(2),getString(3),getString(7),
    getString(4),getTimestamp(5).toInstant().toString(),getTimestamp(6)?.toInstant()?.toString(),
    getInt(8).let { if (wasNull()) null else it })
private const val columns = "id,conversation_id,sender_id,content,sent_at,read_at,message_type,audio_duration_millis"
internal fun CampusQueries.messages(id: UUID) = rows("""
    select $columns from public.messages where conversation_id=? order by sent_at desc,id desc limit 60
""",id) { message() }
internal fun CampusQueries.send(id: UUID,text: String,key: String): MessageResponse = saveMessage(id, text, key, "TEXT")

internal fun CampusQueries.saveMessage(
    chat: UUID,
    content: String,
    key: String,
    kind: String,
    audioDurationMillis: Int? = null,
    onInsert: (UUID) -> Unit = {}
): MessageResponse {
    val inserted = rows("""
        insert into public.messages(conversation_id,sender_id,content,client_id,message_type,audio_duration_millis) values(?,?,?,?,?,?)
        on conflict(sender_id,conversation_id,client_id) do nothing returning $columns
    """, chat, uid, content, key, kind, audioDurationMillis) { message() }.singleOrNull()
    if (inserted != null) {
        onInsert(UUID.fromString(inserted.id))
        return inserted
    }
    return rows("select $columns from public.messages where conversation_id=? and sender_id=? and client_id=?",
        chat, uid, key) { message() }.single()
}
internal fun CampusQueries.read(id: UUID,message: UUID) =
    write("update public.messages set read_at=coalesce(read_at,now()) where conversation_id=? and id=? and sender_id<>?",id,message,uid)

internal fun CampusQueries.overview() = rows("""select
    (select count(*) from private.profiles),(select count(*) from private.profiles where private.age_state(id)='VERIFIED'),
    (select count(*) from public.posts where not hidden),(select count(*) from private.circles),
    (select count(*) from private.verifications where kind='AGE' and status='PENDING' and private.age_state(user_id)='PENDING'),(select count(*) from private.reports where resolved_at is null)
""") { listOf("profiles","verified","posts","circles","pending","reports").mapIndexed { i,k -> k to getInt(i+1) }.toMap() }.single()
