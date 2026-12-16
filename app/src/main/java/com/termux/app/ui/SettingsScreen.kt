package com.termux.app.ui

import android.content.Context
import android.os.Environment
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.termux.R
import com.termux.app.models.UserAction
import com.termux.shared.activities.ReportActivity
import com.termux.shared.android.AndroidUtils
import com.termux.shared.android.PackageUtils
import com.termux.shared.file.FileUtils
import com.termux.shared.interact.ShareUtils
import com.termux.shared.logger.Logger
import com.termux.shared.models.ReportInfo
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.TermuxUtils
import com.termux.shared.termux.settings.preferences.TermuxAPIAppSharedPreferences
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences
import com.termux.shared.termux.settings.preferences.TermuxFloatAppSharedPreferences
import com.termux.shared.termux.settings.preferences.TermuxTaskerAppSharedPreferences
import com.termux.shared.termux.settings.preferences.TermuxWidgetAppSharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ROUTE_ROOT = "root"
private const val ROUTE_TERMUX = "termux"
private const val ROUTE_TERMUX_DEBUGGING = "termux_debugging"
private const val ROUTE_TERMUX_IO = "termux_io"
private const val ROUTE_TERMUX_VIEW = "termux_view"
private const val ROUTE_API = "api"
private const val ROUTE_FLOAT = "float"
private const val ROUTE_TASKER = "tasker"
private const val ROUTE_WIDGET = "widget"

private fun parentRoute(route: String): String = when (route) {
    ROUTE_TERMUX_DEBUGGING, ROUTE_TERMUX_IO, ROUTE_TERMUX_VIEW -> ROUTE_TERMUX
    ROUTE_TERMUX, ROUTE_API, ROUTE_FLOAT, ROUTE_TASKER, ROUTE_WIDGET -> ROUTE_ROOT
    else -> ROUTE_ROOT
}

