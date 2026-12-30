package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.GwenSystemState
import com.example.data.model.Prospect
import com.example.domain.gwen.AppStateRegistry
import com.example.domain.gwen.GwenAvatarProgressionPolicy
import com.example.domain.gwen.GwenLocalBrainStore
import com.example.domain.gwen.GwenMoodAndDedupRules
import com.example.domain.gwen.GwenMoodEngine
import com.example.domain.gwen.GwenSpeechLinkResolver
import com.example.domain.gwen.GwenTapPhrase
import com.example.domain.time.BangladeshTime
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * ভবিষ্যতে Rive/Spine অ্যানিমেশনে সহজে বদল করার জন্য স্প্রাইট রেজলভার ইন্টারফেস।
 */
interface GwenSpriteProvider {
    fun drawableForMood(mood: GwenMoodEngine.GwenMood, level: Int): Int
}

object StaticPngGwenSpriteProvider : GwenSpriteProvider {
    override fun drawableForMood(mood: GwenMoodEngine.GwenMood, level: Int): Int {
        return GwenMoodEngine.drawableForMood(mood)
    }
}

private val HoloElectricBlue = Color(0xFF38BDF8)
private val HoloNeonPurple = Color(0xFFA855F7)
private val HoloManaMagenta = Color(0xFFE879F9)
private val HoloManaViolet = Color(0xFFC026D3)
private val HoloAngryRed = Color(0xFFEF4444)
private val HoloDeepRed = Color(0xFFB91C1C)

/**
 * ফুল-স্ক্রিন স্মার্ট ভাসমান হলোগ্রাম গোয়েন (G.W.E.N) সহচর:
 * - সম্পূর্ণ টাচ-পাসথ্রু: রুট কনটেইনারে কোনো pointerInput নেই, তাই অ্যাপের কোনো বাটন/স্ক্রিন ব্লক হয় না।
 * - স্থায়ী মেমোরি ও অ্যান্টি-রিপিটিশন (`GwenLocalBrainStore` + `SharedPreferences("focus_gwen_memory")`)।
 * - ১–২ ট্যাপ: CURIOUS (বাউন্স), ৩–৫: PLAYFUL (ছোট জাম্প), ৬–৯: ANNOYED (ঝাঁকুনি + লাল আভা), ১০+: SULKY (ঝাঁকুনি + হালকা নুইয়ে পড়া + লাল পালসিং)।
 * - ১০+ মিনিট বিরতির পর ফিরলে আলাদা প্রতিক্রিয়া, ড্র্যাগ-ড্রপ ও অটো-ডজে জীবন্ত সংলাপ, ফলোআপ শেষ হলে শান্ত হয়ে সায়ান/নীল আলোয় ফিরে আসা।
 * - প্রতিটি স্পর্শে হালকা Haptic feedback।
 * - চরিত্রের আকার ১.৫ গুণ (123dp x 159dp), প্রজেক্টর বেস রিং অপরিবর্তিত (74dp x 22dp), কোনো বয়স লেখা নেই।
 */
