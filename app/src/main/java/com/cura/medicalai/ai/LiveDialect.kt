package com.cura.medicalai.ai

/**
 * اللهجة / أسلوب الإجابة الطبية — تُطبَّق عبر SystemPromptFactory.
 * الإنجليزية الطبية مسموحة دائمًا للمصطلحات أصلًا.
 */
enum class LiveDialect(val code: String, val arabicName: String) {
    FUSHA("fusha", "فصحى"),
    EGYPTIAN("egyptian", "مصرية"),
    GULF("gulf", "خليجية"),
    LEVANTINE("levantine", "شامية"),
    ENGLISH("english_medical", "إنجليزية طبية"),
    ;

    companion object {
        fun fromCode(code: String): LiveDialect =
            entries.firstOrNull { it.code == code } ?: FUSHA
    }
}
