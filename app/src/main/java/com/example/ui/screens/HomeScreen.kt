package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.GwenSystemState
import com.example.data.model.Prospect
import com.example.domain.followup.FollowUpLogic
import com.example.domain.permissions.FocusPermissionType
import com.example.domain.permissions.SmartPermissionState
import com.example.domain.phone.BdPhoneUtils
import com.example.domain.time.BangladeshTime
import com.example.ui.components.GwenAvatarBadge
import com.example.ui.components.ProspectSkeletonList
import com.example.ui.components.SmartPermissionBanner
import com.example.ui.components.UnifiedProspectCard
import com.example.ui.theme.FocusIncomeGreen

@Composable
fun HomeScreen(
    prospects: List<Prospect>,
    searchQuery: String,
    onProspectClick: (Prospect) -> Unit,
    onCallRequested: (Prospect) -> Unit,
    smartPermissionState: SmartPermissionState? = null,
    onAllowPermission: (FocusPermissionType) -> Unit = {},
    onDismissPermissionBanner: () -> Unit = {},
    tomorrowCycleBannerBn: String = "",
    showHomeGwenCard: Boolean = false,
    gwenState: GwenSystemState = GwenSystemState(),
    gwenLiveThought: String = "",
    onGwenCardClick: () -> Unit = {},
    onGwenNameClick: () -> Unit = {},
    onGwenImageTapReaction: (() -> Unit)? = null,
    onGwenImageClick: () -> Unit = {},
    belowGwenCardSlot: @Composable () -> Unit = {},
    agentAge: Int = 0,
    isLoading: Boolean = false,
    initialFollowUpCountFallback: Int? = null,
    initialTotalProspectCountFallback: Int? = null
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var debouncedQuery by remember { mutableStateOf(searchQuery) }
    LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank()) {
            debouncedQuery = ""
        } else {
            delay(250L)
            debouncedQuery = searchQuery
        }
    }
    val todayDate = remember { BangladeshTime.todayDate() }

    val filteredProspects = remember(prospects, debouncedQuery) {
        val q = debouncedQuery.trim()
        if (q.isEmpty()) {
            prospects
        } else {
            prospects.filter { p ->
                p.namePrimary.contains(q, ignoreCase = true) ||
                    p.nameSecondary.contains(q, ignoreCase = true) ||
                    BdPhoneUtils.matchesSearch(p.phones.ifEmpty { p.normalizedPhones }, q)
            }
        }
    }

    val followUpPairs = remember(filteredProspects, todayDate) {
        filteredProspects.mapNotNull { p ->
            val eval = FollowUpLogic.evaluate(p, todayDate)
            if (eval.isDueToday) p to eval.isCompletedToday else null
        }.sortedBy { it.second } // Pending follow-ups first, completed today below until midnight
    }

    var visibleFollowUpCount by remember { mutableIntStateOf(10) }
    var visibleAllCount by remember { mutableIntStateOf(10) }
    LaunchedEffect(debouncedQuery) {
        visibleFollowUpCount = 10
        visibleAllCount = 10
    }

    val allSorted = remember(filteredProspects) {
        filteredProspects.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }

    val shownFollowUps = remember(followUpPairs, visibleFollowUpCount) {
        followUpPairs.take(visibleFollowUpCount)
    }

    val shownAll = remember(allSorted, visibleAllCount) {
        allSorted.take(visibleAllCount)
    }

    // প্রথম ১০টি সাথে সাথে দেখানোর পর কোনো বাটন ছাড়াই বাকিগুলো ধাপে ধাপে স্বয়ংক্রিয়ভাবে লোড হবে
    LaunchedEffect(followUpPairs.size, debouncedQuery) {
        while (visibleFollowUpCount < followUpPairs.size) {
            delay(if (visibleFollowUpCount <= 10) 450L else 120L)
            visibleFollowUpCount = (visibleFollowUpCount + 20).coerceAtMost(followUpPairs.size)
        }
    }
    LaunchedEffect(allSorted.size, debouncedQuery) {
        while (visibleAllCount < allSorted.size) {
            delay(if (visibleAllCount <= 10) 550L else 120L)
            visibleAllCount = (visibleAllCount + 20).coerceAtMost(allSorted.size)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (showHomeGwenCard) {
            GwenAvatarBadge(
                gwenState = gwenState,
                compact = true,
                liveThoughtText = gwenLiveThought,
                onImageClick = onGwenImageClick,
                onCardClick = onGwenCardClick,
                onNameClick = onGwenNameClick,
                onImageTapReaction = onGwenImageTapReaction,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("home_gwen_card")
            )
            belowGwenCardSlot()
        }

        if (tomorrowCycleBannerBn.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = FocusIncomeGreen.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, FocusIncomeGreen.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("home_tomorrow_cycle_banner")
            ) {
                Text(
                    text = tomorrowCycleBannerBn,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = FocusIncomeGreen,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        if (smartPermissionState != null && smartPermissionState.shouldShowBanner) {
            SmartPermissionBanner(
                state = smartPermissionState,
                onAllowClick = onAllowPermission,
                onLaterClick = onDismissPermissionBanner,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                modifier = Modifier.testTag("home_tab_followup"),
                text = {
                    val badgeCount = if (debouncedQuery.isBlank() && initialFollowUpCountFallback != null) {
                        initialFollowUpCountFallback
                    } else {
                        followUpPairs.size
                    }
                    Text(
                        text = "ফলোআপ (${BangladeshTime.toBengaliDigits(badgeCount.toString())})",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                modifier = Modifier.testTag("home_tab_all"),
                text = {
                    val totalBadge = if (debouncedQuery.isBlank() && initialTotalProspectCountFallback != null) {
                        initialTotalProspectCountFallback
                    } else {
                        allSorted.size
                    }
                    Text(
                        text = "সকল প্রস্পেক্ট (${BangladeshTime.toBengaliDigits(totalBadge.toString())})",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
        }

        if (isLoading && prospects.isEmpty()) {
            ProspectSkeletonList(count = 5)
        } else if (selectedTab == 0) {
            if (followUpPairs.isEmpty()) {
                if (debouncedQuery.isNotBlank()) {
                    HomeEmptyState(
                        icon = Icons.Outlined.Search,
                        title = "খুঁজে পাওয়া যায়নি",
                        subtitle = "'${debouncedQuery.trim()}' নামে বা নাম্বারে আজকের কোনো ফলোআপ নেই।"
                    )
                } else {
                    HomeEmptyState(
                        icon = Icons.Outlined.EventAvailable,
                        title = "আজকের কোনো ফলোআপ বাকি নেই",
                        subtitle = "নিচের 'যুক্ত করুন' বাটনে নতুন প্রস্পেক্ট যোগ করুন অথবা ফলোআপ তারিখ আজকের দিনে সেট করুন।"
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(shownFollowUps, key = { it.first.id }) { (prospect, completedToday) ->
                        UnifiedProspectCard(
                            prospect = prospect,
                            isFollowUpCompletedToday = completedToday,
                            onCardClick = { onProspectClick(prospect) },
                            onCallRequested = onCallRequested,
                            agentAge = agentAge
                        )
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        } else {
            if (allSorted.isEmpty()) {
                if (debouncedQuery.isNotBlank()) {
                    HomeEmptyState(
                        icon = Icons.Outlined.Search,
                        title = "কোনো প্রস্পেক্ট মেলেনি",
                        subtitle = "'${debouncedQuery.trim()}' দিয়ে কোনো নাম বা মোবাইল নাম্বার পাওয়া যায়নি।"
                    )
                } else {
                    HomeEmptyState(
                        icon = Icons.Outlined.PeopleOutline,
                        title = "কোনো প্রস্পেক্ট পাওয়া যায়নি",
                        subtitle = "নিচের 'যুক্ত করুন' বাটনে ক্লিক করে প্রথম প্রস্পেক্ট যুক্ত করুন।"
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(shownAll, key = { it.id }) { prospect ->
                        UnifiedProspectCard(
                            prospect = prospect,
                            isFollowUpCompletedToday = false,
                            onCardClick = { onProspectClick(prospect) },
                            onCallRequested = onCallRequested,
                            agentAge = agentAge
                        )
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        }
    }
}

@Composable
private fun HomeEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
            modifier = Modifier.height(56.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