@Composable
fun HologramGwenOverlay(
    gwenState: GwenSystemState,
    moodState: GwenMoodEngine.MoodState,
    userName: String,
    userGender: String,
    dueFollowUpCount: Int,
    addedTodayCount: Int,
    liteMode: Boolean,
    activeRoute: String = "home",
    tapPhrases: List<GwenTapPhrase> = emptyList(),
    externalTapNonce: Int = 0,
    externalTapPos: Offset? = null,
    calmDownNonce: Int = 0,
    externalMessageText: String = "",
    externalMessageNonce: Int = 0,
    isCheckedIn: Boolean = true,
    iqScore: Double = 0.0,
    gwenAgeYears: Int = GwenAvatarProgressionPolicy.BASE_AGE_YEARS,
    ownProspects: List<Prospect> = emptyList(),
    scaleFactor: Float = 1.0f,
    hologramConfig: com.example.data.repository.GwenCentralBrainRepository.HologramConfig =
        com.example.data.repository.GwenCentralBrainRepository.HologramConfig(),
    spriteProvider: GwenSpriteProvider = StaticPngGwenSpriteProvider,
    introDelayMs: Long = 10_000L,
    skipIntroAnimation: Boolean = false,
    onSpamTapCountChanged: (Int) -> Unit = {},
    onNavigateAction: (targetRoute: String, targetId: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val brainStore = remember(context) { GwenLocalBrainStore.getInstance(context) }
    val memoryState by brainStore.memory.collectAsState()
    val posPrefs = remember(context) {
        context.applicationContext.getSharedPreferences("focus_gwen_hologram_pos", android.content.Context.MODE_PRIVATE)
    }

    val level = gwenState.level.toInt().coerceIn(1, 4)
    val magicProfile = remember(gwenAgeYears, iqScore) {
        GwenMoodAndDedupRules.computeMagicGlowProfile(gwenAgeYears, iqScore)
    }
    val registeredBounds by AppStateRegistry.interactiveBounds.collectAsState()

    var activeMood by remember(moodState.mood) {
        val persistedMood = if (GwenLocalBrainStore.isRedGlowMood(memoryState.currentMood, memoryState.tapStreak)) {
            runCatching { GwenMoodEngine.GwenMood.valueOf(memoryState.currentMood) }.getOrDefault(moodState.mood)
        } else {
            moodState.mood
        }
        mutableStateOf(persistedMood)
    }
    var bubbleVisible by remember { mutableStateOf(false) }
    var bubbleText by remember { mutableStateOf("") }
    var bubbleTargetRoute by remember { mutableStateOf("") }
    var bubbleTargetId by remember { mutableStateOf("") }
    var bubbleTriggerToken by remember { mutableIntStateOf(0) }
    var lastBubbleShownMs by remember { mutableLongStateOf(0L) }
    var tapStreak by remember { mutableIntStateOf(memoryState.tapStreak) }
    var lastLocalInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var lastAutoDodgeBubbleMs by remember { mutableLongStateOf(0L) }
    var hasShownIdleSilenceHint by remember { mutableStateOf(false) }
    var lastCalmDownHandled by remember { mutableIntStateOf(calmDownNonce) }
    var lastExternalMessageHandled by remember { mutableIntStateOf(externalMessageNonce) }

    var introVisible by remember(skipIntroAnimation) { mutableStateOf(skipIntroAnimation) }
    val projectorSlideOffset = remember(skipIntroAnimation) { Animatable(if (skipIntroAnimation) 0f else 1f) }
    val discEntryAlpha = remember(skipIntroAnimation) { Animatable(if (skipIntroAnimation) 1f else 0f) }
    val beamRevealProgress = remember(skipIntroAnimation) { Animatable(if (skipIntroAnimation) 1f else 0f) }
    val gwenMaterializeAlpha = remember(skipIntroAnimation) { Animatable(if (skipIntroAnimation) 1f else 0f) }

    LaunchedEffect(skipIntroAnimation, introDelayMs) {
        if (skipIntroAnimation) {
            introVisible = true
            projectorSlideOffset.snapTo(0f)
            discEntryAlpha.snapTo(1f)
            beamRevealProgress.snapTo(1f)
            gwenMaterializeAlpha.snapTo(1f)
            return@LaunchedEffect
        }
        introVisible = false
        projectorSlideOffset.snapTo(1f)
        discEntryAlpha.snapTo(0f)
        beamRevealProgress.snapTo(0f)
        gwenMaterializeAlpha.snapTo(0f)
        delay(introDelayMs.coerceAtLeast(0L))
        introVisible = true
        launch {
            discEntryAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
            )
        }
        projectorSlideOffset.animateTo(
            targetValue = 0f,
            animationSpec = tween(
                durationMillis = 920,
                easing = CubicBezierEasing(0.16f, 0.84f, 0.24f, 1.0f)
            )
        )
        delay(45L)
        beamRevealProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 660,
                easing = CubicBezierEasing(0.20f, 0.80f, 0.28f, 1.0f)
            )
        )
        delay(40L)
        gwenMaterializeAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 760,
                easing = CubicBezierEasing(0.18f, 0.82f, 0.26f, 1.0f)
            )
        )
    }

    // টাচ অ্যানিমেশন স্টেট (বাউন্স, জাম্প, ঝাঁকুনি, অভিমানী নুয়ে পড়া)
    val touchScale = remember { Animatable(1f) }
    val touchJumpY = remember { Animatable(0f) }
    val touchShakeX = remember { Animatable(0f) }
    val sulkyDroopY by animateFloatAsState(
        targetValue = if (activeMood == GwenMoodEngine.GwenMood.SULKY) 6f else 0f,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "gwen_sulky_droop"
    )
    val sulkyTiltDeg by animateFloatAsState(
        targetValue = if (activeMood == GwenMoodEngine.GwenMood.SULKY) -4.5f else 0f,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "gwen_sulky_tilt"
    )

    val isRedGlowActive = GwenMoodEngine.isRedProjectionMood(activeMood) || tapStreak >= 6

    // সাধারণত সায়ান/নীল-বেগুনি, রাগ বা অভিমানে স্মুথলি লাল প্রজেকশন আলোয় রূপান্তর
    val glowPrimaryColor by animateColorAsState(
        targetValue = if (isRedGlowActive) HoloAngryRed else HoloElectricBlue,
        animationSpec = tween(durationMillis = if (isRedGlowActive) 450 else 1100, easing = FastOutSlowInEasing),
        label = "gwen_glow_primary"
    )
    val glowSecondaryColor by animateColorAsState(
        targetValue = if (isRedGlowActive) HoloDeepRed else HoloNeonPurple,
        animationSpec = tween(durationMillis = if (isRedGlowActive) 450 else 1100, easing = FastOutSlowInEasing),
        label = "gwen_glow_secondary"
    )

    fun triggerTouchAnimation(mood: GwenMoodEngine.GwenMood) {
        if (liteMode) return
        coroutineScope.launch {
            when (mood) {
                GwenMoodEngine.GwenMood.PLAYFUL -> {
                    touchJumpY.snapTo(0f)
                    touchJumpY.animateTo(-18f, tween(130, easing = FastOutSlowInEasing))
                    touchJumpY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
                }
                GwenMoodEngine.GwenMood.ANNOYED,
                GwenMoodEngine.GwenMood.SULKY,
                GwenMoodEngine.GwenMood.ANGRY -> {
                    val amp = if (mood == GwenMoodEngine.GwenMood.SULKY) 12f else 8f
                    touchShakeX.snapTo(0f)
                    touchShakeX.animateTo(-amp, tween(55))
                    touchShakeX.animateTo(amp, tween(65))
                    touchShakeX.animateTo(-amp * 0.7f, tween(60))
                    touchShakeX.animateTo(amp * 0.5f, tween(55))
                    touchShakeX.animateTo(0f, tween(60))
                }
                else -> {
                    // CURIOUS / PROUD / HAPPY / NORMAL -> হালকা বাউন্স
                    touchScale.snapTo(0.92f)
                    touchScale.animateTo(1.07f, tween(130, easing = FastOutSlowInEasing))
                    touchScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
                }
            }
        }
    }

    fun showBubble(
        mood: GwenMoodEngine.GwenMood,
        text: String,
        targetRoute: String = "",
        targetId: String = ""
    ) {
        val clean = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(text)
        if (clean.isBlank()) return
        activeMood = mood
        bubbleText = clean
        bubbleTargetRoute = targetRoute.trim()
        bubbleTargetId = targetId.trim()
        bubbleVisible = true
        bubbleTriggerToken += 1
        lastBubbleShownMs = System.currentTimeMillis()
    }

    // ব্যবহারকারী কল/ফলোআপ/টাস্ক শেষ করলে গোয়েন শান্ত হয়ে গর্বিত হয় এবং লাল আলো নীল/সায়ানে ফিরে আসে!
    LaunchedEffect(calmDownNonce) {
        if (calmDownNonce > lastCalmDownHandled) {
            lastCalmDownHandled = calmDownNonce
            val salutation = GwenAvatarProgressionPolicy.resolveUserSalutation(userName, userGender, level)
            val reaction = brainStore.recordSituationEvent(
                situation = GwenLocalBrainStore.SIT_FOLLOWUP_DONE,
                preferredMood = GwenMoodEngine.GwenMood.PROUD.name,
                replacements = mapOf(
                    "name" to salutation,
                    "due" to BangladeshTime.toBengaliDigits(dueFollowUpCount.toString()),
                    "added" to BangladeshTime.toBengaliDigits(addedTodayCount.toString())
                ),
                calmDown = true
            )
            tapStreak = 0
            onSpamTapCountChanged(0)
            lastLocalInteractionMs = System.currentTimeMillis()
            hasShownIdleSilenceHint = false
            showBubble(reaction.mood, reaction.textBn, reaction.targetRoute, reaction.targetId)
            triggerTouchAnimation(reaction.mood)
        }
    }

    // অ্যাপের যেকোনো ফিডব্যাক/সফলতা/সতর্কতা মেসেজ হলোগ্রাম চালু থাকলে সরাসরি গোয়েনের স্পিচ বাবলে হালকা বাউন্স সহ দেখাবে
    LaunchedEffect(externalMessageNonce) {
        if (externalMessageNonce > lastExternalMessageHandled && externalMessageText.isNotBlank()) {
            lastExternalMessageHandled = externalMessageNonce
            val cleanMsg = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(externalMessageText.trim())
            if (cleanMsg.isNotBlank()) {
                val msgMood = when {
                    cleanMsg.contains("ব্যর্থ") || cleanMsg.contains("ত্রুটি") || cleanMsg.contains("সমস্যা") ||
                        cleanMsg.contains("যায়নি") || cleanMsg.contains("যায়নি") || cleanMsg.contains("ভুল") ||
                        cleanMsg.contains("PERMISSION_DENIED", ignoreCase = true) -> GwenMoodEngine.GwenMood.CURIOUS
                    cleanMsg.contains("সফল") || cleanMsg.contains("সংরক্ষিত") || cleanMsg.contains("সম্পন্ন") ||
                        cleanMsg.contains("আপডেট হয়েছে") || cleanMsg.contains("আপডেট হয়েছে") || cleanMsg.contains("যুক্ত হয়েছে") ||
                        cleanMsg.contains("যুক্ত হয়েছে") -> GwenMoodEngine.GwenMood.HAPPY
                    else -> activeMood
                }
                showBubble(msgMood, cleanMsg)
                lastLocalInteractionMs = System.currentTimeMillis()
                if (!liteMode) {
                    coroutineScope.launch {
                        touchScale.snapTo(0.90f)
                        touchScale.animateTo(1.10f, tween(140, easing = FastOutSlowInEasing))
                        touchScale.animateTo(
                            1f,
                            spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        )
                    }
                }
            }
        }
    }

    // ৪.৫ সেকেন্ড পর স্পিচ বাবল অটো-হাইড
    LaunchedEffect(bubbleTriggerToken) {
        if (bubbleVisible && bubbleTriggerToken > 0) {
            delay(4500L)
            bubbleVisible = false
        }
    }

    // দীর্ঘ সময় বিরতিতে (১২ সেকেন্ড) রাগ শান্ত ও স্ট্রিক রিসেট — আলো লাল থেকে স্মুথলি সায়ান/নীলে ফিরে যাবে
    LaunchedEffect(tapStreak, activeMood) {
        if (tapStreak > 0 || isRedGlowActive) {
            val waitMs = if (tapStreak >= 10 || activeMood == GwenMoodEngine.GwenMood.SULKY) 12_000L else 8_000L
            delay(waitMs)
            tapStreak = 0
            activeMood = moodState.mood
            brainStore.calmDownAfterIdle(moodState.mood)
            onSpamTapCountChanged(0)
        }
    }

    // দীর্ঘ নীরবতা (৩ মিনিট কোনো স্পর্শ নেই) হলে আসল প্রস্পেক্ট/রুট লিংকসহ খোঁজখবর নেয় (কোনো আলাদা বাটন ছাড়াই লেখাটি ক্লিকেবল)
    LaunchedEffect(lastLocalInteractionMs, activeRoute, ownProspects) {
        if (hasShownIdleSilenceHint) return@LaunchedEffect
        delay(180_000L)
        if (!hasShownIdleSilenceHint && !bubbleVisible) {
            hasShownIdleSilenceHint = true
            val dynamicSpeech = GwenSpeechLinkResolver.buildDynamicProactiveSpeech(
                prospects = ownProspects,
                isCheckedIn = isCheckedIn,
                dueFollowUpCount = dueFollowUpCount
            )
            if (dynamicSpeech != null) {
                showBubble(
                    mood = dynamicSpeech.mood,
                    text = dynamicSpeech.textBn,
                    targetRoute = dynamicSpeech.targetRoute,
                    targetId = dynamicSpeech.targetId
                )
            } else {
                val salutation = GwenAvatarProgressionPolicy.resolveUserSalutation(userName, userGender, level)
                val reaction = brainStore.recordSituationEvent(
                    situation = GwenLocalBrainStore.SIT_LONG_SILENCE,
                    replacements = mapOf(
                        "name" to salutation,
                        "due" to BangladeshTime.toBengaliDigits(dueFollowUpCount.toString()),
                        "added" to BangladeshTime.toBengaliDigits(addedTodayCount.toString())
                    ),
                    calmDown = false
                )
                showBubble(reaction.mood, reaction.textBn, reaction.targetRoute, reaction.targetId)
            }
        }
    }

    val spriteRes = remember(activeMood, level, spriteProvider) {
        spriteProvider.drawableForMood(activeMood, level)
    }

    val infinite = if (liteMode) null else rememberInfiniteTransition(label = "hologram_gwen_alive")
    val floatOffsetYState = if (infinite == null) {
        remember { mutableFloatStateOf(0f) }
    } else {
        infinite.animateFloat(
            initialValue = -5.5f,
            targetValue = 1.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "gwen_float_y"
        )
    }
    val auraPulseState = if (infinite == null) {
        remember { mutableFloatStateOf(0.82f) }
    } else {
        infinite.animateFloat(
            initialValue = 0.74f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "gwen_aura_pulse"
        )
    }
    val ringScaleState = if (infinite == null) {
        remember { mutableFloatStateOf(1f) }
    } else {
        infinite.animateFloat(
            initialValue = 0.95f,
            targetValue = 1.05f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "gwen_base_ring"
        )
    }
    val discRotationState = if (infinite == null) {
        remember { mutableFloatStateOf(0f) }
    } else {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "gwen_disc_rotation"
        )
    }
    val beamProgressState = if (infinite == null) {
        remember { mutableFloatStateOf(0.45f) }
    } else {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "gwen_beam_rise"
        )
    }
    val magicPhaseState = if (infinite == null) {
        remember { mutableFloatStateOf(0.35f) }
    } else {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "gwen_magic_phase"
        )
    }
    val shimmerPhaseState = if (infinite == null) {
        remember { mutableFloatStateOf(0.5f) }
    } else {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "gwen_shimmer_phase"
        )
    }

    val moodAccent = when (activeMood) {
        GwenMoodEngine.GwenMood.HAPPY,
        GwenMoodEngine.GwenMood.PROUD -> FocusIncomeGreen
        GwenMoodEngine.GwenMood.ENCOURAGING,
        GwenMoodEngine.GwenMood.PLAYFUL -> HoloElectricBlue
        GwenMoodEngine.GwenMood.SERIOUS -> FocusOrange
        GwenMoodEngine.GwenMood.ANGRY,
        GwenMoodEngine.GwenMood.ANNOYED,
        GwenMoodEngine.GwenMood.SULKY -> FocusDangerRed
        GwenMoodEngine.GwenMood.THINKING,
        GwenMoodEngine.GwenMood.CURIOUS -> FocusIndigo
        GwenMoodEngine.GwenMood.NORMAL -> HoloNeonPurple
    }

    // কোনো pointerInput বা clickable নেই এই রুট BoxWithConstraints-এ -> ১০০% টাচ নিচের অ্যাপে পৌঁছাবে!
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val safeHoloCfg = remember(hologramConfig) { hologramConfig.clamped() }
        val clampedScale = scaleFactor.coerceIn(0.6f, 1.8f)
        // গোয়েনের আকার ব্যবহারকারীর স্লাইডার (0.6x–1.8x) বা অ্যাডমিন ডিফল্ট অনুযায়ী লাইভ পরিবর্তিত হবে
        val spriteWidthDp = (123f * clampedScale).dp
        val spriteHeightDp = (159f * clampedScale).dp
        // প্রজেকশন সার্কেলের সাইজ কেন্দ্রীয় অ্যাডমিন কনফিগ থেকে নিয়ন্ত্রিত
        val baseRingWidthDp = (74f * clampedScale * safeHoloCfg.circleSize).dp
        val baseRingHeightDp = (22f * clampedScale * safeHoloCfg.circleSize).dp
        val widgetWidthDp = (126f * clampedScale * maxOf(1f, safeHoloCfg.circleSize * 0.72f)).dp
        val widgetHeightDp = (166f * clampedScale).dp
        val edgePadDp = 4.dp

        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val widgetWidthPx = with(density) { widgetWidthDp.toPx() }
        val widgetHeightPx = with(density) { widgetHeightDp.toPx() }
        val edgePadPx = with(density) { edgePadDp.toPx() }

        val minX = edgePadPx
        val maxX = (maxWidthPx - widgetWidthPx - edgePadPx).coerceAtLeast(minX)
        val minY = edgePadPx
        val maxY = (maxHeightPx - widgetHeightPx - edgePadPx).coerceAtLeast(minY)

        val hasValidBounds = maxWidthPx > 0f && maxHeightPx > 0f
        if (!hasValidBounds || !introVisible) {
            return@BoxWithConstraints
        }
        val checkInOffsetPx = with(density) { 96.dp.toPx() }
        val userPlaced = remember { mutableStateOf(posPrefs.getBoolean("user_placed", false)) }
        val initialX = remember(maxWidthPx, maxHeightPx, widgetWidthPx, userPlaced.value) {
            if (userPlaced.value) {
                val savedNormX = posPrefs.getFloat("norm_x", 1f).coerceIn(0f, 1f)
                (minX + (maxX - minX) * savedNormX).coerceIn(minX, maxX)
            } else {
                maxX
            }
        }
        val initialY = remember(maxWidthPx, maxHeightPx, widgetHeightPx, userPlaced.value, checkInOffsetPx) {
            if (userPlaced.value) {
                val savedNormY = posPrefs.getFloat("norm_y", 0.72f).coerceIn(0f, 1f)
                (minY + (maxY - minY) * savedNormY).coerceIn(minY, maxY)
            } else {
                (maxY - checkInOffsetPx).coerceIn(minY, maxY)
            }
        }

        var initialized by remember { mutableStateOf(false) }
        var isDragging by remember { mutableStateOf(false) }
        var targetX by remember { mutableFloatStateOf(initialX) }
        var targetY by remember { mutableFloatStateOf(initialY) }

        val animatedX by animateFloatAsState(
            targetValue = targetX,
            animationSpec = if (!initialized || isDragging || liteMode) {
                snap()
            } else {
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
            },
            label = "gwen_pos_x"
        )
        val animatedY by animateFloatAsState(
            targetValue = targetY,
            animationSpec = if (!initialized || isDragging || liteMode) {
                snap()
            } else {
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
            },
            label = "gwen_pos_y"
        )

        LaunchedEffect(maxX, maxY) {
            if (!initialized) {
                targetX = initialX
                targetY = initialY
                initialized = true
            } else if (!userPlaced.value) {
                targetX = maxX
                targetY = (maxY - checkInOffsetPx).coerceIn(minY, maxY)
            } else {
                targetX = targetX.coerceIn(minX, maxX)
                targetY = targetY.coerceIn(minY, maxY)
            }
        }

        // অটো-অ্যাভয়েড কেবল তখনই চলবে যখন ব্যবহারকারী নিজে গোয়েনকে কোথাও বসিয়ে দেননি।
        // হোম স্ক্রিনে চেক-ইন বাটনের ঠিক উপরে স্থির রাখতে activeRoute == "home"-এ অটো-ডজ বন্ধ রাখা হয়েছে।
        LaunchedEffect(registeredBounds, isDragging, initialized, userPlaced.value, activeRoute) {
            if (!initialized || isDragging || userPlaced.value || activeRoute == "home" || registeredBounds.isEmpty()) return@LaunchedEffect
            val gwenRect = Rect(targetX, targetY, targetX + widgetWidthPx, targetY + widgetHeightPx)
            val overlapping = registeredBounds.values.any { entry -> gwenRect.overlaps(entry.rect) }
            if (overlapping) {
                val safeSlot = findOpenSafeSpot(
                    bounds = registeredBounds.values.map { it.rect },
                    minX = minX,
                    maxX = maxX,
                    minY = minY,
                    maxY = maxY,
                    widgetW = widgetWidthPx,
                    widgetH = widgetHeightPx,
                    currentX = targetX,
                    currentY = targetY
                )
                if (safeSlot != null) {
                    targetX = safeSlot.x
                    targetY = safeSlot.y
                    val nowMs = System.currentTimeMillis()
                    if (nowMs - lastAutoDodgeBubbleMs > 20_000L && !bubbleVisible && !isRedGlowActive) {
                        lastAutoDodgeBubbleMs = nowMs
                        val reaction = brainStore.recordSituationEvent(
                            situation = GwenLocalBrainStore.SIT_AUTO_DODGE,
                            nowMs = nowMs,
                            calmDown = false
                        )
                        showBubble(reaction.mood, reaction.textBn)
                    }
                }
            }
        }

        // প্যারেন্ট বক্সের প্যাসিভ ইভেন্ট থেকে নিয়ার-ট্যাপ ডজ (ইউজার নিজে প্লেস করলে ডজ করবে না)
        LaunchedEffect(externalTapNonce) {
            val tap = externalTapPos ?: return@LaunchedEffect
            if (!initialized || isDragging || userPlaced.value || externalTapNonce <= 0) return@LaunchedEffect
            val insideGwen = tap.x in targetX..(targetX + widgetWidthPx) &&
                tap.y in targetY..(targetY + widgetHeightPx)
            if (!insideGwen) {
                val expandedMargin = 28f
                val nearGwen = tap.x in (targetX - expandedMargin)..(targetX + widgetWidthPx + expandedMargin) &&
                    tap.y in (targetY - expandedMargin)..(targetY + widgetHeightPx + expandedMargin)
                if (nearGwen) {
                    val dodgeShiftY = if (tap.y < targetY + widgetHeightPx / 2f) {
                        widgetHeightPx * 0.45f
                    } else {
                        -widgetHeightPx * 0.45f
                    }
                    targetY = (targetY + dodgeShiftY).coerceIn(minY, maxY)
                    val dodgeShiftX = if (tap.x < maxWidthPx / 2f) maxX else minX
                    if (abs(tap.x - (targetX + widgetWidthPx / 2f)) < widgetWidthPx * 0.85f) {
                        targetX = dodgeShiftX
                    }
                }
            }
        }

        val isOnRightHalf = (animatedX + widgetWidthPx / 2f) >= (maxWidthPx / 2f)
        val isNearTop = animatedY < (minY + with(density) { 80.dp.toPx() })

        // স্পিচ বাবল: লেজসহ, কিনারায় অটো-ফ্লিপ, ১–৪ লাইন (রাগের সময় লাল বর্ডার গ্লো)
        val bubbleWidthPx = with(density) { 228.dp.toPx() }
        val bubbleGapPx = with(density) { 4.dp.toPx() }
        val bubbleX = if (isOnRightHalf) {
            (animatedX - bubbleWidthPx - bubbleGapPx).coerceAtLeast(edgePadPx)
        } else {
            (animatedX + widgetWidthPx + bubbleGapPx)
                .coerceAtMost((maxWidthPx - bubbleWidthPx - edgePadPx).coerceAtLeast(edgePadPx))
        }
        val bubbleY = if (isNearTop) {
            (animatedY + with(density) { 30.dp.toPx() }).coerceIn(minY, maxY)
        } else {
            (animatedY + with(density) { 10.dp.toPx() }).coerceIn(minY, maxY)
        }

        AnimatedVisibility(
            visible = bubbleVisible && bubbleText.isNotBlank(),
            enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.88f),
            exit = fadeOut(tween(200)) + scaleOut(tween(200), targetScale = 0.90f),
            modifier = Modifier.offset { IntOffset(bubbleX.roundToInt(), bubbleY.roundToInt()) }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .widthIn(max = 228.dp)
                    .testTag("hologram_gwen_bubble")
            ) {
                if (!isOnRightHalf) {
                    SpeechBubbleTail(
                        pointLeft = true,
                        fillColor = Color(0xFF0F172A).copy(alpha = 0.88f),
                        borderColor = glowPrimaryColor.copy(alpha = 0.92f)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF0F172A).copy(alpha = 0.88f),
                    border = BorderStroke(
                        1.2.dp,
                        Brush.linearGradient(listOf(glowPrimaryColor, glowSecondaryColor))
                    ),
                    shadowElevation = if (liteMode) 0.dp else 8.dp,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = bubbleText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            lineHeight = 16.sp,
                            textDecoration = if (bubbleTargetRoute.isNotBlank()) TextDecoration.Underline else TextDecoration.None,
                            shadow = Shadow(color = Color.Black, offset = Offset(0f, 1f), blurRadius = 2f)
                        ),
                        fontWeight = FontWeight.Medium,
                        color = if (bubbleTargetRoute.isNotBlank()) Color(0xFFE0F2FE) else Color.White,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .then(
                                if (bubbleTargetRoute.isNotBlank()) {
                                    Modifier
                                        .clickable(
                                            onClickLabel = "লিংক খুলুন",
                                            onClick = {
                                                val r = bubbleTargetRoute
                                                val id = bubbleTargetId
                                                bubbleVisible = false
                                                onNavigateAction(r, id)
                                            }
                                        )
                                        .testTag("hologram_gwen_bubble_link")
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = 11.dp, vertical = 8.dp)
                    )
                }
                if (isOnRightHalf) {
                    SpeechBubbleTail(
                        pointLeft = false,
                        fillColor = Color(0xFF0F172A).copy(alpha = 0.88f),
                        borderColor = glowSecondaryColor.copy(alpha = 0.92f)
                    )
                }
            }
        }

        val offRightExtraPx = with(density) { 48.dp.toPx() }
        val minOffRightPx = widgetWidthPx + with(density) { 64.dp.toPx() }
        val conePath = remember { Path() }
        val outerConePath = remember { Path() }
        val rayFactors = remember { floatArrayOf(-0.82f, -0.40f, 0f, 0.40f, 0.82f) }
        val entryRiseMaxPx = with(density) { 14.dp.toPx() }
        val floatUnitPx = with(density) { 1.dp.toPx() }

        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = animatedX.roundToInt(),
                        y = animatedY.roundToInt()
                    )
                }
                .graphicsLayer {
                    val offRightDistancePx = ((maxWidthPx - animatedX) + offRightExtraPx)
                        .coerceAtLeast(minOffRightPx)
                    translationX = projectorSlideOffset.value * offRightDistancePx
                }
                .width(widgetWidthDp)
                .height(widgetHeightDp)
                .semantics {
                    contentDescription = "গোয়েন হলোগ্রাম, ভাব: ${activeMood.labelBn}, ট্যাপ করলে বার্তা দেখাবে"
                }
                .pointerInput(maxX, maxY, minX, minY) {
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                            lastLocalInteractionMs = System.currentTimeMillis()
                            hasShownIdleSilenceHint = false
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        onDragCancel = { isDragging = false },
                        onDragEnd = {
                            isDragging = false
                            targetX = targetX.coerceIn(minX, maxX)
                            targetY = targetY.coerceIn(minY, maxY)
                            val spanX = (maxX - minX).coerceAtLeast(1f)
                            val spanY = (maxY - minY).coerceAtLeast(1f)
                            val normX = ((targetX - minX) / spanX).coerceIn(0f, 1f)
                            val normY = ((targetY - minY) / spanY).coerceIn(0f, 1f)
                            userPlaced.value = true
                            posPrefs.edit()
                                .putBoolean("user_placed", true)
                                .putFloat("norm_x", normX)
                                .putFloat("norm_y", normY)
                                .apply()
                            val reaction = brainStore.recordSituationEvent(
                                situation = GwenLocalBrainStore.SIT_DRAG_DROP,
                                calmDown = false
                            )
                            showBubble(reaction.mood, reaction.textBn)
                            triggerTouchAnimation(reaction.mood)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            targetX = (targetX + dragAmount.x).coerceIn(minX, maxX)
                            targetY = (targetY + dragAmount.y).coerceIn(minY, maxY)
                        }
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "বার্তা শুনুন",
                    onClick = {
                        val nowWallMs = System.currentTimeMillis()
                        lastLocalInteractionMs = nowWallMs
                        hasShownIdleSilenceHint = false

                        val salutation = GwenAvatarProgressionPolicy.resolveUserSalutation(userName, userGender, level)
                        val reaction = brainStore.recordTapAndReact(
                            nowMs = nowWallMs,
                            salutation = salutation,
                            dueFollowUpCount = dueFollowUpCount,
                            addedTodayCount = addedTodayCount,
                            isCheckedIn = isCheckedIn
                        )

                        val moodChanged = reaction.mood != activeMood
                        com.example.domain.gwen.AppActivityObserver.recordGwenInteraction(
                            tapStreak = reaction.tapStreak,
                            mood = reaction.mood.name,
                            moodShifted = moodChanged,
                            dialogueType = "TAP"
                        )

                        tapStreak = reaction.tapStreak
                        onSpamTapCountChanged(reaction.tapStreak)

                        // প্রতিটি স্পর্শে সূক্ষ্ম Haptic feedback (রাগ/অভিমানে একটু স্পষ্ট)
                        haptic.performHapticFeedback(
                            if (reaction.isRedGlow) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
                        )

                        // অতিরিক্ত দ্রুত ট্যাপ না হলে পুরোনো Gemini ট্যাপ ফ্রেজ fallback শুধু ১–২ ট্যাপে নয়, বরং
                        // ব্রেইন স্টোরের অ্যান্টি-রিপিটিশনসহ জীবন্ত সংলাপকেই অগ্রাধিকার দেয়!
                        showBubble(reaction.mood, reaction.textBn)
                        triggerTouchAnimation(reaction.mood)
                    }
                )
                .testTag("hologram_gwen_overlay"),
            contentAlignment = Alignment.BottomCenter
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("hologram_projection_beam")
            ) {
                val beamReveal = beamRevealProgress.value.coerceIn(0f, 1f)
                if (beamReveal <= 0.005f) return@Canvas

                val shimmerPhase = shimmerPhaseState.value
                val gentleShimmer = if (liteMode) {
                    1f
                } else {
                    (0.94f +
                        sin(shimmerPhase * 2f * PI.toFloat() * 2f) * 0.045f +
                        sin(shimmerPhase * 2f * PI.toFloat() * 5f) * 0.02f)
                        .coerceIn(0.86f, 1.03f)
                }
                val auraPulse = auraPulseState.value
                val lightAlphaMul = (safeHoloCfg.lightIntensity * safeHoloCfg.lightTransparency *
                    gentleShimmer * beamReveal).coerceIn(0f, 1.8f)
                if (lightAlphaMul <= 0.01f) return@Canvas

                val cx = size.width / 2f
                val baseRingW = baseRingWidthDp.toPx()
                val baseCenterY = size.height - 10.dp.toPx()
                val fullSpanY = (size.height * 0.92f) * safeHoloCfg.lightHeight
                val currentSpanY = fullSpanY * beamReveal
                val topY = baseCenterY - currentSpanY
                val bottomHalfW = (baseRingW * 0.44f * safeHoloCfg.beamStartWidth).coerceAtLeast(4f)
                val fullTopHalfW = (size.width * 0.49f * safeHoloCfg.beamEndWidth).coerceAtLeast(6f)
                val currentTopHalfW = bottomHalfW + (fullTopHalfW - bottomHalfW) * beamReveal
                val featherTopHalfW = currentTopHalfW * 1.14f
                val featherBottomHalfW = bottomHalfW * 1.18f

                outerConePath.reset()
                outerConePath.moveTo(cx - featherBottomHalfW, baseCenterY)
                outerConePath.lineTo(cx - featherTopHalfW, topY)
                outerConePath.lineTo(cx + featherTopHalfW, topY)
                outerConePath.lineTo(cx + featherBottomHalfW, baseCenterY)
                outerConePath.close()

                drawPath(
                    path = outerConePath,
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.28f to glowSecondaryColor.copy(alpha = ((if (isRedGlowActive) 0.07f else 0.045f) * auraPulse * lightAlphaMul).coerceIn(0f, 1f)),
                        0.72f to glowPrimaryColor.copy(alpha = ((if (isRedGlowActive) 0.14f else 0.10f) * auraPulse * lightAlphaMul).coerceIn(0f, 1f)),
                        1f to glowPrimaryColor.copy(alpha = ((if (isRedGlowActive) 0.22f else 0.15f) * auraPulse * lightAlphaMul).coerceIn(0f, 1f)),
                        startY = topY,
                        endY = baseCenterY
                    )
                )

                conePath.reset()
                conePath.moveTo(cx - bottomHalfW, baseCenterY)
                conePath.lineTo(cx - currentTopHalfW, topY)
                conePath.lineTo(cx + currentTopHalfW, topY)
                conePath.lineTo(cx + bottomHalfW, baseCenterY)
                conePath.close()

                drawPath(
                    path = conePath,
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.22f to glowSecondaryColor.copy(alpha = ((if (isRedGlowActive) 0.13f else 0.08f) * auraPulse * lightAlphaMul).coerceIn(0f, 1f)),
                        0.68f to glowPrimaryColor.copy(alpha = ((if (isRedGlowActive) 0.26f else 0.19f) * auraPulse * lightAlphaMul).coerceIn(0f, 1f)),
                        1f to glowPrimaryColor.copy(alpha = ((if (isRedGlowActive) 0.42f else 0.32f) * auraPulse * lightAlphaMul).coerceIn(0f, 1f)),
                        startY = topY,
                        endY = baseCenterY
                    )
                )

                for (idx in rayFactors.indices) {
                    val factor = rayFactors[idx]
                    val startX = cx + bottomHalfW * factor * 0.74f
                    val endX = cx + currentTopHalfW * factor * 0.90f
                    val rayMod = if (liteMode) 1f else {
                        (0.76f + 0.24f * sin(shimmerPhase * 2f * PI.toFloat() * 2f + idx * 1.15f))
                    }
                    val alpha = ((if (idx == 2) 0.34f else 0.20f) * rayMod * auraPulse * lightAlphaMul).coerceIn(0f, 1f)
                    drawLine(
                        brush = Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.35f to glowSecondaryColor.copy(alpha = (alpha * 0.55f).coerceIn(0f, 1f)),
                            1f to glowPrimaryColor.copy(alpha = alpha),
                            startY = topY,
                            endY = baseCenterY
                        ),
                        start = Offset(startX, baseCenterY),
                        end = Offset(endX, topY + (idx % 2) * 14f),
                        strokeWidth = if (idx == 2) 3.0f else 1.8f,
                        cap = StrokeCap.Round
                    )
                }

                if (beamReveal > 0.25f) {
                    val baseProgress = beamProgressState.value
                    for (waveIdx in 0..1) {
                        val p = (baseProgress + waveIdx * 0.5f) % 1f
                        val waveY = baseCenterY - currentSpanY * p
                        val waveHalfW = (bottomHalfW + (currentTopHalfW - bottomHalfW) * p) * 0.96f
                        val envelope = sin(p * PI.toFloat()).coerceIn(0f, 1f)
                        val waveThickness = 18.dp.toPx() * (0.75f + 0.25f * envelope)
                        val waveAlpha = (envelope * envelope *
                            (if (isRedGlowActive) 0.24f else 0.18f) * auraPulse * lightAlphaMul).coerceIn(0f, 1f)
                        if (waveAlpha > 0.015f) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.48f to glowPrimaryColor.copy(alpha = waveAlpha),
                                    0.55f to Color.White.copy(alpha = (waveAlpha * 0.55f).coerceIn(0f, 1f)),
                                    1f to Color.Transparent,
                                    startY = waveY - waveThickness / 2f,
                                    endY = waveY + waveThickness / 2f
                                ),
                                topLeft = Offset(cx - waveHalfW, waveY - waveThickness / 2f),
                                size = Size(waveHalfW * 2f, waveThickness)
                            )
                        }
                    }

                    // Smooth leading wavefront edge during Stage 2 expansion
                    if (beamReveal < 0.98f) {
                        val leadAlpha = (1f - (beamReveal - 0.5f).coerceAtLeast(0f) * 1.4f).coerceIn(0f, 1f) * 0.72f
                        drawLine(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    glowPrimaryColor.copy(alpha = leadAlpha),
                                    Color.White.copy(alpha = (leadAlpha * 0.8f).coerceIn(0f, 1f)),
                                    glowSecondaryColor.copy(alpha = leadAlpha),
                                    Color.Transparent
                                ),
                                startX = cx - currentTopHalfW,
                                endX = cx + currentTopHalfW
                            ),
                            start = Offset(cx - currentTopHalfW, topY),
                            end = Offset(cx + currentTopHalfW, topY),
                            strokeWidth = 2.6f,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            Canvas(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .width(baseRingWidthDp)
                    .height(baseRingHeightDp)
                    .padding(bottom = 1.dp)
                    .testTag("hologram_projector_base")
            ) {
                val entryAlpha = discEntryAlpha.value.coerceIn(0f, 1f)
                if (entryAlpha <= 0.01f) return@Canvas

                val auraPulse = auraPulseState.value
                val ringScale = ringScaleState.value
                val rotDeg = discRotationState.value
                val shimmerPhase = shimmerPhaseState.value
                val gentleShimmer = if (liteMode) 1f else {
                    (0.95f + sin(shimmerPhase * 2f * PI.toFloat() * 2f) * 0.04f).coerceIn(0.88f, 1.02f)
                }

                val cx = size.width / 2f
                val cy = size.height / 2f
                val outerW = size.width * 0.94f * ringScale
                val outerH = size.height * 0.78f * ringScale
                val midW = size.width * 0.78f * (1.0f + (ringScale - 1.0f) * 0.4f)
                val midH = size.height * 0.62f * (1.0f + (ringScale - 1.0f) * 0.4f)
                val innerW = size.width * 0.60f * (2f - ringScale)
                val innerH = size.height * 0.44f * (2f - ringScale)
                val glowRadius = size.width * 0.62f * ringScale
                val baseGlowAlpha = (safeHoloCfg.lightIntensity * safeHoloCfg.lightTransparency *
                    gentleShimmer * entryAlpha).coerceIn(0f, 1.5f)

                drawOval(
                    brush = Brush.radialGradient(
                        0f to Color.White.copy(alpha = (0.34f * auraPulse * baseGlowAlpha).coerceIn(0f, 1f)),
                        0.42f to glowPrimaryColor.copy(alpha = ((if (isRedGlowActive) 0.58f else 0.44f) * auraPulse * baseGlowAlpha).coerceIn(0f, 1f)),
                        0.76f to glowSecondaryColor.copy(alpha = ((if (isRedGlowActive) 0.24f else 0.16f) * auraPulse * baseGlowAlpha).coerceIn(0f, 1f)),
                        1f to Color.Transparent,
                        center = Offset(cx, cy),
                        radius = glowRadius
                    ),
                    topLeft = Offset(cx - glowRadius, cy - outerH * 0.68f),
                    size = Size(glowRadius * 2f, outerH * 1.36f)
                )

                drawOval(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            glowPrimaryColor.copy(alpha = (0.42f * entryAlpha * auraPulse).coerceIn(0f, 1f)),
                            glowSecondaryColor.copy(alpha = (0.36f * entryAlpha * auraPulse).coerceIn(0f, 1f))
                        ),
                        start = Offset(cx - outerW / 2f, cy),
                        end = Offset(cx + outerW / 2f, cy)
                    ),
                    topLeft = Offset(cx - outerW / 2f, cy - outerH / 2f),
                    size = Size(outerW, outerH),
                    style = Stroke(width = 2.0f)
                )

                // Continuous rotating elliptical energy arcs on the outer projector rim
                val arcAlpha = (0.90f * entryAlpha * (0.78f + 0.22f * auraPulse)).coerceIn(0f, 1f)
                drawArc(
                    color = glowPrimaryColor.copy(alpha = arcAlpha),
                    startAngle = rotDeg,
                    sweepAngle = 78f,
                    useCenter = false,
                    topLeft = Offset(cx - outerW / 2f, cy - outerH / 2f),
                    size = Size(outerW, outerH),
                    style = Stroke(width = 2.8f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = Color.White.copy(alpha = (arcAlpha * 0.78f).coerceIn(0f, 1f)),
                    startAngle = rotDeg + 18f,
                    sweepAngle = 32f,
                    useCenter = false,
                    topLeft = Offset(cx - outerW / 2f, cy - outerH / 2f),
                    size = Size(outerW, outerH),
                    style = Stroke(width = 1.9f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = glowSecondaryColor.copy(alpha = arcAlpha),
                    startAngle = rotDeg + 180f,
                    sweepAngle = 78f,
                    useCenter = false,
                    topLeft = Offset(cx - outerW / 2f, cy - outerH / 2f),
                    size = Size(outerW, outerH),
                    style = Stroke(width = 2.8f, cap = StrokeCap.Round)
                )

                // Counter-rotating mid luminous rim segment
                drawArc(
                    color = glowPrimaryColor.copy(alpha = (0.62f * entryAlpha * auraPulse).coerceIn(0f, 1f)),
                    startAngle = -rotDeg * 0.75f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(cx - midW / 2f, cy - midH / 2f),
                    size = Size(midW, midH),
                    style = Stroke(width = 1.6f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = Color.White.copy(alpha = (0.58f * entryAlpha * auraPulse).coerceIn(0f, 1f)),
                    startAngle = -rotDeg * 0.75f + 180f,
                    sweepAngle = 76f,
                    useCenter = false,
                    topLeft = Offset(cx - midW / 2f, cy - midH / 2f),
                    size = Size(midW, midH),
                    style = Stroke(width = 1.4f, cap = StrokeCap.Round)
                )

                // Inner breathing core ring
                drawOval(
                    color = Color.White.copy(alpha = (0.72f * auraPulse * entryAlpha * safeHoloCfg.lightTransparency).coerceIn(0f, 1f)),
                    topLeft = Offset(cx - innerW / 2f, cy - innerH / 2f),
                    size = Size(innerW, innerH),
                    style = Stroke(width = 1.5f)
                )

                // Soft floating reflection pool directly underneath Gwen that subtly weakens as she floats higher
                val gwenReveal = gwenMaterializeAlpha.value.coerceIn(0f, 1f)
                if (gwenReveal > 0.05f) {
                    val floatNorm = ((floatOffsetYState.value + 5.5f) / 7f).coerceIn(0f, 1f)
                    val shadowAlpha = (0.28f * (0.65f + 0.35f * floatNorm) * gwenReveal * entryAlpha).coerceIn(0f, 1f)
                    drawOval(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = shadowAlpha),
                                glowPrimaryColor.copy(alpha = shadowAlpha * 0.6f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = innerW * 0.48f
                        ),
                        topLeft = Offset(cx - innerW * 0.48f, cy - innerH * 0.42f),
                        size = Size(innerW * 0.96f, innerH * 0.84f)
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val reveal = gwenMaterializeAlpha.value.coerceIn(0f, 1f)
                        translationY = floatOffsetYState.value * floatUnitPx +
                            (1f - reveal) * entryRiseMaxPx +
                            touchJumpY.value + sulkyDroopY
                    }
                    .testTag("hologram_purple_magic_glow")
            ) {
                val reveal = gwenMaterializeAlpha.value.coerceIn(0f, 1f)
                if (reveal <= 0.01f) return@Canvas

                val magicPhase = magicPhaseState.value
                val cx = size.width / 2f
                val bodyCy = size.height * 0.43f
                val baseRadius = (size.width * 0.56f) * magicProfile.auraRadiusFactor
                val pulseMod = 0.84f + 0.16f * sin(magicPhase * 2f * PI.toFloat())
                val effectiveAura = (magicProfile.auraIntensity * pulseMod * reveal).coerceIn(0f, 1.0f)

                val coreColor = if (isRedGlowActive) HoloAngryRed else HoloManaMagenta
                val rimColor = if (isRedGlowActive) HoloDeepRed else HoloManaViolet
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            coreColor.copy(alpha = 0.36f * effectiveAura),
                            rimColor.copy(alpha = 0.20f * effectiveAura),
                            HoloNeonPurple.copy(alpha = 0.08f * effectiveAura),
                            Color.Transparent
                        ),
                        center = Offset(cx, bodyCy),
                        radius = baseRadius * 1.15f
                    ),
                    radius = baseRadius * 1.15f,
                    center = Offset(cx, bodyCy)
                )

                val specks = magicProfile.sparkCount
                for (i in 0 until specks) {
                    val angle = (i * 2.39996f) + magicPhase * 2f * PI.toFloat() * (if (i % 2 == 0) 0.45f else -0.35f)
                    val ringFraction = 0.38f + ((i % 7) * 0.11f)
                    val driftY = sin((magicPhase * 2f * PI.toFloat()) + i) * 7f
                    val sx = cx + cos(angle) * baseRadius * ringFraction
                    val sy = bodyCy + sin(angle) * (size.height * 0.30f * ringFraction) + driftY
                    val dotRadius = if (i % 4 == 0) 2.5f + magicProfile.auraIntensity * 1.6f else 1.4f + magicProfile.auraIntensity * 1.1f
                    val dotAlpha = (0.26f + 0.56f * effectiveAura) * (0.55f + 0.45f * abs(sin(magicPhase * PI.toFloat() + i * 0.7f)))
                    drawCircle(
                        color = if (i % 3 == 0) Color.White.copy(alpha = dotAlpha * 0.85f) else coreColor.copy(alpha = dotAlpha),
                        radius = dotRadius,
                        center = Offset(sx, sy)
                    )
                }

                if (magicProfile.showHandGlow) {
                    val handWave = sin(magicPhase * 2f * PI.toFloat() * 1.5f) * 0.5f + 0.5f
                    val visibilityGate = if (magicProfile.ageYears <= 8) {
                        if (handWave > 0.45f) (handWave - 0.45f) / 0.55f else 0f
                    } else {
                        0.45f + 0.55f * handWave
                    }
                    val handAlpha = (magicProfile.handGlowIntensity * visibilityGate * reveal).coerceIn(0f, 0.90f)
                    if (handAlpha > 0.03f) {
                        val handR = 14f + magicProfile.handGlowIntensity * 16f
                        val handY = size.height * 0.46f
                        for (side in 0..1) {
                            val hx = if (side == 0) size.width * 0.27f else size.width * 0.73f
                            val hc = Offset(hx, handY)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = handAlpha * 0.62f),
                                        HoloManaMagenta.copy(alpha = handAlpha * 0.70f),
                                        HoloManaViolet.copy(alpha = handAlpha * 0.32f),
                                        Color.Transparent
                                    ),
                                    center = hc,
                                    radius = handR
                                ),
                                radius = handR,
                                center = hc
                            )
                        }
                    }
                }
            }

            Image(
                painter = painterResource(id = spriteRes),
                contentDescription = "গোয়েন (${activeMood.labelBn})",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .width(spriteWidthDp)
                    .height(spriteHeightDp)
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .graphicsLayer {
                        val reveal = gwenMaterializeAlpha.value.coerceIn(0f, 1f)
                        val shimmerPhase = shimmerPhaseState.value
                        val livePresence = if (liteMode) {
                            1f
                        } else {
                            (0.96f + sin(shimmerPhase * 2f * PI.toFloat() * 2f) * 0.035f).coerceIn(0.92f, 1f)
                        }
                        alpha = if (reveal >= 0.99f) livePresence else reveal
                        val entryScale = 0.94f + 0.06f * reveal
                        scaleX = touchScale.value * entryScale
                        scaleY = touchScale.value * entryScale
                        translationX = touchShakeX.value
                        translationY = floatOffsetYState.value * floatUnitPx +
                            (1f - reveal) * entryRiseMaxPx +
                            touchJumpY.value + sulkyDroopY
                        rotationZ = sulkyTiltDeg
                    }
            )
        }
    }
}

