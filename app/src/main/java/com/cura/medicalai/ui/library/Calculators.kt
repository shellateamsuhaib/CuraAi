package com.cura.medicalai.ui.library

import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 8 offline clinical calculators — no network, no keys, fully deterministic:
 * BMI, eGFR (CKD-EPI 2021, race-free), Anion Gap (+ albumin correction),
 * Corrected Calcium, MAP, GCS and Wells score. Every result can be sent to
 * the chat via [Calculators.toChatLine].
 */
object Calculators {

    enum class CalculatorType(val arabicName: String) {
        BMI("BMI"),
        EGFR("eGFR"),
        ANION_GAP("الفجوة الأيونية"),
        CORRECTED_CA("الكالسيوم المصحح"),
        MAP("متوسط ضغط الدم"),
        GCS("غلاسكو"),
        WELLS("وِلز"),
    }

    data class CalculatorInput(
        val heightCm: Double = 0.0,
        val weightKg: Double = 0.0,
        val age: Double = 0.0,
        val female: Boolean = false,
        val creatinine: Double = 0.0,
        val sodium: Double = 0.0,
        val chloride: Double = 0.0,
        val bicarbonate: Double = 0.0,
        val albumin: Double = 3.5,
        val calcium: Double = 0.0,
        val systolic: Double = 0.0,
        val diastolic: Double = 0.0,
        val gcsEye: Int = 4,
        val gcsVerbal: Int = 5,
        val gcsMotor: Int = 6,
        val wellsDvt: Int = 0,
        val wellsPe: Int = 0,
        val wellsHr: Int = 0,
        val wellsHypotension: Int = 0,
        val wellsCancer: Int = 0,
        val wellsTreatment: Int = 0,
        val wellsAlt: Int = 0,
    )

    /** Rendered calculator output — [text] is the single display string. */
    data class Result(val text: String)

    // ------------------------------------------------------------------
    // BMI
    // ------------------------------------------------------------------
    fun bmi(input: CalculatorInput): Result {
        val heightM = input.heightCm / 100.0
        if (heightM <= 0.0 || input.weightKg <= 0.0) {
            return Result("أدخل الطول والوزن بشكل صحيح.")
        }
        val bmi = input.weightKg / heightM.pow(2)
        val category = when {
            bmi < 18.5 -> "نقص وزن"
            bmi < 25.0 -> "وزن طبيعي"
            bmi < 30.0 -> "زيادة وزن"
            bmi < 35.0 -> "سمنة درجة أولى"
            bmi < 40.0 -> "سمنة درجة ثانية"
            else -> "سمنة مرضية"
        }
        return Result(
            "BMI = ${fmt(bmi)} kg/m²\nالتصنيف: $category\nملاحظة: يُفضَّل تقييم محيط الخصر والسمنة البطنية سريريًا.",
        )
    }

    // ------------------------------------------------------------------
    // eGFR — CKD-EPI 2021 (race-free)
    // ------------------------------------------------------------------
    fun egfr(input: CalculatorInput): Result {
        val age = input.age
        val scr = input.creatinine
        if (age <= 0.0 || scr <= 0.0) {
            return Result("أدخل العمر وكرياتينين المصل.")
        }
        val kappa = if (input.female) 0.7 else 0.9
        val alpha = if (input.female) -0.241 else -0.302
        val ratio = scr / kappa
        val egfr = 142.0 *
            kotlin.math.min(ratio, 1.0).pow(alpha) *
            kotlin.math.max(ratio, 1.0).pow(-1.200) *
            0.9938.pow(age) *
            (if (input.female) 1.012 else 1.0)
        val stage = when {
            egfr >= 90 -> "المرحلة G1 (طبيعي أو مرتفع)"
            egfr >= 60 -> "المرحلة G2 (طبيعي أو مرتفع قليلًا)"
            egfr >= 45 -> "المرحلة G3a (انخفاض طفيف إلى متوسط)"
            egfr >= 30 -> "المرحلة G3b (انخفاض متوسط إلى شديد)"
            egfr >= 15 -> "المرحلة G4 (انخفاض شديد)"
            else -> "المرحلة G5 (قصور كلوي)"
        }
        return Result(
            "eGFR (CKD-EPI 2021) = ${egfr.roundToInt()} mL/min/1.73m²\n$stage\nصيغة CKD-EPI 2021 بلا مراعاة العرق.",
        )
    }

    // ------------------------------------------------------------------
    // Anion gap (with albumin correction)
    // ------------------------------------------------------------------
    fun anionGap(input: CalculatorInput): Result {
        if (input.sodium <= 0.0 || input.chloride <= 0.0 || input.bicarbonate <= 0.0) {
            return Result("أدخل Na وCl وHCO3.")
        }
        val gap = input.sodium - input.chloride - input.bicarbonate
        val corrected = gap + 4.0 * (4.0 - input.albumin.coerceAtMost(4.0))
        val normal = "المدى الطبيعي: 8–16 mEq/L (12±4)"
        return Result(
            "الفجوة الأيونية = ${fmt(gap)} mEq/L\n" +
                "بعد تصحيح الألبومين = ${fmt(corrected)} mEq/L\n" +
                "$normal\n" +
                "الفجوة الأيونية الأسمية المصححة: ≤ 25 تُشجع على زيادة الأنيونات غير المقاسة (MUDPILES/ゴールディ).",
        )
    }

