package com.example.ui.screens.citizen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.data.model.ClaimableRewardInfo
import com.example.data.model.LeaderboardEntry
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FeedbackBanner
import com.example.ui.theme.MarigoldAmber
import com.example.ui.theme.MarigoldContainer
import com.example.ui.theme.MarigoldOnContainer
import com.example.viewmodel.CitizenUiState
import com.example.viewmodel.CitizenViewModel
import java.util.Locale

@Composable
fun ClaimCashPrizeBanner(
    reward: ClaimableRewardInfo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MarigoldContainer),
        border = BorderStroke(1.5.dp, MarigoldAmber),
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("claim_prize_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MarigoldAmber.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = "Rank 1 Cash Prize",
                    tint = MarigoldOnContainer,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Rank #1 Winner — ${reward.rewardMonth}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MarigoldOnContainer,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "You won ₹${reward.formattedPrizeAmount()}! Tap to claim your cash prize.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MarigoldOnContainer.copy(alpha = 0.9f)
                )
            }
            FilledTonalButton(
                onClick = onClick,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MarigoldAmber,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.heightIn(min = 44.dp)
            ) {
                Text("Claim", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun CashPrizeClaimDialog(
    reward: ClaimableRewardInfo,
    isClaiming: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSubmitClaim: (payoutDetails: String) -> Unit
) {
    var payoutDetails by remember(reward.rewardMonth) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isClaiming) onDismiss() },
        icon = {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MarigoldContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = "Month-end Rank 1 Trophy",
                    tint = MarigoldAmber,
                    modifier = Modifier.size(32.dp)
                )
            }
        },
        title = {
            Text(
                text = "Rank #1 Citizen Champion!",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    color = MarigoldContainer,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MarigoldAmber.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Reward Period: ${reward.rewardMonth}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MarigoldOnContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Cash Prize: ₹${reward.formattedPrizeAmount()}",
                            style = MaterialTheme.typography.titleLarge,
                            color = MarigoldOnContainer,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Text(
                    text = "You finished Rank #1 on the Namma Nagara Monthly Responsibility Leaderboard. Enter your UPI ID or payout details below to receive your cash reward.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = payoutDetails,
                    onValueChange = { payoutDetails = it },
                    label = { Text("UPI ID or Payout Details") },
                    placeholder = { Text("yourname@upi") },
                    leadingIcon = { Icon(Icons.Default.AccountBalanceWallet, contentDescription = null) },
                    singleLine = true,
                    enabled = !isClaiming,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("claim_payout_input")
                )

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmitClaim(payoutDetails) },
                enabled = !isClaiming && payoutDetails.trim().length >= 4,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("claim_prize_submit_button")
            ) {
                if (isClaiming) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Claiming...")
                } else {
                    Text("Claim Cash Prize")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isClaiming,
                modifier = Modifier.testTag("claim_prize_dismiss_button")
            ) {
                Text("Later")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CitizenLeaderboardScreen(
    currentUserId: String?,
    uiState: CitizenUiState,
    citizenViewModel: CitizenViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    LaunchedEffect(Unit) {
        citizenViewModel.loadLeaderboard()
    }

    val data = uiState.leaderboard
    val entries = remember(data, currentUserId) {
        data?.resolvedEntries(currentUserId).orEmpty()
    }
    val myRank = remember(data, currentUserId) {
        data?.resolvedCurrentUserRank(currentUserId)
    }
    val monthLabel = remember(data) {
        data?.resolvedMonthLabel() ?: "Monthly Standings"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Responsibility Leaderboard", style = MaterialTheme.typography.titleLarge)
                        Text(
                            monthLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("leaderboard_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Home")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { citizenViewModel.loadLeaderboard() },
                        modifier = Modifier.testTag("leaderboard_refresh_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh leaderboard")
                    }
                }
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    FeedbackBanner(
                        message = uiState.leaderboardError,
                        isError = true,
                        onDismiss = { citizenViewModel.loadLeaderboard() }
                    )
                    FeedbackBanner(
                        message = uiState.bannerMessage,
                        isError = false,
                        onDismiss = citizenViewModel::clearBanner
                    )
                }

                val claimable = data?.claimableReward
                if (claimable != null && !uiState.showPrizeClaimDialog) {
                    item {
                        ClaimCashPrizeBanner(
                            reward = claimable,
                            onClick = { citizenViewModel.openPrizeClaimDialog() }
                        )
                    }
                }

                item {
                    Card(
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("current_rank_summary_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EmojiEvents,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Your Current Rank",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = if (myRank != null) "#$myRank" else "Unranked",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Rank #1 at month-end earns the Namma Nagara cash prize.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }

                if (uiState.isLoadingLeaderboard && entries.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                } else if (entries.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.EmojiEvents,
                            title = "No Rankings Yet This Month",
                            subtitle = "Verify resolved reports in your neighborhood to climb the monthly leaderboard.",
                            actionLabel = "Refresh",
                            onAction = { citizenViewModel.loadLeaderboard() }
                        )
                    }
                } else {
                    item {
                        Text(
                            text = "Monthly Standings",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Strict privacy rule: render ONLY rank, avatar/initial, and name (never complaint counts)
                    items(entries, key = { "${it.rank}_${it.resolvedId()}_${it.name}" }) { entry ->
                        LeaderboardRankRow(
                            entry = entry,
                            serverBaseUrl = citizenViewModel.repository.apiProvider.getServerBaseUrl(),
                            imageLoader = citizenViewModel.repository.apiProvider.authenticatedImageLoader
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LeaderboardRankRow(
    entry: LeaderboardEntry,
    serverBaseUrl: String,
    imageLoader: coil.ImageLoader
) {
    val isTopThree = entry.rank in 1..3
    val medalColor = when (entry.rank) {
        1 -> Color(0xFFD97706)
        2 -> Color(0xFF64748B)
        3 -> Color(0xFFB45309)
        else -> MaterialTheme.colorScheme.primary
    }
    val containerColor = if (entry.isCurrentUser) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val border = if (entry.isCurrentUser) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else if (entry.rank == 1) {
        BorderStroke(1.5.dp, MarigoldAmber.copy(alpha = 0.7f))
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("leaderboard_row_${entry.rank}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = if (isTopThree) medalColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.widthIn(min = 44.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "#${entry.rank}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isTopThree) medalColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LeaderboardAvatar(
                name = entry.name,
                avatarUrl = entry.avatarUrl,
                serverBaseUrl = serverBaseUrl,
                imageLoader = imageLoader,
                highlight = entry.isCurrentUser
            )

            Text(
                text = entry.name.ifBlank { "Citizen" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (entry.isCurrentUser || entry.rank == 1) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (entry.isCurrentUser) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "YOU",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            } else if (entry.rank == 1) {
                Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = "Rank 1",
                    tint = MarigoldAmber,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun LeaderboardAvatar(
    name: String,
    avatarUrl: String?,
    serverBaseUrl: String,
    imageLoader: coil.ImageLoader,
    highlight: Boolean
) {
    val initial = name.trim().take(1).uppercase(Locale.getDefault()).ifBlank { "C" }
    val resolvedUrl = remember(avatarUrl, serverBaseUrl) {
        val raw = avatarUrl?.trim().orEmpty()
        if (raw.isBlank()) ""
        else com.example.data.network.PhotoUrlResolver.resolve(serverBaseUrl, raw)
    }

    val bg = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer
    val fg = if (highlight) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer

    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        if (resolvedUrl.isNotBlank()) {
            SubcomposeAsyncImage(
                model = resolvedUrl,
                imageLoader = imageLoader,
                contentDescription = "$name avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                error = {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text(initial, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = fg)
                    }
                }
            )
        } else {
            Text(
                text = initial,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = fg
            )
        }
    }
}