@Composable
fun SettingsScreen(
    onClose: (() -> Unit)? = null,
    onOpenReport: ((title: String, markdown: String) -> Unit)? = null
) {
    val context = LocalContext.current
    var route by rememberSaveable { mutableStateOf(ROUTE_ROOT) }
    var availablePlugins by remember { mutableStateOf(setOf<String>()) }
    var donateVisible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        availablePlugins = withContext(Dispatchers.IO) {
            runCatching {
                buildSet {
                    if (TermuxAPIAppSharedPreferences.build(context, false) != null) add(ROUTE_API)
                    if (TermuxFloatAppSharedPreferences.build(context, false) != null) add(ROUTE_FLOAT)
                    if (TermuxTaskerAppSharedPreferences.build(context, false) != null) add(ROUTE_TASKER)
                    if (TermuxWidgetAppSharedPreferences.build(context, false) != null) add(ROUTE_WIDGET)
                }
            }.getOrDefault(emptySet())
        }
        donateVisible = withContext(Dispatchers.IO) {
            runCatching {
                val digest = PackageUtils.getSigningCertificateSHA256DigestForPackage(context)
                if (digest != null) {
                    val apkRelease = TermuxUtils.getAPKRelease(digest)
                    apkRelease != null &&
                        apkRelease != TermuxConstants.APK_RELEASE_GOOGLE_PLAYSTORE_SIGNING_CERTIFICATE_SHA256_DIGEST
                } else {
                    false
                }
            }.getOrDefault(false)
        }
    }

    BackHandler(enabled = route != ROUTE_ROOT || onClose != null) {
        if (route != ROUTE_ROOT) route = parentRoute(route) else onClose?.invoke()
    }

    when (route) {
        ROUTE_TERMUX -> SettingsListScreen(
            title = stringResource(R.string.termux_preferences_title),
            onBack = { route = ROUTE_ROOT }
        ) {
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    SettingsRow(
                        title = stringResource(R.string.termux_debugging_preferences_title),
                        summary = stringResource(R.string.termux_debugging_preferences_summary),
                        onClick = { route = ROUTE_TERMUX_DEBUGGING }
                    )
                }
                item {
                    SettingsRow(
                        title = stringResource(R.string.termux_terminal_io_preferences_title),
                        summary = stringResource(R.string.termux_terminal_io_preferences_summary),
                        onClick = { route = ROUTE_TERMUX_IO }
                    )
                }
                item {
                    SettingsRow(
                        title = stringResource(R.string.termux_terminal_view_preferences_title),
                        summary = stringResource(R.string.termux_terminal_view_preferences_summary),
                        onClick = { route = ROUTE_TERMUX_VIEW }
                    )
                }
            }
        }

        ROUTE_TERMUX_DEBUGGING -> TermuxDebuggingScreen(onBack = { route = ROUTE_TERMUX })
        ROUTE_TERMUX_IO -> TermuxTerminalIoScreen(onBack = { route = ROUTE_TERMUX })
        ROUTE_TERMUX_VIEW -> TermuxTerminalViewScreen(onBack = { route = ROUTE_TERMUX })
        ROUTE_API -> TermuxApiDebugScreen(onBack = { route = ROUTE_ROOT })
        ROUTE_FLOAT -> TermuxFloatDebugScreen(onBack = { route = ROUTE_ROOT })
        ROUTE_TASKER -> TermuxTaskerDebugScreen(onBack = { route = ROUTE_ROOT })
        ROUTE_WIDGET -> TermuxWidgetDebugScreen(onBack = { route = ROUTE_ROOT })

        else -> SettingsListScreen(
            title = stringResource(R.string.title_activity_termux_settings),
            onBack = null,
            onClose = onClose
        ) {
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    SettingsRow(
                        title = stringResource(R.string.termux_preferences_title),
                        summary = stringResource(R.string.termux_preferences_summary),
                        onClick = { route = ROUTE_TERMUX }
                    )
                }
                if (ROUTE_API in availablePlugins) {
                    item {
                        SettingsRow(
                            title = stringResource(R.string.termux_api_preferences_title),
                            summary = stringResource(R.string.termux_api_preferences_summary),
                            onClick = { route = ROUTE_API }
                        )
                    }
                }
                if (ROUTE_FLOAT in availablePlugins) {
                    item {
                        SettingsRow(
                            title = stringResource(R.string.termux_float_preferences_title),
                            summary = stringResource(R.string.termux_float_preferences_summary),
                            onClick = { route = ROUTE_FLOAT }
                        )
                    }
                }
                if (ROUTE_TASKER in availablePlugins) {
                    item {
                        SettingsRow(
                            title = stringResource(R.string.termux_tasker_preferences_title),
                            summary = stringResource(R.string.termux_tasker_preferences_summary),
                            onClick = { route = ROUTE_TASKER }
                        )
                    }
                }
                if (ROUTE_WIDGET in availablePlugins) {
                    item {
                        SettingsRow(
                            title = stringResource(R.string.termux_widget_preferences_title),
                            summary = stringResource(R.string.termux_widget_preferences_summary),
                            onClick = { route = ROUTE_WIDGET }
                        )
                    }
                }
                item {
                    SettingsRow(
                        title = stringResource(R.string.about_preference_title),
                        summary = null,
                        onClick = { openAbout(context, onOpenReport) }
                    )
                }
                if (donateVisible) {
                    item {
                        SettingsRow(
                            title = stringResource(R.string.donate_preference_title),
                            summary = null,
                            onClick = { ShareUtils.openUrl(context, TermuxConstants.TERMUX_DONATE_URL) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TermuxDebuggingScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val preferences: TermuxAppSharedPreferences? =
        remember { TermuxAppSharedPreferences.build(context, false) }
    val title = stringResource(R.string.termux_debugging_preferences_title)
    if (preferences == null) {
        SettingsListScreen(title, onBack) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Unable to read Termux preferences")
            }
        }
        return
    }

    var logLevel by remember { mutableStateOf(preferences.getLogLevel()) }
    var keyLogging by remember { mutableStateOf(preferences.isTerminalViewKeyLoggingEnabled()) }
    var pluginErrors by remember {
        mutableStateOf(preferences.arePluginErrorNotificationsEnabled(false))
    }
    var crashReports by remember {
        mutableStateOf(preferences.areCrashReportNotificationsEnabled(false))
    }

    SettingsListScreen(title = title, onBack = onBack) {
        LazyColumn(Modifier.fillMaxSize()) {
            item { SettingsCategoryHeader(stringResource(R.string.termux_logging_header)) }
            item {
                LogLevelRow(
                    currentLevel = logLevel,
                    onLevelSelected = {
                        preferences.setLogLevel(context, it)
                        logLevel = preferences.getLogLevel()
                    }
                )
            }
            item {
                SettingsSwitchRow(
                    title = stringResource(R.string.termux_terminal_view_key_logging_enabled_title),
                    summary = stringResource(
                        if (keyLogging) R.string.termux_terminal_view_key_logging_enabled_on
                        else R.string.termux_terminal_view_key_logging_enabled_off
                    ),
                    checked = keyLogging,
                    onCheckedChange = {
                        keyLogging = it
                        preferences.setTerminalViewKeyLoggingEnabled(it)
                    }
                )
            }
            item {
                SettingsSwitchRow(
                    title = stringResource(R.string.termux_plugin_error_notifications_enabled_title),
                    summary = stringResource(
                        if (pluginErrors) R.string.termux_plugin_error_notifications_enabled_on
                        else R.string.termux_plugin_error_notifications_enabled_off
                    ),
                    checked = pluginErrors,
                    onCheckedChange = {
                        pluginErrors = it
                        preferences.setPluginErrorNotificationsEnabled(it)
                    }
                )
            }
            item {
                SettingsSwitchRow(
                    title = stringResource(R.string.termux_crash_report_notifications_enabled_title),
                    summary = stringResource(
                        if (crashReports) R.string.termux_crash_report_notifications_enabled_on
                        else R.string.termux_crash_report_notifications_enabled_off
                    ),
                    checked = crashReports,
                    onCheckedChange = {
                        crashReports = it
                        preferences.setCrashReportNotificationsEnabled(it)
                    }
                )
            }
        }
    }
}

@Composable
private fun TermuxTerminalIoScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val preferences: TermuxAppSharedPreferences? =
        remember { TermuxAppSharedPreferences.build(context, false) }
    val title = stringResource(R.string.termux_terminal_io_preferences_title)
    if (preferences == null) {
        SettingsListScreen(title, onBack) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Unable to read Termux preferences")
            }
        }
        return
    }

    var softKeyboard by remember { mutableStateOf(preferences.isSoftKeyboardEnabled()) }
    var softKeyboardNoHardware by remember {
        mutableStateOf(preferences.isSoftKeyboardEnabledOnlyIfNoHardware())
    }

    SettingsListScreen(title = title, onBack = onBack) {
        LazyColumn(Modifier.fillMaxSize()) {
            item { SettingsCategoryHeader(stringResource(R.string.termux_keyboard_header)) }
            item {
                SettingsSwitchRow(
                    title = stringResource(R.string.termux_soft_keyboard_enabled_title),
                    summary = stringResource(
                        if (softKeyboard) R.string.termux_soft_keyboard_enabled_on
                        else R.string.termux_soft_keyboard_enabled_off
                    ),
                    checked = softKeyboard,
                    onCheckedChange = {
                        softKeyboard = it
                        preferences.setSoftKeyboardEnabled(it)
                    }
                )
            }
            item {
                SettingsSwitchRow(
                    title = stringResource(R.string.termux_soft_keyboard_enabled_only_if_no_hardware_title),
                    summary = stringResource(
                        if (softKeyboardNoHardware) R.string.termux_soft_keyboard_enabled_only_if_no_hardware_on
                        else R.string.termux_soft_keyboard_enabled_only_if_no_hardware_off
                    ),
                    checked = softKeyboardNoHardware,
                    onCheckedChange = {
                        softKeyboardNoHardware = it
                        preferences.setSoftKeyboardEnabledOnlyIfNoHardware(it)
                    }
                )
            }
        }
    }
}

