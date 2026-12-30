package com.example.ui.components

import android.os.SystemClock
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.GwenSystemState
import com.example.domain.gwen.GwenAvatarProgressionPolicy
import com.example.domain.gwen.GwenEasterEggEngine
import com.example.domain.time.BangladeshTime
import com.example.ui.theme.FocusCyan
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusPurple

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow

private val GwenGlassTextBlack = Color(0xFF111111)
private val GwenGlassBorder = Color.White.copy(alpha = 0.90f)

/**
 * উন্নত G.W.E.N প্রোফাইল কার্ড:
 * - "গোয়েন" ব্যাজে ক্লিক করলে G.W.E.N-এর পূর্ণরূপ ও অর্থ দেখাবে।
 * - ডান পাশে "IQ X" ব্যাজ দেখাবে (সফলতা/শিক্ষা % নয়)।
 * - ছবিতে ১ বার ক্লিক করলে বয়স ও জেন্ডারভিত্তিক রাগ/আবেগের প্রতিক্রিয়া ডার্ক স্ন্যাকবারে দেখাবে।
 * - ছবিতে পরপর ৩ বার ক্লিক করলে পূর্ণ স্ক্রিন (Full Screen) ছবি ওপেন হবে।
 * - কার্ডের অন্য অংশে ক্লিক করলে গোয়েনের লাইভ কথা ও দিকনির্দেশনা দেখাবে।
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GwenAvatarBadge(
    gwenState: GwenSystemState,
    onImageClick: () -> Unit = {},
    onCardClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    liveThoughtText: String = "",
    onNameClick: () -> Unit = {},
    onImageTapReaction: (() -> Unit)? = null,
    onImageTripleTapZoom: () -> Unit = onImageClick
) {
    val level = gwenState.level.toInt().coerceIn(1, 4)
    val descriptor = remember(level) { GwenAvatarProgressionPolicy.descriptorForLevel(level) }
    val iqBadgeText = remember(gwenState.iqScore) {
        GwenAvatarProgressionPolicy.formatIqBadgeTextBn(gwenState.iqScore)
    }
    val displayedThought = liveThoughtText.ifBlank {
        "গার্ডিয়ান লাইফ ইন্স্যুরেন্সে প্রতিটি সৎ প্রচেষ্টা, মনোবল ও ফলোআপ আপনাকে এগিয়ে নেবে।"
    }

    var consecutiveTaps by remember { mutableIntStateOf(0) }
    var lastTapUptimeMs by remember { mutableLongStateOf(0L) }

    val cardBrush = Brush.linearGradient(
        colors = listOf(
            FocusPurple.copy(alpha = 0.13f),
            FocusIndigo.copy(alpha = 0.08f),
            MaterialTheme.colorScheme.surface
        )
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
        border = BorderStroke(1.2.dp, Brush.linearGradient(listOf(FocusPurple.copy(alpha = 0.50f), FocusIndigo.copy(alpha = 0.35f)))),
        modifier = modifier
            .height(if (compact) 118.dp else 128.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(
                onClickLabel = "গোয়েনের কথা শুনুন",
                onClick = onCardClick
            )
            .testTag("gwen_avatar_badge")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(cardBrush)
                .padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ১-ট্যাপে প্রতিক্রিয়া ও পরপর ৩-ট্যাপে ফুল-স্ক্রিন ছবি জুম
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(if (compact) 66.dp else 72.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(
                        width = 2.dp,
                        brush = Brush.linearGradient(listOf(FocusPurple, FocusIndigo)),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .clickable(
                        onClickLabel = "গোয়েনের ছবি: ১ ট্যাপে প্রতিক্রিয়া, ৩ ট্যাপে পূর্ণ ছবি",
                        onClick = {
                            if (onImageTapReaction == null) {
                                onImageTripleTapZoom()
                            } else {
                                val now = SystemClock.uptimeMillis()
                                val nextCount = if (lastTapUptimeMs > 0L && (now - lastTapUptimeMs) <= 1400L) {
                                    consecutiveTaps + 1
                                } else {
                                    1
                                }
                                if (nextCount >= 3) {
                                    consecutiveTaps = 0
                                    lastTapUptimeMs = 0L
                                    onImageTripleTapZoom()
                                } else {
                                    consecutiveTaps = nextCount
                                    lastTapUptimeMs = now
                                    onImageTapReaction()
                                }
                            }
                        }
                    )
                    .testTag("gwen_avatar_image"),
                contentAlignment = Alignment.BottomCenter
            ) {
                Image(
                    painter = painterResource(id = descriptor.drawableRes),
                    contentDescription = "গোয়েনের ছবি (১ বার ট্যাপে প্রতিক্রিয়া, পরপর ৩ বার ট্যাপে পূর্ণ ছবি)",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                FlowRow(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // হাইলাইটেড ক্লিকেবল "গোয়েন" ব্যাজ — ট্যাপ করলে G.W.E.N পূর্ণরূপ ও অর্থ দেখাবে
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = FocusPurple.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, FocusPurple.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable(
                                onClickLabel = "গোয়েনের পূর্ণরূপ ও অর্থ দেখুন",
                                onClick = onNameClick
                            )
                            .testTag("gwen_name_identity_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = GwenAvatarProgressionPolicy.GWEN_NAME_BN,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = FocusPurple
                            )
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = "G.W.E.N পরিচয়",
                                tint = FocusPurple,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }

                    // IQ ব্যাজ ("শিক্ষা X%"-এর পরিবর্তে "IQ X")
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = FocusCyan.copy(alpha = 0.14f),
                        border = BorderStroke(0.9.dp, FocusCyan.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .testTag("gwen_iq_badge")
                    ) {
                        Text(
                            text = iqBadgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = FocusIndigo,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = FocusPurple,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = descriptor.roleTitleBn,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = FocusPurple,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    androidx.compose.animation.AnimatedContent(
                        targetState = displayedThought,
                        transitionSpec = {
                            androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)) togetherWith
                                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140))
                        },
                        label = "gwen_card_inline_thought"
                    ) { thought ->
                        Text(
                            text = thought,
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 15.5.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("gwen_card_thought_text")
                        )
                    }
                }
            }
        }
    }
}

/**
 * হলোগ্রাম বন্ধ রেখে হোমস্ক্রিন গোয়েন কার্ড চালু থাকলে গোয়েনের সব কথা, ছবি-ট্যাপ প্রতিক্রিয়া ও মেসেজ
 * স্ক্রিনে ফিক্সড বার হিসেবে নয় বরং ভাসমান স্পিচ বাবল আকারে দেখায়।
 */
