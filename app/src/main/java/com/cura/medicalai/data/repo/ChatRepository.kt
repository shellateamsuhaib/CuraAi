package com.cura.medicalai.data.repo

import com.cura.medicalai.data.db.ChatDao
import com.cura.medicalai.data.db.ChatEntity
import com.cura.medicalai.data.db.MessageEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/** Persisted citation chip (matches the retrieved Qdrant payload). */
@kotlinx.serialization.Serializable
data class Citation(
    val bookTitle: String,
    val pageNumber: Int,
    val specialty: String = "",
    val sourceFile: String = "",
    val score: Double = 0.0,
    val verified: Boolean = true,
)

/** Attachment metadata kept with a message (bytes are never persisted). */
@kotlinx.serialization.Serializable
data class AttachmentMeta(
    val kind: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long = 0L,
)

/**
 * Conversation persistence. Attachments are stored as metadata only and the
 * message text carries the model answer plus programmatically verified
 * citation chips.
 */
class ChatRepository(private val dao: ChatDao) {

    fun observeChats(): Flow<List<ChatEntity>> = dao.observeChats()

    fun observeMessages(chatId: String): Flow<List<MessageEntity>> = dao.observeMessages(chatId)

    suspend fun getMessages(chatId: String): List<MessageEntity> = dao.getMessages(chatId)

    suspend fun getChat(chatId: String): ChatEntity? = dao.getChat(chatId)

    suspend fun createChat(mode: String): ChatEntity {
        val now = System.currentTimeMillis()
        val chat = ChatEntity(
            id = UUID.randomUUID().toString(),
            title = "محادثة طبية",
            mode = mode,
            createdAt = now,
            updatedAt = now,
        )
        dao.upsertChat(chat)
        return chat
    }

    suspend fun touchChat(chatId: String, mode: String? = null) {
        val chat = dao.getChat(chatId) ?: return
        dao.upsertChat(
            chat.copy(
                updatedAt = System.currentTimeMillis(),
                mode = mode ?: chat.mode,
            ),
        )
    }

    /** Titles the thread from the first user message (kept short & PHI-light). */
    suspend fun titleFromFirstMessage(chatId: String, text: String) {
        val chat = dao.getChat(chatId) ?: return
        if (chat.title != DEFAULT_TITLE) return
        val title = text.trim().take(42).replace('\n', ' ')
        if (title.isNotBlank()) {
            dao.upsertChat(chat.copy(title = title, updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun saveMessage(
        chatId: String,
        role: String,
        text: String,
        mode: String,
        provider: String? = null,
        citations: List<Citation> = emptyList(),
        attachments: List<AttachmentMeta> = emptyList(),
    ): MessageEntity {
        val message = MessageEntity(
            id = UUID.randomUUID().toString(),
            chatId = chatId,
            role = role,
            text = text,
            mode = mode,
            provider = provider,
            citationsJson = citations.takeIf { it.isNotEmpty() }?.let(CitationJson::encode),
            attachmentsJson = attachments.takeIf { it.isNotEmpty() }?.let(AttachmentJson::encode),
            createdAt = System.currentTimeMillis(),
        )
        dao.upsertMessage(message)
        touchChat(chatId, mode)
        return message
    }

    suspend fun deleteChat(chatId: String) = dao.deleteChat(chatId)

    suspend fun clearAll() {
        dao.clearAllMessages()
        dao.clearAllChats()
    }

    suspend fun exportMessages(): List<MessageEntity> = dao.getAllMessages()

    companion object {
        const val DEFAULT_TITLE = "محادثة طبية"
    }
}

/** Tiny JSON helpers for the two metadata columns (no external deps). */
object CitationJson {
    private val json = kotlinx.serialization.json.Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    fun encode(items: List<Citation>): String =
        json.encodeToString(kotlinx.serialization.builtins.ListSerializer(Citation.serializer()), items)

    fun decode(raw: String?): List<Citation> = if (raw.isNullOrBlank()) emptyList() else try {
        json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(Citation.serializer()), raw)
    } catch (e: Exception) {
        emptyList()
    }
}

object AttachmentJson {
    private val json = kotlinx.serialization.json.Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    fun encode(items: List<AttachmentMeta>): String =
        json.encodeToString(kotlinx.serialization.builtins.ListSerializer(AttachmentMeta.serializer()), items)

    fun decode(raw: String?): List<AttachmentMeta> = if (raw.isNullOrBlank()) emptyList() else try {
        json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(AttachmentMeta.serializer()), raw)
    } catch (e: Exception) {
        emptyList()
    }
}
