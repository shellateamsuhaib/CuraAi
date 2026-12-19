package com.cura.medicalai.ai

import android.content.Context
import com.cura.medicalai.core.CuraLog
import com.cura.medicalai.core.CuraPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Loads `assets/cura_system_prompts.json` (Phase 1 contract texts, verbatim)
 * and builds the final system prompt for a [CuraMode].
 *
 * Architecture note: retrieved RAG passages, PubMed results and OpenFDA
 * results are NEVER placed in the system prompt — they travel inside the
 * user message as a separate "Unified RAG Context" block.
 */
@Serializable
data class CuraSystemPrompts(
    val base_persona: String,
    val modes: Map<String, String> = emptyMap(),
)

class SystemPromptFactory(context: Context) {

    private val prompts: CuraSystemPrompts = load(context)

    fun persona(): String = prompts.base_persona

    fun modePrompt(mode: CuraMode): String =
        prompts.modes[mode.assetKey].orEmpty()

    /**
     * buildCuraSystemPrompt(): base persona + mode instructions +
     * dialect + detail level + optional local profile block.
     */
    fun buildCuraSystemPrompt(
        mode: CuraMode,
        dialect: String = CuraPreferences.DIALECT_FUSHA,
        detailLevel: String = CuraPreferences.LEVEL_STUDENT,
        profileEnabled: Boolean = false,
        profileStage: String = "",
        profileNotes: String = "",
    ): String = buildString {
        append(persona().trim())
        append("\n\n")
        append(modePrompt(mode).trim())
        append("\n\n")
        append(CuraLabels.dialectDirective(dialect))
        append("\n")
        append(CuraLabels.detailDirective(detailLevel))
        if (profileEnabled && (profileStage.isNotBlank() || profileNotes.isNotBlank())) {
            append("\n\n")
            append("[ملف المستخدم المحلي — بيانات اختيارية زوّدها المستخدم بنفسه]\n")
            if (profileStage.isNotBlank()) append("- المرحلة/الصف: $profileStage\n")
            if (profileNotes.isNotBlank()) append("- ملاحظات (حساسية دوائية أو غيرها): $profileNotes")
        }
    }

    private fun load(context: Context): CuraSystemPrompts = try {
        val text = context.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val parsed = Json { ignoreUnknownKeys = true; explicitNulls = false }
            .decodeFromString(CuraSystemPrompts.serializer(), text)
        if (parsed.base_persona.isBlank()) throw IllegalStateException("empty persona")
        parsed
    } catch (e: Exception) {
        // Never crash the app over a missing asset; a minimal safe fallback is
        // used and the event (not the content) is logged.
        CuraLog.e("system_prompts_asset_missing", e)
        CuraSystemPrompts(
            base_persona = FALLBACK_PERSONA,
            modes = CuraMode.entries.associate { it.assetKey to FALLBACK_MODE },
        )
    }

    companion object {
        const val ASSET_NAME = "cura_system_prompts.json"

        private const val FALLBACK_PERSONA =
            "أنت Cura، مساعد طبي ذكي. قدّم معلومات تعليمية ومرجعية فقط ولا تدّعِ أنك طبيب."

        private const val FALLBACK_MODE = "أجب بدقة ووضوح مع الاعتراف بحدود معرفتك."
    }
}