@Composable
fun GwenCardFloatingSpeechBubble(
    visible: Boolean,
    message: String,
    gwenLevel: Int,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val avatarRes = remember(gwenLevel) {
        GwenAvatarProgressionPolicy.avatarDrawableForLevel(gwenLevel)
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = visible && message.isNotBlank(),
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)) +
            androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(180), initialScale = 0.88f),
        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)) +
            androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(200), targetScale = 0.90f),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.Start,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("gwen_card_floating_speech_bubble")
        ) {
            // ছোট স্পিচ বাবল লেজ (উপরে থাকা গোয়েন কার্ডের দিকে নির্দেশ করে)
            androidx.compose.foundation.Canvas(
                modifier = Modifier
                    .padding(start = 34.dp)
                    .size(width = 16.dp, height = 8.dp)
            ) {
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(0f, size.height)
                    lineTo(size.width / 2f, 0f)
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(path = path, color = Color(0xFF0F172A).copy(alpha = 0.92f))
                drawLine(
                    color = FocusPurple.copy(alpha = 0.90f),
                    start = Offset(0f, size.height),
                    end = Offset(size.width / 2f, 0f),
                    strokeWidth = 2f
                )
                drawLine(
                    color = FocusPurple.copy(alpha = 0.90f),
                    start = Offset(size.width / 2f, 0f),
                    end = Offset(size.width, size.height),
                    strokeWidth = 2f
                )
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0F172A).copy(alpha = 0.92f),
                border = BorderStroke(
                    1.2.dp,
                    Brush.linearGradient(listOf(FocusPurple, FocusCyan))
                ),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onDismiss)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = painterResource(id = avatarRes),
                        contentDescription = "গোয়েন",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .border(1.4.dp, FocusCyan.copy(alpha = 0.85f), CircleShape)
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall.copy(
                            lineHeight = 17.sp,
                            shadow = Shadow(color = Color.Black, offset = Offset(0f, 1f), blurRadius = 2f)
                        ),
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * ট্রান্সপারেন্ট ও গ্লাসি ফ্লোটিং নোটিফিকেশন/স্ন্যাকবার —
 * হালকা ফ্রস্টেড গ্লাস ব্যাকগ্রাউন্ড ও স্পষ্ট কালো ফন্ট (যাতে ব্যাকগ্রাউন্ড ও ফন্ট কখনোই এক রঙ না হয়)।
 */
