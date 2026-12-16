package com.termux.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.termux.R
import com.termux.app.TermuxActivity
import com.termux.shared.interact.ShareUtils
import com.termux.shared.markdown.MarkdownUtils
import com.termux.shared.termux.shell.command.runner.terminal.TermuxSession
import com.termux.terminal.TerminalSession
import com.termux.view.textselection.TextSelectionCursorController
import android.text.method.ScrollingMovementMethod
import android.widget.TextView

private data class TerminalLayout(
    val marginHorizontal: Int,
    val marginVertical: Int,
    val toolbarRows: Int,
    val toolbarScale: Float
)

@Composable
fun TermuxMainScreen(activity: TermuxActivity) {
    val ui = activity.getTermuxUiState()

    TermuxTerminalTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(ui.terminalBackgroundColor))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .displayCutoutPadding()
            ) {
                TerminalContent(activity, ui)
            }
        }
        TermuxDialogs(activity, ui)
    }
}

@Composable
private fun TerminalContent(activity: TermuxActivity, ui: TermuxUiState) {
    val revision = ui.terminalRevision
    val properties = activity.getProperties()
    val preferences = activity.getPreferences()
    val toolbarVisible = ui.toolbarVisible
    val marginAdjustment = preferences.isTerminalMarginAdjustmentEnabled()
    val extraKeysState = activity.getExtraKeysState()
    val extraKeysInfo = extraKeysState?.extraKeysInfo

    val layout = remember(revision, extraKeysInfo) {
        TerminalLayout(
            marginHorizontal = properties.getTerminalMarginHorizontal(),
            marginVertical = properties.getTerminalMarginVertical(),
            toolbarRows = extraKeysInfo?.matrix?.size ?: 1,
            toolbarScale = properties.getTerminalToolbarHeightScaleFactor()
        )
    }

    val contentModifier = Modifier
        .fillMaxSize()
        .then(if (marginAdjustment) Modifier.imePadding() else Modifier)

    Column(
        modifier = contentModifier.padding(
            horizontal = layout.marginHorizontal.dp,
            vertical = layout.marginVertical.dp
        )
    ) {
        AndroidView(
            factory = { activity.getTerminalView() },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        )

        if (toolbarVisible) {
            val toolbarHeight = (37.5f * layout.toolbarRows * layout.toolbarScale)
                .coerceAtLeast(37.5f)
            TerminalToolbar(
                activity = activity,
                ui = ui,
                extraKeysState = extraKeysState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(toolbarHeight.dp)
            )
        }
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        if (ui.toolbarPage == 0) {
            activity.getTerminalView().requestFocus()
        }
    }
}

