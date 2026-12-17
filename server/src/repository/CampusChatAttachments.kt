package com.sebxcode.vibely.server.repository

import java.util.UUID

internal fun CampusQueries.attachment(chat: UUID, message: UUID): Pair<String, ByteArray>? = rows("""
    select m.message_type,a.payload from private.message_attachments a
    join public.messages m on m.id=a.message_id
    where m.conversation_id=? and m.id=?
""", chat, message) { getString(1) to getBytes(2) }.singleOrNull()

internal fun CampusQueries.saveAttachment(
    chat: UUID, key: String, kind: String, label: String, payload: ByteArray, audioDurationMillis: Int?
) = saveMessage(chat, label, key, kind, audioDurationMillis) { messageId ->
        write("insert into private.message_attachments(message_id,payload) values(?,?)", messageId, payload)
    }
