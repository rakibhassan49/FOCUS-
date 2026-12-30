package com.example.domain.gwen

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * কেন্দ্রীয় রিড-অনলি অ্যাপ স্টেট ও UI বাউন্ডস রেজিস্ট্রি:
 * - অ্যাপের সব মেনু/রাউটের অনুমোদিত সারাংশ রাখে যাতে গোয়েন ও জেমিনি সব সময়
 *   সম্পূর্ণ অ্যাপ পর্যবেক্ষণ করতে পারে (কখনো কোনো সিক্রেট বা API কি রাখে না)।
 * - ইন্টারেক্টিভ বাটন/আইটেমের Rect বাউন্ডস রাখে যাতে হলোগ্রাম গোয়েন
 *   স্বয়ংক্রিয়ভাবে বাটন বা লেখার ওপর থেকে সরে যেতে পারে।
 */
object AppStateRegistry {

    data class BoundEntry(
        val id: String,
        val route: String,
        val label: String,
        val rect: Rect
    )

    val ALL_MENU_ROUTES: List<String> = listOf(
        "home",
        "add_prospect",
        "prospects",
        "profile",
        "profile_settings",
        "team",
        "personal_dashboard",
        "challenge",
        "messages",
        "calculator",
        "policy_search",
        "inventory",
        "school",
        "news",
        "admin_advance",
        "update",
        "admin_gwen"
    )

    private val boundsMap = ConcurrentHashMap<String, BoundEntry>()
    private val sectionSummariesMap = ConcurrentHashMap<String, Map<String, String>>()

    private val _interactiveBounds = MutableStateFlow<Map<String, BoundEntry>>(emptyMap())
    val interactiveBounds: StateFlow<Map<String, BoundEntry>> = _interactiveBounds.asStateFlow()

    private val _activeRoute = MutableStateFlow("home")
    val activeRoute: StateFlow<String> = _activeRoute.asStateFlow()

    private val _observerActive = MutableStateFlow(true)
    val observerActive: StateFlow<Boolean> = _observerActive.asStateFlow()

    private val _lastHeartbeatBdt = MutableStateFlow("")
    val lastHeartbeatBdt: StateFlow<String> = _lastHeartbeatBdt.asStateFlow()

    fun updateActiveRoute(route: String) {
        val clean = route.trim().ifBlank { "home" }
        _activeRoute.value = clean
    }

    fun recordObserverHeartbeat(source: String = "APP") {
        _observerActive.value = true
        _lastHeartbeatBdt.value = "${BangladeshTime.todayIso()} ${BangladeshTime.formatNowTimeBn()} ($source)"
    }

    fun registerBound(
        id: String,
        rect: Rect,
        route: String = _activeRoute.value,
        label: String = id
    ) {
        if (id.isBlank() || rect.width <= 0f || rect.height <= 0f) return
        boundsMap[id] = BoundEntry(
            id = id,
            route = route,
            label = label,
            rect = rect
        )
        _interactiveBounds.value = HashMap(boundsMap)
    }

    fun unregisterBound(id: String) {
        if (boundsMap.remove(id) != null) {
            _interactiveBounds.value = HashMap(boundsMap)
        }
    }

    fun clearBoundsForRoute(route: String) {
        var changed = false
        val it = boundsMap.entries.iterator()
        while (it.hasNext()) {
            if (it.next().value.route == route) {
                it.remove()
                changed = true
            }
        }
        if (changed) _interactiveBounds.value = HashMap(boundsMap)
    }

    fun currentBoundsSnapshot(limit: Int = 24): List<BoundEntry> =
        boundsMap.values.take(limit)

    fun putSectionSummary(sectionKey: String, data: Map<String, String>) {
        if (sectionKey.isBlank()) return
        sectionSummariesMap[sectionKey] = data.entries.associate { (k, v) ->
            k to FocusAiStateSnapshotEngine.sanitizeText(v)
        }
    }

    fun getAllSectionSummaries(): Map<String, Map<String, String>> =
        HashMap(sectionSummariesMap)

    fun clearAllForTest() {
        boundsMap.clear()
        sectionSummariesMap.clear()
        _interactiveBounds.value = emptyMap()
        _activeRoute.value = "home"
    }
}

/**
 * যেকোনো Compose বাটন বা ইন্টারেক্টিভ উপাদানের স্ক্রিন বাউন্ডস `AppStateRegistry`-তে নিবন্ধন করে,
 * যাতে হলোগ্রাম গোয়েন স্বয়ংক্রিয়ভাবে তা এড়িয়ে খালি জায়গায় সরে যায়।
 */
fun Modifier.registerInteractiveBound(
    id: String,
    route: String = "",
    label: String = id
): Modifier = composed {
    DisposableEffect(id) {
        onDispose { AppStateRegistry.unregisterBound(id) }
    }
    this.onGloballyPositioned { coords ->
        if (coords.isAttached) {
            val rect = coords.boundsInRoot()
            if (rect.width > 0f && rect.height > 0f) {
                AppStateRegistry.registerBound(
                    id = id,
                    rect = rect,
                    route = route.ifBlank { AppStateRegistry.activeRoute.value },
                    label = label
                )
            }
        }
    }
}
