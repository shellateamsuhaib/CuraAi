package com.cura.medicalai.core

import kotlinx.serialization.json.Json

/**
 * Single kotlinx.serialization configuration for the whole app.
 *  - ignoreUnknownKeys: providers may add fields we do not model.
 *  - explicitNulls = false: omit nulls on the wire (contract requirement).
 */
object CuraJson {
    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }
}
