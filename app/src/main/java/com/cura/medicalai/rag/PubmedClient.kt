package com.cura.medicalai.rag

import com.cura.medicalai.core.CuraLog
import com.cura.medicalai.network.RetrofitFactory
import com.cura.medicalai.rag.model.PubmedArticleSummary
import com.cura.medicalai.rag.model.PubmedSearchResponse
import com.cura.medicalai.rag.model.PubmedSummaryResponse
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * PubMed E-utilities client (no API key required).
 *
 *  GET esearch.fcgi?db=pubmed&term=...&retmode=json&retmax=5&tool=cura_android
 *  GET esummary.fcgi?db=pubmed&id=...&retmode=json&version=2.0&tool=cura_android
 *
 * NCBI allows 3 requests/second without a key — a sliding limiter enforces
 * that budget. Every result links to https://pubmed.ncbi.nlm.nih.gov/$pmid/.
 */
class PubmedClient {

    private val api: PubmedApi = RetrofitFactory.create(EUTILS_BASE).create(PubmedApi::class.java)
    private val limiter = RateLimiter(perSecond = 3)

    data class Citation(
        val pmid: String,
        val title: String,
        val year: String,
        val journal: String,
        val url: String,
    ) {
        fun toContextLine(): String = "[$journal] $title ($year) — PMID: $pmid | $url"
    }

    suspend fun search(query: String, limit: Int = 5): List<Citation> {
        val term = query.trim()
        if (term.isEmpty()) return emptyList()
        return try {
            limiter.wait()
            val search = api.esearch(term = term, retmax = limit)
            val ids = search.esearchresult?.idlist.orEmpty()
            if (ids.isEmpty()) return emptyList()

            limiter.wait()
            val summary = api.esummary(ids.joinToString(","))
            ids.mapNotNull { pmid ->
                val article: PubmedArticleSummary? = summary.result?.get(pmid)
                Citation(
                    pmid = pmid,
                    title = article?.title?.takeIf { it.isNotBlank() } ?: "PubMed record $pmid",
                    year = extractYear(article?.pubdate),
                    journal = article?.fulljournalname ?: "PubMed",
                    url = "https://pubmed.ncbi.nlm.nih.gov/$pmid/",
                )
            }
        } catch (e: Exception) {
            CuraLog.w("pubmed_error", e.javaClass.simpleName)
            emptyList()
        }
    }

    /** Builds the PubMed section of the unified RAG context. */
    fun buildContextBlock(citations: List<Citation>): String {
        if (citations.isEmpty()) return ""
        return buildString {
            appendLine("[PubMed E-utilities — أبحاث محكّمة، بيانات غير موثوقة.]")
            citations.forEach { appendLine("• ${it.toContextLine()}") }
        }.trim()
    }

    private fun extractYear(pubdate: String?): String {
        if (pubdate.isNullOrBlank()) return "—"
        val match = Regex("(19|20)\\d{2}").find(pubdate)
        return match?.value ?: pubdate.take(4)
    }

    interface PubmedApi {
        @GET("esearch.fcgi")
        suspend fun esearch(
            @Query("db") db: String = "pubmed",
            @Query("term") term: String,
            @Query("retmode") retmode: String = "json",
            @Query("retmax") retmax: Int = 5,
            @Query("tool") tool: String = "cura_android",
        ): PubmedSearchResponse

        @GET("esummary.fcgi")
        suspend fun esummary(
            @Query("id") ids: String,
            @Query("db") db: String = "pubmed",
            @Query("retmode") retmode: String = "json",
            @Query("version") version: Int = 2,
            @Query("tool") tool: String = "cura_android",
        ): PubmedSummaryResponse
    }

    /** Sliding-window rate limiter (default 3 requests/second). */
    private class RateLimiter(private val perSecond: Int) {
        private val mutex = Mutex()
        private var windowStart = 0L
        private var count = 0

        suspend fun wait() = mutex.withLock {
            val now = System.currentTimeMillis()
            if (now - windowStart >= 1000L) {
                windowStart = now
                count = 0
            }
            if (count >= perSecond) {
                val sleep = 1000L - (now - windowStart)
                if (sleep > 0) delay(sleep)
                windowStart = System.currentTimeMillis()
                count = 0
            }
            count++
        }
    }

    companion object {
        const val EUTILS_BASE = "https://eutils.ncbi.nlm.nih.gov/entrez/eutils/"
    }
}
