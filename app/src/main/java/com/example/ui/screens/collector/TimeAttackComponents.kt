package com.example.ui.screens.collector

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DisposalWindowInfo
import com.example.data.model.TaskTimeAttack
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Formats non-negative seconds as HH:MM:SS (e.g. 00:44:59).
 */
fun formatCountdownHms(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hours = safe / 3600L
    val minutes = (safe % 3600L) / 60L
    val seconds = safe % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}

/**
 * Parses an ISO-8601 UTC / offset timestamp string into epoch millis safely on API 24+.
 */
fun parseIsoDeadlineMillis(deadlineAt: String?): Long? {
    val raw = deadlineAt?.trim()?.takeIf { it.isNotBlank() } ?: return null
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'"
    )
    for (pattern in patterns) {
        val parsed = runCatching {
            SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(raw)?.time
        }.getOrNull()
        if (parsed != null) return parsed
    }
    return null
}

/**
 * Computes live remaining seconds using remainingSeconds anchored to fetch time when available,
 * or deadlineAt against nowMs. Anchoring remainingSeconds avoids device clock skew while
 * deadlineAt handles re-hydration cleanly.
 */
fun computeRemainingSeconds(
    deadlineAt: String?,
    fallbackRemainingSeconds: Int,
    fetchedAtMs: Long,
    nowMs: Long
): Long {
    val deadlineMs = parseIsoDeadlineMillis(deadlineAt)
    val elapsedSinceFetchSec = ((nowMs - fetchedAtMs) / 1000L).coerceAtLeast(0L)
    return when {
        fallbackRemainingSeconds > 0 -> (fallbackRemainingSeconds.toLong() - elapsedSinceFetchSec).coerceAtLeast(0L)
        deadlineMs != null -> ((deadlineMs - nowMs) / 1000L).coerceAtLeast(0L)
        else -> 0L
    }
}

/**
 * Returns the seconds to display for a Time Attack task:
 * - When timerPaused is true (queued upcoming task), returns the full target duration without ticking down.
 * - When active (timerPaused == false), computes live remaining seconds.
 */
fun resolveTimeAttackDisplaySeconds(
    timeAttack: TaskTimeAttack,
    fetchedAtMs: Long,
    nowMs: Long
): Long {
    if (timeAttack.timerPaused) {
        return when {
            timeAttack.targetSeconds > 0 -> timeAttack.targetSeconds.toLong()
            timeAttack.targetMinutes > 0 -> timeAttack.targetMinutes.toLong() * 60L
            else -> timeAttack.remainingSeconds.toLong().coerceAtLeast(0L)
        }
    }
    return computeRemainingSeconds(
        deadlineAt = timeAttack.deadlineAt,
        fallbackRemainingSeconds = timeAttack.remainingSeconds,
        fetchedAtMs = fetchedAtMs,
        nowMs = nowMs
    )
}

private fun timeAttackTierLabel(tier: String): String = when (tier.trim().lowercase()) {
    "small" -> "SMALL TIER"
    "heavy_hazardous" -> "HEAVY / HAZARDOUS"
    else -> "MEDIUM TIER"
}

