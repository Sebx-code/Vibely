package com.sebxcode.vibely.server.service

import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.*
import com.sebxcode.vibely.api.*
import com.sebxcode.vibely.server.exception.*
import com.sebxcode.vibely.server.repository.*
import com.sebxcode.vibely.server.integration.supabase.CampusGateway

internal class CampusService(private val db: CampusDatabase, private val gateway: CampusGateway,
    private val push: ActivityPush = ActivityPush.disabled()) {
    private fun denied(): Nothing = throw ForbiddenException("Accès interdit.")
    private fun absent(): Nothing = throw ResourceNotFoundException("Élément introuvable.")
    private fun conflict(): Nothing = throw ConflictException("Cette opération n’est plus disponible.")
    private suspend fun <T> participant(actor: UUID, work: CampusQueries.() -> T) = db.tx(actor) {
        if (state()!="VERIFIED") denied()
        work()
    }
    private suspend fun <T> reader(actor: UUID, work: CampusQueries.(Boolean) -> T) = db.tx(actor) {
        val status = profileState() ?: denied()
        if (status == "SUSPENDED" || status == "OUT_OF_RANGE") denied()
        work(status == "VERIFIED")
    }

    private fun CampusQueries.readablePost(id: UUID, verified: Boolean): Pair<UUID?, String?> {
        val entry = post(id) ?: absent()
        if (entry.first != null && !verified) absent()
        return entry
    }
    private suspend fun <T> admin(actor: UUID, work: CampusQueries.() -> T) = db.tx(actor) {
        if (!reviewer()) denied()
        work()
    }
    private fun CampusQueries.requireMember(circle: UUID) {
        if (member(circle) !in setOf("OWNER","ADMIN","MEMBER")) denied()
    }
    private fun CampusQueries.requireOther(target: UUID) {
        require(target!=uid)
        if (!visible(target)) denied()
    }
    private fun CampusQueries.requireChat(id: UUID) {
        val other = lockConnection(id) ?: denied()
        if (state(other)!="VERIFIED" || !allowedPair(other)) denied()
    }
    suspend fun deleteAccount(actor: UUID) {
        db.tx(actor) { if (reviewer()) denied() }
        gateway.deleteAccount(actor)
    }
    suspend fun exportAccount(actor: UUID) = db.tx(actor) { accountExport() }
    suspend fun me(actor: UUID) = db.tx(actor) { profile() ?: absent() }
    suspend fun register(actor: UUID, request: CreateUserRequest) {
        val date = request.birthDate.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: throw ValidationException("Date invalide.")
        val today = LocalDate.now(ZoneId.of("Africa/Douala"))
        if (date <= today.minusYears(36) || date > today.minusYears(18))
            throw ValidationException("Vibely est réservé aux 18–35 ans.")
        db.tx(actor) { create(request.displayName.trim(),date,request.bio) }
    }
    suspend fun edit(actor: UUID, request: UpdateUserRequest) {
        reader(actor) { if (update(request)!=1) absent() }
    }
    suspend fun interests(actor: UUID, values: List<String>) {
        require(values.size<=20 && values.all { it.trim().length in 1..48 })
        reader(actor) { profileLock() ?: absent(); replaceInterests(values.map(String::trim).toSet()) }
    }
    suspend fun verification(actor: UUID) = db.tx(actor) { verification() }
    suspend fun pending(actor: UUID) = admin(actor) { pending() }
    suspend fun proof(actor: UUID, owner: UUID, id: UUID) =
        gateway.download(admin(actor) { proof(owner,id) ?: absent() })

    private suspend fun <T> upload(path: String, raw: ByteArray, save: suspend () -> T): T {
        val jpeg = withContext(Dispatchers.Default) { studentProofJpeg(raw) }
        return storeMedia(path,jpeg,save)
    }
    private suspend fun <T> storeMedia(path: String, data: ByteArray, save: suspend () -> T): T {
        return withContext(NonCancellable) {
            gateway.upload(path,data)
            try { save() } catch (e: Exception) {
                try { gateway.delete(path) } catch (_: Exception) {
                    db.tx(system) { scheduleRemoval(path) }
                }
                throw e
            }
        }
    }
    suspend fun submit(actor: UUID, bytes: ByteArray): VerificationState {
        fun CampusQueries.checkSubmission() {
            if (state() !in setOf("UNVERIFIED","REJECTED","EXPIRED")) conflict()
        }
        db.tx(actor) { profileLock() ?: absent(); checkSubmission() }
        val id = UUID.randomUUID()
        val path = "age-verifications/$actor/$id.jpg"
        return upload(path,bytes) {
            db.tx(actor) {
                profileLock() ?: absent()
                checkSubmission()
                submit(id,path)
                verification()
            }
        }
    }
    suspend fun decide(actor: UUID, owner: UUID, body: ReviewDecision) = admin(actor) {
        if (actor==owner) denied()
        require(body.reason.length<=240 && (body.approve || body.reason.isNotBlank()))
        profileLock(owner) ?: absent()
        if (state(owner) != "PENDING") conflict()
        if (body.approve && (body.verifiedBirthDate == null || body.verifiedBirthDate != birthDate(owner)))
            throw ValidationException("La date du justificatif ne correspond pas à celle du profil.")
        val path = decision(owner,UUID.fromString(body.submissionId),body) ?: conflict()
        scheduleRemoval(path)
        VerificationState(if(body.approve) VerificationStatus.APPROVED else VerificationStatus.REJECTED,body.reason.takeUnless { body.approve })
    }
    private val system = UUID(0,0)
    suspend fun clean() {
        db.tx(system) { expireProofs(); removals() }.forEach { path ->
            try {
                gateway.delete(path)
                db.tx(system) { removed(path) }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* persist for next scheduled batch */ }
        }
    }
    suspend fun addPhoto(actor: UUID, bytes: ByteArray, order: Int, primary: Boolean): PhotoResponse {
        require(order in 0..8)
        val id = UUID.randomUUID()
        val path = "avatars/$actor/$id.jpg"
        return upload(path,bytes) {
            reader(actor) {
                profileLock() ?: absent()
                avatar(id,path,order,primary)
                PhotoResponse(id.toString(),"/api/photos/avatar/$id",order,primary)
            }
        }
    }
    suspend fun photo(actor: UUID, id: UUID, avatar: Boolean): ByteArray {
        val path = if (avatar) db.tx(actor) { avatarPath(id) } else reader(actor) { readablePost(id, it).second }
        return gateway.download(path?.takeUnless { it.endsWith(".mp4") } ?: absent())
    }
    suspend fun primary(actor: UUID,id: UUID) = reader(actor) { profileLock() ?: absent(); if(makePrimary(id)!=1) absent() }
    suspend fun deletePhoto(actor: UUID,id: UUID) = db.tx(actor) { scheduleRemoval(removePhoto(id) ?: absent()) }

    suspend fun feed(actor: UUID, circle: UUID?, before: UUID?) = reader(actor) { verified ->
        if (circle != null) {
            if (!verified) denied()
            requireMember(circle)
        }
        if (before != null && readablePost(before, verified).first != circle) absent()
        feed(circle,before,includeSaved=verified)
    }
    suspend fun publicPost(actor: UUID, id: UUID) = reader(actor) { verified ->
        feed(null,null,id,includeSaved=verified).singleOrNull() ?: absent()
    }
    suspend fun savedFeed(actor: UUID, before: UUID?) = participant(actor) {
        if (before != null && feed(null,null,before,savedOnly=true).isEmpty()) absent()
        feed(null,before,savedOnly=true)
    }
    suspend fun setPostSaved(actor: UUID, id: UUID, saved: Boolean) {
        participant(actor) {
            if (!lockPublicPost(id)) absent()
            if (saved) savePost(id) else removeSavedPost(id)
        }
    }
    suspend fun publish(actor: UUID,circle: UUID?,body: NewPost,photo: ByteArray? = null,imageAlt: String? = null): CommunityPost {
        val text = body.text.trim()
        require(text.length<=500 && (photo!=null || text.isNotEmpty()))
        require(imageAlt == null || (photo != null && imageAlt.codePointCount(0, imageAlt.length) <= 300 && '\u0000' !in imageAlt))
        val alt = imageAlt?.trim()?.takeIf(String::isNotEmpty)
        val id = UUID.randomUUID()
        suspend fun save(path: String?) = participant(actor) {
            if(circle!=null) requireMember(circle)
            publish(id,circle,text,path,alt,body.sensitive)
            feed(circle,null,id).single()
        }
        if(photo==null) return save(null)
        participant(actor) { if(circle!=null) requireMember(circle) }
        val path = "post-media/$actor/$id.jpg"
        return upload(path,photo) { save(path) }
    }
    suspend fun publishVideo(actor: UUID, body: NewPost, bytes: ByteArray): CommunityPost {
        participant(actor) { }
        val text = body.text.trim()
        require(text.length <= 500 && '\u0000' !in text)
        validateAndScrubPostVideo(bytes)
        val id = UUID.randomUUID()
        val path = "post-media/$actor/$id.mp4"
        return storeMedia(path,bytes) {
            participant(actor) {
                publish(id,null,text,path,null,body.sensitive)
                feed(null,null,id).single()
            }
        }
    }

    suspend fun video(actor: UUID, id: UUID): ByteArray {
        val path = reader(actor) { verified -> readablePost(id,verified).second }
        return gateway.download(path?.takeIf { it.endsWith(".mp4") } ?: absent())
    }

    suspend fun albumPhoto(actor: UUID, id: UUID, position: Int): ByteArray {
        require(position in 2..4)
        val path = reader(actor) { verified ->
            readablePost(id,verified)
            value("select path from private.post_photos where post_id=? and position=?",id,position) ?: absent()
        }
        return gateway.download(path)
    }

    suspend fun publishAlbum(actor: UUID, bytes: ByteArray): CommunityPost {
        participant(actor) { }
        val (header, photos) = unpackAlbum(bytes)
        val text = header.post.text.trim()
        require(text.length <= 500)
        val id = UUID.randomUUID()
        val paths = photos.map { "post-media/$actor/${UUID.randomUUID()}.jpg" }
        val alt = header.descriptions.map { it.trim().ifEmpty { null } }
        // Each upload owns cleanup if a later image or the final transaction fails.
        suspend fun store(index: Int): CommunityPost {
            if (index < photos.size) return upload(paths[index],photos[index]) { store(index+1) }
            return participant(actor) {
                publish(id,null,text,paths.first(),alt.first(),header.post.sensitive)
                for (i in 1 until photos.size) write(
                    "insert into private.post_photos(post_id,position,path,alt) values(?,?,?,?)",
                    id,i+1,paths[i],alt[i])
                feed(null,null,id).single()
            }
        }
        return store(0)
    }

    suspend fun comments(actor: UUID,id: UUID) = reader(actor) { readablePost(id, it); comments(id) }
    suspend fun comment(actor: UUID,id: UUID,body: NewComment) = participant(actor) {
        post(id) ?: absent()
        val text = body.text.trim()
        require(text.length in 1..500 && (body.replyTo == null || body.mentionOf == null))
        val reply = body.replyTo?.let(UUID::fromString)
        val mention = body.mentionOf?.let(UUID::fromString)
        (reply ?: mention)?.let { target ->
            value("""select id from private.comments where id=? and post_id=?
                and private.connected(?,author_id)""",target,id,actor) ?: absent()
        }
        comment(id,text,reply,mention)
    }
    suspend fun react(actor: UUID,id: UUID) = participant(actor) { post(id) ?: absent(); reaction(id) }
    suspend fun report(actor: UUID,id: UUID,reason: String,isPost: Boolean) = reader(actor) { verified ->
        require(reason.trim().length in 1..500)
        if(isPost) { readablePost(id, verified); report(id,null,reason) }
        else { if (!verified) denied(); require(id!=uid); report(null,id,reason) }
    }
    suspend fun circles(actor: UUID) = participant(actor) { circles() }
    suspend fun createCircle(actor: UUID, body: NewCircle) = participant(actor) {
        val id = UUID.randomUUID()
        require(body.name.trim().length in 2..64 && body.description.length <= 300)
        createCircle(id,body.name.trim(),body.description.trim())
        CircleDto(id.toString(),body.name.trim(),body.description.trim(),"OWNER")
    }
    suspend fun invite(actor: UUID, circle: UUID, target: UUID) = participant(actor) {
        if (!lockCircle(circle) || member(circle) !in setOf("OWNER","ADMIN")) denied()
        requireOther(target)
        invite(circle,target)
        Unit
    }
    suspend fun join(actor: UUID,circle: UUID) = participant(actor) {
        if (!lockCircle(circle) || accept(circle)!=1) denied()
    }
    suspend fun decline(actor: UUID, circle: UUID) = participant(actor) {
        if (!lockCircle(circle) || member(circle) != "INVITED") denied()
        removeMembership(circle,uid)
        Unit
    }
    suspend fun leave(actor: UUID, circle: UUID) = participant(actor) {
        if (!lockCircle(circle)) denied()
        requireMember(circle)
        if (member(circle) == "OWNER") throw ConflictException("Transfère d’abord la propriété du cercle.")
        removePendingInvitations(circle,uid)
        removeMembership(circle,uid)
        Unit
    }
    suspend fun members(actor: UUID, circle: UUID) = participant(actor) {
        requireMember(circle)
        circleMembers(circle,member(circle) in setOf("OWNER","ADMIN"))
    }
    suspend fun removeFromCircle(actor: UUID, circle: UUID, target: UUID, invitation: Boolean) = participant(actor) {
        if (!lockCircle(circle) || target == uid) denied()
        val role = member(circle)
        if (role !in setOf("OWNER","ADMIN")) denied()
        val other = circleRole(circle,target) ?: absent()
        if (other == "OWNER" || (other == "ADMIN" && role != "OWNER")) denied()
        if (invitation != (other == "INVITED")) conflict()
        removePendingInvitations(circle,target)
        removeMembership(circle,target)
        Unit
    }
    suspend fun changeRole(actor: UUID, circle: UUID, target: UUID, body: CircleRoleChange) = participant(actor) {
        require(body.role in setOf("MEMBER","ADMIN","OWNER"))
        if (!lockCircle(circle) || member(circle) != "OWNER" || target == uid) denied()
        val other = circleRole(circle,target) ?: absent()
        if (other !in setOf("MEMBER","ADMIN") || other == body.role) conflict()
        if (body.role != "MEMBER") requireOther(target)
        if (body.role == "OWNER" && assignRole(circle,uid,"ADMIN") != 1) conflict()
        if (body.role == "MEMBER") removePendingInvitations(circle,target)
        if (assignRole(circle,target,body.role) != 1) conflict()
    }
    suspend fun explore(actor: UUID,cursor: UUID?,interest: String?) = participant(actor) {
        val users = people(false,cursor,interest)
        DiscoveryResponse(users.take(30).map { DiscoveryProfile(it) },if(users.size>30) users[29].uid else null)
    }
    suspend fun requests(actor: UUID) = participant(actor) { people(true,null,null) }
    suspend fun friend(actor: UUID,target: UUID,accept: Boolean) = participant(actor) {
        requireOther(target)
        if (accept) { if(confirm(target)!=1) conflict() } else friends(target)
    }
    suspend fun block(actor: UUID,target: UUID) = participant(actor) { require(uid!=target); block(target) }
    suspend fun disconnect(actor: UUID,id: UUID) = participant(actor) { if(disconnect(id)!=1) denied() }
    suspend fun chats(actor: UUID) = participant(actor) { conversations() }
    suspend fun messages(actor: UUID,id: UUID) = participant(actor) { requireChat(id); messages(id) }
    suspend fun send(actor: UUID,id: UUID,body: SendMessageRequest) = participant(actor) {
        requireChat(id)
        require(body.messageType=="TEXT" && body.content.trim().length in 1..2000)
        val key = body.clientMessageId ?: UUID.randomUUID().toString()
        require(key.length in 1..100)
        send(id,body.content.trim(),key).also { if(it.messageType!="TEXT" || it.content!=body.content.trim()) conflict() }
    }
    suspend fun sendAttachment(actor: UUID, chat: UUID, key: String, kind: ChatAttachmentKind, input: ByteArray): MessageResponse {
        require(key.length in 1..100)
        participant(actor) { requireChat(chat) }
        val payload = withContext(Dispatchers.Default) { kind.prepare(input) }
        val duration = if (kind == ChatAttachmentKind.AUDIO) VoiceWav.durationMillis(payload) else null
        return participant(actor) {
            requireChat(chat)
            val sent = saveAttachment(chat, key, kind.name, kind.label, payload, duration)
            if (sent.messageType != kind.name ||
                attachment(chat, UUID.fromString(sent.id))?.second?.contentEquals(payload) != true) conflict()
            sent
        }
    }

    suspend fun chatAttachment(actor: UUID, chat: UUID, message: UUID) = participant(actor) {
        requireChat(chat)
        attachment(chat, message) ?: absent()
    }
    suspend fun read(actor: UUID,id: UUID,message: UUID) = participant(actor) { requireChat(id); if(read(id,message)!=1) absent() }
    suspend fun setPush(actor: UUID, request: PushRegistration) {
        require(request.platform == "android" || request.platform == "ios")
        val tokenPattern = if (request.platform == "ios") Regex("[0-9a-f]{2,2048}") else Regex("[A-Za-z0-9_:\u002d]{1,2048}")
        require(tokenPattern.matches(request.token))
        require(request.platform != "ios" || request.token.length % 2 == 0)
        if (!request.enabled) {
            db.tx(actor) { unregisterPush(request.platform, request.token) }
            return
        }
        participant(actor) {
            if (!inboxActive()) denied()
            if (!push.supports(request.platform)) throw ExternalServiceException("Notifications à distance indisponibles.")
            registerPush(request.platform, request.token)
        }
    }

    suspend fun notifications(actor: UUID) = participant(actor) {
        if (!inboxActive()) denied()
        notifications()
    }
    suspend fun markNoticesRead(actor: UUID, request: ReadNotices) = participant(actor) {
        if (!inboxActive()) denied()
        require(request.ids.size in 1..50)
        val ids = request.ids.mapTo(mutableSetOf()) { id ->
            UUID.fromString(id).also { require(it.toString().equals(id, ignoreCase = true)) }
        }
        require(ids.size == request.ids.size)
        markNoticesRead(ids)
    }
    suspend fun overview(actor: UUID) = admin(actor) { overview() }
    suspend fun audit(actor: UUID) = admin(actor) { audit() }
    suspend fun reports(actor: UUID) = admin(actor) { reports(moderator()) }
    suspend fun resolve(actor: UUID, id: UUID, body: ResolveReport) = admin(actor) {
        require((body.decision == null) != (body.remove == null))
        val action = body.decision ?: if (body.remove == true) "HIDE_POST" else "DISMISS"
        val target = lockReport(id) ?: conflict()
        if (target.account != null && !moderator()) denied()
        when (action) {
            "DISMISS" -> Unit
            "HIDE_POST" -> hidePost(target.post ?: conflict())
            "SUSPEND", "BAN" -> {
                val user = target.account ?: conflict()
                if (user == actor || isStaff(user)) denied()
                profileLock(user) ?: absent()
                restrictAccount(user, id, if (action == "SUSPEND") 7 else null)
            }
            else -> throw ValidationException("Décision inconnue.")
        }
        closeReport(id)
        recordDecision(action, target.account ?: requireNotNull(target.post), id)
        Unit
    }
    suspend fun sanctions(actor: UUID) = admin(actor) {
        if (!moderator()) denied()
        sanctions()
    }
    suspend fun lift(actor: UUID, id: UUID) = admin(actor) {
        if (!moderator()) denied()
        val (user, report) = liftSanction(id) ?: conflict()
        recordDecision("LIFT", user, report)
        Unit
    }
}
