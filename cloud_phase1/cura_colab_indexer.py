# ============================================================
# CURA MEDICAL REFERENCES INDEXER (BATCH-EMBEDDED EDITION)
# Google Colab / Google Drive / Gemini / Qdrant Cloud
# ============================================================

import sys
import subprocess

subprocess.check_call([
    sys.executable,
    "-m",
    "pip",
    "install",
    "-q",
    "PyMuPDF>=1.24.4,<2",
    "requests>=2.32,<3"
])

import os
import re
import gc
import json
import math
import time
import uuid
import random
import hashlib
import tempfile
import logging

from datetime import datetime, timezone
from pathlib import Path
from urllib.parse import quote, urlparse

import pymupdf as fitz
import requests

from google.colab import drive, userdata


# ============================================================
# 1. CONFIGURATION
# ============================================================

EMBEDDING_MODEL = "gemini-embedding-2"

VECTOR_SIZE = 768
OUTPUT_DIMENSIONALITY = 768

COLLECTION_NAME = "cura_medical_refs"

REFERENCES_ROOT = Path("/content/drive/MyDrive/Cura_References")
STATE_ROOT = Path("/content/drive/MyDrive/Cura_Indexer_State")

CHECKPOINT_PATH = STATE_ROOT / "indexed_books_log.json"
ERROR_LOG_PATH = STATE_ROOT / "indexer_errors.log"
OCR_LOG_PATH = STATE_ROOT / "ocr_required_pages.jsonl"

CHUNK_SIZE = 800
CHUNK_OVERLAP = 150

# Up to 100 chunks embedded in a SINGLE :batchEmbedContents HTTP call
# and uploaded in a SINGLE Qdrant upsert batch (50x-100x faster).
EMBED_BATCH_SIZE = 100
UPLOAD_BATCH_SIZE = 100

# Adjust according to the RPM quota shown in Google AI Studio.
GEMINI_REQUESTS_PER_MINUTE = 30

MAX_RETRIES = 8
INITIAL_BACKOFF_SECONDS = 2.0
MAX_BACKOFF_SECONDS = 120.0

HTTP_TIMEOUT = (15, 180)

SCHEMA_VERSION = 1
CHUNKING_VERSION = 1

GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta"
POINT_NAMESPACE = uuid.UUID("d015348c-038b-4b2a-aea5-91bd98518f04")

REQUIRED_PAYLOAD_FIELDS = {
    "book_title",
    "specialty",
    "page_number",
    "chunk_index",
    "text",
    "language",
    "source_file",
}

if not 0 <= CHUNK_OVERLAP < CHUNK_SIZE:
    raise ValueError("Invalid chunk overlap configuration.")

if VECTOR_SIZE != OUTPUT_DIMENSIONALITY:
    raise ValueError("Embedding and Qdrant dimensions must match.")

if GEMINI_REQUESTS_PER_MINUTE <= 0:
    raise ValueError("GEMINI_REQUESTS_PER_MINUTE must be positive.")

if not 1 <= EMBED_BATCH_SIZE <= 100:
    raise ValueError("EMBED_BATCH_SIZE must be between 1 and 100.")


# ============================================================
# 2. GOOGLE DRIVE
# ============================================================

print("Mounting Google Drive...")
drive.mount("/content/drive")

STATE_ROOT.mkdir(parents=True, exist_ok=True)

if not REFERENCES_ROOT.is_dir():
    raise FileNotFoundError(
        f"References directory does not exist: {REFERENCES_ROOT}"
    )


# ============================================================
# 3. LOGGING
# ============================================================

logger = logging.getLogger("cura_indexer")
logger.setLevel(logging.INFO)
logger.handlers.clear()
logger.propagate = False

console_handler = logging.StreamHandler(sys.stdout)
console_handler.setLevel(logging.INFO)

file_handler = logging.FileHandler(ERROR_LOG_PATH, encoding="utf-8")
file_handler.setLevel(logging.WARNING)

formatter = logging.Formatter("%(asctime)s | %(levelname)s | %(message)s")
console_handler.setFormatter(formatter)
file_handler.setFormatter(formatter)

logger.addHandler(console_handler)
logger.addHandler(file_handler)


# ============================================================
# 4. GOOGLE COLAB SECRETS
# ============================================================

