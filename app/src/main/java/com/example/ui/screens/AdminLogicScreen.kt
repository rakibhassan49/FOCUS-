package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppSettings
import com.example.data.repository.GwenCentralBrainRepository
import com.example.domain.logic.AppLogicEntry
import com.example.domain.logic.AppLogicRegistry
import com.example.domain.logic.LogicCategory
import com.example.domain.time.BangladeshTime
import com.example.ui.components.FocusOutlinedTextField
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo

@Composable
fun AdminLogicSection(
    centralRules: List<GwenCentralBrainRepository.CentralRule>,
    appSettings: AppSettings,
    hologramConfig: GwenCentralBrainRepository.HologramConfig,
    selectedLogic: AppLogicEntry?,
    onSelectLogic: (AppLogicEntry?) -> Unit,
    selectedCategory: LogicCategory? = null,
    onSelectCategory: (LogicCategory?) -> Unit = {}
) {
    val allEntries = remember(centralRules, appSettings, hologramConfig) {
        AppLogicRegistry.buildEntries(
            centralRules = centralRules,
            appSettings = appSettings,
            hologramConfig = hologramConfig
        )
    }

    if (selectedLogic != null) {
        val liveEntry = allEntries.firstOrNull { it.id == selectedLogic.id } ?: selectedLogic
        AdminLogicDetailView(entry = liveEntry)
        return
    }

    val filtered = remember(allEntries, selectedCategory) {
        if (selectedCategory == null) allEntries
        else allEntries.filter { it.category == selectedCategory }
    }

    val grouped = remember(filtered) {
        filtered.groupBy { it.category }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // শুধুমাত্র ক্যাটাগরি ফিল্টার চিপ (সার্চবার ও উপরের সারাংশ লেখা বাদ দেওয়া হয়েছে)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { onSelectCategory(null) },
                label = { Text("সব (${BangladeshTime.toBengaliDigits(allEntries.size.toString())})") },
                modifier = Modifier.testTag("admin_logic_filter_all")
            )
            LogicCategory.entries.forEach { cat ->
                val count = allEntries.count { it.category == cat }
                if (count > 0 || cat == LogicCategory.DYNAMIC_RULE) {
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { onSelectCategory(cat) },
                        label = { Text("${cat.labelBn} (${BangladeshTime.toBengaliDigits(count.toString())})") },
                        modifier = Modifier.testTag("admin_logic_filter_${cat.key.lowercase()}")
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            BoxEmptyMessage("এই ক্যাটাগরি বা সার্চে কোনো লজিক পাওয়া যায়নি।")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                grouped.forEach { (category, itemsInCat) ->
                    item(key = "hdr_${category.key}") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(category.colorHex))
                            )
                            Text(
                                text = "${category.labelBn} (${BangladeshTime.toBengaliDigits(itemsInCat.size.toString())})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(category.colorHex)
                            )
                        }
                    }

                    items(itemsInCat, key = { it.id }) { entry ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectLogic(entry) }
                                .testTag("admin_logic_item_${entry.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = entry.titleBn,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val badgeColor = if (entry.isActive) FocusIncomeGreen else FocusDangerRed
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = badgeColor.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = if (entry.isDynamic) {
                                                if (entry.isActive) "লাইভ রুল" else "বন্ধ"
                                            } else {
                                                "সক্রিয়"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = entry.shortSummaryBn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "বিস্তারিত দেখতে ক্লিক করুন →",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(entry.category.colorHex)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminLogicDetailView(entry: AppLogicEntry) {
    val accent = Color(entry.category.colorHex)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.10f)),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accent
                    ) {
                        Text(
                            text = entry.category.labelBn,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = (if (entry.isActive) FocusIncomeGreen else FocusDangerRed).copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (entry.isActive) "সক্রিয়" else "নিষ্ক্রিয়",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (entry.isActive) FocusIncomeGreen else FocusDangerRed,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = entry.titleBn,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = entry.shortSummaryBn,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        LogicDetailSectionCard(
            title = "এই লজিকের কাজ কী?",
            body = entry.purposeBn,
            accent = FocusIndigo
        )

        LogicDetailSectionCard(
            title = "বর্তমান নিয়ম / সূত্র ও মান (লাইভ)",
            body = entry.currentRuleBn,
            accent = accent
        )

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "কোথায় ব্যবহৃত হচ্ছে?",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = FocusIncomeGreen
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                entry.usedInBn.forEach { place ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = FocusIncomeGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = place,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "উৎস: ${entry.sourceLabelBn}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun LogicDetailSectionCard(
    title: String,
    body: String,
    accent: Color
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
