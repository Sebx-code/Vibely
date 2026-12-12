package org.example.tinder.server.service

import org.example.tinder.server.dto.ApiSuccess
import org.example.tinder.server.dto.ConversationResponse
import org.example.tinder.server.dto.ConversationUserSummary
import org.example.tinder.server.dto.MessageResponse
import org.example.tinder.server.exception.ConflictException
import org.example.tinder.server.exception.ForbiddenException
import org.example.tinder.server.exception.ResourceNotFoundException
import org.example.tinder.server.mapper.toResponse
import org.example.tinder.server.models.Conversation
import org.example.tinder.server.models.Match
import org.example.tinder.server.models.MatchStatus
import org.example.tinder.server.models.Message
import org.example.tinder.server.models.MessageType
import org.example.tinder.server.repository.BlockRepository
import org.example.tinder.server.repository.ConversationAccess
import org.example.tinder.server.repository.ConversationRepository
import org.example.tinder.server.repository.MatchRepository
import org.example.tinder.server.repository.UserRepository
import org.example.tinder.server.request.SendMessageRequest
import org.example.tinder.server.utils.TimestampUtil

class ConversationService(
    private val matchRepo: MatchRepository,
    private val conversationRepo: ConversationRepository,
    private val userRepo: UserRepository,
    private val blockRepo: BlockRepository
) {
    suspend fun list(uid: String): List<ConversationResponse> {
        val matches = matchRepo.getMatchesForUser(uid)

        val conversations = matches.mapNotNull { match ->
            val conv = conversationRepo.getConversationByMatch(match.id) ?: return@mapNotNull null
            val otherUid = if (match.user1Id == uid) match.user2Id else match.user1Id
            if (blockRepo.isBlocked(uid, otherUid)) return@mapNotNull null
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
        return conversations
    }

    suspend fun messages(uid: String, conversationId: String): List<MessageResponse> {
        val conversation = conversationRepo.getConversation(conversationId)
            ?: throw ResourceNotFoundException("Conversation not found")

        val match = matchRepo.getMatch(conversation.matchId) ?: throw ResourceNotFoundException("Match introuvable.")
        val otherUid = if (match.user1Id == uid) match.user2Id else match.user1Id
        authorize(uid, ConversationAccess(match, false, blockRepo.isBlocked(uid, otherUid)))
        return conversationRepo.getMessages(conversationId).map(Message::toResponse)
    }

    private fun authorize(uid: String, access: ConversationAccess) {
        val match = access.match
        if (uid !in listOf(match.user1Id, match.user2Id) || access.blocked || access.unavailable)
            throw ForbiddenException("Conversation indisponible.")
        if (match.status != MatchStatus.ACTIVE) throw ConflictException("Ce match est terminé.")
    }

    suspend fun send(uid: String, conversationId: String, request: SendMessageRequest): MessageResponse {
        val message = Message(conversationId = conversationId, senderId = uid, messageType = MessageType.TEXT, content = request.content)
        return conversationRepo.addMessage(message, request.clientMessageId) { access, previous ->
            authorize(uid, access)
            if (previous != null && (previous.content != message.content || previous.messageType != message.messageType))
                throw ConflictException("Identifiant de message déjà utilisé.")
        }.toResponse()
    }

    suspend fun markRead(uid: String, conversationId: String, messageId: String): ApiSuccess {
        conversationRepo.markAsRead(conversationId, messageId) { access, message ->
            authorize(uid, access)
            if (message.conversationId != conversationId || message.senderId == uid)
                throw ForbiddenException("Lecture non autorisée.")
        }
        return ApiSuccess("Message marked as read")
    }
}