def read_secret(name):
    try:
        value = userdata.get(name)
    except Exception as exc:
        raise RuntimeError(f"Missing or inaccessible Colab Secret: {name}") from exc

    if not value or not value.strip():
        raise RuntimeError(f"Empty Colab Secret: {name}")

    return value.strip()


GEMINI_API_KEY = read_secret("GEMINI_API_KEY")
QDRANT_URL = read_secret("QDRANT_URL").rstrip("/")
QDRANT_API_KEY = read_secret("QDRANT_API_KEY")

parsed_qdrant_url = urlparse(QDRANT_URL)

if (
    parsed_qdrant_url.scheme != "https"
    or not parsed_qdrant_url.hostname
    or parsed_qdrant_url.username
    or parsed_qdrant_url.password
    or parsed_qdrant_url.query
    or parsed_qdrant_url.fragment
    or parsed_qdrant_url.path not in ("", "/")
):
    raise ValueError(
        "QDRANT_URL must be an HTTPS origin without credentials or paths."
    )


# ============================================================
# 5. HTTP CLIENTS
# ============================================================

gemini_session = requests.Session()
qdrant_session = requests.Session()

gemini_session.headers.update({
    "Content-Type": "application/json",
    "x-goog-api-key": GEMINI_API_KEY,
})

qdrant_session.headers.update({
    "Content-Type": "application/json",
    "api-key": QDRANT_API_KEY,
})


class APIError(RuntimeError):
    def __init__(self, service, status_code, message):
        self.service = service
        self.status_code = status_code
        super().__init__(f"{service} HTTP {status_code}: {message}")


class RetryExhausted(RuntimeError):
    pass


class EmptyDocumentError(RuntimeError):
    pass


class RateLimiter:
    def __init__(self, requests_per_minute):
        self.interval = 60.0 / requests_per_minute
        self.last_request = 0.0

    def wait(self):
        now = time.monotonic()
        remaining = self.interval - (now - self.last_request)
        if remaining > 0:
            time.sleep(remaining)
        self.last_request = time.monotonic()


gemini_limiter = RateLimiter(GEMINI_REQUESTS_PER_MINUTE)


def redact_message(message):
    message = str(message)
    for secret in (GEMINI_API_KEY, QDRANT_API_KEY):
        if secret:
            message = message.replace(secret, "[REDACTED]")
    return message[:600]


def retry_delay(attempt, response=None):
    delay = min(MAX_BACKOFF_SECONDS, INITIAL_BACKOFF_SECONDS * (2 ** attempt))
    delay += random.uniform(0.1, 1.0)

    if response is not None:
        retry_after = response.headers.get("Retry-After")
        if retry_after:
            try:
                delay = max(delay, float(retry_after))
            except ValueError:
                pass

        try:
            details = response.json().get("error", {}).get("details", [])
            for detail in details:
                retry_value = detail.get("retryDelay")
                if retry_value and retry_value.endswith("s"):
                    delay = max(delay, float(retry_value[:-1]))
        except (ValueError, TypeError, AttributeError):
            pass

    return delay


def request_json(
    session,
    method,
    url,
    service,
    body=None,
    params=None,
    allowed_statuses=(200,),
    limiter=None,
):
    retryable_statuses = {408, 425, 429, 500, 502, 503, 504}

    for attempt in range(MAX_RETRIES + 1):
        response = None
        if limiter is not None:
            limiter.wait()

        try:
            response = session.request(
                method=method,
                url=url,
                json=body,
                params=params,
                timeout=HTTP_TIMEOUT,
                allow_redirects=False,
            )
        except (requests.ConnectionError, requests.Timeout) as exc:
            if attempt >= MAX_RETRIES:
                raise RetryExhausted(f"{service}: network retries exhausted.") from exc
            delay = retry_delay(attempt)
            logger.warning("%s connection failure; retry in %.1f seconds.", service, delay)
            time.sleep(delay)
            continue

        if response.status_code in allowed_statuses:
            if not response.content:
                return response.status_code, {}
            try:
                return response.status_code, response.json()
            except ValueError as exc:
                raise APIError(
                    service,
                    response.status_code,
                    "The server returned invalid JSON.",
                ) from exc

        if response.status_code in retryable_statuses:
            if attempt >= MAX_RETRIES:
                raise RetryExhausted(
                    f"{service} HTTP {response.status_code}: "
                    "retry limit reached. Check the service quota."
                )
            delay = retry_delay(attempt, response)
            logger.warning(
                "%s HTTP %s; retry %s/%s in %.1f seconds.",
                service,
                response.status_code,
                attempt + 1,
                MAX_RETRIES,
                delay,
            )
            time.sleep(delay)
            continue

        try:
            error_body = response.json()
            if service == "Gemini":
                error_message = error_body.get("error", {}).get("message", "API request failed.")
            else:
                error_message = error_body.get("status", {})
                if isinstance(error_message, dict):
                    error_message = error_message.get("error", "API request failed.")
        except (ValueError, AttributeError):
            error_message = "API request failed."

        raise APIError(service, response.status_code, redact_message(error_message))

    raise RetryExhausted(f"{service}: request failed.")


