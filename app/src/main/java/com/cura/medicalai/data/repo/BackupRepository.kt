package com.cura.medicalai.data.repo

import com.cura.medicalai.data.db.ChatDao
import com.cura.medicalai.data.db.ChatEntity
import com.cura.medicalai.data.db.FlashcardDao
import com.cura.medicalai.data.db.FlashcardEntity
import com.cura.medicalai.data.db.InteractionCheckEntity
import com.cura.medicalai.data.db.LabDao
import com.cura.medicalai.data.db.LabResultEntity
import com.cura.medicalai.data.db.McqDao
import com.cura.medicalai.data.db.McqEntity
import com.cura.medicalai.data.db.MessageEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * JSON backup / restore for conversations, flashcards, MCQ and lab results.
 * The file never contains API keys — only the encrypted vault holds those.
 */
private const val CURA_BACKUP_SCHEMA = 1

@Serializable
data class CuraBackup(
    val schema: Int = CURA_BACKUP_SCHEMA,
    val app: String = "Cura",
    val exportedAt: Long,
    val chats: List<ChatEntity> = emptyList(),
    val messages: List<MessageEntity> = emptyList(),
    val flashcards: List<FlashcardEntity> = emptyList(),
    val mcqs: List<McqEntity> = emptyList(),
    val labResults: List<LabResultEntity> = emptyList(),
    val interactions: List<InteractionCheckEntity> = emptyList(),
)

class BackupRepository(
    private val context: android.content.Context,
    private val chatDao: ChatDao,
    private val flashcardDao: FlashcardDao,
    private val mcqDao: McqDao,
    private val labDao: LabDao,
) {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        prettyPrint = true
    }

    suspend fun exportAll(): CuraBackup = CuraBackup(
        exportedAt = System.currentTimeMillis(),
        chats = chatDao.getAllChats(),
        messages = chatDao.getAllMessages(),
        flashcards = flashcardDao.getAll(),
        mcqs = mcqDao.getAll(),
        labResults = labDao.getResults(),
        interactions = labDao.getInteractions(),
    )

    fun encode(backup: CuraBackup): String =
        json.encodeToString(CuraBackup.serializer(), backup)

    /**
     * Restores a backup, replacing local medical data (explicit user action).
     * Returns the number of restored records.
     */
    suspend fun importFrom(rawJson: String): Int {
        val backup = json.decodeFromString(CuraBackup.serializer(), rawJson)
        // Replace local data so the restore is deterministic.
        chatDao.clearAllChats()
        flashcardDao.clear()
        mcqDao.clear()
        labDao.clearResults()
        labDao.clearInteractions()

        backup.chats.forEach { chatDao.upsertChat(it) }
        backup.messages.forEach { chatDao.upsertMessage(it) }
        if (backup.flashcards.isNotEmpty()) flashcardDao.upsertAll(backup.flashcards)
        if (backup.mcqs.isNotEmpty()) mcqDao.upsertAll(backup.mcqs)
        backup.labResults.forEach { labDao.upsertResult(it) }
        backup.interactions.forEach { labDao.upsertInteraction(it) }

        return backup.messages.size + backup.flashcards.size + backup.mcqs.size +
            backup.labResults.size + backup.interactions.size
    }

    /** Writes the encoded backup to a user-picked SAF destination. */
    fun writeTo(uri: android.net.Uri, json: String) {
        val stream = context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("cannot_open_output")
        stream.use { out -> out.write(json.toByteArray(Charsets.UTF_8)) }
    }

    /** Reads a backup JSON from a user-picked SAF source. */
    fun readFrom(uri: android.net.Uri): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("cannot_open_input")
        return stream.use { it.readBytes().toString(Charsets.UTF_8) }
    }

    companion object {
        const val BACKUP_SCHEMA = CURA_BACKUP_SCHEMA
        const val MIME = "application/json"
    }
}