private fun findOpenSafeSpot(
    bounds: List<Rect>,
    minX: Float,
    maxX: Float,
    minY: Float,
    maxY: Float,
    widgetW: Float,
    widgetH: Float,
    currentX: Float,
    currentY: Float
): Offset? {
    val candidates = listOf(
        Offset(maxX, (minY + maxY) * 0.62f),
        Offset(minX, (minY + maxY) * 0.62f),
        Offset(maxX, (minY + maxY) * 0.30f),
        Offset(minX, (minY + maxY) * 0.30f),
        Offset(maxX, minY),
        Offset(minX, minY),
        Offset(maxX, maxY),
        Offset(minX, maxY)
    )
    return candidates
        .filter { pos ->
            val r = Rect(pos.x, pos.y, pos.x + widgetW, pos.y + widgetH)
            bounds.none { it.overlaps(r) }
        }
        .minByOrNull { pos ->
            abs(pos.x - currentX) + abs(pos.y - currentY)
        }
}

@Composable
private fun SpeechBubbleTail(
    pointLeft: Boolean,
    fillColor: Color,
    borderColor: Color
) {
    Canvas(modifier = Modifier.size(width = 7.dp, height = 12.dp)) {
        val path = Path().apply {
            if (pointLeft) {
                moveTo(size.width, 0f)
                lineTo(0f, size.height / 2f)
                lineTo(size.width, size.height)
                close()
            } else {
                moveTo(0f, 0f)
                lineTo(size.width, size.height / 2f)
                lineTo(0f, size.height)
                close()
            }
        }
        drawPath(path = path, color = fillColor)
        drawLine(
            color = borderColor,
            start = if (pointLeft) Offset(size.width, 0f) else Offset(0f, 0f),
            end = if (pointLeft) Offset(0f, size.height / 2f) else Offset(size.width, size.height / 2f),
            strokeWidth = 1.8f
        )
        drawLine(
            color = borderColor,
            start = if (pointLeft) Offset(0f, size.height / 2f) else Offset(size.width, size.height / 2f),
            end = if (pointLeft) Offset(size.width, size.height) else Offset(0f, size.height),
            strokeWidth = 1.8f
        )
    }
}
