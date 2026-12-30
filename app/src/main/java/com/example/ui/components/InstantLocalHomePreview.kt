package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.LocalStartupSnapshot
import com.example.domain.followup.FollowUpLogic
import com.example.domain.navigation.BottomNavConfig
import com.example.domain.time.BangladeshTime

/**
 * অ্যাপ চালুর প্রথম ফ্রেমেই (< ৫ মিলিসেকেন্ডে) আলাদা লোকাল স্টোরেজ থেকে দেখানো হোমস্ক্রিন।
 * এটি মূল হোমস্ক্রিনের হুবহু একই হেডার (FocusCommandHeader), একই দুটি ট্যাব
 * ("ফলোআপ (X)" এবং "সকল প্রস্পেক্ট (Y)"), একই প্রস্পেক্ট কার্ড এবং একই বটম নেভিগেশন বার দেখায় —
 * কোনো অতিরিক্ত হেডার, নাম/চেক-ইন ব্যানার বা মেট্রিক কার্ড ছাড়াই।
 */
@Composable
fun InstantLocalHomePreview(
    snapshot: LocalStartupSnapshot,
    modifier: Modifier = Modifier
) {
    val todayDate = remember { BangladeshTime.todayDate() }
    val todayIso = remember(todayDate) { BangladeshTime.formatDateIso(todayDate) }
    val followUpCountToday = remember(snapshot, todayIso) {
        snapshot.effectiveFollowUpCountToday(todayIso)
    }
    val followUpsToday = remember(snapshot, todayIso) {
        snapshot.effectiveFollowUpsToday(todayIso).take(10)
    }
    val bottomBarOptions = remember(snapshot.customBottomNavRoutes, snapshot.isAdmin) {
        BottomNavConfig.resolveOptions(snapshot.customBottomNavRoutes, snapshot.isAdmin)
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("instant_local_home_preview"),
        bottomBar = {
            NavigationBar {
                bottomBarOptions.forEach { option ->
                    NavigationBarItem(
                        selected = option.route == "home",
                        onClick = {},
                        icon = { Icon(option.icon, contentDescription = option.label) },
                        label = {
                            Text(
                                text = option.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
        }
    ) { innerScaffoldPadding ->
        val bottomBarInset = innerScaffoldPadding.calculateBottomPadding()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = bottomBarInset)
                .consumeWindowInsets(PaddingValues(bottom = bottomBarInset))
        ) {
            // মূল অ্যাপের হুবহু একই হেডার (FOCUS লোগো, সার্চ, নোটিফিকেশন ও মেনু আইকন)
            FocusCommandHeader(
                unreadNotificationCount = 0,
                isSearchExpanded = false,
                searchQuery = "",
                isOnline = true,
                onSearchToggle = {},
                onSearchQueryChange = {},
                onLogoClick = {},
                onNotificationClick = {},
                onMenuClick = {}
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .consumeWindowInsets(WindowInsets.statusBars)
            ) {
                // মূল অ্যাপের হুবহু একই দুটি ট্যাব: ফলোআপ (X) ও সকল প্রস্পেক্ট (Y)
                TabRow(selectedTabIndex = 0) {
                    Tab(
                        selected = true,
                        onClick = {},
                        modifier = Modifier.testTag("home_tab_followup"),
                        text = {
                            Text(
                                text = "ফলোআপ (${BangladeshTime.toBengaliDigits(followUpCountToday.toString())})",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    )
                    Tab(
                        selected = false,
                        onClick = {},
                        modifier = Modifier.testTag("home_tab_all"),
                        text = {
                            Text(
                                text = "সকল প্রস্পেক্ট (${BangladeshTime.toBengaliDigits(snapshot.totalProspectCount.toString())})",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    )
                }

                if (followUpsToday.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.EventAvailable,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "আজকের কোনো ফলোআপ বাকি নেই",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(
                            followUpsToday,
                            key = { it.id.ifBlank { it.namePrimary + it.hashCode() } }
                        ) { p ->
                            val eval = FollowUpLogic.evaluate(p, todayDate)
                            UnifiedProspectCard(
                                prospect = p,
                                isFollowUpCompletedToday = eval.isCompletedToday,
                                onCardClick = {},
                                onCallRequested = {},
                                agentAge = snapshot.age.toInt()
                            )
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }
            }
        }
    }
}
