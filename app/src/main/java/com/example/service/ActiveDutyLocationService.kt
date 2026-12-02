package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.NammaNagaraDatabase
import com.example.data.local.OfflineActionEntity
import com.example.data.local.SessionStore
import com.example.data.model.LocationUpdateRequest
import com.example.data.network.ApiClientProvider
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Active-Duty-Only Foreground Location Service (Google Play & Privacy Compliant).
 * Starts ONLY when a Waste Collector explicitly starts duty, and shuts down immediately
 * when duty ends or when the user logs out.
 */
class ActiveDutyLocationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var fusedClient: FusedLocationProviderClient
    private lateinit var sessionStore: SessionStore
    private lateinit var apiProvider: ApiClientProvider
    private lateinit var database: NammaNagaraDatabase

    private var locationCallback: LocationCallback? = null

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        sessionStore = SessionStore(applicationContext)
        apiProvider = ApiClientProvider(applicationContext)
        database = NammaNagaraDatabase.getInstance(applicationContext)
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTrackingAndSelf()
            return START_NOT_STICKY
        }

        val hasLocationPermission =
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED

        if (!hasLocationPermission) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification("Active Duty — Sharing live GPS for task dispatch")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        startLocationUpdates()
        return START_STICKY
    }

    private fun startLocationUpdates() {
        if (locationCallback != null) return

        serviceScope.launch {
            val session = sessionStore.currentState()
            if (!session.isAuthenticated || session.user?.role != "driver") {
                stopTrackingAndSelf()
                return@launch
            }
            apiProvider.setServerBaseUrl(session.serverBaseUrl)
            apiProvider.setAuthToken(session.token)

            val priority = if (session.highAccuracyGps) {
                Priority.PRIORITY_HIGH_ACCURACY
            } else {
                Priority.PRIORITY_BALANCED_POWER_ACCURACY
            }

            val request = LocationRequest.Builder(priority, 20_000L)
                .setMinUpdateIntervalMillis(12_000L)
                .setMinUpdateDistanceMeters(25f)
                .build()

            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val loc = result.lastLocation ?: return
                    serviceScope.launch {
                        val current = sessionStore.currentState()
                        if (!current.isAuthenticated) {
                            stopTrackingAndSelf()
                            return@launch
                        }
                        apiProvider.setServerBaseUrl(current.serverBaseUrl)
                        apiProvider.setAuthToken(current.token)

                        val payload = LocationUpdateRequest(
                            latitude = loc.latitude,
                            longitude = loc.longitude,
                            accuracy = loc.accuracy.toDouble(),
                            speed = if (loc.hasSpeed()) loc.speed.toDouble() else null,
                            heading = if (loc.hasBearing()) loc.bearing.toDouble() else null
                        )
                        val sent = runCatching {
                            apiProvider.api().sendDriverLocation(payload).isSuccessful
                        }.getOrDefault(false)

                        if (!sent) {
                            // Deduplicated per 20-second bucket so offline pings don't flood the queue
                            val bucket = System.currentTimeMillis() / 20_000L
                            database.offlineActionDao().upsertAction(
                                OfflineActionEntity(
                                    type = "location",
                                    dedupeKey = "loc_$bucket",
                                    latitude = loc.latitude,
                                    longitude = loc.longitude,
                                    accuracy = loc.accuracy.toDouble()
                                )
                            )
                        }
                    }
                }
            }
            locationCallback = callback
            try {
                fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
            } catch (_: SecurityException) {
                stopTrackingAndSelf()
            }
        }
    }

    private fun stopTrackingAndSelf() {
        locationCallback?.let {
            runCatching { fusedClient.removeLocationUpdates(it) }
        }
        locationCallback = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        locationCallback?.let { runCatching { fusedClient.removeLocationUpdates(it) } }
        locationCallback = null
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.duty_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.duty_channel_desc)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "namma_active_duty_gps"
        const val NOTIFICATION_ID = 4201
        const val ACTION_START = "com.example.action.START_DUTY_GPS"
        const val ACTION_STOP = "com.example.action.STOP_DUTY_GPS"

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, ActiveDutyLocationService::class.java).apply {
                    action = ACTION_START
                }
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, ActiveDutyLocationService::class.java).apply {
                    action = ACTION_STOP
                }
                context.stopService(intent)
            }
        }
    }
}