# ============================================================
# 6. QDRANT COLLECTION
# ============================================================

COLLECTION_ENDPOINT = f"/collections/{COLLECTION_NAME}"


def qdrant_request(method, endpoint, body=None, params=None, allowed_statuses=(200,)):
    return request_json(
        session=qdrant_session,
        method=method,
        url=f"{QDRANT_URL}{endpoint}",
        service="Qdrant",
        body=body,
        params=params,
        allowed_statuses=allowed_statuses,
    )


def get_collection_info():
    code, response = qdrant_request(
        "GET", COLLECTION_ENDPOINT, allowed_statuses=(200, 404)
    )
    if code == 404:
        return None
    return response["result"]


def collection_creation_body():
    return {
        "vectors": {
            "size": VECTOR_SIZE,
            "distance": "Cosine",
            "on_disk": True,
        },
        "hnsw_config": {
            "on_disk": True,
            "m": 16,
            "ef_construct": 100,
        },
        "quantization_config": {
            "binary": {
                "always_ram": True,
            }
        },
        "on_disk_payload": True,
    }


def validate_collection(info):
    config = info["config"]
    vectors = config["params"]["vectors"]

    if "size" not in vectors:
        raise RuntimeError("Cura requires a single unnamed vector.")
    if vectors["size"] != VECTOR_SIZE:
        raise RuntimeError("Existing Qdrant vector size is incompatible.")
    if str(vectors["distance"]).lower() != "cosine":
        raise RuntimeError("Existing Qdrant distance is not Cosine.")
    if vectors.get("on_disk") is not True:
        raise RuntimeError("Existing collection does not use on-disk vectors.")
    if config.get("hnsw_config", {}).get("on_disk") is not True:
        raise RuntimeError("Existing collection does not use on-disk HNSW.")

    quantization = config.get("quantization_config") or {}
    binary = quantization.get("binary") or {}
    if binary.get("always_ram") is not True:
        raise RuntimeError("Binary quantization with always_ram=True is required.")
    if config["params"].get("on_disk_payload") is not True:
        raise RuntimeError("Existing collection does not use on-disk payloads.")


def ensure_payload_indexes(info):
    existing = info.get("payload_schema", {})
    for field_name in ("specialty", "book_title"):
        if field_name in existing:
            data_type = existing[field_name].get("data_type")
            if str(data_type).lower() != "keyword":
                raise RuntimeError(f"Incompatible payload index: {field_name}")
            logger.info("Payload index exists: %s", field_name)
            continue

        logger.info("Creating keyword index: %s", field_name)
        qdrant_request(
            "PUT",
            f"{COLLECTION_ENDPOINT}/index",
            body={"field_name": field_name, "field_schema": "keyword"},
            params={"wait": "true"},
        )


def ensure_collection(checkpoint):
    info = get_collection_info()

    if info is None:
        if checkpoint["books"]:
            raise RuntimeError(
                "Checkpoint exists but the Qdrant collection is missing. "
                "Restore the collection or explicitly start a fresh index."
            )
        logger.info("Creating Qdrant collection: %s", COLLECTION_NAME)
        qdrant_request("PUT", COLLECTION_ENDPOINT, body=collection_creation_body())
        info = get_collection_info()
        if info is None:
            raise RuntimeError("Qdrant collection creation failed.")
    else:
        logger.info("Using existing Qdrant collection: %s", COLLECTION_NAME)

    validate_collection(info)

    if checkpoint["books"] and info.get("points_count") == 0:
        raise RuntimeError(
            "Checkpoint contains completed books but the collection is empty."
        )

    ensure_payload_indexes(info)
    logger.info(
        "Collection status: %s | Points: %s",
        info.get("status"),
        info.get("points_count"),
    )