@Composable
fun GwenFloatingSnackbarHost(
    hostState: SnackbarHostState,
    gwenLevel: Int,
    modifier: Modifier = Modifier
) {
    val avatarRes = remember(gwenLevel) {
        GwenAvatarProgressionPolicy.avatarDrawableForLevel(gwenLevel)
    }
    val glassBrush = remember {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.84f),
                Color(0xFFEEF2FF).copy(alpha = 0.74f),
                Color.White.copy(alpha = 0.80f)
            )
        )
    }
    SnackbarHost(
        hostState = hostState,
        modifier = modifier.testTag("gwen_floating_snackbar_host")
    ) { snackbarData ->
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White.copy(alpha = 0.22f),
            contentColor = GwenGlassTextBlack,
            shadowElevation = 6.dp,
            tonalElevation = 0.dp,
            border = BorderStroke(1.2.dp, GwenGlassBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(18.dp))
                .testTag("gwen_floating_snackbar_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassBrush)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = avatarRes),
                    contentDescription = "গোয়েন",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, FocusPurple.copy(alpha = 0.80f), CircleShape)
                )
                Text(
                    text = snackbarData.visuals.message,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = GwenGlassTextBlack,
                    modifier = Modifier.weight(1f)
                )
                snackbarData.visuals.actionLabel?.let { actionLabel ->
                    TextButton(onClick = { snackbarData.performAction() }) {
                        Text(
                            text = actionLabel,
                            color = FocusIndigo,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

/**
 * "গোয়েন" নামে ক্লিক করলে G.W.E.N-এর পূর্ণরূপ ও গার্ডিয়ান লাইফ অর্থ দেখানোর ডায়ালগ।
 */
@Composable
fun GwenIdentityDialog(
    gwenState: GwenSystemState,
    onDismiss: () -> Unit
) {
    val level = gwenState.level.toInt().coerceIn(1, 4)
    val descriptor = remember(level) { GwenAvatarProgressionPolicy.descriptorForLevel(level) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.2.dp, FocusPurple.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 430.dp)
                .testTag("gwen_identity_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(id = descriptor.drawableRes),
                        contentDescription = "গোয়েন",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, FocusPurple, CircleShape)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "গোয়েন (G.W.E.N)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = FocusPurple
                        )
                        Text(
                            text = "${descriptor.roleTitleBn} • ${GwenAvatarProgressionPolicy.formatIqBadgeTextBn(gwenState.iqScore)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = FocusPurple.copy(alpha = 0.10f),
                    border = BorderStroke(0.8.dp, FocusPurple.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = GwenAvatarProgressionPolicy.GWEN_FULL_FORM_TITLE,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = FocusIndigo
                        )
                        Text(
                            text = GwenAvatarProgressionPolicy.GWEN_MEANING_BN,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GwenPillarRow("G", "Guidance", "সঠিক দিকনির্দেশনা ও দৈনিক কর্মপরিকল্পনা")
                    GwenPillarRow("W", "Willpower", "কাজের প্রবল ইচ্ছা, সাহস ও মানসিক দৃঢ়তা")
                    GwenPillarRow("E", "Empowerment", "পেশাগত দক্ষতা ও আত্মবিশ্বাস গড়ে তোলা")
                    GwenPillarRow("N", "Nurture", "গ্রাহক ও টিম সম্পর্ক এবং ফলোআপ এগিয়ে নেওয়া")
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = FocusPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("gwen_identity_close_btn")
                ) {
                    Text("বুঝেছি", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun GwenPillarRow(
    letter: String,
    word: String,
    meaningBn: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = FocusIndigo.copy(alpha = 0.14f),
            modifier = Modifier.size(28.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = letter,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = FocusIndigo
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "$word — $meaningBn",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * ছবিতে পরপর ৩ বার ক্লিক করলে পূর্ণ স্ক্রিনে (Full Screen) ছবি দেখানোর ডায়ালগ।
 */
@Composable
fun GwenFullAvatarDialog(
    gwenState: GwenSystemState,
    onDismiss: () -> Unit
) {
    val level = gwenState.level.toInt().coerceIn(1, 4)
    val descriptor = remember(level) { GwenAvatarProgressionPolicy.descriptorForLevel(level) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("gwen_full_avatar_dialog")
        ) {
            Image(
                painter = painterResource(id = descriptor.drawableRes),
                contentDescription = "গোয়েনের পূর্ণ স্ক্রিন ছবি",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        onClickLabel = "পূর্ণ ছবি বন্ধ করুন",
                        onClick = onDismiss
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.60f)
                ) {
                    Text(
                        text = "গোয়েন • ${descriptor.roleTitleBn}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.60f))
                        .testTag("gwen_full_dialog_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "বন্ধ করুন",
                        tint = Color.White
                    )
                }
            }
        }
    }
}

/**
 * কার্ডে ক্লিক করলে গোয়েনের লাইভ বাংলা কথা ও দিকনির্দেশনার ডায়ালগ।
 */
@Composable
fun GwenEasterEggDialog(
    gwenLevel: Int,
    result: GwenEasterEggEngine.EasterEggResult,
    onDismiss: () -> Unit
) {
    val descriptor = remember(gwenLevel) { GwenAvatarProgressionPolicy.descriptorForLevel(gwenLevel) }
    val accent = if (result.isStudyingCooldown) FocusOrange else FocusPurple

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.2.dp, accent.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 420.dp)
                .testTag("gwen_easter_egg_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(id = descriptor.drawableRes),
                        contentDescription = "গোয়েন",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "গোয়েন বলছে...",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(3.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = accent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = result.stageLabelBn,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accent.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = result.reactionText,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(14.dp)
                    )
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("gwen_easter_egg_ok")
                ) {
                    Text("বুঝেছি", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

