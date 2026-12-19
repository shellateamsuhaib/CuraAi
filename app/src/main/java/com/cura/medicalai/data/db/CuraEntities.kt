package com.cura.medicalai.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/** A conversation thread (one per chat session). */
@Entity(
    tableName = "chats",
    indices = [Index(value = ["updatedAt"])],
)
@Serializable
data class ChatEntity(
    @PrimaryKey val id: String,
    val title: String,
    val mode: String,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * A single message. Attachments are stored as metadata JSON only — the
 * actual image/video/PDF bytes live in the cache directory and are cleared by
 * "مسح سريع للبيانات".
 */
@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatEntity::class,
            parentColumns = ["id"],
            childColumns = ["chatId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["chatId"]), Index(value = ["createdAt"])],
)
@Serializable
data class MessageEntity(
    @PrimaryKey val id: String,
    val chatId: String,
    val role: String,
    val text: String,
    val mode: String,
    val provider: String? = null,
    /** Serialized `List<Citation>` (book/page/score) — no raw payload text. */
    val citationsJson: String? = null,
    /** Serialized attachment metadata (name/mime/kind) — never file bytes. */
    val attachmentsJson: String? = null,
    val createdAt: Long,
)

/** Spaced-repetition flashcard (Leitner boxes 1..5). */
@Entity(tableName = "flashcards")
@Serializable
data class FlashcardEntity(
    @PrimaryKey val id: String,
    val question: String,
    val answer: String,
    val reference: String = "",
    val box: Int = 1,
    val lastGrade: Int = 0,
    val dueAt: Long,
    val createdAt: Long,
)

/** Offline MCQ item (exam mode). */
@Entity(tableName = "mcq_cards")
@Serializable
data class McqEntity(
    @PrimaryKey val id: String,
    val question: String,
    val optionsJson: String,
    val correctIndex: Int,
    val selectedIndex: Int = -1,
    val explanation: String = "",
    val reference: String = "",
    val createdAt: Long,
) {
    val answered: Boolean get() = selectedIndex >= 0
}

/** Stored lab / imaging / prescription analysis (structured JSON + raw text). */
@Entity(tableName = "lab_results")
@Serializable
data class LabResultEntity(
    @PrimaryKey val id: String,
    val reportType: String,
    val title: String,
    val payloadJson: String,
    val rawText: String,
    val createdAt: Long,
)

/** Archived OpenFDA interaction checks. */
@Entity(tableName = "interaction_checks")
@Serializable
data class InteractionCheckEntity(
    @PrimaryKey val id: String,
    val drugsJson: String,
    val outcomeJson: String,
    val createdAt: Long,
)