    // ------------------------------------------------------------------
    // Corrected calcium (Payne formula)
    // ------------------------------------------------------------------
    fun correctedCalcium(input: CalculatorInput): Result {
        if (input.calcium <= 0.0) {
            return Result("أدخل الكالسيوم المقيس.")
        }
        val corrected = input.calcium + 0.8 * (4.0 - input.albumin)
        val flag = if (corrected > 10.5) "فرط كالسيوم" else if (corrected < 8.5) "نقص كالسيوم" else "طبيعي"
        return Result(
            "الكالسيوم المصحح = ${fmt(corrected)} mg/dL\nالتصنيف: $flag\nالصيغة: Ca + 0.8 × (4 − الألبومين).",
        )
    }

    // ------------------------------------------------------------------
    // Mean arterial pressure
    // ------------------------------------------------------------------
    fun map(input: CalculatorInput): Result {
        if (input.systolic <= 0.0 || input.diastolic <= 0.0) {
            return Result("أدخل الضغط الانقباضي والانبساطي.")
        }
        val mapValue = (input.systolic + 2.0 * input.diastolic) / 3.0
        val flag = when {
            mapValue < 65 -> "⚠ أقل من 65 — قد يوجَّه بالسوائل/الودكين حسب الحالة"
            else -> "ضمن الحدود المقبولة (≥ 65)"
        }
        return Result(
            "MAP = ${fmt(mapValue)} mmHg\n$flag\nالصيغة: (SBP + 2×DBP) ÷ 3.",
        )
    }

    // ------------------------------------------------------------------
    // Glasgow Coma Scale
    // ------------------------------------------------------------------
    fun gcs(input: CalculatorInput): Result {
        val eye = input.gcsEye.coerceIn(1, 4)
        val verbal = input.gcsVerbal.coerceIn(1, 5)
        val motor = input.gcsMotor.coerceIn(1, 6)
        val total = eye + verbal + motor
        val severity = when {
            total >= 13 -> "إصابة خفيفة"
            total >= 9 -> "إصابة متوسطة"
            total >= 3 -> "إصابة شديدة"
            else -> "غير صالح"
        }
        return Result(
            "GCS = $total (E$eye V$verbal M$motor)\nالشدة: $severity\nالتعبير القياسي: E${eye}V${verbal}M${motor}.",
        )
    }

    // ------------------------------------------------------------------
    // Wells score for PE
    // ------------------------------------------------------------------
    fun wells(input: CalculatorInput): Result {
        val score = (input.wellsDvt * 3) + input.wellsPe + input.wellsHr +
            input.wellsHypotension + input.wellsCancer + input.wellsTreatment + (input.wellsAlt * 3)
        val probability = when {
            score >= 6 -> "احتمال مرتفع (> 60%)"
            score >= 2 -> "احتمال متوسط (20–60%)"
            else -> "احتمال منخفض (< 20%)"
        }
        return Result(
            "درجة وِلز لنَذَر الخُطَر = $score\nالاحتمال: $probability\n" +
                "التقييم السريري يبقى مسؤولية الطبيب — استخدم النتيجة مع D-dimer حسب البروتوكول.",
        )
    }

    // ------------------------------------------------------------------
    // Chat hand-off
    // ------------------------------------------------------------------
    fun toChatLine(type: CalculatorType, input: CalculatorInput, result: Result): String = buildString {
        appendLine("نتيجة حاسبة ${type.arabicName} (Offline):")
        appendLine(result.text)
        appendLine()
        appendLine("القيم المدخلة:")
        when (type) {
            CalculatorType.BMI -> {
                appendLine("الطول: ${input.heightCm} سم — الوزن: ${input.weightKg} كجم")
            }

            CalculatorType.EGFR -> {
                appendLine("العمر: ${input.age} — الكرياتينين: ${input.creatinine} mg/dL — " +
                    (if (input.female) "أنثى" else "ذكر"))
            }

            CalculatorType.ANION_GAP -> {
                appendLine("Na: ${input.sodium} — Cl: ${input.chloride} — HCO3: ${input.bicarbonate} — " +
                    "الألبومين: ${input.albumin}")
            }

            CalculatorType.CORRECTED_CA -> {
                appendLine("Ca: ${input.calcium} mg/dL — الألبومين: ${input.albumin}")
            }

            CalculatorType.MAP -> {
                appendLine("SBP: ${input.systolic} — DBP: ${input.diastolic}")
            }

            CalculatorType.GCS -> {
                appendLine("E: ${input.gcsEye} — V: ${input.gcsVerbal} — M: ${input.gcsMotor}")
            }

            CalculatorType.WELLS -> {
                appendLine(
                    "DVT: ${input.wellsDvt} — PE سابق: ${input.wellsPe} — نبض>100: ${input.wellsHr} — " +
                        "هبوط: ${input.wellsHypotension} — سرطان: ${input.wellsCancer} — " +
                        "علاج: ${input.wellsTreatment} — بديل أقل 50%: ${input.wellsAlt}",
                )
            }
        }
        appendLine()
        appendLine("هل احسبت القيمة بنفسك؟ أكمل التحليل مع Cura في الشات.")
    }

    private fun fmt(value: Double): String =
        if (value == value.toLong().toDouble()) value.toLong().toString()
        else String.format(java.util.Locale.US, "%.2f", value)
}
