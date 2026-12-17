package com.sebxcode.vibely.server.service

import com.sebxcode.vibely.server.dto.ApiSuccess
import com.sebxcode.vibely.server.dto.ConversationResponse
import com.sebxcode.vibely.server.dto.ConversationUserSummary
import com.sebxcode.vibely.server.dto.MessageResponse
import com.sebxcode.vibely.server.exception.ConflictException
import com.sebxcode.vibely.server.exception.ForbiddenException
import com.sebxcode.vibely.server.exception.ResourceNotFoundException
import com.sebxcode.vibely.server.mapper.toResponse
import com.sebxcode.vibely.server.models.Conversation
import com.sebxcode.vibely.server.models.Match
import com.sebxcode.vibely.server.models.MatchStatus
import com.sebxcode.vibely.server.models.Message
import com.sebxcode.vibely.server.models.MessageType
import com.sebxcode.vibely.server.repository.BlockRepository
import com.sebxcode.vibely.server.repository.ConversationAccess
import com.sebxcode.vibely.server.repository.ConversationRepository
import com.sebxcode.vibely.server.repository.MatchRepository
import com.sebxcode.vibely.server.repository.UserRepository
import com.sebxcode.vibely.server.request.SendMessageRequest
import com.sebxcode.vibely.server.utils.TimestampUtil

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
