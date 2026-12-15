package com.termux.app.api.file

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Patterns
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.termux.R
import com.termux.app.TermuxService
import com.termux.app.ui.TermuxTheme
import com.termux.shared.android.PackageUtils
import com.termux.shared.data.DataUtils
import com.termux.shared.data.IntentUtils
import com.termux.shared.logger.Logger
import com.termux.shared.net.uri.UriScheme
import com.termux.shared.net.uri.UriUtils
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.TermuxConstants.TERMUX_APP
import com.termux.shared.termux.TermuxConstants.TERMUX_APP.TERMUX_SERVICE
import com.termux.shared.termux.settings.properties.TermuxAppSharedProperties
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream

class FileReceiverActivity : AppCompatActivity() {

    private var finishOnDismissNameDialog = true
    private var handled = false
    private var pendingInputStream: InputStream? = null
    private var errorMessage by mutableStateOf<String?>(null)
    private var namePrompt by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TermuxTheme {
                FileReceiverDialogs()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (handled) return
        handled = true
        processIntent()
    }

    private fun processIntent() {
        val receivedIntent = getIntent()
        val action = receivedIntent.action
        val type = receivedIntent.type
        val scheme = receivedIntent.scheme

        Logger.logVerbose(LOG_TAG, "Intent Received:\n" + IntentUtils.getIntentString(receivedIntent))

        val sharedTitle = IntentUtils.getStringExtraIfSet(receivedIntent, Intent.EXTRA_TITLE, null)

        if (Intent.ACTION_SEND == action && type != null) {
            val sharedText = receivedIntent.getStringExtra(Intent.EXTRA_TEXT)
            @Suppress("DEPRECATION")
            val sharedUri = receivedIntent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)

            if (sharedUri != null) {
                handleContentUri(sharedUri, sharedTitle)
            } else if (sharedText != null) {
                if (isSharedTextAnUrl(sharedText)) {
                    handleUrlAndFinish(sharedText)
                } else {
                    var subject = IntentUtils.getStringExtraIfSet(receivedIntent, Intent.EXTRA_SUBJECT, null)
                    if (subject == null) subject = sharedTitle
                    val fileName = if (subject != null) subject + ".txt" else null
                    promptNameAndSave(
                        ByteArrayInputStream(sharedText.toByteArray(Charsets.UTF_8)),
                        fileName
                    )
                }
            } else {
                showErrorDialogAndQuit("Send action without content - nothing to save.")
            }
        } else {
            val dataUri = receivedIntent.data
            if (dataUri == null) {
                showErrorDialogAndQuit("Data uri not passed.")
                return
            }

            if (UriScheme.SCHEME_CONTENT == scheme) {
                handleContentUri(dataUri, sharedTitle)
            } else if (UriScheme.SCHEME_FILE == scheme) {
                Logger.logVerbose(
                    LOG_TAG,
                    "uri: \"$dataUri\", path: \"${dataUri.path}\", fragment: \"${dataUri.fragment}\""
                )

                val path = UriUtils.getUriFilePathWithFragment(dataUri)
                if (path == null) {
                    showErrorDialogAndQuit("File path from data uri is null, empty or invalid.")
                    return
                }
                if (DataUtils.isNullOrEmpty(path)) {
                    showErrorDialogAndQuit("File path from data uri is null, empty or invalid.")
                    return
                }

                val file = File(path)
                try {
                    promptNameAndSave(FileInputStream(file), file.name)
                } catch (e: FileNotFoundException) {
                    showErrorDialogAndQuit("Cannot open file: ${e.message}.")
                }
            } else {
                showErrorDialogAndQuit("Unable to receive any file or URL.")
            }
        }
    }

    private fun showErrorDialogAndQuit(message: String) {
        finishOnDismissNameDialog = false
        namePrompt = null
        errorMessage = message
    }

    private fun handleContentUri(uri: Uri, subjectFromIntent: String?) {
        try {
            Logger.logVerbose(
                LOG_TAG,
                "uri: \"$uri\", path: \"${uri.path}\", fragment: \"${uri.fragment}\""
            )

            var attachmentFileName: String? = null
            val projection = arrayOf(OpenableColumns.DISPLAY_NAME)
            contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val fileNameColumnId = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (fileNameColumnId >= 0) {
                        attachmentFileName = cursor.getString(fileNameColumnId)
                    }
                }
            }

            if (attachmentFileName == null) attachmentFileName = subjectFromIntent
            if (attachmentFileName == null) {
                attachmentFileName = UriUtils.getUriFileBasename(uri, true)
            }

            val inputStream = contentResolver.openInputStream(uri)
            if (inputStream == null) {
                showErrorDialogAndQuit("Unable to open shared content: $uri")
                return
            }
            promptNameAndSave(inputStream, attachmentFileName)
        } catch (e: Exception) {
            showErrorDialogAndQuit("Unable to handle shared content:\n\n${e.message}")
            Logger.logStackTraceWithMessage(LOG_TAG, "handleContentUri(uri=$uri) failed", e)
        }
    }

    private fun promptNameAndSave(input: InputStream, attachmentFileName: String?) {
        pendingInputStream = input
        namePrompt = attachmentFileName ?: ""
    }

    private fun saveStreamWithName(input: InputStream, attachmentFileName: String): File? {
        val receiveDir = File(TERMUX_RECEIVEDIR)

        if (DataUtils.isNullOrEmpty(attachmentFileName)) {
            showErrorDialogAndQuit("File name cannot be null or empty")
            return null
        }

        if (!receiveDir.isDirectory && !receiveDir.mkdirs()) {
            showErrorDialogAndQuit("Cannot create directory: ${receiveDir.absolutePath}")
            return null
        }

        try {
            val outFile = File(receiveDir, attachmentFileName)
            FileOutputStream(outFile).use { output ->
                val buffer = ByteArray(4096)
                while (true) {
                    val readBytes = input.read(buffer)
                    if (readBytes <= 0) break
                    output.write(buffer, 0, readBytes)
                }
            }
            return outFile
        } catch (e: IOException) {
            showErrorDialogAndQuit("Error saving file:\n\n$e")
            Logger.logStackTraceWithMessage(LOG_TAG, "Error saving file", e)
            return null
        }
    }

    private fun saveAndEdit(attachmentFileName: String) {
        val input = pendingInputStream ?: return
        pendingInputStream = null
        val outFile = input.use { saveStreamWithName(it, attachmentFileName) } ?: return

        val editorProgramFile = File(EDITOR_PROGRAM)
        if (!editorProgramFile.isFile) {
            showErrorDialogAndQuit(
                "The following file does not exist:\n\$HOME/bin/termux-file-editor\n\n" +
                    "Create this file as a script or a symlink - it will be called with the received file as only argument."
            )
            return
        }

        editorProgramFile.setExecutable(true)

        val scriptUri = UriUtils.getFileUri(EDITOR_PROGRAM)
        val executeIntent = Intent(TERMUX_SERVICE.ACTION_SERVICE_EXECUTE, scriptUri)
        executeIntent.setClass(this, TermuxService::class.java)
        executeIntent.putExtra(TERMUX_SERVICE.EXTRA_ARGUMENTS, arrayOf(outFile.absolutePath))
        startService(executeIntent)
        finish()
    }

    private fun saveAndOpenDirectory(attachmentFileName: String) {
        val input = pendingInputStream ?: return
        pendingInputStream = null
        if (input.use { saveStreamWithName(it, attachmentFileName) } == null) return

        val executeIntent = Intent(TERMUX_SERVICE.ACTION_SERVICE_EXECUTE)
        executeIntent.putExtra(TERMUX_SERVICE.EXTRA_WORKDIR, TERMUX_RECEIVEDIR)
        executeIntent.setClass(this, TermuxService::class.java)
        startService(executeIntent)
        finish()
    }

    private fun handleUrlAndFinish(url: String) {
        val urlOpenerProgramFile = File(URL_OPENER_PROGRAM)
        if (!urlOpenerProgramFile.isFile) {
            showErrorDialogAndQuit(
                "The following file does not exist:\n\$HOME/bin/termux-url-opener\n\n" +
                    "Create this file as a script or a symlink - it will be called with the shared URL as the first argument."
            )
            return
        }

        urlOpenerProgramFile.setExecutable(true)

        val urlOpenerProgramUri = UriUtils.getFileUri(URL_OPENER_PROGRAM)
        val executeIntent = Intent(TERMUX_SERVICE.ACTION_SERVICE_EXECUTE, urlOpenerProgramUri)
        executeIntent.setClass(this, TermuxService::class.java)
        executeIntent.putExtra(TERMUX_SERVICE.EXTRA_ARGUMENTS, arrayOf(url))
        startService(executeIntent)
        finish()
    }

    @Composable
    private fun FileReceiverDialogs() {
        val error = errorMessage
        val prompt = namePrompt

        if (error != null) {
            AlertDialog(
                onDismissRequest = {
                    errorMessage = null
                    finish()
                },
                title = { Text(API_TAG) },
                text = { Text(error) },
                confirmButton = {
                    TextButton(onClick = {
                        errorMessage = null
                        finish()
                    }) {
                        Text(stringResource(android.R.string.ok))
                    }
                }
            )
            return
        }

        if (prompt != null) {
            var value by remember(prompt) { mutableStateOf(prompt) }
            val title = stringResource(R.string.title_file_received)
            val editLabel = stringResource(R.string.action_file_received_edit)
            val openLabel = stringResource(R.string.action_file_received_open_directory)
            val cancelLabel = stringResource(android.R.string.cancel)

            AlertDialog(
                onDismissRequest = {
                    namePrompt = null
                    if (finishOnDismissNameDialog) finish()
                },
                title = { Text(title) },
                text = {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                dismissButton = {
                    TextButton(onClick = {
                        namePrompt = null
                        finish()
                    }) {
                        Text(cancelLabel)
                    }
                },
                confirmButton = {
                    Row {
                        TextButton(onClick = {
                            namePrompt = null
                            saveAndOpenDirectory(value)
                        }) {
                            Text(openLabel)
                        }
                        TextButton(onClick = {
                            namePrompt = null
                            saveAndEdit(value)
                        }) {
                            Text(editLabel)
                        }
                    }
                }
            )
        }
    }

    companion object {
        private val TERMUX_RECEIVEDIR =
            TermuxConstants.TERMUX_FILES_DIR_PATH + "/home/downloads"
        private val EDITOR_PROGRAM =
            TermuxConstants.TERMUX_HOME_DIR_PATH + "/bin/termux-file-editor"
        private val URL_OPENER_PROGRAM =
            TermuxConstants.TERMUX_HOME_DIR_PATH + "/bin/termux-url-opener"

        private val API_TAG = TermuxConstants.TERMUX_APP_NAME + "FileReceiver"
        private const val LOG_TAG = "FileReceiverActivity"

        @JvmStatic
        fun isSharedTextAnUrl(sharedText: String?): Boolean {
            if (sharedText == null || sharedText.isEmpty()) return false

            return Patterns.WEB_URL.matcher(sharedText).matches() ||
                java.util.regex.Pattern.matches("magnet:\\?xt=urn:btih:.*?", sharedText)
        }

        @JvmStatic
        fun updateFileReceiverActivityComponentsState(context: Context) {
            Thread {
                val properties = TermuxAppSharedProperties.getProperties()

                var state = !properties.isFileShareReceiverDisabled()
                Logger.logVerbose(
                    LOG_TAG,
                    "Setting " + TERMUX_APP.FILE_SHARE_RECEIVER_ACTIVITY_CLASS_NAME +
                        " component state to " + state
                )
                var errmsg = PackageUtils.setComponentState(
                    context,
                    TermuxConstants.TERMUX_PACKAGE_NAME,
                    TERMUX_APP.FILE_SHARE_RECEIVER_ACTIVITY_CLASS_NAME,
                    state,
                    null,
                    false,
                    false
                )
                if (errmsg != null) Logger.logError(LOG_TAG, errmsg)

                state = !properties.isFileViewReceiverDisabled()
                Logger.logVerbose(
                    LOG_TAG,
                    "Setting " + TERMUX_APP.FILE_VIEW_RECEIVER_ACTIVITY_CLASS_NAME +
                        " component state to " + state
                )
                errmsg = PackageUtils.setComponentState(
                    context,
                    TermuxConstants.TERMUX_PACKAGE_NAME,
                    TERMUX_APP.FILE_VIEW_RECEIVER_ACTIVITY_CLASS_NAME,
                    state,
                    null,
                    false,
                    false
                )
                if (errmsg != null) Logger.logError(LOG_TAG, errmsg)
            }.start()
        }
    }
}
