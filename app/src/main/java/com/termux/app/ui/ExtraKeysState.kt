package com.termux.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.shared.termux.extrakeys.ExtraKeysInfo
import com.termux.shared.termux.extrakeys.SpecialButton

/**
 * Compose-backed state holder for the extra keys bar.
 *
 * Mirrors the state machine of the legacy `ExtraKeysView`:
 * - tapping a modifier key (CTRL/ALT/SHIFT/FN) arms it for the next key press,
 * - long pressing a modifier key locks it,
 * - [readSpecialButton] is called by `TermuxTerminalViewClient` while a key is typed and
 *   clears a non-locked modifier after it has been consumed.
 */
class ExtraKeysState {

    /** Extra keys matrix currently displayed by the Compose extra keys bar. */
    var extraKeysInfo by mutableStateOf<ExtraKeysInfo?>(null)
        private set

    /** Whether extra keys display labels should be shown in upper case. */
    var allCaps by mutableStateOf(true)
        private set

    private val createdKeys = mutableStateMapOf<String, Boolean>()
    private val activeKeys = mutableStateMapOf<String, Boolean>()
    private val lockedKeys = mutableStateMapOf<String, Boolean>()

    fun setExtraKeys(extraKeysInfo: ExtraKeysInfo?, allCaps: Boolean) {
        this.extraKeysInfo = extraKeysInfo
        this.allCaps = allCaps
        createdKeys.clear()
        activeKeys.clear()
        lockedKeys.clear()

        extraKeysInfo?.matrix?.forEach { row ->
            row.forEach { button ->
                if (SpecialButton.valueOf(button.key) != null) {
                    createdKeys[button.key] = true
                }
            }
        }
    }

    fun isActive(key: String): Boolean = activeKeys[key] == true

    fun isLocked(key: String): Boolean = lockedKeys[key] == true

    /** Tap on a modifier key: toggle it, clearing the lock when deactivated. */
    fun toggle(key: String) {
        val active = !isActive(key)
        activeKeys[key] = active
        if (!active) lockedKeys[key] = false
    }

    /** Long press on a modifier key: lock it active, or unlock and deactivate it. */
    fun toggleLock(key: String) {
        val active = !isActive(key)
        activeKeys[key] = active
        lockedKeys[key] = active
    }

    /**
     * Reads and consumes the state of a modifier key, mirroring the legacy
     * `ExtraKeysView.readSpecialButton(specialButton, autoSetInActive)`.
     */
    @JvmOverloads
    fun readSpecialButton(specialButton: SpecialButton?, autoSetInActive: Boolean = true): Boolean {
        if (specialButton == null) return false
        val key = specialButton.key
        if (createdKeys[key] != true || activeKeys[key] != true) return false
        if (autoSetInActive && lockedKeys[key] != true) activeKeys[key] = false
        return true
    }
}