@Composable
fun TimeAttackCountdownCard(
    timeAttack: TaskTimeAttack,
    fetchedAtMs: Long,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isPaused = timeAttack.timerPaused
    var nowMs by remember(timeAttack.deadlineAt, timeAttack.remainingSeconds, fetchedAtMs, isPaused) {
        mutableLongStateOf(System.currentTimeMillis())
    }

    LaunchedEffect(timeAttack.deadlineAt, timeAttack.remainingSeconds, fetchedAtMs, isPaused) {
        if (isPaused) return@LaunchedEffect
        while (true) {
            nowMs = System.currentTimeMillis()
            val rem = computeRemainingSeconds(
                deadlineAt = timeAttack.deadlineAt,
                fallbackRemainingSeconds = timeAttack.remainingSeconds,
                fetchedAtMs = fetchedAtMs,
                nowMs = nowMs
            )
            if (rem <= 0L) break
            delay(1000L)
        }
    }

    val displaySec = resolveTimeAttackDisplaySeconds(
        timeAttack = timeAttack,
        fetchedAtMs = fetchedAtMs,
        nowMs = nowMs
    )
    val formatted = formatCountdownHms(displaySec)
    val isExpired = !isPaused && displaySec <= 0L
    val isUrgent = !isPaused && displaySec in 1L..599L

    val containerColor = when {
        isPaused -> StatusInfoContainer
        isExpired -> StatusDangerContainer
        isUrgent -> StatusWarningContainer
        else -> StatusSuccessContainer
    }
    val accentColor = when {
        isPaused -> StatusInfo
        isExpired -> StatusDanger
        isUrgent -> StatusWarning
        else -> StatusSuccess
    }

    Surface(
        color = containerColor,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag(if (isPaused) "time_attack_paused_card" else "time_attack_countdown_card")
    ) {
        if (compact) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = when {
                                isPaused -> Icons.Default.PauseCircleOutline
                                isExpired -> Icons.Default.TimerOff
                                else -> Icons.Default.Timer
                            },
                            contentDescription = if (isPaused) "Time Attack paused" else "Time Attack timer",
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isExpired) "00:00:00" else formatted,
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                        Text(
                            text = "• ${timeAttackTierLabel(timeAttack.tier)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor.copy(alpha = 0.9f)
                        )
                    }
                    if (timeAttack.potentialBonusPoints > 0) {
                        Surface(
                            color = accentColor,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = if (isExpired) "Bonus Missed" else "+${timeAttack.potentialBonusPoints} Bonus Pts",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                if (isPaused) {
                    Text(
                        text = "Queued (Starts when active)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                isPaused -> Icons.Default.PauseCircleOutline
                                isExpired -> Icons.Default.TimerOff
                                else -> Icons.Default.Bolt
                            },
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isPaused) {
                                "QUEUED • ${timeAttackTierLabel(timeAttack.tier)}"
                            } else {
                                "TIME ATTACK • ${timeAttackTierLabel(timeAttack.tier)}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                    }
                    if (timeAttack.potentialBonusPoints > 0) {
                        Surface(
                            color = accentColor,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "+${timeAttack.potentialBonusPoints} Bonus Pts",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = formatted,
                            style = MaterialTheme.typography.headlineMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            color = accentColor
                        )
                        Text(
                            text = when {
                                isPaused -> "Queued (Starts when active) • Full target: ${timeAttack.targetMinutes} min"
                                isExpired -> "Time Attack bonus window expired — still complete collection promptly."
                                else -> "Target: ${timeAttack.targetMinutes} min • Disposal window after pickup: ${timeAttack.disposalWindowMinutes} min"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = accentColor.copy(alpha = 0.92f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WasteDisposalCountdownCard(
    disposalWindow: DisposalWindowInfo,
    bonusAwarded: Int?,
    receivedAtMs: Long,
    onNavigate: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fallbackSec = (disposalWindow.windowMinutes * 60).coerceAtLeast(0)
    var nowMs by remember(disposalWindow.deadlineAt, disposalWindow.windowMinutes, receivedAtMs) {
        mutableLongStateOf(System.currentTimeMillis())
    }

    LaunchedEffect(disposalWindow.deadlineAt, disposalWindow.windowMinutes, receivedAtMs) {
        while (true) {
            nowMs = System.currentTimeMillis()
            val rem = computeRemainingSeconds(
                deadlineAt = disposalWindow.deadlineAt,
                fallbackRemainingSeconds = fallbackSec,
                fetchedAtMs = receivedAtMs,
                nowMs = nowMs
            )
            if (rem <= 0L) break
            delay(1000L)
        }
    }

    val remainingSec = computeRemainingSeconds(
        deadlineAt = disposalWindow.deadlineAt,
        fallbackRemainingSeconds = fallbackSec,
        fetchedAtMs = receivedAtMs,
        nowMs = nowMs
    )
    val formatted = formatCountdownHms(remainingSec)

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = modifier
            .fillMaxWidth()
            .testTag("waste_disposal_countdown_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFFB45309), Color(0xFF92400E))
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Default.LocalShipping,
                            contentDescription = null,
                            tint = Color(0xFFFEF3C7)
                        )
                        Text(
                            text = "Navigate to Waste Disposal Area",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Dismiss disposal countdown",
                            tint = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }

                if (bonusAwarded != null && bonusAwarded > 0) {
                    Surface(
                        color = Color(0xFF16A34A),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Default.EmojiEvents,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "+$bonusAwarded Time Attack Bonus Points Awarded!",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = disposalWindow.targetLabel.ifBlank { "Designated Waste Disposal Facility" },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFFEF3C7)
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "%.5f, %.5f • %d min window",
                                disposalWindow.latitude,
                                disposalWindow.longitude,
                                disposalWindow.windowMinutes
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    Surface(
                        color = Color.Black.copy(alpha = 0.28f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = formatted,
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Button(
                    onClick = onNavigate,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF92400E)
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("navigate_waste_disposal_button")
                ) {
                    Icon(Icons.Default.Navigation, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Open Disposal Area in Google Maps", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