def upload_points(points):
    if not points:
        return
    if len(points) > UPLOAD_BATCH_SIZE:
        raise ValueError("Qdrant upload batch is too large.")

    for point in points:
        if set(point["payload"]) != REQUIRED_PAYLOAD_FIELDS:
            raise ValueError("Unexpected payload schema.")
        if len(point["vector"]) != VECTOR_SIZE:
            raise ValueError("Invalid vector dimension.")

    _, response = qdrant_request(
        "PUT",
        f"{COLLECTION_ENDPOINT}/points",
        body={"points": points},
        params={"wait": "true"},
    )
    result = response.get("result", {})
    if result.get("status") != "completed":
        raise RuntimeError("Qdrant did not confirm completed upsert.")


# ============================================================
# 7. GEMINI EMBEDDINGS (UPGRADED WITH :batchEmbedContents)
# ============================================================

def normalize_vector(values):
    if len(values) != VECTOR_SIZE:
        raise ValueError(
            f"Expected {VECTOR_SIZE} embedding dimensions, received {len(values)}."
        )
    values = [float(value) for value in values]
    if not all(math.isfinite(x) for x in values):
        raise ValueError("Embedding contains non-finite values.")
    norm = math.sqrt(sum(x * x for x in values))
    if norm <= 0:
        raise ValueError("Embedding has zero norm.")
    return [value / norm for value in values]


def build_embedding_text(text, book_title):
    if EMBEDDING_MODEL.startswith("gemini-embedding-2"):
        return f"title: {book_title} | text: {text}"
    return text


def build_embed_request_item(text, book_title):
    model_name = EMBEDDING_MODEL.removeprefix("models/")
    item = {
        "model": f"models/{model_name}",
        "content": {
            "parts": [{"text": build_embedding_text(text, book_title)}]
        },
        "outputDimensionality": OUTPUT_DIMENSIONALITY,
    }
    if not model_name.startswith("gemini-embedding-2"):
        item["taskType"] = "RETRIEVAL_DOCUMENT"
        item["title"] = book_title
    return item


def embed_document(text, book_title):
    """Single-chunk embedding fallback."""
    model_name = EMBEDDING_MODEL.removeprefix("models/")
    endpoint = (
        f"{GEMINI_API_BASE}/models/"
        f"{quote(model_name, safe='-._')}:embedContent"
    )
    body = build_embed_request_item(text, book_title)

    _, response = request_json(
        session=gemini_session,
        method="POST",
        url=endpoint,
        service="Gemini",
        body=body,
        limiter=gemini_limiter,
    )
    try:
        values = response["embedding"]["values"]
    except (KeyError, TypeError) as exc:
        raise RuntimeError("Gemini returned an unexpected embedding response.") from exc
    return normalize_vector(values)


def embed_documents_batch(chunk_items):
    """
    Embeds up to 100 chunks in ONE HTTP call using :batchEmbedContents.
    Each item in chunk_items is a tuple: (text, book_title).
    Falls back automatically to single embed_document calls if batch endpoint
    rejects a specific payload or is unavailable.
    """
    if not chunk_items:
        return []

    if len(chunk_items) == 1:
        text, book_title = chunk_items[0]
        return [embed_document(text, book_title)]

    model_name = EMBEDDING_MODEL.removeprefix("models/")
    endpoint = (
        f"{GEMINI_API_BASE}/models/"
        f"{quote(model_name, safe='-._')}:batchEmbedContents"
    )
    requests_payload = [
        build_embed_request_item(text, book_title)
        for text, book_title in chunk_items
    ]

    try:
        _, response = request_json(
            session=gemini_session,
            method="POST",
            url=endpoint,
            service="Gemini",
            body={"requests": requests_payload},
            limiter=gemini_limiter,
        )
        embeddings = response.get("embeddings")
        if not isinstance(embeddings, list) or len(embeddings) != len(chunk_items):
            raise RuntimeError("Batch embedding count mismatch.")
        return [normalize_vector(item["values"]) for item in embeddings]

    except APIError as exc:
        if exc.status_code in (400, 404, 413):
            logger.warning(
                "Batch embedding fallback triggered (HTTP %s); embedding %s chunks individually.",
                exc.status_code,
                len(chunk_items),
            )
            return [
                embed_document(text, book_title)
                for text, book_title in chunk_items
            ]
        raise


