package com.cura.medicalai.rag.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// ============================================================================
// Phase 1 Contract v1.0.0 — Qdrant payload (7 fixed fields, verbatim)
// ============================================================================
@Serializable
data class CuraMedicalPayload(
    @SerialName("book_title") val bookTitle: String,
    val specialty: String,
    @SerialName("page_number") val pageNumber: Int,
    @SerialName("chunk_index") val chunkIndex: Int,
    val text: String,
    val language: String,
    @SerialName("source_file") val sourceFile: String,
)

/** One retrieved reference together with its similarity score. */
data class RetrievedPassage(
    val payload: CuraMedicalPayload,
    val score: Double,
)

// ============================================================================
// Gemini embedContent (gemini-embedding-2, 768 dims, L2-normalized)
// ============================================================================
@Serializable
data class EmbedContentRequest(
    val model: String,
    val content: EmbedContentBody,
    @SerialName("outputDimensionality") val outputDimensionality: Int = 768,
)

@Serializable
data class EmbedContentBody(val parts: List<TextPartBody>)

@Serializable
data class TextPartBody(val text: String)

@Serializable
data class EmbedContentResponse(val embedding: EmbeddingBody? = null)

@Serializable
data class EmbeddingBody(val values: List<Float> = emptyList())

// ============================================================================
// Qdrant Cloud — points/query (preferred) + points/search (fallback)
// ============================================================================
@Serializable
data class QdrantQueryRequest(
    val query: List<Float>,
    val limit: Int = 5,
    @SerialName("with_payload") val withPayload: Boolean = true,
    @SerialName("with_vector") val withVector: Boolean = false,
    val params: QdrantSearchParams = QdrantSearchParams(),
    val filter: QdrantFilter? = null,
)

/** Legacy `/points/search` body uses `vector` instead of `query`. */
@Serializable
data class QdrantSearchRequest(
    val vector: List<Float>,
    val limit: Int = 5,
    @SerialName("with_payload") val withPayload: Boolean = true,
    @SerialName("with_vector") val withVector: Boolean = false,
    val params: QdrantSearchParams = QdrantSearchParams(),
    val filter: QdrantFilter? = null,
)

@Serializable
data class QdrantSearchParams(
    @SerialName("hnsw_ef") val hnswEf: Int = 128,
    val quantization: QdrantQuantization = QdrantQuantization(),
)

@Serializable
data class QdrantQuantization(
    val rescore: Boolean = true,
    val oversampling: Double = 2.0,
)

@Serializable
data class QdrantFilter(val must: List<QdrantCondition> = emptyList())

@Serializable
data class QdrantCondition(
    val key: String,
    val match: QdrantMatch,
)

/**
 * Case-sensitive payload filter: `keyword` for a single value, `any` for a
 * multi-value (OR) condition — both required by the Phase 1 contract.
 */
@Serializable
data class QdrantMatch(
    val keyword: String? = null,
    val any: List<String>? = null,
)

@Serializable
data class QdrantQueryResponse(
    val result: List<QdrantPoint> = emptyList(),
    val status: String? = null,
)

@Serializable
data class QdrantPoint(
    val id: JsonElement? = null,
    val score: Double = 0.0,
    val payload: CuraMedicalPayload? = null,
)

// ============================================================================
// Gemini generateContent (non-streaming: OCR, lab JSON, flashcards…)
// ============================================================================
@Serializable
data class GenerateContentResponse(val candidates: List<GenCandidate> = emptyList())

@Serializable
data class GenCandidate(val content: GenContent? = null)

@Serializable
data class GenContent(val parts: List<GenPart> = emptyList())

@Serializable
data class GenPart(val text: String? = null)

// ============================================================================
// PubMed E-utilities
// ============================================================================
@Serializable
data class PubmedSearchResponse(val esearchresult: PubmedSearchResult? = null)

@Serializable
data class PubmedSearchResult(
    val count: String = "0",
    val idlist: List<String> = emptyList(),
)

@Serializable
data class PubmedSummaryResponse(val result: PubmedSummaryResult? = null)

@Serializable
data class PubmedSummaryResult(
    val uids: List<String> = emptyList(),
    val pmids: Map<String, PubmedArticleSummary> = emptyMap(),
) {
    operator fun get(pmid: String): PubmedArticleSummary? = pmids[pmid]
}

@Serializable
data class PubmedArticleSummary(
    val uid: String = "",
    val title: String = "",
    val pubdate: String = "",
    val fulljournalname: String? = null,
    val sortfirstauthor: String? = null,
)

// ============================================================================
// OpenFDA drug label + interaction search
// ============================================================================
@Serializable
data class OpenFdaLabelResponse(
    val meta: OpenFdaMeta? = null,
    val results: List<OpenFdaLabel> = emptyList(),
)

@Serializable
data class OpenFdaMeta(val total: Int = 0)

@Serializable
data class OpenFdaLabel(
    val effective_time: String? = null,
    val updated_time: String? = null,
    val openfda: OpenFdaNames? = null,
    val drug_interactions: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val boxed_warning: List<String> = emptyList(),
    val indications_and_usage: List<String> = emptyList(),
    val dosage_and_administration: List<String> = emptyList(),
)

@Serializable
data class OpenFdaNames(
    val generic_name: List<String> = emptyList(),
    val brand_name: List<String> = emptyList(),
    val manufacturer_name: List<String> = emptyList(),
    val substance_name: List<String> = emptyList(),
)

/** Bidirectional interaction check result — never claims "safe". */
data class DrugInteractionOutcome(
    val drugA: String,
    val drugB: String,
    val forwardMatches: List<OpenFdaLabel>,
    val backwardMatches: List<OpenFdaLabel>,
    val forwardFailed: Boolean,
    val backwardFailed: Boolean,
) {
    val hasAnyMatch: Boolean get() = forwardMatches.isNotEmpty() || backwardMatches.isNotEmpty()

    /** True when the official label literature carries no mention in either direction. */
    val noEvidenceFound: Boolean get() = !hasAnyMatch && !forwardFailed && !backwardFailed
}
