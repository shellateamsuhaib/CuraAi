# Cura — Android API Integration Contract (v1.0.0)

## 1. Constants
- COLLECTION_NAME: cura_medical_refs
- EMBEDDING_MODEL: gemini-embedding-2
- VECTOR_SIZE: 768 (Cosine, L2-normalized)
- DEFAULT_SEARCH_LIMIT: 5
- DEFAULT_HNSW_EF: 128
- DEFAULT_OVERSAMPLING: 2.0

## 2. Qdrant Payload Schema (7 Fixed Fields)
- book_title (String)
- specialty (String, keyword index)
- page_number (Int, 1-based)
- chunk_index (Int, 0-based)
- text (String)
- language ("en" | "ar")
- source_file (String)

## 3. Gemini Query Embedding
POST https://generativelanguage.googleapis.com/v1beta/models/gemini-embedding-2:embedContent
Header: x-goog-api-key
Query prefix: "task: search result | query: <USER_QUESTION>"
outputDimensionality: 768 -> Apply L2 normalization before Qdrant.

## 4. Qdrant Cloud Search (Preferred Query API)
POST {${QDRANT_URL}}/collections/cura_medical_refs/points/query
Header: api-key: {${QDRANT_READ_ONLY_API_KEY}}
Body:
```json
{json.dumps({
    "query": TEST_VECTOR[:4],
    "limit": 5,
    "with_payload": True,
    "with_vector": False,
    "params": {"hnsw_ef": 128, "quantization": {"rescore": True, "oversampling": 2.0}},
}, indent=2)}
```
(Replace `query` with the full 768-float L2-normalized vector. Legacy fallback: `/points/search` with field `vector`.)

## 5. PubMed E-utilities
Base: https://eutils.ncbi.nlm.nih.gov/entrez/eutils/
1) GET esearch.fcgi?db=pubmed&term=&lt;QUERY&gt;&retmode=json&retmax=5&tool=cura_android
2) GET esummary.fcgi?db=pubmed&id=<PMID1,PMID2>&retmode=json&version=2.0&tool=cura_android

## 6. OpenFDA Drug Labels
Base: https://api.fda.gov/drug/label.json
- Generic: ?search=openfda.generic_name:"METFORMIN"&limit=3
- Interaction (bidirectional): ?search=openfda.generic_name:"WARFARIN"+AND+drug_interactions:"aspirin"&limit=5
- Handle HTTP 404 as empty result; never show a green "safe" indicator on empty matches.
