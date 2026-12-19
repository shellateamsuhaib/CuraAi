package com.cura.medicalai.data.repo

import com.cura.medicalai.data.db.FlashcardDao
import com.cura.medicalai.data.db.FlashcardEntity
import com.cura.medicalai.data.db.InteractionCheckEntity
import com.cura.medicalai.data.db.LabDao
import com.cura.medicalai.data.db.LabResultEntity
import com.cura.medicalai.data.db.McqDao
import com.cura.medicalai.data.db.McqEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/** Flashcards + offline MCQ + lab history (Library screen). */
class LibraryRepository(
    private val flashcardDao: FlashcardDao,
    private val mcqDao: McqDao,
    private val labDao: LabDao,
) {

    // ---------------- Flashcards ----------------
    fun observeFlashcards(): Flow<List<FlashcardEntity>> = flashcardDao.observeAll()

    suspend fun importFlashcards(cards: List<FlashcardEntity>) {
        if (cards.isNotEmpty()) flashcardDao.upsertAll(cards)
    }

    suspend fun addFlashcard(question: String, answer: String, reference: String): FlashcardEntity {
        val card = FlashcardEntity(
            id = UUID.randomUUID().toString(),
            question = question.trim(),
            answer = answer.trim(),
            reference = reference.trim(),
            box = 1,
            dueAt = System.currentTimeMillis(),
            createdAt = System.currentTimeMillis(),
        )
        flashcardDao.upsert(card)
        return card
    }

    /** Leitner scheduling: correct → box+1 (max 5), again → box 1. */
    suspend fun gradeCard(card: FlashcardEntity, correct: Boolean) {
        val nextBox = if (correct) (card.box + 1).coerceAtMost(5) else 1
        val intervalMinutes = when (nextBox) {
            1 -> 10L
            2 -> 60L
            3 -> 6 * 60L
            4 -> 24 * 60L
            else -> 3 * 24 * 60L
        }
        flashcardDao.schedule(card.id, nextBox, System.currentTimeMillis() + intervalMinutes * 60_000L)
    }

    suspend fun deleteFlashcard(id: String) = flashcardDao.delete(id)

    suspend fun allFlashcards(): List<FlashcardEntity> = flashcardDao.getAll()

    // ---------------- MCQ ----------------
    fun observeMcqs(): Flow<List<McqEntity>> = mcqDao.observeAll()

    suspend fun importMcqs(items: List<McqEntity>) {
        if (items.isNotEmpty()) mcqDao.upsertAll(items)
    }

    suspend fun allMcqs(): List<McqEntity> = mcqDao.getAll()

    suspend fun deleteMcq(id: String) = mcqDao.delete(id)

    // ---------------- Lab / Rx history ----------------
    fun observeLabResults(): Flow<List<LabResultEntity>> = labDao.observeResults()

    suspend fun saveLabResult(result: LabResultEntity) = labDao.upsertResult(result)

    suspend fun allLabResults(): List<LabResultEntity> = labDao.getResults()

    fun observeInteractions(): Flow<List<InteractionCheckEntity>> = labDao.observeInteractions()

    suspend fun saveInteraction(check: InteractionCheckEntity) = labDao.upsertInteraction(check)

    suspend fun allInteractions(): List<InteractionCheckEntity> = labDao.getInteractions()

    /** Wipes every locally stored medical record (quick clear). */
    suspend fun clearMedicalData() {
        flashcardDao.clear()
        mcqDao.clear()
        labDao.clearResults()
        labDao.clearInteractions()
    }
}
