package com.sebxcode.vibely.server.routes

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import com.sebxcode.vibely.api.*
import com.sebxcode.vibely.server.models.Message
import com.sebxcode.vibely.server.models.MessageType
import com.sebxcode.vibely.server.models.MatchStatus
import com.sebxcode.vibely.server.plugins.authenticateStudent
import com.sebxcode.vibely.server.repositories.*
import com.sebxcode.vibely.server.utils.TimestampUtil

fun Route.conversationRoutes() {
    val matchRepo = MatchRepository()
    val conversationRepo = ConversationRepository()
    val userRepo = UserRepository()
    val blockRepo = BlockRepository()

    route("/api/conversations") {

        // GET /api/conversations - List my conversations
        get {
            val uid = authenticateStudent() ?: return@get
            val matches = matchRepo.getMatchesForUser(uid)

            val conversations = matches.mapNotNull { match ->
                val conv = conversationRepo.getConversationByMatch(match.id) ?: return@mapNotNull null
                val otherUid = if (match.user1Id == uid) match.user2Id else match.user1Id
                val otherUser = userRepo.getUser(otherUid)
                val primaryPhoto = userRepo.getPrimaryPhoto(otherUid)

                ConversationResponse(
                    id = conv.id,
                    matchId = match.id,
                    otherUser = ConversationUserSummary(
                        uid = otherUid,
                        displayName = otherUser?.displayName ?: "Unknown",
                        primaryPhotoPath = primaryPhoto?.storagePath
                    ),
                    lastMessage = conv.lastMessage,
                    lastMessageAt = TimestampUtil.toIsoString(conv.lastMessageAt)
                )
            }
            call.respond(conversations)
        }

        // GET /api/conversations/{id}/messages
        get("/{id}/messages") {
            val uid = authenticateStudent() ?: return@get
            val conversationId = call.parameters["id"]
                ?: throw IllegalArgumentException("Missing conversation id")

            val conversation = conversationRepo.getConversation(conversationId)
                ?: throw NoSuchElementException("Conversation not found")

            // Rule #4: verify user belongs to the match
            val match = matchRepo.getMatch(conversation.matchId)
                ?: throw NoSuchElementException("Match not found")
            check(match.user1Id == uid || match.user2Id == uid) {
                throw SecurityException("Not your conversation")
            }

            check(match.status == MatchStatus.ACTIVE) { "Match is no longer active" }
            val otherUid = if (match.user1Id == uid) match.user2Id else match.user1Id
            if (blockRepo.isBlocked(uid, otherUid)) throw SecurityException("Conversation unavailable")
            val messages = conversationRepo.getMessages(conversationId)
            call.respond(messages.map {
                MessageResponse(
                    id = it.id,
                    conversationId = it.conversationId,
                    senderId = it.senderId,
                    messageType = it.messageType.name,
                    content = it.content,
                    sentAt = TimestampUtil.toIsoStringNonNull(it.sentAt),
                    readAt = TimestampUtil.toIsoString(it.readAt)
                )
            })
        }

        // POST /api/conversations/{id}/messages - Send a message
        post("/{id}/messages") {
            val uid = authenticateStudent() ?: return@post
            val conversationId = call.parameters["id"]
                ?: throw IllegalArgumentException("Missing conversation id")
            val request = call.receive<SendMessageRequest>()
            require(request.content.isNotBlank() && request.content.length <= 2000) { "Message must contain 1–2000 characters" }
            require(request.messageType == "TEXT") { "Only text messages are supported" }
            require(request.clientMessageId?.matches(Regex("[A-Za-z0-9_-]{1,100}")) != false) { "Invalid client message ID" }

            val conversation = conversationRepo.getConversation(conversationId)
                ?: throw NoSuchElementException("Conversation not found")

            // Rule #4: sender must belong to the active match
            val match = matchRepo.getMatch(conversation.matchId)
                ?: throw NoSuchElementException("Match not found")
            check(match.user1Id == uid || match.user2Id == uid) {
                throw SecurityException("Not your conversation")
            }
            check(match.status == MatchStatus.ACTIVE) {
                "Match is no longer active"
            }

            // Rule #5: check blocks
            val otherUid = if (match.user1Id == uid) match.user2Id else match.user1Id
            check(!blockRepo.isBlocked(uid, otherUid)) {
                "Cannot send messages to this user"
            }

            val msgType = try {
                MessageType.valueOf(request.messageType)
            } catch (_: Exception) {
                throw IllegalArgumentException("Invalid message type: ${request.messageType}")
            }

            val message = conversationRepo.addMessage(
                Message(
                    conversationId = conversationId,
                    senderId = uid,
                    messageType = msgType,
                    content = request.content
                ), request.clientMessageId
            )

            call.respond(HttpStatusCode.Created, MessageResponse(
                id = message.id,
                conversationId = message.conversationId,
                senderId = message.senderId,
                messageType = message.messageType.name,
                content = message.content,
                sentAt = TimestampUtil.toIsoStringNonNull(message.sentAt),
                readAt = null
            ))
        }

        // PUT /api/conversations/{id}/messages/{messageId}/read
        put("/{id}/messages/{messageId}/read") {
            val uid = authenticateStudent() ?: return@put
            val messageId = call.parameters["messageId"]
                ?: throw IllegalArgumentException("Missing messageId")
            val conversationId = call.parameters["id"] ?: throw IllegalArgumentException("Missing conversation id")
            val message = conversationRepo.getMessage(messageId) ?: throw NoSuchElementException("Message not found")
            val conversation = conversationRepo.getConversation(conversationId) ?: throw NoSuchElementException("Conversation not found")
            val match = matchRepo.getMatch(conversation.matchId) ?: throw NoSuchElementException("Match not found")
            if (message.conversationId != conversationId || uid !in listOf(match.user1Id, match.user2Id) || message.senderId == uid || match.status != MatchStatus.ACTIVE)
                throw SecurityException("Cannot mark this message as read")
            val otherUid = if (match.user1Id == uid) match.user2Id else match.user1Id
            if (blockRepo.isBlocked(uid, otherUid)) throw SecurityException("Conversation unavailable")
            conversationRepo.markAsRead(messageId)
            call.respond(ApiSuccess("Message marked as read"))
        }
    }
}
