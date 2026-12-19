package com.cura.medicalai.ai

import com.cura.medicalai.core.CuraPreferences

/** The five chat modes (top bar of the chat screen) + the live-call mode. */
enum class CuraMode(val assetKey: String, val arabicLabel: String) {
    GENERAL("general_medical", "عام"),
    STRICT_RAG("strict_rag_only", "مراجع فقط"),
    LAB_IMAGING_RX("lab_imaging_rx_analyzer", "تحاليل وأشعة"),
    CLINICAL_CASE("clinical_case_ddx", "حالة إكلينيكية"),
    EXAM("exam_ospe_mcq", "امتحانات OSPE/MCQ"),
    LIVE_CALL("live_voice_call", "مكالمة حية");

    companion object {
        /** Modes shown in the chat top bar (live call has its own screen). */
        val chatModes: List<CuraMode>
            get() = listOf(GENERAL, STRICT_RAG, LAB_IMAGING_RX, CLINICAL_CASE, EXAM)
    }
}

/** Human labels for the settings dropdowns. */
object CuraLabels {
    fun dialect(code: String): String = when (code) {
        CuraPreferences.DIALECT_EGYPTIAN -> "مصري"
        CuraPreferences.DIALECT_GULF -> "خليجي"
        CuraPreferences.DIALECT_LEVANTINE -> "شامي"
        CuraPreferences.DIALECT_ENGLISH -> "إنجليزي طبي"
        else -> "فصحى"
    }

    fun detail(code: String): String = when (code) {
        CuraPreferences.LEVEL_SIMPLE -> "مبسط"
        CuraPreferences.LEVEL_CLINICAL -> "إكلينيكي"
        else -> "طالب طب"
    }

    fun dialectDirective(code: String): String = when (code) {
        CuraPreferences.DIALECT_EGYPTIAN -> "خاطب المستخدم باللهجة المصرية البسيطة مع الحفاظ على دقة المصطلحات الطبية."
        CuraPreferences.DIALECT_GULF -> "خاطب المستخدم باللهجة الخليجية البسيطة مع الحفاظ على دقة المصطلحات الطبية."
        CuraPreferences.DIALECT_LEVANTINE -> "خاطب المستخدم باللهجة الشامية البسيطة مع الحفاظ على دقة المصطلحات الطبية."
        CuraPreferences.DIALECT_ENGLISH -> "Answer in clear clinical English while keeping Arabic medical terms explained when helpful."
        else -> "استخدم العربية الفصحى الواضحة."
    }

    fun detailDirective(code: String): String = when (code) {
        CuraPreferences.LEVEL_SIMPLE -> "مستوى التفصيل: مبسط — لغة يومية بسيطة، بدون مصطلحات معقدة غير مشروحة."
        CuraPreferences.LEVEL_CLINICAL -> "مستوى التفصيل: إكلينيكي — مختصر ودقيق بطبيعة المناقشة بين الأطباء."
        else -> "مستوى التفصيل: طالب طب — تعليمي: عرّف المفاهيم، اشرح السبب، واربطها بالمرجع."
    }
}
