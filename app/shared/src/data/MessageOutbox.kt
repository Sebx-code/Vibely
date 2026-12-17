package com.sebxcode.vibely.data

import androidx.compose.runtime.mutableStateMapOf
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import com.sebxcode.vibely.api.SendMessageRequest

internal const val OUTBOX_KEY = "vibely.messages.v1"

@Serializable
private class SavedMessages(val owner: String, val pending: Map<String,SendMessageRequest>)

/** One unconfirmed message per conversation, including its original idempotency key. */
internal class MessageOutbox(private val vault: DeviceVault?) {
    private var owner: String? = null
    private val pending = mutableStateMapOf<String,SendMessageRequest>()
    val items: Map<String,SendMessageRequest> get() = pending

    fun bind(uid: String) {
        if (owner == uid) return
        detach()
        val saved = vault?.read(OUTBOX_KEY)?.let { Json.decodeFromString<SavedMessages>(it) }
        if (saved != null) {
            if (saved.owner == uid) pending.putAll(saved.pending)
            else vault.write(OUTBOX_KEY,null)
        }
        owner = uid
    }

    private fun persist() {
        val uid = owner ?: return
        val snapshot = if (pending.isEmpty()) null else Json.encodeToString(SavedMessages(uid,pending.toMap()))
        vault?.write(OUTBOX_KEY,snapshot)
    }

    fun enqueue(uid: String, chat: String, message: SendMessageRequest) {
        bind(uid)
        require(!message.clientMessageId.isNullOrBlank() && chat !in pending)
        pending[chat] = message
        try { persist() } catch (e: Exception) {
            pending.remove(chat)
            throw e
        }
    }

    fun remove(chat: String) {
        val old = pending.remove(chat) ?: return
        try { persist() } catch (e: Exception) {
            pending[chat] = old
            throw e
        }
    }

    fun detach() {
        owner = null
        pending.clear()
    }

    fun discard() {
        detach()
        vault?.write(OUTBOX_KEY,null)
    }
}