@Composable
private fun TerminalToolbar(
    activity: TermuxActivity,
    ui: TermuxUiState,
    extraKeysState: ExtraKeysState?,
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(initialPage = ui.toolbarPage) { 2 }
    val textFocusRequester = remember { FocusRequester() }

    LaunchedEffect(pagerState) {
        // Same contract as the original Termux `TerminalToolbarViewPager.OnPageChangeListener`
        // (`onPageSelected`): page 0 hands focus back to the terminal, page 1 hands it to the text
        // input. Because the terminal view and the text field are both text editors for the IME,
        // an already open keyboard simply keeps its state instead of closing and popping up again.
        // Focus must also be moved as soon as the page changes, otherwise keys typed right after
        // swiping back to the extra keys page still land in the toolbar input.
        snapshotFlow { pagerState.currentPage }.collect { page ->
            ui.toolbarPage = page
            if (page == 0) {
                activity.getTerminalView().requestFocus()
            } else {
                runCatching { textFocusRequester.requestFocus() }
            }
        }
    }

    HorizontalPager(
        state = pagerState,
        beyondViewportPageCount = 1,
        modifier = modifier.background(Color.Black)
    ) { page ->
        if (page == 0) {
            if (extraKeysState != null) {
                ExtraKeysBar(
                    extraKeysInfo = extraKeysState.extraKeysInfo,
                    allCaps = extraKeysState.allCaps,
                    state = extraKeysState,
                    onKeyClick = { button ->
                        activity.getTermuxTerminalExtraKeys()
                            ?.onExtraKeyButtonClick(button)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            ToolbarTextInput(
                activity = activity,
                ui = ui,
                focusRequester = textFocusRequester
            )
        }
    }
}

/**
 * Text input page of the terminal toolbar. Shows the typed command with a visible Material 3
 * underline so the empty page never looks blank, and keeps the IME open while swiping between the
 * extra keys and input pages.
 */
@Composable
private fun ToolbarTextInput(
    activity: TermuxActivity,
    ui: TermuxUiState,
    focusRequester: FocusRequester
) {
    val colorScheme = MaterialTheme.colorScheme
    val focused = ui.toolbarTextFocused

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.Center
    ) {
        BasicTextField(
            value = ui.toolbarText,
            onValueChange = { ui.toolbarText = it },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged { ui.toolbarTextFocused = it.isFocused },
            textStyle = TextStyle(
                color = colorScheme.onSurface,
                fontSize = 16.sp
            ),
            singleLine = true,
            cursorBrush = SolidColor(colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { sendToolbarInput(activity, ui) })
        )
        Spacer(Modifier.height(6.dp))
        // Visible underline: thicker and primary-tinted while focused, dim otherwise.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (focused) 2.dp else 1.dp)
                .background(
                    if (focused) colorScheme.primary
                    else colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
        )
    }
}

private fun sendToolbarInput(activity: TermuxActivity, ui: TermuxUiState) {
    val session = activity.getCurrentSession() ?: return
    if (session.isRunning()) {
        var text = ui.toolbarText
        if (text.isEmpty()) text = "\r"
        session.write(text)
    } else {
        activity.getTermuxTerminalSessionClient().removeFinishedSession(session)
    }
    ui.toolbarText = ""
}

/**
 * Floating Material 3 copy/paste/more pill for the active terminal text selection. A non-focusable
 * Popup is used instead of a Dialog window because a Dialog window steals window focus, which
 * hides and re-shows the soft keyboard ("flicker") whenever the selection menu is shown or
 * dismissed. The popup inherits the window focus of the activity, so the IME stays put.
 */
@Composable
private fun SelectionActionsMenu(
    activity: TermuxActivity,
    ui: TermuxUiState,
    dialog: TermuxDialog.SelectionActions
) {
    val densityScale = LocalDensity.current.density
    val positionProvider = remember(
        dialog.anchorLeft,
        dialog.anchorTop,
        dialog.anchorRight,
        dialog.anchorBottom,
        densityScale
    ) {
        SelectionPillPositionProvider(
            dialog.anchorLeft,
            dialog.anchorTop,
            dialog.anchorRight,
            dialog.anchorBottom,
            densityScale
        )
    }

    Popup(
        popupPositionProvider = positionProvider,
        // Route dismissal through the activity so the terminal view also suppresses the menu for
        // the rest of the current selection. Otherwise the same tap's ACTION_UP re-shows the pill
        // and it looks like the pill flickers instead of closing.
        onDismissRequest = { activity.onSelectionActionsDismissed() },
        properties = PopupProperties(
            focusable = false,
            dismissOnClickOutside = true,
            dismissOnBackPress = true,
            clippingEnabled = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(percent = 50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SelectionPillItem(
                    label = stringResource(R.string.action_copy),
                    onClick = {
                        activity.onTextSelectionMenuActionSelected(
                            TextSelectionCursorController.ACTION_COPY
                        )
                    }
                )
                SelectionPillItem(
                    label = stringResource(R.string.action_paste),
                    enabled = dialog.canPaste,
                    onClick = {
                        activity.onTextSelectionMenuActionSelected(
                            TextSelectionCursorController.ACTION_PASTE
                        )
                    }
                )
                SelectionPillItem(
                    label = stringResource(R.string.action_more),
                    onClick = {
                        activity.onTextSelectionMenuActionSelected(
                            TextSelectionCursorController.ACTION_MORE
                        )
                    }
                )
            }
        }
    }
}

/** Positions the selection pill above the selected text, falling back below when there is no room. */
private class SelectionPillPositionProvider(
    private val anchorLeft: Int,
    private val anchorTop: Int,
    private val anchorRight: Int,
    private val anchorBottom: Int,
    private val densityScale: Float
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val margin = (8 * densityScale).toInt()
        val gap = (10 * densityScale).toInt()
        val centerX = (anchorLeft + anchorRight) / 2
        val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
        val x = (centerX - popupContentSize.width / 2).coerceIn(margin, maxX)

        val maxY = (windowSize.height - popupContentSize.height - margin).coerceAtLeast(margin)
        val above = anchorTop - popupContentSize.height - gap
        val y = if (above >= margin) above else (anchorBottom + gap).coerceIn(margin, maxY)
        return IntOffset(x, y)
    }
}

@Composable
private fun SelectionPillItem(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    Text(
        text = label,
        color = if (enabled) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp)
    )
}

/**
 * Material 3 floating list used by the "More" entry of the text selection actions menu. It replaces
 * the platform context menu so every action opens in the same Compose dialog style.
 */