@Composable
private fun TermuxTerminalViewScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val preferences: TermuxAppSharedPreferences? =
        remember { TermuxAppSharedPreferences.build(context, false) }
    val title = stringResource(R.string.termux_terminal_view_preferences_title)
    if (preferences == null) {
        SettingsListScreen(title, onBack) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Unable to read Termux preferences")
            }
        }
        return
    }

    var marginAdjustment by remember {
        mutableStateOf(preferences.isTerminalMarginAdjustmentEnabled())
    }

    SettingsListScreen(title = title, onBack = onBack) {
        LazyColumn(Modifier.fillMaxSize()) {
            item { SettingsCategoryHeader(stringResource(R.string.termux_terminal_view_view_header)) }
            item {
                SettingsSwitchRow(
                    title = stringResource(R.string.termux_terminal_view_terminal_margin_adjustment_title),
                    summary = stringResource(
                        if (marginAdjustment) R.string.termux_terminal_view_terminal_margin_adjustment_on
                        else R.string.termux_terminal_view_terminal_margin_adjustment_off
                    ),
                    checked = marginAdjustment,
                    onCheckedChange = {
                        marginAdjustment = it
                        preferences.setTerminalMarginAdjustment(it)
                    }
                )
            }
        }
    }
}

@Composable
private fun TermuxApiDebugScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val preferences: TermuxAPIAppSharedPreferences? =
        remember { TermuxAPIAppSharedPreferences.build(context, false) }
    val title = stringResource(R.string.termux_api_preferences_title)
    if (preferences == null) {
        SettingsListScreen(title, onBack) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Termux:API is not installed")
            }
        }
        return
    }

    var logLevel by remember { mutableStateOf(preferences.getLogLevel(true)) }

    SettingsListScreen(title = title, onBack = onBack) {
        LazyColumn(Modifier.fillMaxSize()) {
            item { SettingsCategoryHeader(stringResource(R.string.termux_logging_header)) }
            item {
                LogLevelRow(
                    currentLevel = logLevel,
                    onLevelSelected = {
                        preferences.setLogLevel(context, it, true)
                        logLevel = preferences.getLogLevel(true)
                    }
                )
            }
        }
    }
}