def test_embedding_model():
    logger.info("Testing batch embedding model: %s", EMBEDDING_MODEL)
    vectors = embed_documents_batch([
        ("A medical reference describes the anatomy of the heart.", "Cura Validation"),
        ("Beta-blockers reduce myocardial oxygen demand in angina.", "Cura Validation"),
    ])
    logger.info(
        "Batch embedding validated: %s vectors x %s dimensions.",
        len(vectors),
        len(vectors[0]),
    )


# ============================================================
# 8. CHECKPOINT AND RESUME
# ============================================================

def utc_now():
    return datetime.now(timezone.utc).isoformat()


def index_signature():
    return {
        "schema_version": SCHEMA_VERSION,
        "chunking_version": CHUNKING_VERSION,
        "collection": COLLECTION_NAME,
        "embedding_model": EMBEDDING_MODEL,
        "vector_size": VECTOR_SIZE,
        "chunk_size": CHUNK_SIZE,
        "chunk_overlap": CHUNK_OVERLAP,
        "qdrant_cluster": hashlib.sha256(QDRANT_URL.encode("utf-8")).hexdigest(),
    }


def new_checkpoint():
    return {
        "signature": index_signature(),
        "created_at": utc_now(),
        "updated_at": utc_now(),
        "books": {},
    }


def load_checkpoint():
    if not CHECKPOINT_PATH.exists():
        return new_checkpoint()

    try:
        with CHECKPOINT_PATH.open("r", encoding="utf-8") as file:
            checkpoint = json.load(file)
    except (OSError, json.JSONDecodeError) as exc:
        raise RuntimeError(
            "Checkpoint is unreadable or corrupted. It was not overwritten."
        ) from exc

    if checkpoint.get("signature") != index_signature():
        raise RuntimeError(
            "Indexer configuration differs from the saved checkpoint. "
            "Do not mix embedding spaces or chunking configurations."
        )
    if not isinstance(checkpoint.get("books"), dict):
        raise RuntimeError("Invalid checkpoint structure.")
    return checkpoint


def save_checkpoint(checkpoint):
    checkpoint["updated_at"] = utc_now()
    temporary_path = None
    try:
        with tempfile.NamedTemporaryFile(
            mode="w",
            encoding="utf-8",
            dir=STATE_ROOT,
            prefix="checkpoint_",
            suffix=".tmp",
            delete=False,
        ) as temporary_file:
            temporary_path = Path(temporary_file.name)
            json.dump(checkpoint, temporary_file, ensure_ascii=False, indent=2)
            temporary_file.flush()
            os.fsync(temporary_file.fileno())
        os.replace(temporary_path, CHECKPOINT_PATH)
    finally:
        if temporary_path and temporary_path.exists():
            temporary_path.unlink(missing_ok=True)


def file_fingerprint(path):
    stat = path.stat()
    return {"size": stat.st_size, "modified_ns": stat.st_mtime_ns}


def calculate_sha256(path):
    digest = hashlib.sha256()
    with path.open("rb") as source:
        while True:
            block = source.read(1024 * 1024)
            if not block:
                break
            digest.update(block)
    return digest.hexdigest()


def is_completed(path, checkpoint):
    relative_path = path.relative_to(REFERENCES_ROOT).as_posix()
    record = checkpoint["books"].get(relative_path)
    if record is None or record.get("status") != "completed":
        return False

    fingerprint = file_fingerprint(path)
    if record.get("fingerprint") == fingerprint:
        return True

    current_hash = calculate_sha256(path)
    if current_hash == record.get("sha256"):
        record["fingerprint"] = fingerprint
        save_checkpoint(checkpoint)
        return True

    raise RuntimeError(
        f"Indexed PDF was modified: {relative_path}. "
        "Automatic replacement is disabled to prevent stale chunks."
    )


# ============================================================
# 9. DISCOVER PDF FILES
# ============================================================

