package org.example.tinder.server.repository

import java.util.UUID
import java.sql.ResultSet
import kotlinx.serialization.json.*
import org.example.tinder.api.*

internal fun CampusQueries.circles() = rows("""
    select c.id,c.name,c.description,m.role from private.circles c join private.circle_members m on c.id=m.circle_id
    where m.user_id=? order by c.created_at desc limit 100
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
    write("update private.circle_members set role='MEMBER' where circle_id=? and user_id=? and role='INVITED'",id,uid)

internal fun CampusQueries.feed(
    circle: UUID?, before: UUID?, single: UUID? = null, includeSaved: Boolean = true, savedOnly: Boolean = false
) = rows("""
    select p.id,a.name,p.body,p.created_at,p.media_path,
        (select count(*) from private.post_reactions where post_id=p.id),
        exists(select 1 from private.post_reactions where post_id=p.id and user_id=?),
        p.image_alt,p.sensitive,s.post_id is not null
    from public.posts p join private.profiles a on p.author_id=a.id
    left join private.saved_posts s on s.post_id=p.id and s.user_id=? and p.circle_id is null and ?::boolean
    where not p.hidden and p.circle_id is not distinct from ?::uuid and private.connected(?,p.author_id)
    and (not ?::boolean or s.post_id is not null)
    and (?::uuid is null or (p.created_at,p.id)<(select created_at,id from public.posts where id=?))
    and (?::uuid is null or p.id=?) order by p.created_at desc,p.id desc limit 20
""",uid,uid,includeSaved,circle,uid,savedOnly,before,before,single,single) {
    CommunityPost(getString(1),getString(2),getString(3),getTimestamp(4).time,
        getString(5)?.let { "/api/photos/post/"+getString(1) },getInt(6),getBoolean(7),
        getString(8),getBoolean(9),getBoolean(10))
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
    select c.id,a.name,c.body,c.created_at from private.comments c join private.profiles a on a.id=c.author_id
    where post_id=? and private.connected(?,author_id) order by c.created_at desc,c.id desc limit 50
""",id,uid) { CommunityPost(getString(1),getString(2),getString(3),getTimestamp(4).time) }
internal fun CampusQueries.comment(id: UUID,text: String) =
    write("insert into private.comments(post_id,author_id,body) values(?,?,?)",id,uid,text)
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
    select c.id,p.id,p.name,last_message.content,last_message.sent_at,ph.id
    from private.connections c join private.profiles p on p.id=case when sender=? then recipient else sender end
    left join private.photos ph on ph.user_id=p.id and ph.primary_photo
    left join lateral (select content,sent_at from public.messages where conversation_id=c.id order by sent_at desc,id desc limit 1) last_message on true
    where ? in(sender,recipient) and accepted_at is not null and private.connected(sender,recipient)
    and private.age_state(p.id)='VERIFIED' order by coalesce(last_message.sent_at,c.accepted_at) desc limit 80
""",uid,uid) {
    ConversationResponse(getString(1),getString(1),ConversationUserSummary(getString(2),getString(3),
        getString(6)?.let { "/api/photos/avatar/$it" }),getString(4),getTimestamp(5)?.toInstant()?.toString())
}
private fun ResultSet.message() = MessageResponse(getString(1),getString(2),getString(3),"TEXT",
    getString(4),getTimestamp(5).toInstant().toString(),getTimestamp(6)?.toInstant()?.toString())
private const val columns = "id,conversation_id,sender_id,content,sent_at,read_at"
internal fun CampusQueries.messages(id: UUID) = rows("""
    select $columns from public.messages where conversation_id=? order by sent_at desc,id desc limit 60
""",id) { message() }
internal fun CampusQueries.send(id: UUID,text: String,key: String): MessageResponse {
    write("""insert into public.messages(conversation_id,sender_id,content,client_id) values(?,?,?,?)
        on conflict(sender_id,conversation_id,client_id) do nothing""",id,uid,text,key)
    return rows("select $columns from public.messages where conversation_id=? and sender_id=? and client_id=?",id,uid,key) { message() }.single()
}
internal fun CampusQueries.read(id: UUID,message: UUID) =
    write("update public.messages set read_at=coalesce(read_at,now()) where conversation_id=? and id=? and sender_id<>?",id,message,uid)

internal fun CampusQueries.overview() = rows("""select
    (select count(*) from private.profiles),(select count(*) from private.profiles where private.age_state(id)='VERIFIED'),
    (select count(*) from public.posts where not hidden),(select count(*) from private.circles),
    (select count(*) from private.verifications where kind='AGE' and status='PENDING' and private.age_state(user_id)='PENDING'),(select count(*) from private.reports where resolved_at is null)
""") { listOf("profiles","verified","posts","circles","pending","reports").mapIndexed { i,k -> k to getInt(i+1) }.toMap() }.single()
internal fun CampusQueries.audit() = rows("select action,subject,created_at from private.audit_logs order by created_at desc limit 100") {
    mapOf("action" to getString(1),"subject" to getString(2),"createdAt" to getTimestamp(3).toInstant().toString())
}
internal fun CampusQueries.reports() = rows("""
    select id,coalesce(post_id,target),reason,created_at from private.reports where resolved_at is null order by created_at limit 100
""") { mapOf("id" to getString(1),"subject" to getString(2),"reason" to getString(3),"createdAt" to getTimestamp(4).toInstant().toString()) }
internal fun CampusQueries.resolve(id: UUID,remove: Boolean): Boolean {
    val subject = rows("update private.reports set resolved_at=now() where id=? and resolved_at is null returning post_id",id) {
        getObject(1,UUID::class.java)
    }
    if (subject.isEmpty() || (remove && subject.first()==null)) return false
    if (remove) write("update public.posts set hidden=true where id=?",subject.first())
    write("insert into private.audit_logs(actor,action,subject) values(?,?,?)",uid,if(remove) "HIDE_POST" else "DISMISS",id)
    return true
}