@Composable
private fun TermuxFloatDebugScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val preferences: TermuxFloatAppSharedPreferences? =
        remember { TermuxFloatAppSharedPreferences.build(context, false) }
    val title = stringResource(R.string.termux_float_preferences_title)
    if (preferences == null) {
        SettingsListScreen(title, onBack) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Termux:Float is not installed")
            }
        }
        return
    }

    var logLevel by remember { mutableStateOf(preferences.getLogLevel(true)) }
    var keyLogging by remember {
        mutableStateOf(preferences.isTerminalViewKeyLoggingEnabled(true))
    }

    SettingsListScreen(title = title, onBack = onBack) {
        LazyColumn(Modifier.fillMaxSize()) {
            item { SettingsCategoryHeader(stringResource(R.string.termux_logging_header)) }
            item {
                LogLevelRow(
                    currentLevel = logLevel,
                    onLevelSelected = {
                        preferences.setLogLevel(context, it, true)
                        logLevel = preferences.getLogLevel(true)
                    }
                )
            }
            item {
                SettingsSwitchRow(
                    title = stringResource(R.string.termux_terminal_view_key_logging_enabled_title),
                    summary = stringResource(
                        if (keyLogging) R.string.termux_terminal_view_key_logging_enabled_on
                        else R.string.termux_terminal_view_key_logging_enabled_off
                    ),
                    checked = keyLogging,
                    onCheckedChange = {
                        keyLogging = it
                        preferences.setTerminalViewKeyLoggingEnabled(it, true)
                    }
                )
            }
        }
    }
}

@Composable
private fun TermuxTaskerDebugScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val preferences: TermuxTaskerAppSharedPreferences? =
        remember { TermuxTaskerAppSharedPreferences.build(context, false) }
    val title = stringResource(R.string.termux_tasker_preferences_title)
    if (preferences == null) {
        SettingsListScreen(title, onBack) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Termux:Tasker is not installed")
            }
        }
        return
    }

    var logLevel by remember { mutableStateOf(preferences.getLogLevel(true)) }

    SettingsListScreen(title = title, onBack = onBack) {
        LazyColumn(Modifier.fillMaxSize()) {
            item { SettingsCategoryHeader(stringResource(R.string.termux_logging_header)) }
            item {
                LogLevelRow(
                    currentLevel = logLevel,
                    onLevelSelected = {
                        preferences.setLogLevel(context, it, true)
                        logLevel = preferences.getLogLevel(true)
                    }
                )
            }
        }
    }
}

