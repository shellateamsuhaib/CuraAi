package com.cura.medicalai.rag

import com.cura.medicalai.core.CuraLog
import com.cura.medicalai.network.RetrofitFactory
import com.cura.medicalai.rag.model.DrugInteractionOutcome
import com.cura.medicalai.rag.model.OpenFdaLabel
import com.cura.medicalai.rag.model.OpenFdaLabelResponse
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import retrofit2.HttpException
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * OpenFDA Drug Labels client.
 *
 *  Base: https://api.fda.gov/drug/label.json
 *  - Search by scientific name (openfda.generic_name) and brand name.
 *  - Interaction check runs in BOTH directions (A→B and B→A).
 *  - HTTP 404 == "no results" (not an error).
 *
 * SAFETY RULE: an empty result NEVER produces a green "safe" badge. The
 * mandated copy is shown instead:
 *  «لم يُعثر على معلومات كافية عن هذا التفاعل في النشرات المسترجعة.
 *    غياب النتيجة لا يعني أن الجمع بين الدواءين آمن.»
 */
class OpenFdaClient {

    private val api: OpenFdaApi = RetrofitFactory.create(FDA_BASE).create(OpenFdaApi::class.java)

    /** Looks up drug labels by generic or brand name (up to [limit] labels). */
    suspend fun findDrugLabels(name: String, limit: Int = 3): List<OpenFdaLabel> {
        val clean = name.trim()
        if (clean.isEmpty()) return emptyList()
        val search = "openfda.generic_name:\"$clean\" OR openfda.brand_name:\"$clean\""
        return try {
            api.searchLabel(search = search, limit = limit).results
        } catch (e: HttpException) {
            if (e.code() == 404) emptyList() else {
                CuraLog.w("openfda_http", "status=${e.code()}")
                emptyList()
            }
        } catch (e: Exception) {
            CuraLog.w("openfda_error", e.javaClass.simpleName)
            emptyList()
        }
    }

    /**
     * Bidirectional interaction check between two drugs.
     * Direction 1: labels of drug A that mention drug B.
     * Direction 2: labels of drug B that mention drug A.
     */
    suspend fun checkInteraction(drugA: String, drugB: String): DrugInteractionOutcome = coroutineScope {
        val a = drugA.trim()
        val b = drugB.trim()
        val forward = async { queryInteraction(a, b) }
        val backward = async { queryInteraction(b, a) }
        val f = forward.await()
        val bResult = backward.await()
        DrugInteractionOutcome(
            drugA = a,
            drugB = b,
            forwardMatches = f.first,
            backwardMatches = bResult.first,
            forwardFailed = f.second,
            backwardFailed = bResult.second,
        )
    }

    /** Multi-drug screen: checks every unique pair in both directions. */
    suspend fun checkInteractionMatrix(drugs: List<String>): List<DrugInteractionOutcome> {
        val clean = drugs.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (clean.size < 2) return emptyList()
        val outcomes = mutableListOf<DrugInteractionOutcome>()
        for (i in clean.indices) {
            for (j in i + 1 until clean.size) {
                outcomes += checkInteraction(clean[i], clean[j])
            }
        }
        return outcomes
    }

    private suspend fun queryInteraction(primary: String, mention: String): Pair<List<OpenFdaLabel>, Boolean> {
        val search = "openfda.generic_name:\"$primary\" AND drug_interactions:\"$mention\""
        return try {
            api.searchLabel(search = search, limit = 5).results to false
        } catch (e: HttpException) {
            // 404 from OpenFDA means "no matching label" — an empty result.
            if (e.code() == 404) emptyList<OpenFdaLabel>() to false
            else {
                CuraLog.w("openfda_interaction_http", "status=${e.code()}")
                emptyList<OpenFdaLabel>() to true
            }
        } catch (e: Exception) {
            CuraLog.w("openfda_interaction_error", e.javaClass.simpleName)
            emptyList<OpenFdaLabel>() to true
        }
    }

    interface OpenFdaApi {
        @GET("drug/label.json")
        suspend fun searchLabel(
            @Query("search") search: String,
            @Query("limit") limit: Int = 3,
        ): OpenFdaLabelResponse
    }

    companion object {
        const val FDA_BASE = "https://api.fda.gov/"

        /** Exact mandated copy for "no evidence found" — never a safe badge. */
        const val NO_EVIDENCE_MESSAGE =
            "لم يُعثر على معلومات كافية عن هذا التفاعل في النشرات المسترجعة. " +
                "غياب النتيجة لا يعني أن الجمع بين الدواءين آمن."

        const val NEVER_SAFE_NOTE =
            "تنبيه: النشرات الرسمية غير شاملة لكل التفاعلات. تحقّق دائمًا من الصيدلي/الطبيب قبل الجمع."

        fun labelSummary(label: OpenFdaLabel): String {
            val names = buildList {
                label.openfda?.generic_name?.firstOrNull()?.let { add("الاسم العلمي: $it") }
                label.openfda?.brand_name?.firstOrNull()?.let { add("الاسم التجاري: $it") }
                label.openfda?.manufacturer_name?.firstOrNull()?.let { add("الشركة: $it") }
                val date = label.updated_time ?: label.effective_time
                date?.let { add("تاريخ النشرة: $it") }
            }
            return names.joinToString(" • ").ifBlank { "نشرة دوائية (بدون بيانات openfda)" }
        }
    }
}
