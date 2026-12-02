package com.example.data.network

import android.content.Context
import coil.ImageLoader
import com.example.data.local.PRODUCTION_API_BASE_URL
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class ApiClientProvider(private val context: Context) {

    @Volatile
    private var currentToken: String? = null

    @Volatile
    private var currentBaseUrl: String = PRODUCTION_API_BASE_URL

    @Volatile
    private var cachedApi: NammaNagaraApi? = null

    @Volatile
    private var cachedBaseUrlForApi: String? = null

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val authInterceptor = Interceptor { chain ->
        val original = chain.request()
        val token = currentToken
        val builder = original.newBuilder()
            .header("Accept", "application/json")
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
        }
        chain.proceed(builder.build())
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(authInterceptor)
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                // Never log full bodies or auth headers in logs to prevent leaking JWTs/passwords
                level = HttpLoggingInterceptor.Level.BASIC
                redactHeader("Authorization")
            }
        )
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    val authenticatedImageLoader: ImageLoader by lazy {
        ImageLoader.Builder(context.applicationContext)
            .okHttpClient(okHttpClient)
            .crossfade(true)
            .build()
    }

    fun setAuthToken(token: String?) {
        currentToken = token
    }

    fun setServerBaseUrl(rawUrl: String) {
        val normalized = com.example.data.local.resolveProductionServerUrl(rawUrl)
            .ifBlank { PRODUCTION_API_BASE_URL }
        if (normalized != currentBaseUrl) {
            currentBaseUrl = normalized
            cachedApi = null
            cachedBaseUrlForApi = null
        }
    }

    fun getServerBaseUrl(): String = currentBaseUrl

    fun api(): NammaNagaraApi {
        val targetBase = PhotoUrlResolver.apiBaseUrl(currentBaseUrl)
        val existing = cachedApi
        if (existing != null && cachedBaseUrlForApi == targetBase) {
            return existing
        }
        return synchronized(this) {
            val recheck = cachedApi
            if (recheck != null && cachedBaseUrlForApi == targetBase) {
                recheck
            } else {
                Retrofit.Builder()
                    .baseUrl(targetBase)
                    .client(okHttpClient)
                    .addConverterFactory(MoshiConverterFactory.create(moshi))
                    .build()
                    .create(NammaNagaraApi::class.java)
                    .also {
                        cachedApi = it
                        cachedBaseUrlForApi = targetBase
                    }
            }
        }
    }

    companion object {
        private val errorJsonAdapter = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
            .adapter<Map<String, Any?>>(
                Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
            )

        fun extractErrorMessage(response: Response<*>): String {
            val rawError = runCatching { response.errorBody()?.string() }.getOrNull()
            return parseErrorMessageFromBody(rawError, response.code())
        }

        fun parseErrorMessageFromBody(rawError: String?, statusCode: Int): String {
            if (!rawError.isNullOrBlank()) {
                runCatching {
                    val json = errorJsonAdapter.fromJson(rawError) ?: return@runCatching
                    val msg = (json["message"] as? String)?.trim().orEmpty()
                        .ifBlank { (json["error"] as? String)?.trim().orEmpty() }
                    val errorsList = json["errors"] as? List<*>
                    val details = buildList {
                        errorsList?.forEach { entry ->
                            val item = entry as? Map<*, *> ?: return@forEach
                            val field = (item["field"] as? String)?.trim().orEmpty()
                            val errMsg = (item["message"] as? String)?.trim().orEmpty()
                            if (errMsg.isNotBlank()) {
                                add(if (field.isNotBlank() && field != "body") "$field: $errMsg" else errMsg)
                            }
                        }
                    }
                    if (msg.isNotBlank() && details.isNotEmpty()) {
                        return "$msg (${details.joinToString("; ")})"
                    }
                    if (msg.isNotBlank()) return msg
                }
            }
            return when (statusCode) {
                401 -> "Session expired or invalid credentials. Please sign in again."
                403 -> "You do not have permission for this action."
                404 -> "Requested record or endpoint was not found on the server."
                409 -> "This action conflicts with existing server records."
                429 -> "Too many requests. Please wait a moment and try again."
                in 500..599 -> "Server error ($statusCode). Please retry shortly."
                else -> "Request failed (HTTP $statusCode)."
            }
        }
    }
}