@Composable
private fun TermuxWidgetDebugScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val preferences: TermuxWidgetAppSharedPreferences? =
        remember { TermuxWidgetAppSharedPreferences.build(context, false) }
    val title = stringResource(R.string.termux_widget_preferences_title)
    if (preferences == null) {
        SettingsListScreen(title, onBack) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Termux:Widget is not installed")
            }
        }
        return
    }

    var logLevel by remember { mutableStateOf(preferences.getLogLevel(true)) }

    SettingsListScreen(title = title, onBack = onBack) {
        LazyColumn(Modifier.fillMaxSize()) {
            item { SettingsCategoryHeader(stringResource(R.string.termux_logging_header)) }
            item {
                LogLevelRow(
                    currentLevel = logLevel,
                    onLevelSelected = {
                        preferences.setLogLevel(context, it, true)
                        logLevel = preferences.getLogLevel(true)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsListScreen(
    title: String,
    onBack: (() -> Unit)?,
    onClose: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Scaffold(
        // The settings screen is hosted inside a Compose dialog that already applies system bar
        // padding. Default Scaffold insets would be added a second time and clip the bottom row.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    when {
                        onBack != null -> {
                            IconButton(onClick = onBack) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_arrow_back),
                                    contentDescription = stringResource(R.string.action_back)
                                )
                            }
                        }
                        onClose != null -> {
                            IconButton(onClick = onClose) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close),
                                    contentDescription = stringResource(R.string.action_close)
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsCategoryHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsRow(
    title: String,
    summary: String?,
    onClick: () -> Unit
) {
    val supportingContent: (@Composable () -> Unit)? = if (summary != null) {
        { Text(summary) }
    } else {
        null
    }
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = supportingContent,
        trailingContent = { Text("›", fontSize = 22.sp) },
        modifier = Modifier.clickable(onClick = onClick)
    )
    HorizontalDivider()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsSwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(summary) },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        },
        modifier = Modifier.clickable { onCheckedChange(!checked) }
    )
    HorizontalDivider()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogLevelRow(
    currentLevel: Int,
    onLevelSelected: (Int) -> Unit
) {
    val context = LocalContext.current
    val levels = remember { Logger.getLogLevelsArray() }
    val labels = remember(levels) { Logger.getLogLevelLabelsArray(context, levels, true) }
    val entries = remember(levels, labels) {
        levels.indices.map { index ->
            levels[index].toString().toInt() to labels[index].toString()
        }
    }
    var showDialog by remember { mutableStateOf(false) }
    val currentLabel = entries.firstOrNull { it.first == currentLevel }?.second
        ?: currentLevel.toString()

    ListItem(
        headlineContent = { Text(stringResource(R.string.termux_log_level_title)) },
        supportingContent = { Text(currentLabel) },
        modifier = Modifier.clickable { showDialog = true }
    )
    HorizontalDivider()

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(stringResource(R.string.termux_log_level_title)) },
            text = {
                Column {
                    entries.forEach { (value, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showDialog = false
                                    onLevelSelected(value)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = value == currentLevel,
                                onClick = {
                                    showDialog = false
                                    onLevelSelected(value)
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text(stringResource(android.R.string.ok))
                }
            }
        )
    }
}

private fun openAbout(context: Context, onOpenReport: ((title: String, markdown: String) -> Unit)?) {
    Thread {
        val title = "About"
        val aboutString = StringBuilder()
        aboutString.append(
            TermuxUtils.getAppInfoMarkdownString(
                context,
                TermuxUtils.AppInfoMode.TERMUX_AND_PLUGIN_PACKAGES
            )
        )
        aboutString.append("\n\n")
            .append(AndroidUtils.getDeviceInfoMarkdownString(context, true))
        aboutString.append("\n\n")
            .append(TermuxUtils.getImportantLinksMarkdownString(context))

        val reportCallback = onOpenReport
        if (reportCallback != null) {
            val markdown = aboutString.toString()
            Handler(Looper.getMainLooper()).post { reportCallback(title, markdown) }
            return@Thread
        }

        val userActionName = UserAction.ABOUT.getName()
        val reportInfo = ReportInfo(
            userActionName,
            TermuxConstants.TERMUX_APP.TERMUX_SETTINGS_ACTIVITY_NAME,
            title
        )
        reportInfo.setReportString(aboutString.toString())
        reportInfo.setReportSaveFileLabelAndPath(
            userActionName,
            Environment.getExternalStorageDirectory().toString() + "/" +
                FileUtils.sanitizeFileName(
                    TermuxConstants.TERMUX_APP_NAME + "-" + userActionName + ".log",
                    true,
                    true
                )
        )

        ReportActivity.startReportActivity(context, reportInfo)
    }.start()
}
