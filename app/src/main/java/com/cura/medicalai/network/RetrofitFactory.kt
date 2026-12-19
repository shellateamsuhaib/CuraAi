package com.cura.medicalai.network

import com.cura.medicalai.core.CuraJson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Shared Retrofit factory (Retrofit 2 + OkHttp 4 + kotlinx.serialization).
 *
 * A dedicated logging interceptor is intentionally NOT installed: no request
 * body (which may contain health data) and no header (which carries API keys)
 * may ever reach Logcat.
 */
object RetrofitFactory {

    val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    fun create(baseUrl: String): Retrofit = Retrofit.Builder()
        .baseUrl(if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/")
        .client(http)
        .addConverterFactory(CuraJson.json.asConverterFactory("application/json".toMediaType()))
        .build()
}
