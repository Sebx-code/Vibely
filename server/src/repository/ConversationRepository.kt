package com.sebxcode.vibely.server.repository

import com.google.cloud.Timestamp
import com.google.cloud.firestore.Transaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.config.FirebaseService
import com.sebxcode.vibely.server.models.Conversation
import com.sebxcode.vibely.server.models.Match
import com.sebxcode.vibely.server.models.Message

class ConversationRepository {

    private val db get() = FirebaseService.firestore
    private val conversationsCol get() = db.collection("conversations")
    private val messagesCol get() = db.collection("messages")

    // ---- Conversations ----

    suspend fun getConversation(conversationId: String): Conversation? =
        withContext(Dispatchers.IO) {
            val doc = conversationsCol.document(conversationId).get().get()
            if (!doc.exists()) null
            else Conversation.fromMap(doc.data!!, doc.id)
        }

    suspend fun getConversationByMatch(matchId: String): Conversation? =
        withContext(Dispatchers.IO) {
            conversationsCol.whereEqualTo("matchId", matchId)
                .limit(1)
                .get().get()
                .documents.firstOrNull()?.let { Conversation.fromMap(it.data!!, it.id) }
        }

    // ---- Messages ----

    private fun access(tx: Transaction, conversationId: String): ConversationAccess {
        val conversation = tx.get(conversationsCol.document(conversationId)).get()
        val matchId = conversation.getString("matchId") ?: throw NoSuchElementException("Conversation not found")
        val doc = tx.get(db.collection("matches").document(matchId)).get()
        val match = Match.fromMap(doc.data ?: throw NoSuchElementException("Match not found"), doc.id)
        val pair = listOf(match.user1Id, match.user2Id).sorted()
        tx.get(db.collection("interaction_pairs").document(recordId(*pair.toTypedArray()))).get()
        val blocks = db.collection("blocks")
        fun blocked(from: String, to: String) = tx.get(blocks.whereEqualTo("blockerId", from)
            .whereEqualTo("blockedId", to).limit(1)).get().documents.isNotEmpty()
        val unavailable = pair.any { uid ->
            val owner = tx.get(db.collection("users").document(uid)).get()
            !owner.exists() || owner.getBoolean("deleting") == true
        }
        return ConversationAccess(match, unavailable, blocked(pair[0], pair[1]) || blocked(pair[1], pair[0]))
    }

    suspend fun addMessage(message: Message, clientMessageId: String?,
                           authorize: (ConversationAccess, Message?) -> Unit): Message = withContext(Dispatchers.IO) {
        val id = clientMessageId?.let { recordId(message.conversationId, message.senderId, it) } ?: messagesCol.document().id
        val ref = messagesCol.document(id)
        db.runTransaction { tx ->
            val access = access(tx, message.conversationId)
            val previous = tx.get(ref).get().data?.let { Message.fromMap(it, id) }
            authorize(access, previous)
            previous ?: message.copy(id = id, sentAt = Timestamp.now()).also { sent ->
                tx.set(ref, sent.toMap())
                tx.update(conversationsCol.document(message.conversationId),
                    mapOf("lastMessage" to sent.content, "lastMessageAt" to sent.sentAt))
            }
        }.get()
    }
    suspend fun getMessages(conversationId: String, limit: Int = 50): List<Message> =
        withContext(Dispatchers.IO) {
            messagesCol
                .whereEqualTo("conversationId", conversationId)
                .orderBy("sentAt", com.google.cloud.firestore.Query.Direction.DESCENDING)
                .limit(limit)
                .get().get()
                .documents.map { Message.fromMap(it.data!!, it.id) }
        }

    suspend fun markAsRead(conversationId: String, messageId: String,
                           authorize: (ConversationAccess, Message) -> Unit): Unit = withContext(Dispatchers.IO) {
        db.runTransaction { tx ->
            val ref = messagesCol.document(messageId)
            val message = tx.get(ref).get().data?.let { Message.fromMap(it, messageId) }
                ?: throw NoSuchElementException("Message not found")
            authorize(access(tx, conversationId), message)
            if (message.readAt == null) tx.update(ref, "readAt", Timestamp.now())
        }.get()
    }
}

data class ConversationAccess(val match: Match, val unavailable: Boolean, val blocked: Boolean)
