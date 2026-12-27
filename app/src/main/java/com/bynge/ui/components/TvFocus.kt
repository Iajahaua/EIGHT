package com.bynge.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.bynge.ui.theme.EuthopiarMotionTokens
import com.bynge.ui.theme.LocalReduceMotion
import com.bynge.ui.theme.ShapeS
import com.bynge.ui.theme.TextPrimary

/**
 * Flagship TV focus modifier providing:
 * - Proper modifier ordering: zIndex, onFocusChanged, optional D-pad click, focusable, GPU graphicsLayer scale, and focus ring
 * - Spring-animated scale with zIndex elevation so scaled cards never clip under siblings
 * - Respects LocalReduceMotion
 * - Crisp 2dp focus ring when focused (zero glow shadow slop)
 * - Full D-pad Center / Enter click event forwarding
 */
fun Modifier.tvFocusable(
    shape: Shape = ShapeS,
    focusedScale: Float = 1.05f,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    focusedBorderColor: Color = TextPrimary
): Modifier = composed {
    var isFocused by remember { mutableStateOf(false) }
    var pressedActivateKeyCode by remember { mutableStateOf<Int?>(null) }
    val reduceMotion = LocalReduceMotion.current

    val scale by animateFloatAsState(
        targetValue = if (isFocused && !reduceMotion) focusedScale else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringSnappy,
        label = "tvFocusScale"
    )

    this
        .zIndex(if (isFocused) 1f else 0f)
        .onFocusChanged {
            isFocused = it.isFocused
            if (!it.isFocused) {
                pressedActivateKeyCode = null
            }
        }
        .then(
            if (onClick != null) {
                Modifier.onKeyEvent { event ->
                    val isActivateKey = event.key == Key.DirectionCenter ||
                        event.key == Key.Enter ||
                        event.key == Key.NumPadEnter
                    if (!isActivateKey) return@onKeyEvent false
                    val keyCode = event.nativeKeyEvent.keyCode
                    if (!enabled) {
                        if (pressedActivateKeyCode == keyCode) pressedActivateKeyCode = null
                        return@onKeyEvent false
                    }
                    when (event.nativeKeyEvent.action) {
                        android.view.KeyEvent.ACTION_DOWN -> {
                            if (event.nativeKeyEvent.repeatCount == 0) {
                                pressedActivateKeyCode = keyCode
                            }
                            true
                        }
                        android.view.KeyEvent.ACTION_UP -> {
                            val wasDown = pressedActivateKeyCode == keyCode
                            if (wasDown) {
                                pressedActivateKeyCode = null
                            }
                            if (wasDown && !event.nativeKeyEvent.isCanceled) {
                                onClick()
                                true
                            } else {
                                false
                            }
                        }
                        else -> false
                    }
                }
            } else Modifier
        )
        .focusable(enabled = enabled)
        .graphicsLayer {
            clip = false
            scaleX = scale
            scaleY = scale
        }
        .then(
            if (isFocused) {
                Modifier.border(2.dp, focusedBorderColor, shape)
            } else {
                Modifier
            }
        )
}
