package com.example.data.network

import java.net.URLEncoder

/**
 * Resolves photo paths returned by NAMMA NAGARA backend endpoints without double-nesting.
 *
 * The Express backend returns full endpoint paths such as:
 *   "/api/v1/driver/tasks/<taskId>/photos/<filename>"
 *   "/api/v1/citizen/complaints/<complaintId>/photos/<filename>"
 *   "/api/v1/zonal/complaints/<complaintId>/photos/<filename>"
 *   "/api/v1/admin/complaints/<complaintId>/photos/<filename>"
 *
 * This resolver fixes the previous mobile 404 bug where full paths were URL-encoded and appended
 * a second time onto a photo prefix.
 */
object PhotoUrlResolver {

    fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        return when {
            trimmed.endsWith("/api/v1") -> trimmed.removeSuffix("/api/v1")
            trimmed.endsWith("/api") -> trimmed.removeSuffix("/api")
            else -> trimmed
        }
    }

    fun apiBaseUrl(rawUrl: String): String {
        val origin = normalizeBaseUrl(rawUrl)
        return "$origin/api/v1/"
    }

    fun resolve(
        serverBaseUrl: String,
        rawPhotoPath: String,
        fallbackEndpointPrefix: String? = null
    ): String {
        val trimmed = rawPhotoPath.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }

        val origin = normalizeBaseUrl(serverBaseUrl)
        if (trimmed.startsWith("/api/")) {
            return "$origin$trimmed"
        }
        if (trimmed.startsWith("api/")) {
            return "$origin/$trimmed"
        }
        if (trimmed.startsWith("/")) {
            return "$origin$trimmed"
        }

        if (!fallbackEndpointPrefix.isNullOrBlank()) {
            val cleanPrefix = fallbackEndpointPrefix.trimEnd('/')
            val encodedFilename = URLEncoder.encode(trimmed, "UTF-8").replace("+", "%20")
            return "$origin$cleanPrefix/$encodedFilename"
        }

        return "$origin/$trimmed"
    }
}
