package com.termux.app.ui

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.res.painterResource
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.termux.R
import com.termux.app.TermuxActivity
import com.termux.app.activities.SettingsActivity
import com.termux.shared.activity.ActivityUtils
import com.termux.shared.interact.ShareUtils
import com.termux.shared.termux.shell.command.runner.terminal.TermuxSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private data class TerminalLayout(
    val marginHorizontal: Int,
    val marginVertical: Int,
    val toolbarRows: Int,
    val toolbarScale: Float
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TermuxMainScreen(activity: TermuxActivity) {
    val ui = activity.getTermuxUiState()
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val sessionsRevision = ui.sessionListRevision

    LaunchedEffect(ui.drawerOpen) {
        if (ui.drawerOpen) {
            if (!drawerState.isOpen) drawerState.open()
        } else {
            if (drawerState.isOpen) drawerState.close()
        }
    }
    LaunchedEffect(drawerState) {
        snapshotFlow { drawerState.isOpen }.collect { open ->
            if (ui.drawerOpen != open) ui.drawerOpen = open
        }
    }

    TermuxTerminalTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(ui.terminalBackgroundColor))
        ) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = !ui.drawerLocked,
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .displayCutoutPadding(),
                drawerContent = {
                    ModalDrawerSheet(modifier = Modifier.width(240.dp)) {
                        DrawerContent(activity, ui, scope, drawerState, sessionsRevision)
                    }
                }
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
        snapshotFlow { pagerState.settledPage }.collect { page ->
            ui.toolbarPage = page
            if (page == 0) {
                activity.getTerminalView().requestFocus()
            } else {
                withFrameNanos { }
                runCatching { textFocusRequester.requestFocus() }
            }
        }
    }
    LaunchedEffect(ui.toolbarPage) {
        if (ui.toolbarPage != pagerState.currentPage && ui.toolbarPage in 0..1) {
            pagerState.animateScrollToPage(ui.toolbarPage)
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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = ui.toolbarText,
                    onValueChange = { ui.toolbarText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(textFocusRequester)
                        .onFocusChanged { ui.toolbarTextFocused = it.isFocused },
                    textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                    singleLine = true,
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { sendToolbarInput(activity, ui) })
                )
            }
        }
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

@Composable
private fun DrawerContent(
    activity: TermuxActivity,
    ui: TermuxUiState,
    scope: CoroutineScope,
    drawerState: DrawerState,
    sessionsRevision: Int
) {
    val sessions: List<TermuxSession> = remember(sessionsRevision, activity.getTermuxService()) {
        activity.getTermuxService()?.getTermuxSessions()?.toList() ?: emptyList()
    }
    val listState = rememberLazyListState()
    val scrollTarget = ui.scrollToSessionIndex

    LaunchedEffect(scrollTarget) {
        if (scrollTarget != null) {
            if (sessions.isNotEmpty()) {
                listState.animateScrollToItem(scrollTarget.coerceIn(0, sessions.size - 1))
            }
            ui.consumeScrollToSession()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            IconButton(
                onClick = {
                    scope.launch { drawerState.close() }
                    ActivityUtils.startActivity(
                        activity,
                        Intent(activity, SettingsActivity::class.java)
                    )
                }
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_settings),
                    contentDescription = stringResource(R.string.action_open_settings)
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            state = listState
        ) {
            itemsIndexed(sessions) { index, termuxSession ->
                SessionRow(activity, index, termuxSession)
            }
        }

        Row(modifier = Modifier.fillMaxWidth().height(48.dp)) {
            DrawerActionButton(
                text = stringResource(R.string.action_toggle_soft_keyboard),
                onClick = {
                    activity.getTermuxTerminalViewClient().onToggleSoftKeyboardRequest()
                    activity.closeDrawers()
                },
                onLongClick = { activity.toggleTerminalToolbar() },
                modifier = Modifier.weight(1f)
            )
            DrawerActionButton(
                text = stringResource(R.string.action_new_session),
                onClick = {
                    activity.getTermuxTerminalSessionClient().addNewSession(false, null)
                },
                onLongClick = { showNewNamedSessionDialog(activity, ui) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerActionButton(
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
    index: Int,
    termuxSession: TermuxSession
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
            append(if (name.isEmpty()) " " else "\n")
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
                    activity.closeDrawers()
                },
                onLongClick = {
                    activity.getTermuxTerminalSessionClient().renameSession(session)
                }
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
    )
}

@Composable
private fun TermuxDialogs(activity: TermuxActivity, ui: TermuxUiState) {
    val dialog = ui.dialog ?: return

    when (dialog) {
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
