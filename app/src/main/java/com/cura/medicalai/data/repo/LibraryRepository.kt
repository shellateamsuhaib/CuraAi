package com.cura.medicalai.data.repo

import com.cura.medicalai.data.db.FlashcardDao
import com.cura.medicalai.data.db.FlashcardEntity
import com.cura.medicalai.data.db.InteractionCheckEntity
import com.cura.medicalai.data.db.LabDao
import com.cura.medicalai.data.db.LabResultEntity
import com.cura.medicalai.data.db.McqDao
import com.cura.medicalai.data.db.McqEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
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
        flashcardDao.recordGrade(card.id, if (correct) 1 else 0)
    }

    /** Persists the chosen MCQ option (-1 clears). */
    suspend fun answerMcq(id: String, selectedIndex: Int) {
        mcqDao.recordAnswer(id, selectedIndex)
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

    // ------------------------------------------------------------------
    // Offline generation (LLM → JSON → Room)
    // ------------------------------------------------------------------
    /**
     * Asks the router for flashcards JSON derived from [sourceText] and stores
     * them. Returns how many cards were saved (0 on any failure).
     */
    suspend fun generateFlashcards(
        router: com.cura.medicalai.ai.CuraAiRouter,
        systemPrompt: String,
        sourceText: String,
    ): Int {
        val payload = try {
            router.complete(
                com.cura.medicalai.ai.ChatRequest(
                    systemPrompt = systemPrompt,
                    turns = listOf(
                        com.cura.medicalai.ai.ChatTurn(
                            com.cura.medicalai.ai.ChatTurn.ROLE_USER,
                            "ولّد من النص التالي 3 إلى 6 بطاقات مذاكرة (سؤال في المقدمة وإجابة مختصرة " +
                                "مع المرجع إن وُجد) وأعد JSON فقط بالشكل:\n" +
                                "{\"cards\":[{\"q\":\"...\",\"a\":\"...\",\"ref\":\"\"}]}\n\n" +
                                sourceText,
                        ),
                    ),
                    maxOutputTokens = 1600,
                ),
            )
        } catch (e: Exception) {
            return 0
        }
        val cards = parseJsonArrayField(payload, "cards", listOf("q", "a", "ref"))
        if (cards.isEmpty()) return 0
        importFlashcards(
            cards.map { raw ->
                FlashcardEntity(
                    id = java.util.UUID.randomUUID().toString(),
                    question = (raw["q"] as? String ?: "").ifBlank { raw["question"] as? String ?: "" },
                    answer = (raw["a"] as? String ?: "").ifBlank { raw["answer"] as? String ?: "" },
                    reference = (raw["ref"] as? String ?: "").ifBlank { raw["reference"] as? String ?: "" },
                    box = 1,
                    dueAt = System.currentTimeMillis(),
                    createdAt = System.currentTimeMillis(),
                )
            }.filter { it.question.isNotBlank() && it.answer.isNotBlank() },
        )
        return cards.size
    }

    /** Generates offline MCQ items from a topic (exam mode). */
    suspend fun generateMcqs(
        router: com.cura.medicalai.ai.CuraAiRouter,
        systemPrompt: String,
        topic: String,
        count: Int = 5,
    ): Int {
        val payload = try {
            router.complete(
                com.cura.medicalai.ai.ChatRequest(
                    systemPrompt = systemPrompt,
                    turns = listOf(
                        com.cura.medicalai.ai.ChatTurn(
                            com.cura.medicalai.ai.ChatTurn.ROLE_USER,
                            "ولّد $count أسئلة MCQ (4 اختيارات، إجابة واحدة صحيحة) عن الموضوع: $topic\n" +
                                "أعد JSON فقط بالشكل:\n" +
                                "{\"items\":[{\"q\":\"...\",\"opts\":[\"a\",\"b\",\"c\",\"d\"]," +
                                "\"correct\":0,\"exp\":\"...\",\"ref\":\"\"}]}",
                        ),
                    ),
                    maxOutputTokens = 2400,
                ),
            )
        } catch (e: Exception) {
            return 0
        }
        val items = parseJsonArrayField(payload, "items", listOf("q", "opts", "correct", "exp", "ref"))
        if (items.isEmpty()) return 0
        val now = System.currentTimeMillis()
        mcqDao.upsertAll(
            items.mapNotNull { raw ->
                val options = when (val o = raw["opts"]) {
                    is List<*> -> o.mapNotNull { it?.toString() }
                    else -> emptyList()
                }
                val correct = raw["correct"]?.toString()?.toIntOrNull() ?: -1
                val question = raw["q"] as? String ?: ""
                if (question.isBlank() || options.size < 2 || correct !in options.indices) null
                else McqEntity(
                    id = java.util.UUID.randomUUID().toString(),
                    question = question,
                    optionsJson = kotlinx.serialization.json.Json.encodeToString(options),
                    correctIndex = correct,
                    explanation = raw["exp"] as? String ?: "",
                    reference = raw["ref"] as? String ?: "",
                    createdAt = now,
                )
            },
        )
        return items.size
    }

    /**
     * Lenient JSON extraction: finds the first `{ "field": [ ... ] }` array in
     * an LLM answer even when the model added prose around it.
     */
    private fun parseJsonArrayField(
        raw: String,
        field: String,
        keys: List<String>,
    ): List<Map<String, Any?>> {
        return try {
            val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; isLenient = true }
            val root = json.parseToJsonElement(extractJsonObject(raw)).jsonObject
            val array = root[field]?.jsonArray ?: return emptyList()
            array.mapNotNull { element ->
                val obj = element as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                val map = mutableMapOf<String, Any?>()
                keys.forEach { key ->
                    when (val value = obj[key]) {
                        is kotlinx.serialization.json.JsonPrimitive -> map[key] = value.content
                        is kotlinx.serialization.json.JsonArray ->
                            map[key] = value.map { it.toString().trim('"') }
                        else -> map[key] = null
                    }
                }
                map
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun extractJsonObject(raw: String): String {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        return if (start >= 0 && end > start) raw.substring(start, end + 1) else raw
    }

    /** Wipes every locally stored medical record (quick clear). */
    suspend fun clearMedicalData() {
        flashcardDao.clear()
        mcqDao.clear()
        labDao.clearResults()
        labDao.clearInteractions()
    }
}
