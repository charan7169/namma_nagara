package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.PRODUCTION_SOCKET_URL
import com.example.data.local.resolveProductionServerUrl
import io.socket.client.IO
import io.socket.client.Socket
import org.json.JSONObject

/**
 * Manages the Collector's JWT-authenticated Socket.IO connection for real-time auto-dispatch.
 * Listens for `task:assigned` events, fires a local notification, and notifies ViewModel to refresh.
 */
class CollectorSocketManager(
    private val context: Context,
    private val onTaskAssigned: (bannerMessage: String) -> Unit
) {

    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var activeServerOrigin: String? = null

    @Volatile
    private var activeToken: String? = null

    fun connectIfNeeded(serverBaseUrl: String = PRODUCTION_SOCKET_URL, token: String) {
        val origin = resolveProductionServerUrl(serverBaseUrl).ifBlank { PRODUCTION_SOCKET_URL }
        if (token.isBlank()) return

        val existing = socket
        if (existing != null && activeServerOrigin == origin && activeToken == token) {
            if (!existing.connected()) {
                runCatching { existing.connect() }
            }
            return
        }

        disconnect()
        ensureDispatchChannel()

        runCatching {
            val opts = IO.Options().apply {
                auth = mapOf("token" to token)
                extraHeaders = mapOf("Authorization" to listOf("Bearer $token"))
                reconnection = true
                reconnectionAttempts = Int.MAX_VALUE
                reconnectionDelay = 2_000L
                reconnectionDelayMax = 10_000L
                timeout = 12_000L
            }
            val client = IO.socket(origin, opts)
            client.on("task:assigned") { args ->
                val summary = parseTaskAssignedSummary(args)
                showDispatchNotification(summary.first, summary.second)
                onTaskAssigned(summary.second)
            }
            client.connect()
            socket = client
            activeServerOrigin = origin
            activeToken = token
        }
    }

    fun disconnect() {
        val current = socket
        socket = null
        activeServerOrigin = null
        activeToken = null
        if (current != null) {
            runCatching {
                current.off("task:assigned")
                current.disconnect()
                current.close()
            }
        }
    }

    private fun parseTaskAssignedSummary(args: Array<out Any?>): Pair<String, String> {
        val json = args.firstOrNull()?.let { payload ->
            when (payload) {
                is JSONObject -> payload
                is String -> runCatching { JSONObject(payload) }.getOrNull()
                else -> runCatching { JSONObject(payload.toString()) }.getOrNull()
            }
        }
        val nestedTask = json?.optJSONObject("task") ?: json
        val complaintNo = nestedTask?.optString("complaintNumber")?.takeIf { it.isNotBlank() }
            ?: json?.optString("complaintNumber")?.takeIf { it.isNotBlank() }
        val address = nestedTask?.optString("address")?.takeIf { it.isNotBlank() }
            ?: nestedTask?.optString("collectionAreaName")?.takeIf { it.isNotBlank() }
            ?: json?.optString("address")?.takeIf { it.isNotBlank() }
        val waste = nestedTask?.optString("wasteCategory")?.takeIf { it.isNotBlank() }
            ?.replace('_', ' ')

        val title = if (complaintNo != null) {
            "New Task #$complaintNo Assigned"
        } else {
            "New Collection Task Assigned"
        }
        val body = buildString {
            append(title)
            if (!waste.isNullOrBlank()) append(" • ${waste.uppercase()}")
            if (!address.isNullOrBlank()) append(" at $address")
        }
        return title to body
    }

    private fun ensureDispatchChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.dispatch_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.dispatch_channel_desc)
            }
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun showDispatchNotification(title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            DISPATCH_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(DISPATCH_NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val CHANNEL_ID = "namma_task_dispatch"
        const val DISPATCH_NOTIFICATION_ID = 4202
    }
}
