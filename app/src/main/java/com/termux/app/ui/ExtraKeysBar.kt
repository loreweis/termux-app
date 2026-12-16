package com.termux.app.ui

import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.termux.shared.termux.extrakeys.ExtraKeyButton
import com.termux.shared.termux.extrakeys.ExtraKeysConstants
import com.termux.shared.termux.extrakeys.ExtraKeysInfo
import com.termux.shared.termux.extrakeys.SpecialButton
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Long press timings, matching the legacy `ExtraKeysView` behaviour. */
private const val MIN_LONG_PRESS_DURATION = 200L
private const val MAX_LONG_PRESS_DURATION = 3000L
private const val FALLBACK_LONG_PRESS_DURATION = 400L
private const val LONG_PRESS_REPEAT_DELAY = 80L

/** How long the pressed tint stays visible after a quick tap so it is never skipped visually. */
private const val KEY_PRESS_FLASH_MILLIS = 140L

private data class ExtraKeysColors(
    val text: Color,
    val pressedText: Color,
    val activeText: Color,
    val popupBackground: Color
)

/**
 * Pure Jetpack Compose implementation of the Termux extra keys bar (ESC, CTRL, ALT, arrows, ...).
 *
 * It renders the matrix from [ExtraKeysInfo] with the same behaviour as the legacy Android View
 * `ExtraKeysView`:
 * - tap a modifier key (CTRL/ALT/SHIFT/FN) to arm it for the next key, tap again to disarm,
 * - long press a modifier key to lock it (long press again to unlock),
 * - long press a repetitive key (arrows, BKSP, DEL, PGUP, PGDN) to auto-repeat,
 * - swipe up on a key that has a popup to select the alternate key.
 */
