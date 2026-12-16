package com.termux.app.ui

import android.graphics.Color
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Java-friendly callback for text input dialogs. */
fun interface TextCallback {
    fun onText(text: String)
}

sealed interface TermuxDialog {
    data class Message(
        val title: String?,
        val message: String,
        val positiveLabel: String? = null,
        val onPositive: Runnable? = null,
        val negativeLabel: String? = null,
        val onNegative: Runnable? = null,
        val onDismiss: Runnable? = null
    ) : TermuxDialog

    data class TextInput(
        val title: String,
        val initialText: String,
        val positiveLabel: String,
        val onPositive: TextCallback,
        val neutralLabel: String? = null,
        val onNeutral: TextCallback? = null,
        val negativeLabel: String? = null,
        val onNegative: Runnable? = null,
        val onDismiss: Runnable? = null
    ) : TermuxDialog

    data class UrlSelection(
        val urls: List<String>
    ) : TermuxDialog

    data object SessionList : TermuxDialog

    data object Settings : TermuxDialog

    data class Report(
        val title: String,
        val markdown: String,
        val returnToSettings: Boolean = false
    ) : TermuxDialog
}

/**
 * Observable UI state shared between the Java lifecycle/backend code and the Compose UI.
 */
class TermuxUiState {

    var sessionListRevision by mutableIntStateOf(0)

    var toolbarVisible by mutableStateOf(true)

    /** 0 = extra keys page, 1 = text input page. */
    var toolbarPage by mutableIntStateOf(0)

    var toolbarText by mutableStateOf("")

    var toolbarTextFocused by mutableStateOf(false)

    var terminalRevision by mutableIntStateOf(0)

    var terminalBackgroundColor by mutableIntStateOf(Color.BLACK)

    var scrollToSessionIndex by mutableStateOf<Int?>(null)

    var rootViewLoggingEnabled by mutableStateOf(false)

    var dialog by mutableStateOf<TermuxDialog?>(null)

    fun notifySessionListUpdated() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            sessionListRevision++
        } else {
            Handler(Looper.getMainLooper()).post { sessionListRevision++ }
        }
    }

    fun reloadTerminalLayout() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            terminalRevision++
        } else {
            Handler(Looper.getMainLooper()).post { terminalRevision++ }
        }
    }

    fun requestScrollToSession(index: Int) {
        if (index < 0) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            scrollToSessionIndex = index
        } else {
            Handler(Looper.getMainLooper()).post { scrollToSessionIndex = index }
        }
    }

    fun consumeScrollToSession() {
        scrollToSessionIndex = null
    }

    @JvmOverloads
    fun showMessageDialog(
        title: String?,
        message: String,
        positiveLabel: String? = null,
        onPositive: Runnable? = null,
        negativeLabel: String? = null,
        onNegative: Runnable? = null,
        onDismiss: Runnable? = null
    ) {
        dialog = TermuxDialog.Message(
            title = title,
            message = message,
            positiveLabel = positiveLabel,
            onPositive = onPositive,
            negativeLabel = negativeLabel,
            onNegative = onNegative,
            onDismiss = onDismiss
        )
    }

    @JvmOverloads
    fun showTextInputDialog(
        title: String,
        initialText: String,
        positiveLabel: String,
        onPositive: TextCallback,
        neutralLabel: String? = null,
        onNeutral: TextCallback? = null,
        negativeLabel: String? = null,
        onNegative: Runnable? = null,
        onDismiss: Runnable? = null
    ) {
        dialog = TermuxDialog.TextInput(
            title = title,
            initialText = initialText,
            positiveLabel = positiveLabel,
            onPositive = onPositive,
            neutralLabel = neutralLabel,
            onNeutral = onNeutral,
            negativeLabel = negativeLabel,
            onNegative = onNegative,
            onDismiss = onDismiss
        )
    }

    fun showUrlSelectionDialog(urls: List<String>) {
        dialog = TermuxDialog.UrlSelection(urls)
    }

    fun showSessionListDialog() {
        runOnMain {
            dialog = TermuxDialog.SessionList
        }
    }

    fun dismissSessionListDialog() {
        runOnMain {
            if (dialog is TermuxDialog.SessionList) dialog = null
        }
    }

    fun toggleSessionListDialog() {
        runOnMain {
            dialog = if (dialog is TermuxDialog.SessionList) null else TermuxDialog.SessionList
        }
    }

    fun showSettingsDialog() {
        runOnMain { dialog = TermuxDialog.Settings }
    }

    @JvmOverloads
    fun showReportDialog(title: String, markdown: String, returnToSettings: Boolean = false) {
        runOnMain { dialog = TermuxDialog.Report(title, markdown, returnToSettings) }
    }

    fun dismissDialog() {
        dialog = null
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            Handler(Looper.getMainLooper()).post(block)
        }
    }
}
