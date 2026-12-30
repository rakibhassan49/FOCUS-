package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.prospect.ProspectPriorityScoreResult
import com.example.domain.prospect.ProspectPriorityScorer
import com.example.domain.time.BangladeshTime
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusWarningAmber

/**
 * ক্লিকযোগ্য A+ / A / B / C প্রায়োরিটি গ্রেড ব্যাজ বাটন (ন্যূনতম ৪৮dp টাচ টার্গেটসহ)।
 */
@Composable
fun PriorityGradeBadgeButton(
    scoreResult: ProspectPriorityScoreResult,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeTestTag: String = "priority_grade_badge_button",
    compact: Boolean = false
) {
    val gradeLabel = if (scoreResult.isValid && scoreResult.grade != null) {
        scoreResult.grade.code
    } else "—"
    val gradeColor = if (scoreResult.isValid && scoreResult.grade != null) {
        Color(scoreResult.grade.colorHex)
    } else FocusDangerRed

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClickLabel = "প্রায়োরিটি স্কোর দেখুন", onClick = onClick)
            .testTag(badgeTestTag)
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = gradeColor.copy(alpha = 0.14f),
            border = BorderStroke(0.9.dp, gradeColor.copy(alpha = 0.55f))
        ) {
            Text(
                text = gradeLabel,
                fontSize = if (compact) 10.sp else 12.sp,
                lineHeight = if (compact) 13.sp else 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = gradeColor,
                maxLines = 1,
                modifier = Modifier.padding(
                    horizontal = if (compact) 7.dp else 10.dp,
                    vertical = if (compact) 2.dp else 5.dp
                )
            )
        }
    }
}

/**
 * প্রস্পেক্ট কার্ড ও প্রস্পেক্ট বিস্তারিত উভয় পেজের জন্য শেয়ার্ড প্রায়োরিটি স্কোর পপ-আপ ডায়ালগ।
 */
@Composable
fun PriorityScorePopupDialog(
    prospectName: String,
    scoreResult: ProspectPriorityScoreResult,
    onDismiss: () -> Unit
) {
    val gradeColor = if (scoreResult.isValid && scoreResult.grade != null) {
        Color(scoreResult.grade.colorHex)
    } else FocusDangerRed

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("priority_score_popup_dialog"),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "প্রায়োরিটি স্কোর",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (prospectName.isNotBlank()) {
                        Text(
                            text = prospectName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (scoreResult.isValid && scoreResult.grade != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = ProspectPriorityScorer.formatScoreBn(scoreResult.totalScore),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = gradeColor
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = gradeColor
                        ) {
                            Text(
                                text = scoreResult.grade.code,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "আদর্শ বয়সসীমা: ${BangladeshTime.toBengaliDigits(scoreResult.minIdealAge.toString())}–${BangladeshTime.toBengaliDigits(scoreResult.maxIdealAge.toString())} বছর",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!scoreResult.isValid) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = FocusDangerRed.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, FocusDangerRed.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = scoreResult.errorMessageBn.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = FocusDangerRed,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                } else if (scoreResult.grade != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = gradeColor.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = scoreResult.grade.titleBn,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = gradeColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ScoreBreakdownRow(
                            label = "মাসিক আয় পয়েন্ট",
                            value = ProspectPriorityScorer.formatSignedPointsBn(scoreResult.incomePoints)
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        ScoreBreakdownRow(
                            label = "বয়স পয়েন্ট",
                            value = ProspectPriorityScorer.formatSignedPointsBn(scoreResult.agePoints.toDouble()),
                            valueColor = if (scoreResult.agePoints < 0) FocusDangerRed else MaterialTheme.colorScheme.onSurface
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        ScoreBreakdownRow(
                            label = "পরিবার: ${scoreResult.familyOption.labelBn}",
                            value = ProspectPriorityScorer.formatSignedPointsBn(scoreResult.familyPoints.toDouble())
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        ScoreBreakdownRow(
                            label = "সাক্ষাৎ: ${scoreResult.meetingOption.labelBn}",
                            value = ProspectPriorityScorer.formatSignedPointsBn(scoreResult.meetingPoints.toDouble())
                        )
                    }

                    scoreResult.warningMessageBn?.let { warn ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = FocusWarningAmber.copy(alpha = 0.14f),
                            border = BorderStroke(0.8.dp, FocusWarningAmber.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = warn,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = FocusWarningAmber,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("priority_score_popup_close_button")
            ) {
                Text("ঠিক আছে", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun ScoreBreakdownRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}

/**
 * হালকা স্কেলেটন লোডার — ডেটা লোড হওয়ার সময় ফাঁকা স্ক্রিন বা ধীর স্পিনারের পরিবর্তে তাৎক্ষণিক ভিজ্যুয়াল ফিডব্যাক।
 */
@Composable
fun ProspectSkeletonList(
    count: Int = 5,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "skeleton_pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.62f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )
    val barColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        repeat(count) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .height(16.dp)
                                .width(150.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(barColor)
                        )
                        Box(
                            modifier = Modifier
                                .height(16.dp)
                                .width(64.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(barColor)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .height(13.dp)
                                .width(120.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(barColor)
                        )
                        Box(
                            modifier = Modifier
                                .height(13.dp)
                                .width(40.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(barColor)
                        )
                    }
                }
            }
        }
    }
}
