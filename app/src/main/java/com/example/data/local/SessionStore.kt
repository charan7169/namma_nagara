package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.data.model.AuthUser
import com.example.data.network.PhotoUrlResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.nammaDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "namma_nagara_prefs"
)

data class SessionState(
    val token: String? = null,
    val user: AuthUser? = null,
    val authMode: String = "express", // "express" | "firebase_only" | "firebase_demo"
    val serverBaseUrl: String = defaultServerUrl(),
    val language: String = "en",
    val themeMode: String = "system", // "system" | "light" | "dark"
    val highAccuracyGps: Boolean = true,
    val isLoaded: Boolean = false
) {
    val isAuthenticated: Boolean
        get() = !token.isNullOrBlank() && user != null && user.id.isNotBlank()

    val isFirebaseOnlySession: Boolean
        get() = isAuthenticated && authMode == "firebase_only"

    val isFirebaseDemoSession: Boolean
        get() = isAuthenticated && authMode == "firebase_demo"
}

const val PRODUCTION_API_BASE_URL = "https://namma-nagara-api.onrender.com"
const val PRODUCTION_SOCKET_URL = PRODUCTION_API_BASE_URL

fun isLegacyLocalServerUrl(rawUrl: String): Boolean {
    val normalized = PhotoUrlResolver.normalizeBaseUrl(rawUrl)
    if (normalized.isBlank()) return true
    val host = runCatching { java.net.URI(normalized).host?.lowercase().orEmpty() }
        .getOrDefault("")
    if (host.isBlank()) {
        return normalized.contains("10.10.19.150") ||
            normalized.contains("10.0.2.2") ||
            normalized.contains("localhost") ||
            normalized.contains("127.0.0.1") ||
            normalized.contains("trycloudflare.com", ignoreCase = true)
    }
    return host == "10.10.19.150" ||
        host == "10.0.2.2" ||
        host == "localhost" ||
        host == "127.0.0.1" ||
        host == "trycloudflare.com" ||
        host.endsWith(".trycloudflare.com") ||
        host.startsWith("192.168.") ||
        host.startsWith("10.") ||
        Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\..*").matches(host)
}

fun defaultServerUrl(): String {
    val fromEnv = runCatching {
        val field = BuildConfig::class.java.getField("API_BASE_URL")
        (field.get(null) as? String).orEmpty().trim()
    }.getOrDefault("")
    if (fromEnv.isBlank()) return PRODUCTION_API_BASE_URL
    val normalized = PhotoUrlResolver.normalizeBaseUrl(fromEnv)
    return if (isLegacyLocalServerUrl(normalized)) PRODUCTION_API_BASE_URL else normalized
}

fun resolveProductionServerUrl(savedUrl: String?): String {
    val fallback = defaultServerUrl()
    if (savedUrl.isNullOrBlank()) return fallback
    val normalized = PhotoUrlResolver.normalizeBaseUrl(savedUrl)
    return if (isLegacyLocalServerUrl(normalized)) fallback else normalized
}

class SessionStore(private val context: Context) {

    private object Keys {
        val TOKEN = stringPreferencesKey("auth_token")
        val USER_ID = stringPreferencesKey("user_id")
        val USER_NAME = stringPreferencesKey("user_name")
        val USER_EMAIL = stringPreferencesKey("user_email")
        val USER_PHONE = stringPreferencesKey("user_phone")
        val USER_ROLE = stringPreferencesKey("user_role")
        val ZONAL_OFFICE_ID = stringPreferencesKey("zonal_office_id")
        val ZONAL_OFFICE_NAME = stringPreferencesKey("zonal_office_name")
        val AUTH_MODE = stringPreferencesKey("auth_mode")
        val SERVER_BASE_URL = stringPreferencesKey("server_base_url")
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val HIGH_ACCURACY_GPS = booleanPreferencesKey("high_accuracy_gps")
    }