@Composable
private fun MoreActionsMenu(
    activity: TermuxActivity,
    ui: TermuxUiState,
    dialog: TermuxDialog.MoreActions
) {
    val session = activity.getCurrentSession()
    val pid = session?.getPid() ?: -1
    val items = remember(dialog, pid) {
        buildList {
            add(TermuxActivity.MORE_ACTION_SESSIONS to
                activity.getString(R.string.action_sessions))
            add(TermuxActivity.MORE_ACTION_SELECT_URL to
                activity.getString(R.string.action_select_url))
            add(TermuxActivity.MORE_ACTION_SHARE_TRANSCRIPT to
                activity.getString(R.string.action_share_transcript))
            if (dialog.hasSelectedText) {
                add(TermuxActivity.MORE_ACTION_SHARE_SELECTED_TEXT to
                    activity.getString(R.string.action_share_selected_text))
            }
            if (dialog.autoFillEnabled) {
                add(TermuxActivity.MORE_ACTION_AUTOFILL_USERNAME to
                    activity.getString(R.string.action_autofill_username))
                add(TermuxActivity.MORE_ACTION_AUTOFILL_PASSWORD to
                    activity.getString(R.string.action_autofill_password))
            }
            add(TermuxActivity.MORE_ACTION_RESET_TERMINAL to
                activity.getString(R.string.action_reset_terminal))
            add(TermuxActivity.MORE_ACTION_KILL_PROCESS to
                activity.getString(R.string.action_kill_process, pid))
            add(TermuxActivity.MORE_ACTION_STYLING to
                activity.getString(R.string.action_style_terminal))
            add(TermuxActivity.MORE_ACTION_TOGGLE_KEEP_SCREEN_ON to
                activity.getString(R.string.action_toggle_keep_screen_on))
            add(TermuxActivity.MORE_ACTION_HELP to
                activity.getString(R.string.action_open_help))
            add(TermuxActivity.MORE_ACTION_SETTINGS to
                activity.getString(R.string.action_open_settings))
            add(TermuxActivity.MORE_ACTION_REPORT to
                activity.getString(R.string.action_report_issue))
        }
    }

    Dialog(
        onDismissRequest = { ui.dismissDialog() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(onClick = { ui.dismissDialog() }),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 380.dp)
                    .fillMaxWidth(0.9f)
                    .heightIn(max = 640.dp)
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .clickable { },
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 4.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(items) { (id, label) ->
                        if (id == TermuxActivity.MORE_ACTION_TOGGLE_KEEP_SCREEN_ON) {
                            MoreActionRow(
                                label = label,
                                // Checkbox reflects the current keep-screen-on state.
                                checked = dialog.keepScreenOn,
                                onClick = {
                                    activity.toggleKeepScreenOn()
                                    ui.showMoreActionsMenu(
                                        dialog.hasSelectedText,
                                        dialog.autoFillEnabled,
                                        activity.getTerminalView().getKeepScreenOn()
                                    )
                                }
                            )
                        } else {
                            MoreActionRow(label = label) {
                                activity.onTextSelectionMoreActionSelected(id)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Single row of the floating "More" list. Rows that represent a toggle show a Material 3 checkbox
 * so their state is visible, matching the original Termux options menu checkable items.
 */
@Composable
private fun MoreActionRow(
    label: String,
    checked: Boolean? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 15.sp,
            modifier = Modifier
                .weight(1f)
                .padding(start = 20.dp, end = 8.dp, top = 7.dp, bottom = 7.dp)
        )
        if (checked != null) {
            Checkbox(
                checked = checked,
                // Row handles the click; a live checkbox would fire twice for one tap.
                onCheckedChange = null,
                modifier = Modifier.padding(end = 12.dp)
            )
        }
    }
}

@Composable
private fun SessionListDialog(
    activity: TermuxActivity,
    ui: TermuxUiState
) {
    val sessions: List<TermuxSession> = remember(ui.sessionListRevision, activity.getTermuxService()) {
        activity.getTermuxService()?.getTermuxSessions()?.toList() ?: emptyList()
    }
    val listState = rememberLazyListState()
    val scrollTarget = ui.scrollToSessionIndex
    var renameTarget by remember { mutableStateOf<TerminalSession?>(null) }

    LaunchedEffect(Unit) {
        val currentIndex = sessions.indexOfFirst { it.getTerminalSession() === activity.getCurrentSession() }
        if (currentIndex >= 0) {
            listState.scrollToItem(currentIndex)
        }
    }
    LaunchedEffect(scrollTarget) {
        if (scrollTarget != null) {
            if (sessions.isNotEmpty()) {
                listState.animateScrollToItem(scrollTarget.coerceIn(0, sessions.size - 1))
            }
            ui.consumeScrollToSession()
        }
    }

    Dialog(
        onDismissRequest = { ui.dismissDialog() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth(0.92f)
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 4.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.action_sessions),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                    HorizontalDivider()

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        state = listState
                    ) {
                        itemsIndexed(sessions) { index, termuxSession ->
                            SessionRow(
                                activity = activity,
                                ui = ui,
                                index = index,
                                termuxSession = termuxSession,
                                onRenameRequest = { session -> renameTarget = session }
                            )
                        }
                    }

                    HorizontalDivider()
                    Row(modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        DialogActionButton(
                            text = stringResource(R.string.action_toggle_soft_keyboard),
                            onClick = {
                                ui.dismissDialog()
                                activity.getTermuxTerminalViewClient().onToggleSoftKeyboardRequest()
                            },
                            onLongClick = { activity.toggleTerminalToolbar() },
                            modifier = Modifier.weight(1f)
                        )
                        DialogActionButton(
                            text = stringResource(R.string.action_new_session),
                            onClick = {
                                activity.getTermuxTerminalSessionClient().addNewSession(false, null)
                            },
                            onLongClick = { showNewNamedSessionDialog(activity, ui) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                val target = renameTarget
                if (target != null) {
                    RenameSessionOverlay(
                        session = target,
                        onDismiss = { renameTarget = null },
                        onConfirm = { name ->
                            activity.getTermuxTerminalSessionClient().renameSession(target, name)
                            renameTarget = null
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxScope.RenameSessionOverlay(
    session: TerminalSession,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember(session) { mutableStateOf(session.mSessionName ?: "") }
    Box(
        modifier = Modifier
            .matchParentSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .clickable { },
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.title_rename_session),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(android.R.string.cancel))
                    }
                    TextButton(onClick = { onConfirm(name) }) {
                        Text(stringResource(R.string.action_rename_session_confirm))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsDialog(ui: TermuxUiState) {
    Dialog(
        onDismissRequest = { ui.dismissDialog() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(onClick = { ui.dismissDialog() })
                .systemBarsPadding()
                .imePadding()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(0.8f)
                    // Swallow taps inside the sheet so only the backdrop closes the dialog.
                    .clickable { },
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 4.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                SettingsScreen(
                    onClose = { ui.dismissDialog() },
                    onOpenReport = { title, markdown ->
                        ui.showReportDialog(title, markdown, true)
                    }
                )
            }
        }
    }
}

@Composable
private fun ReportDialog(activity: TermuxActivity, ui: TermuxUiState, dialog: TermuxDialog.Report) {
    val close = {
        if (dialog.returnToSettings) ui.showSettingsDialog() else ui.dismissDialog()
    }
    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(onClick = close)
                .systemBarsPadding()
                .imePadding()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(0.8f)
                    .clickable { },
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 4.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = dialog.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = close) {
                            Text(stringResource(R.string.action_close))
                        }
                    }
                    HorizontalDivider()
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
                        AndroidView(
                            factory = { context ->
                                TextView(context).apply {
                                    setTextIsSelectable(true)
                                    textSize = 12f
                                    movementMethod = ScrollingMovementMethod()
                                    isVerticalScrollBarEnabled = true
                                    setTextColor(textColor)
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                            update = { view ->
                                view.setTextColor(textColor)
                                view.text = MarkdownUtils.getSpannedMarkdownText(activity, dialog.markdown)
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DialogActionButton(
    text: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp
        )
    }
}

private fun showNewNamedSessionDialog(activity: TermuxActivity, ui: TermuxUiState) {
    ui.showTextInputDialog(
        title = activity.getString(R.string.title_create_named_session),
        initialText = "",
        positiveLabel = activity.getString(R.string.action_create_named_session_confirm),
        onPositive = TextCallback { text ->
            activity.getTermuxTerminalSessionClient().addNewSession(false, text)
        },
        neutralLabel = activity.getString(R.string.action_new_session_failsafe),
        onNeutral = TextCallback { text ->
            activity.getTermuxTerminalSessionClient().addNewSession(true, text)
        },
        negativeLabel = activity.getString(android.R.string.cancel),
        onNegative = null,
        onDismiss = null
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SessionRow(
    activity: TermuxActivity,
    ui: TermuxUiState,
    index: Int,
    termuxSession: TermuxSession,
    onRenameRequest: (TerminalSession) -> Unit
) {
    val session = termuxSession.getTerminalSession() ?: return
    val name = session.mSessionName ?: ""
    val title = session.getTitle() ?: ""
    val running = session.isRunning()
    val exitStatus = session.getExitStatus()
    val isCurrent = activity.getCurrentSession() === session
    val textColor = if (!running && exitStatus != 0) {
        Color.Red
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val styledTitle = buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
            append("[${index + 1}] ")
            append(name)
        }
        if (title.isNotEmpty()) {
            append(if (name.isEmpty()) "" else "\n")
            withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                append(title)
            }
        }
    }

    Text(
        text = styledTitle,
        color = textColor,
        textDecoration = if (running) null else TextDecoration.LineThrough,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isCurrent) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent
            )
            .combinedClickable(
                onClick = {
                    activity.getTermuxTerminalSessionClient().setCurrentSession(session)
                    ui.dismissDialog()
                },
                onLongClick = {
                    onRenameRequest(session)
                }
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
    )
}

@Composable
private fun TermuxDialogs(activity: TermuxActivity, ui: TermuxUiState) {
    val dialog = ui.dialog ?: return

    when (dialog) {
        is TermuxDialog.SessionList -> SessionListDialog(activity, ui)

        is TermuxDialog.SelectionActions -> SelectionActionsMenu(activity, ui, dialog)

        is TermuxDialog.MoreActions -> MoreActionsMenu(activity, ui, dialog)

        is TermuxDialog.Settings -> SettingsDialog(ui)

        is TermuxDialog.Report -> ReportDialog(activity, ui, dialog)

        is TermuxDialog.Message -> {
            val title = dialog.title
            val positiveLabel = dialog.positiveLabel
            val negativeLabel = dialog.negativeLabel
            val titleContent: (@Composable () -> Unit)? = if (title != null) {
                { Text(title) }
            } else {
                null
            }
            val dismissContent: (@Composable () -> Unit)? = if (negativeLabel != null) {
                {
                    TextButton(onClick = {
                        ui.dismissDialog()
                        dialog.onNegative?.run()
                    }) {
                        Text(negativeLabel)
                    }
                }
            } else {
                null
            }
            AlertDialog(
                onDismissRequest = {
                    ui.dismissDialog()
                    dialog.onDismiss?.run()
                },
                title = titleContent,
                text = { Text(dialog.message) },
                confirmButton = {
                    if (positiveLabel != null) {
                        TextButton(onClick = {
                            ui.dismissDialog()
                            dialog.onPositive?.run()
                        }) {
                            Text(positiveLabel)
                        }
                    }
                },
                dismissButton = dismissContent
            )
        }

        is TermuxDialog.TextInput -> {
            var value by remember(dialog) { mutableStateOf(dialog.initialText) }
            val negativeLabel = dialog.negativeLabel
            val neutralLabel = dialog.neutralLabel
            val onNeutral = dialog.onNeutral
            val dismissContent: (@Composable () -> Unit)? = if (negativeLabel != null) {
                {
                    TextButton(onClick = {
                        ui.dismissDialog()
                        dialog.onNegative?.run()
                    }) {
                        Text(negativeLabel)
                    }
                }
            } else {
                null
            }
            AlertDialog(
                onDismissRequest = {
                    ui.dismissDialog()
                    dialog.onDismiss?.run()
                },
                title = { Text(dialog.title) },
                text = {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Row {
                        if (neutralLabel != null && onNeutral != null) {
                            TextButton(onClick = {
                                ui.dismissDialog()
                                onNeutral.onText(value)
                            }) {
                                Text(neutralLabel)
                            }
                        }
                        TextButton(onClick = {
                            ui.dismissDialog()
                            dialog.onPositive.onText(value)
                        }) {
                            Text(dialog.positiveLabel)
                        }
                    }
                },
                dismissButton = dismissContent
            )
        }

        is TermuxDialog.UrlSelection -> {
            AlertDialog(
                onDismissRequest = { ui.dismissDialog() },
                title = { Text(stringResource(R.string.title_select_url_dialog)) },
                text = {
                    LazyColumn {
                        items(dialog.urls) { url ->
                            UrlRow(
                                url = url,
                                onClick = {
                                    ui.dismissDialog()
                                    ShareUtils.copyTextToClipboard(
                                        activity,
                                        url,
                                        activity.getString(R.string.msg_select_url_copied_to_clipboard)
                                    )
                                },
                                onLongClick = {
                                    ui.dismissDialog()
                                    ShareUtils.openUrl(activity, url)
                                }
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { ui.dismissDialog() }) {
                        Text(stringResource(android.R.string.cancel))
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UrlRow(
    url: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Text(
        text = url,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 10.dp)
    )
}