def discover_references():
    paths = [
        path
        for path in REFERENCES_ROOT.rglob("*")
        if path.is_file() and path.suffix.lower() == ".pdf"
    ]
    return sorted(
        paths,
        key=lambda path: path.relative_to(REFERENCES_ROOT).as_posix().casefold(),
    )


def get_book_metadata(pdf_path):
    relative = pdf_path.relative_to(REFERENCES_ROOT)
    specialty = relative.parts[0] if len(relative.parts) > 1 else "General_Medicine"
    return {
        "relative_path": relative.as_posix(),
        "book_title": pdf_path.stem,
        "specialty": specialty,
        "source_file": pdf_path.name,
    }


# ============================================================
# 10. TEXT CLEANING AND LANGUAGE DETECTION
# ============================================================

ARABIC_PATTERN = re.compile(
    r"[\u0621-\u063A\u0641-\u064A\u066E-\u066F\u0671-\u06D3\u06FA-\u06FF]"
)
ENGLISH_PATTERN = re.compile(r"[A-Za-z]")


def clean_text(text):
    if not text:
        return ""
    text = text.replace("\x00", " ").replace("\u00ad", "").replace("\u00a0", " ")
    text = re.sub(r"(?<=[A-Za-z])-\s*\n\s*(?=[a-z])", "", text)
    text = re.sub(r"[ \t]+", " ", text)
    text = re.sub(r"\n{3,}", "\n\n", text)
    return text.strip()


def detect_language(text):
    arabic_count = len(ARABIC_PATTERN.findall(text))
    english_count = len(ENGLISH_PATTERN.findall(text))
    return "ar" if arabic_count > english_count else "en"


# ============================================================
# 11. TABLE AND PAGE EXTRACTION
# ============================================================

def table_to_text(table):
    rows = table.extract()
    if not rows:
        return ""
    lines = []
    for row in rows:
        if not row:
            continue
        cells = [
            clean_text(str(cell)).replace("\n", " ") if cell is not None else ""
            for cell in row
        ]
        if any(cells):
            lines.append(" | ".join(cells))
    if not lines:
        return ""
    return "[TABLE]\n" + "\n".join(lines) + "\n[/TABLE]"


def center_in_rectangle(word, rectangle):
    center_x = (word[0] + word[2]) / 2
    center_y = (word[1] + word[3]) / 2
    return (
        rectangle.x0 <= center_x <= rectangle.x1
        and rectangle.y0 <= center_y <= rectangle.y1
    )


def extract_page_content(page, relative_path):
    table_rectangles = []
    elements = []

    try:
        finder = page.find_tables()
        for table in finder.tables:
            table_text = table_to_text(table)
            if not table_text:
                continue
            rectangle = fitz.Rect(table.bbox)
            table_rectangles.append(rectangle)
            elements.append((rectangle.y0, rectangle.x0, table_text))
    except Exception as exc:
        logger.warning(
            "Table detection failed: %s | Page %s | %s",
            relative_path,
            page.number + 1,
            redact_message(exc),
        )

    if not table_rectangles:
        return clean_text(page.get_text("text", sort=True))

    words = page.get_text("words", sort=True)
    lines = {}
    for word in words:
        if any(center_in_rectangle(word, rectangle) for rectangle in table_rectangles):
            continue
        key = (word[5], word[6])
        if key not in lines:
            lines[key] = {"x": word[0], "y": word[1], "words": []}
        lines[key]["x"] = min(lines[key]["x"], word[0])
        lines[key]["y"] = min(lines[key]["y"], word[1])
        lines[key]["words"].append((word[7], word[4]))

    for line in lines.values():
        ordered_words = sorted(line["words"], key=lambda item: item[0])
        line_text = " ".join(item[1] for item in ordered_words)
        elements.append((line["y"], line["x"], line_text))

    elements.sort(key=lambda item: (item[0], item[1]))
    return clean_text("\n".join(item[2] for item in elements))


def log_ocr_candidate(relative_path, page_number):
    record = {
        "relative_path": relative_path,
        "page_number": page_number,
        "detected_at": utc_now(),
        "reason": "No extractable PDF text",
    }
    with OCR_LOG_PATH.open("a", encoding="utf-8") as file:
        file.write(json.dumps(record, ensure_ascii=False) + "\n")


