package com.happypuppy.bastionsalvo

enum class HapticKind {
    UI_TAP,
    BUILD_COMPLETE,
    CANNON_FIRE,
    FLAK_INTERCEPT,
    SALVO_SYNC,
    MATCH_OVER,
}

interface HapticDriver {
    fun trigger(kind: HapticKind)
}

object NoOpHapticDriver : HapticDriver {
    override fun trigger(kind: HapticKind) = Unit
}

interface PreferencesStore {
    fun getString(key: String, default: String = ""): String
    fun putString(key: String, value: String)
    fun flush()
}

class InMemoryPreferencesStore : PreferencesStore {
    private val map = mutableMapOf<String, String>()
    override fun getString(key: String, default: String): String = map[key] ?: default
    override fun putString(key: String, value: String) {
        map[key] = value
    }
    override fun flush() = Unit
}

data class PlatformBridge(
    val hapticDriver: HapticDriver = NoOpHapticDriver,
    val safeInsetsPxProvider: () -> Pair<Float, Float> = { 0f to 0f },
    val safeHorizontalInsetsPxProvider: () -> Pair<Float, Float> = { 0f to 0f },
    /** Zero-allocation reader filling `[top, bottom, left, right]` safe insets in screen px. */
    val safeInsetsPxReader: ((FloatArray) -> Unit)? = null,
    val systemReducedMotionProvider: () -> Boolean = { false },
    val appVersionName: String = "1.0.0",
    val appVersionCode: Int = 1,
    val rateAppSubtitle: String = "Rate Bastion Salvo on Google Play",
    val privacyPolicyUrl: String = "https://guyguy2.github.io/BastionSalvo/privacy.html",
    val onRateApp: () -> Unit = {},
    val onOpenPrivacyPolicy: () -> Unit = {},
    val onFirstFrameRendered: () -> Unit = {},
    val onExitApp: () -> Unit = {},
)