    val sessionFlow: Flow<SessionState> = context.nammaDataStore.data.map { prefs ->
        val token = prefs[Keys.TOKEN]
        val userId = prefs[Keys.USER_ID]
        val user = if (!token.isNullOrBlank() && !userId.isNullOrBlank()) {
            AuthUser(
                id = userId,
                name = prefs[Keys.USER_NAME].orEmpty(),
                email = prefs[Keys.USER_EMAIL].orEmpty(),
                phone = prefs[Keys.USER_PHONE],
                role = prefs[Keys.USER_ROLE].orEmpty(),
                zonalOfficeId = prefs[Keys.ZONAL_OFFICE_ID],
                zonalOfficeName = prefs[Keys.ZONAL_OFFICE_NAME],
                isActive = true
            )
        } else {
            null
        }
        SessionState(
            token = token,
            user = user,
            authMode = prefs[Keys.AUTH_MODE] ?: "express",
            serverBaseUrl = resolveProductionServerUrl(prefs[Keys.SERVER_BASE_URL]),
            language = prefs[Keys.LANGUAGE] ?: "en",
            themeMode = prefs[Keys.THEME_MODE] ?: "system",
            highAccuracyGps = prefs[Keys.HIGH_ACCURACY_GPS] ?: true,
            isLoaded = true
        )
    }

    suspend fun migrateLegacyServerUrlIfNeeded(): String {
        val resolved = resolveProductionServerUrl(currentState().serverBaseUrl)
        context.nammaDataStore.edit { prefs ->
            val stored = prefs[Keys.SERVER_BASE_URL]
            if (!stored.isNullOrBlank() && isLegacyLocalServerUrl(stored)) {
                prefs[Keys.SERVER_BASE_URL] = resolved
            }
        }
        return resolved
    }

    suspend fun currentState(): SessionState = sessionFlow.first()

    suspend fun saveAuthSession(token: String, user: AuthUser, authMode: String = "express") {
        context.nammaDataStore.edit { prefs ->
            prefs[Keys.TOKEN] = token
            prefs[Keys.AUTH_MODE] = authMode
            prefs[Keys.USER_ID] = user.id
            prefs[Keys.USER_NAME] = user.name
            prefs[Keys.USER_EMAIL] = user.email
            if (user.phone != null) prefs[Keys.USER_PHONE] = user.phone else prefs.remove(Keys.USER_PHONE)
            prefs[Keys.USER_ROLE] = user.role
            if (user.zonalOfficeId != null) prefs[Keys.ZONAL_OFFICE_ID] = user.zonalOfficeId
            else prefs.remove(Keys.ZONAL_OFFICE_ID)
            if (user.zonalOfficeName != null) prefs[Keys.ZONAL_OFFICE_NAME] = user.zonalOfficeName
            else prefs.remove(Keys.ZONAL_OFFICE_NAME)
        }
    }

    suspend fun clearAuthSession() {
        context.nammaDataStore.edit { prefs ->
            prefs.remove(Keys.TOKEN)
            prefs.remove(Keys.AUTH_MODE)
            prefs.remove(Keys.USER_ID)
            prefs.remove(Keys.USER_NAME)
            prefs.remove(Keys.USER_EMAIL)
            prefs.remove(Keys.USER_PHONE)
            prefs.remove(Keys.USER_ROLE)
            prefs.remove(Keys.ZONAL_OFFICE_ID)
            prefs.remove(Keys.ZONAL_OFFICE_NAME)
        }
    }

    suspend fun updateServerBaseUrl(rawUrl: String): String {
        val normalized = PhotoUrlResolver.normalizeBaseUrl(rawUrl)
        context.nammaDataStore.edit { prefs ->
            prefs[Keys.SERVER_BASE_URL] = normalized
        }
        return normalized
    }

    suspend fun updateSettings(
        language: String? = null,
        themeMode: String? = null,
        highAccuracyGps: Boolean? = null
    ) {
        context.nammaDataStore.edit { prefs ->
            language?.let { prefs[Keys.LANGUAGE] = it }
            themeMode?.let { prefs[Keys.THEME_MODE] = it }
            highAccuracyGps?.let { prefs[Keys.HIGH_ACCURACY_GPS] = it }
        }
    }
}