# ============================================================
# 12. PAGE-AWARE SMART CHUNKING
# ============================================================

SENTENCE_ENDINGS = (".", "!", "?", "؟", "؛", ":")


def chunk_page_text(text):
    matches = list(re.finditer(r"\S+", text))
    total_words = len(matches)
    if total_words == 0:
        return

    start = 0
    chunk_index = 0

    while start < total_words:
        end = min(start + CHUNK_SIZE, total_words)
        if end < total_words:
            minimum_boundary = start + max(CHUNK_OVERLAP + 1, int(CHUNK_SIZE * 0.80))
            for candidate in range(end, minimum_boundary - 1, -1):
                token = matches[candidate - 1].group()
                if token.endswith(SENTENCE_ENDINGS):
                    end = candidate
                    break

        start_char = matches[start].start()
        end_char = matches[end - 1].end()
        chunk = text[start_char:end_char].strip()
        if chunk:
            yield chunk_index, chunk
            chunk_index += 1

        if end >= total_words:
            break
        start = max(start + 1, end - CHUNK_OVERLAP)


# ============================================================
# 13. DETERMINISTIC QDRANT POINT IDS & BATCH FLUSH
# ============================================================

def stable_point_id(relative_path, page_number, chunk_index):
    identity = f"{relative_path}\n{page_number}\n{chunk_index}"
    return str(uuid.uuid5(POINT_NAMESPACE, identity))


def flush_chunk_buffer(metadata, chunk_buffer):
    """Embeds a batch of raw chunks in 1 API call and upserts to Qdrant."""
    if not chunk_buffer:
        return 0

    embed_inputs = [(item["text"], metadata["book_title"]) for item in chunk_buffer]
    vectors = embed_documents_batch(embed_inputs)

    points = []
    for item, vector in zip(chunk_buffer, vectors):
        payload = {
            "book_title": metadata["book_title"],
            "specialty": metadata["specialty"],
            "page_number": int(item["page_number"]),
            "chunk_index": int(item["chunk_index"]),
            "text": item["text"],
            "language": detect_language(item["text"]),
            "source_file": metadata["source_file"],
        }
        points.append({
            "id": stable_point_id(
                metadata["relative_path"],
                item["page_number"],
                item["chunk_index"],
            ),
            "vector": vector,
            "payload": payload,
        })

    upload_points(points)
    return len(points)


# ============================================================
# 14. INDEX ONE BOOK (BATCHED)
# ============================================================

def index_book(pdf_path):
    metadata = get_book_metadata(pdf_path)
    relative_path = metadata["relative_path"]
    fingerprint_before = file_fingerprint(pdf_path)
    document_sha256 = calculate_sha256(pdf_path)

    chunk_buffer = []
    total_chunks = 0
    uploaded_chunks = 0
    text_pages = 0
    empty_pages = 0
    batch_limit = min(EMBED_BATCH_SIZE, UPLOAD_BATCH_SIZE)

    start_time = time.monotonic()

    with fitz.open(str(pdf_path)) as document:
        if document.needs_pass:
            raise ValueError("Password-protected PDF cannot be indexed.")

        total_pages = document.page_count
        logger.info(
            "Book: %s | Specialty: %s | Pages: %s",
            metadata["book_title"],
            metadata["specialty"],
            total_pages,
        )

        for page_index in range(total_pages):
            page = document.load_page(page_index)
            page_number = page_index + 1
            text = extract_page_content(page, relative_path)

            if not text.strip():
                empty_pages += 1
                log_ocr_candidate(relative_path, page_number)
                del page
                continue

            text_pages += 1
            for chunk_index, chunk_text in chunk_page_text(text):
                chunk_buffer.append({
                    "page_number": page_number,
                    "chunk_index": chunk_index,
                    "text": chunk_text,
                })
                total_chunks += 1

                if len(chunk_buffer) >= batch_limit:
                    uploaded_chunks += flush_chunk_buffer(metadata, chunk_buffer)
                    logger.info(
                        "Batch embedded & uploaded %s chunks | Page %s/%s",
                        uploaded_chunks,
                        page_number,
                        total_pages,
                    )
                    chunk_buffer.clear()

            del page
            if page_number % 25 == 0:
                gc.collect()
                fitz.TOOLS.store_shrink(50)

        if chunk_buffer:
            uploaded_chunks += flush_chunk_buffer(metadata, chunk_buffer)
            chunk_buffer.clear()

    if total_chunks == 0:
        raise EmptyDocumentError("No extractable text. OCR may be required.")
    if uploaded_chunks != total_chunks:
        raise RuntimeError("Not all chunks were confirmed by Qdrant.")
    if fingerprint_before != file_fingerprint(pdf_path):
        raise RuntimeError("The PDF changed during indexing.")

    elapsed = time.monotonic() - start_time
    return {
        "status": "completed",
        "book_title": metadata["book_title"],
        "specialty": metadata["specialty"],
        "source_file": metadata["source_file"],
        "fingerprint": fingerprint_before,
        "sha256": document_sha256,
        "total_pages": total_pages,
        "text_pages": text_pages,
        "empty_pages": empty_pages,
        "total_chunks": total_chunks,
        "uploaded_chunks": uploaded_chunks,
        "completed_at": utc_now(),
        "elapsed_seconds": round(elapsed, 2),
    }


