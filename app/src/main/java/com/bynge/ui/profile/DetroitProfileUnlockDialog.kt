package com.bynge.ui.profile

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bynge.data.profile.UserProfile
import com.bynge.data.profile.verifyPinHash
import com.bynge.ui.theme.AppGlassTypography
import com.bynge.ui.theme.ApplyWindowBlurEffect
import com.bynge.ui.theme.Dimens
import com.bynge.ui.theme.EuthopiarColors
import com.bynge.ui.theme.EuthopiarGlassTokens
import com.bynge.ui.theme.EuthopiarMotionTokens
import com.bynge.ui.theme.LocalReduceMotion
import com.bynge.ui.theme.Motion
import com.bynge.ui.theme.ShapeDialog
import com.bynge.ui.theme.adaptiveHorizontalSafePadding
import com.bynge.ui.theme.euthopiarGlassCard
import com.bynge.ui.theme.rememberWindowDimensions
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal object PinLockoutStore {
    private const val PREFS_NAME = "euthopiar_profiles"
    private const val KEY_FAIL_COUNT_PREFIX = "pin_fail_count_"
    private const val KEY_LOCKOUT_UNTIL_PREFIX = "pin_lockout_until_"
    const val MAX_FREE_ATTEMPTS = 5
    const val BASE_LOCKOUT_MS = 30_000L
    const val MAX_LOCKOUT_MS = 300_000L

    fun lockoutDurationMsForFailureCount(failCount: Int): Long {
        if (failCount < MAX_FREE_ATTEMPTS) return 0L
        val exponent = (failCount - MAX_FREE_ATTEMPTS).coerceIn(0, 4)
        return (BASE_LOCKOUT_MS shl exponent).coerceAtMost(MAX_LOCKOUT_MS)
    }

    fun getLockoutUntilMs(context: Context, profileId: String, nowMs: Long = System.currentTimeMillis()): Long {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = "$KEY_LOCKOUT_UNTIL_PREFIX$profileId"
        val until = prefs.getLong(key, 0L)
        if (until <= nowMs) return 0L
        // Clamp against backwards clock jumps so a user is never locked out indefinitely.
        val maxUntil = nowMs + MAX_LOCKOUT_MS
        if (until > maxUntil) {
            prefs.edit().putLong(key, maxUntil).apply()
            return maxUntil
        }
        return until
    }

    fun recordFailure(context: Context, profileId: String, nowMs: Long = System.currentTimeMillis()): Pair<Int, Long> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val countKey = "$KEY_FAIL_COUNT_PREFIX$profileId"
        val untilKey = "$KEY_LOCKOUT_UNTIL_PREFIX$profileId"
        val nextCount = prefs.getInt(countKey, 0) + 1
        val lockoutMs = lockoutDurationMsForFailureCount(nextCount)
        val lockoutUntil = if (lockoutMs > 0L) nowMs + lockoutMs else 0L
        prefs.edit().apply {
            putInt(countKey, nextCount)
            if (lockoutUntil > 0L) {
                putLong(untilKey, lockoutUntil)
            } else {
                remove(untilKey)
            }
            apply()
        }
        return nextCount to lockoutUntil
    }

    fun clear(context: Context, profileId: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove("$KEY_FAIL_COUNT_PREFIX$profileId")
            .remove("$KEY_LOCKOUT_UNTIL_PREFIX$profileId")
            .apply()
    }
}

/**
 * Profile Unlock PIN Dialog using canonical frosted glass & GPU motion tokens.
 * Supports inline hosting so cold-start ignition never gets occluded by a separate OS Dialog window.
 */