@Composable
fun ExtraKeysBar(
    extraKeysInfo: ExtraKeysInfo?,
    allCaps: Boolean,
    state: ExtraKeysState,
    onKeyClick: (ExtraKeyButton) -> Unit,
    modifier: Modifier = Modifier
) {
    val matrix = extraKeysInfo?.matrix ?: return
    if (matrix.isEmpty() || matrix[0].isEmpty()) return

    val colorScheme = MaterialTheme.colorScheme
    val colors = remember(
        colorScheme.onSurfaceVariant,
        colorScheme.onSurface,
        colorScheme.primary
    ) {
        ExtraKeysColors(
            text = colorScheme.onSurfaceVariant,
            // A tap on a plain key only flashes the label for a moment, so the pressed tint must be
            // a saturated Material You accent that clearly differs from the idle grey label.
            pressedText = colorScheme.tertiary,
            // Armed modifier/combo keys stay highlighted until used again, using a second accent
            // tone so held keys are still distinguishable from a quick tap.
            activeText = colorScheme.primary,
            popupBackground = colorScheme.surfaceVariant
        )
    }

    val longPressTimeout = LocalViewConfiguration.current.longPressTimeoutMillis.let { timeout ->
        if (timeout in MIN_LONG_PRESS_DURATION..MAX_LONG_PRESS_DURATION) {
            timeout
        } else {
            FALLBACK_LONG_PRESS_DURATION
        }
    }

    val currentOnKeyClick by rememberUpdatedState(onKeyClick)
    val dispatchClick: (ExtraKeyButton) -> Unit = remember(state) {
        { button ->
            if (SpecialButton.valueOf(button.key) != null) {
                state.toggle(button.key)
            } else {
                currentOnKeyClick(button)
            }
        }
    }

    val maxColumns = remember(matrix) { matrix.maxOf { it.size } }

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        matrix.forEach { row ->
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                row.forEach { button ->
                    val isSpecial = SpecialButton.valueOf(button.key) != null
                    ExtraKeyButtonView(
                        buttonInfo = button,
                        isSpecial = isSpecial,
                        isRepetitive = button.key in ExtraKeysConstants.PRIMARY_REPETITIVE_KEYS,
                        state = state,
                        allCaps = allCaps,
                        colors = colors,
                        longPressTimeout = longPressTimeout,
                        repeatDelay = LONG_PRESS_REPEAT_DELAY,
                        dispatchClick = dispatchClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                repeat(maxColumns - row.size) {
                    Spacer(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtraKeyButtonView(
    buttonInfo: ExtraKeyButton,
    isSpecial: Boolean,
    isRepetitive: Boolean,
    state: ExtraKeysState,
    allCaps: Boolean,
    colors: ExtraKeysColors,
    longPressTimeout: Long,
    repeatDelay: Long,
    dispatchClick: (ExtraKeyButton) -> Unit,
    modifier: Modifier = Modifier
) {
    val isActive = isSpecial && state.isActive(buttonInfo.key)
    var pressed by remember(buttonInfo) { mutableStateOf(false) }
    // Keeps the pressed tint visible for a few frames after release. A quick tap is shorter than a
    // frame on some devices, so without this the Material You press colour was never visible.
    var tapFlash by remember(buttonInfo) { mutableStateOf(false) }
    var showPopup by remember(buttonInfo) { mutableStateOf(false) }
    var buttonSize by remember(buttonInfo) { mutableStateOf(IntSize.Zero) }

    val popup = buttonInfo.popup
    val view = LocalView.current
    val density = LocalDensity.current
    val currentDispatchClick by rememberUpdatedState(dispatchClick)

    val display = if (allCaps) buttonInfo.display.uppercase() else buttonInfo.display

    Box(
        modifier = modifier
            .onSizeChanged { buttonSize = it }
            .pointerInput(buttonInfo, isSpecial, isRepetitive, longPressTimeout, repeatDelay) {
                coroutineScope {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val pointerId = down.id
                        pressed = true
                        var longPressCount = 0
                        var popupVisible = false
                        var cancelled = false

                        val longPressJob = launch {
                            when {
                                isRepetitive -> {
                                    delay(longPressTimeout)
                                    while (true) {
                                        longPressCount++
                                        currentDispatchClick(buttonInfo)
                                        delay(repeatDelay)
                                    }
                                }
                                isSpecial -> {
                                    delay(longPressTimeout)
                                    longPressCount++
                                    state.toggleLock(buttonInfo.key)
                                }
                            }
                        }

                        try {
                            while (true) {
                                // Use the Final pass so consumption by an ancestor gesture (e.g. the
                                // toolbar pager swipe) is visible and can cancel this key press.
                                val event = awaitPointerEvent(PointerEventPass.Final)
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break

                                if (!change.pressed) break
                                if (change.isConsumed && !popupVisible) {
                                    // Another gesture (e.g. the toolbar pager swipe) took over.
                                    cancelled = true
                                    break
                                }

                                if (popup != null) {
                                    val y = change.position.y
                                    if (!popupVisible && y < 0f) {
                                        popupVisible = true
                                        showPopup = true
                                        longPressJob.cancel()
                                    } else if (popupVisible && y > 0f) {
                                        popupVisible = false
                                        showPopup = false
                                    }
                                }
                            }
                        } finally {
                            longPressJob.cancel()
                            showPopup = false
                            pressed = false
                        }

                        if (!cancelled) {
                            tapFlash = true
                            launch {
                                delay(KEY_PRESS_FLASH_MILLIS)
                                tapFlash = false
                            }
                        }
                        if (!cancelled) {
                            if (popupVisible && popup != null) {
                                performKeyHapticFeedback(view)
                                currentDispatchClick(popup)
                            } else if (longPressCount == 0) {
                                performKeyHapticFeedback(view)
                                currentDispatchClick(buttonInfo)
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = display,
            color = when {
                isActive -> colors.activeText
                pressed || tapFlash -> colors.pressedText
                else -> colors.text
            },
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )

        if (showPopup && popup != null) {
            Popup(
                popupPositionProvider = AboveAnchorPopupPositionProvider,
                properties = PopupProperties(focusable = false)
            ) {
                val popupDisplay = if (allCaps) popup.display.uppercase() else popup.display
                val popupActive = SpecialButton.valueOf(popup.key)?.let { state.isActive(it.key) } == true
                Box(
                    modifier = Modifier
                        .size(
                            width = with(density) { buttonSize.width.toDp() },
                            height = with(density) { buttonSize.height.toDp() }
                        )
                        .background(colors.popupBackground),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = popupDisplay,
                        color = if (popupActive) colors.activeText else colors.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

private object AboveAnchorPopupPositionProvider : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        return IntOffset(
            x = anchorBounds.left,
            y = anchorBounds.top - popupContentSize.height
        )
    }
}

private fun performKeyHapticFeedback(view: View) {
    val contentResolver = view.context.contentResolver
    if (Settings.System.getInt(contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 0) == 0) {
        return
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    } else if (Settings.Global.getInt(contentResolver, "zen_mode", 0) != 2) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
}