# ============================================================
# 15. MAIN
# ============================================================

def main():
    logger.info("=" * 65)
    logger.info("CURA MEDICAL REFERENCES INDEXER (BATCH MODE)")
    logger.info("=" * 65)

    files = discover_references()
    if not files:
        raise FileNotFoundError("No PDF files were found inside Cura_References.")

    checkpoint = load_checkpoint()
    logger.info("PDF files discovered: %s", len(files))
    logger.info("Checkpoint contains %s completed books.", len(checkpoint["books"]))

    pending = []
    skipped = 0
    for pdf_path in files:
        if is_completed(pdf_path, checkpoint):
            skipped += 1
        else:
            pending.append(pdf_path)

    logger.info("Already indexed: %s | Pending: %s", skipped, len(pending))
    ensure_collection(checkpoint)

    if not pending:
        logger.info("All discovered PDF files are already indexed.")
        return

    test_embedding_model()

    successful = 0
    failed = 0
    new_chunks = 0

    for position, pdf_path in enumerate(pending, start=1):
        relative_path = pdf_path.relative_to(REFERENCES_ROOT).as_posix()
        logger.info("-" * 65)
        logger.info("[%s/%s] %s", position, len(pending), relative_path)

        try:
            record = index_book(pdf_path)
            checkpoint["books"][relative_path] = record
            save_checkpoint(checkpoint)
            successful += 1
            new_chunks += record["total_chunks"]
            logger.info(
                "Completed: %s | Chunks: %s | Time: %.2f s",
                relative_path,
                record["total_chunks"],
                record["elapsed_seconds"],
            )
            if record["empty_pages"]:
                logger.warning(
                    "%s has %s pages with no extractable text.",
                    relative_path,
                    record["empty_pages"],
                )
        except KeyboardInterrupt:
            logger.warning("Indexing interrupted manually. Completed books remain checkpointed.")
            raise
        except (APIError, RetryExhausted) as exc:
            logger.error("Cloud service error: %s", redact_message(exc))
            raise
        except (OSError, RuntimeError) as exc:
            if isinstance(exc, EmptyDocumentError):
                failed += 1
                logger.error("Skipped image-only PDF: %s | %s", relative_path, redact_message(exc))
                continue
            logger.error("Indexing stopped safely: %s | %s", relative_path, redact_message(exc))
            raise
        except Exception as exc:
            failed += 1
            logger.error("Book failed and was not checkpointed: %s | %s", relative_path, redact_message(exc))
        finally:
            gc.collect()
            fitz.TOOLS.store_shrink(100)

    info = get_collection_info()
    logger.info("=" * 65)
    logger.info("CURA INDEXING REPORT")
    logger.info("=" * 65)
    logger.info("Discovered: %s | Skipped: %s | New: %s | Failed: %s", len(files), skipped, successful, failed)
    logger.info("New chunks: %s | Qdrant total points: %s", new_chunks, info.get("points_count"))
    logger.info("Collection status: %s", info.get("status"))
    logger.info("Checkpoint: %s | OCR log: %s", CHECKPOINT_PATH, OCR_LOG_PATH)


if __name__ == "__main__":
    try:
        main()
    finally:
        gemini_session.close()
        qdrant_session.close()