@Composable
fun DetroitProfileUnlockDialog(
    profile: UserProfile,
    onDismissRequest: () -> Unit,
    onUnlocked: () -> Unit,
    onSwitchProfileClick: (() -> Unit)? = null,
    hazeState: HazeState? = null,
    inlineHost: Boolean = false,
    revealReady: Boolean = true,
) {
    val context = LocalContext.current
    var enteredPin by remember(profile.id) { mutableStateOf("") }
    var isError by remember(profile.id) { mutableStateOf(false) }
    var errorMessage by remember(profile.id) { mutableStateOf<String?>(null) }
    var lockoutUntilMs by remember(profile.id) {
        mutableStateOf(PinLockoutStore.getLockoutUntilMs(context, profile.id))
    }
    var lockoutRemainingSec by remember(profile.id) {
        val rem = (lockoutUntilMs - System.currentTimeMillis()).coerceAtLeast(0L)
        mutableStateOf(if (rem > 0L) ((rem + 999L) / 1000L).toInt() else 0)
    }
    val isLockedOut = lockoutRemainingSec > 0
    val haptic = LocalHapticFeedback.current

    val reduceMotion = LocalReduceMotion.current
    val coroutineScope = rememberCoroutineScope()
    val dialogAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(profile.id, lockoutUntilMs) {
        while (lockoutUntilMs > 0L) {
            val remainingMs = (lockoutUntilMs - System.currentTimeMillis()).coerceAtLeast(0L)
            if (remainingMs <= 0L) {
                lockoutRemainingSec = 0
                lockoutUntilMs = 0L
                isError = false
                errorMessage = null
                break
            }
            val sec = ((remainingMs + 999L) / 1000L).toInt()
            lockoutRemainingSec = sec
            isError = true
            errorMessage = "Too many attempts. Try again in ${sec}s."
            delay(1_000L)
        }
    }

    LaunchedEffect(revealReady, reduceMotion) {
        if (!revealReady) {
            if (reduceMotion) dialogAnim.snapTo(1f)
            return@LaunchedEffect
        }
        if (!reduceMotion) {
            dialogAnim.animateTo(
                targetValue = 1f,
                animationSpec = EuthopiarMotionTokens.SpringDialogScale
            )
        } else {
            dialogAnim.snapTo(1f)
        }
    }

    fun animateDismiss(action: () -> Unit) {
        if (isClosing) return
        isClosing = true
        coroutineScope.launch {
            if (!reduceMotion) {
                dialogAnim.animateTo(0f, tween(Motion.DurationExit, easing = Motion.EaseOutQuint))
            }
            action()
        }
    }

    fun onDigitPress(digit: String) {
        val activeUntil = PinLockoutStore.getLockoutUntilMs(context, profile.id)
        if (activeUntil > 0L) {
            lockoutUntilMs = activeUntil
            val sec = (((activeUntil - System.currentTimeMillis()).coerceAtLeast(0L) + 999L) / 1000L).toInt()
            lockoutRemainingSec = sec
            isError = true
            errorMessage = "Too many attempts. Try again in ${sec}s."
            return
        }
        if (isError) {
            isError = false
            errorMessage = null
        }
        if (enteredPin.length < 4) {
            val updated = enteredPin + digit
            enteredPin = updated
            if (updated.length == 4) {
                val isValid = verifyPinHash(updated, profile.pinHash)
                if (isValid) {
                    PinLockoutStore.clear(context, profile.id)
                    lockoutUntilMs = 0L
                    lockoutRemainingSec = 0
                    try {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    } catch (_: Exception) {}
                    animateDismiss { onUnlocked() }
                } else {
                    val (failCount, nextLockoutUntil) = PinLockoutStore.recordFailure(context, profile.id)
                    isError = true
                    enteredPin = ""
                    if (nextLockoutUntil > 0L) {
                        lockoutUntilMs = nextLockoutUntil
                        val sec = (((nextLockoutUntil - System.currentTimeMillis()).coerceAtLeast(0L) + 999L) / 1000L).toInt()
                        lockoutRemainingSec = sec
                        errorMessage = "Too many attempts. Try again in ${sec}s."
                    } else {
                        val remaining = (PinLockoutStore.MAX_FREE_ATTEMPTS - failCount).coerceAtLeast(1)
                        errorMessage = "Wrong PIN. $remaining attempt${if (remaining == 1) "" else "s"} left."
                    }
                    try {
                        haptic.performHapticFeedback(HapticFeedbackType.Reject)
                    } catch (_: Exception) {
                        try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                    }
                }
            }
        }
    }

    fun onBackspacePress() {
        if (isLockedOut) return
        if (isError) {
            isError = false
            errorMessage = null
        }
        if (enteredPin.isNotEmpty()) {
            enteredPin = enteredPin.dropLast(1)
        }
    }

    val animVal = dialogAnim.value
    val scrimAlpha = if (reduceMotion) EuthopiarGlassTokens.ScrimAlpha else (EuthopiarGlassTokens.ScrimAlpha * animVal).coerceIn(0f, EuthopiarGlassTokens.ScrimAlpha)
    val cardScale = if (reduceMotion) 1f else EuthopiarMotionTokens.DialogInitialScale + (1f - EuthopiarMotionTokens.DialogInitialScale) * animVal
    val cardTranslationY = if (reduceMotion) 0f else (1f - animVal) * 24f

    val content: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (inlineHost) Color.Transparent else Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (!inlineHost) animateDismiss(onDismissRequest) }
                ),
            contentAlignment = Alignment.Center
        ) {
            val windowDims = rememberWindowDimensions()
            Box(
                modifier = Modifier
                    .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing16, baseEnd = Dimens.spacing16, includeRailClearance = false)
                    .widthIn(max = if (windowDims.isCompactHeight) 560.dp else Dimens.maxDialogWidth)
                    .fillMaxWidth()
                    .heightIn(max = windowDims.dialogMaxHeight())
                    .graphicsLayer {
                        alpha = animVal.coerceIn(0f, 1f)
                        scaleX = cardScale
                        scaleY = cardScale
                        translationY = cardTranslationY
                    }
                    .euthopiarGlassCard(
                        shape = ShapeDialog,
                        hazeState = hazeState
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(if (windowDims.isCompactHeight) Dimens.spacing16 else Dimens.spacing24),
            ) {
                if (windowDims.isCompactHeight) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing20)
                    ) {
                        Column(
                            modifier = Modifier.weight(0.95f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AvatarWithThinRing(
                                avatarId = profile.avatarId,
                                avatarSize = Dimens.spacing48,
                                ringGap = Dimens.spacing4,
                                ringBorderWidth = EuthopiarGlassTokens.HairlineWidth,
                                ringColor = Color.White.copy(alpha = 0.20f)
                            )
                            Spacer(modifier = Modifier.height(Dimens.spacing8))
                            Text(
                                text = profile.name,
                                style = AppGlassTypography.sheetTitle,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(Dimens.spacing4))
                            Text(
                                text = "Enter 4-digit PIN",
                                style = AppGlassTypography.sheetSubtitle,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(Dimens.spacing12))
                            PinDots(
                                pinLength = enteredPin.length,
                                isError = isError
                            )
                            if (errorMessage != null) {
                                Spacer(modifier = Modifier.height(Dimens.spacing8))
                                Text(
                                    text = errorMessage ?: "",
                                    style = AppGlassTypography.caption.copy(color = EuthopiarColors.DestructiveText),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(Dimens.spacing12))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (onSwitchProfileClick != null) {
                                    ProfileGlassPill(
                                        text = "Switch Profile",
                                        onClick = onSwitchProfileClick,
                                        visualHeight = 36.dp,
                                        fontSize = 12
                                    )
                                }
                                ProfileGlassPill(
                                    text = "Cancel",
                                    onClick = { animateDismiss(onDismissRequest) },
                                    visualHeight = 36.dp,
                                    fontSize = 12
                                )
                            }
                        }

                        PinKeypad(
                            onDigitClick = ::onDigitPress,
                            onBackspaceClick = ::onBackspacePress,
                            buttonSize = Dimens.spacing48,
                            modifier = Modifier
                                .weight(1.05f)
                                .graphicsLayer { alpha = if (isLockedOut) 0.45f else 1f }
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AvatarWithThinRing(
                            avatarId = profile.avatarId,
                            avatarSize = Dimens.spacing64,
                            ringGap = Dimens.spacing4,
                            ringBorderWidth = EuthopiarGlassTokens.HairlineWidth,
                            ringColor = Color.White.copy(alpha = 0.20f)
                        )

                        Spacer(modifier = Modifier.height(Dimens.spacing12))

                        Text(
                            text = profile.name,
                            style = AppGlassTypography.sheetTitle,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(Dimens.spacing4))

                        Text(
                            text = "Enter 4-digit PIN to access",
                            style = AppGlassTypography.sheetSubtitle,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(Dimens.spacing20))

                        PinDots(
                            pinLength = enteredPin.length,
                            isError = isError
                        )

                        if (errorMessage != null) {
                            Spacer(modifier = Modifier.height(Dimens.spacing8))
                            Text(
                                text = errorMessage ?: "",
                                style = AppGlassTypography.caption.copy(color = EuthopiarColors.DestructiveText),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.height(Dimens.spacing24))

                        PinKeypad(
                            onDigitClick = ::onDigitPress,
                            onBackspaceClick = ::onBackspacePress,
                            buttonSize = Dimens.spacing64,
                            modifier = Modifier.graphicsLayer { alpha = if (isLockedOut) 0.45f else 1f }
                        )

                        Spacer(modifier = Modifier.height(Dimens.spacing16))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (onSwitchProfileClick != null) {
                                ProfileGlassPill(
                                    text = "Switch Profile",
                                    onClick = onSwitchProfileClick,
                                    visualHeight = Dimens.spacing40,
                                    fontSize = 13
                                )
                            }
                            ProfileGlassPill(
                                text = "Cancel",
                                onClick = { animateDismiss(onDismissRequest) },
                                visualHeight = Dimens.spacing40,
                                fontSize = 13
                            )
                        }
                    }
                }
            }
        }
    }

    if (inlineHost) {
        BackHandler(enabled = revealReady && !isClosing) {
            animateDismiss(onDismissRequest)
        }
        content()
    } else {
        Dialog(
            onDismissRequest = { animateDismiss(onDismissRequest) },
            properties = DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
            ),
        ) {
            ApplyWindowBlurEffect(dismissing = isClosing)
            content()
        }
    }
}
