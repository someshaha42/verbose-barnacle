package app.absentmotion.ui.home

import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.absentmotion.R
import app.absentmotion.export.formatBytes
import app.absentmotion.library.AppSettings
import app.absentmotion.library.Backup
import app.absentmotion.library.MediaAccess
import app.absentmotion.library.ProjectStore
import app.absentmotion.platform.BitmapFactory
import app.absentmotion.platform.Context
import app.absentmotion.platform.DialogStatusBarIcons
import app.absentmotion.platform.LocalContext
import app.absentmotion.platform.appVersion
import app.absentmotion.platform.asImageBitmap
import app.absentmotion.platform.sheetDialogProperties
import app.absentmotion.ui.editor.PhoneScreen
import app.absentmotion.ui.theme.Am
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TitleBar(title: String, icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().background(Am.Card).statusBarsPadding().height(49.dp)) {
        Box(Modifier.size(48.dp).align(Alignment.CenterStart).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(icon, description, Modifier.size(24.dp), tint = Am.Navy)
        }
        Text(title, Modifier.align(Alignment.Center), color = Am.Navy, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(0.7.dp).background(Am.HomeLine))
    }
}

@Composable
internal fun rememberFileBitmap(file: File?, stamp: Long): ImageBitmap? {
    val bitmap by produceState<ImageBitmap?>(null, file?.path, stamp) {
        value = if (file == null || !file.isFile) null
        else withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull() }
    }
    return bitmap
}

@Composable
fun AboutScreen(onClose: () -> Unit) {
    val version = appVersion()
    Dialog(onClose, sheetDialogProperties()) {
        PhoneScreen {
            DialogStatusBarIcons(darkIcons = Am.Card.luminance() > 0.5f)
            Column(Modifier.fillMaxSize().background(Am.HomeBg).navigationBarsPadding()) {
                TitleBar(stringResource(R.string.settings_about), HomeIcons.Close, stringResource(R.string.action_close), onClose)
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(stringResource(R.string.about_version, version.ifEmpty { "3.0.0" }), color = Am.Navy, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.about_licence_line), color = Am.HomeInk, fontSize = 14.sp, lineHeight = 20.sp)
                    Text(stringResource(R.string.about_independent_note), color = Am.HomeMid, fontSize = 14.sp, lineHeight = 20.sp)
                    Text(stringResource(R.string.about_compatibility_note), color = Am.HomeMid, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
        }
    }
}

@Composable
internal fun BackupRows(settings: AppSettings, onRestored: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var workingTitle by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf(0f) }
    var resultTitle by remember { mutableStateOf<String?>(null) }
    var resultBody by remember { mutableStateOf<String?>(null) }

    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        workingTitle = context.getString(R.string.backup_backing_up_title)
        progress = 0f
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val ai = context.getExternalFilesDir(null)?.resolve("ai")
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        Backup.write(context.filesDir, out, includeMedia = true, ai = ai) { done, total ->
                            progress = (done.toFloat() / total.coerceAtLeast(1L)).coerceIn(0f, 1f)
                        }
                    } ?: error(context.getString(R.string.backup_open_failed))
                }
                resultTitle = context.getString(R.string.backup_result_title)
                resultBody = context.getString(R.string.backup_saved, uri.lastPathSegment ?: "backup.${Backup.EXTENSION}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                resultTitle = context.getString(R.string.backup_result_title)
                resultBody = context.getString(R.string.backup_error_generic, e.message ?: e.javaClass.simpleName)
            } finally {
                workingTitle = null
            }
        }
    }

    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        workingTitle = context.getString(R.string.backup_restoring_title)
        progress = 0f
        scope.launch {
            try {
                val restored = withContext(Dispatchers.IO) {
                    val ai = context.getExternalFilesDir(null)?.resolve("ai")
                    val store = ProjectStore(context)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        Backup.restore(store, context.filesDir, input, MediaAccess.forPhone(context.filesDir), ai)
                    } ?: error(context.getString(R.string.backup_open_failed))
                }
                onRestored()
                val parts = buildList {
                    val countStr = context.resources.getQuantityString(R.plurals.backup_projects, restored.added, restored.added)
                    add(context.getString(R.string.backup_restored, countStr))
                    if (restored.renamed > 0) add(context.resources.getQuantityString(R.plurals.backup_restored_copies, restored.renamed, restored.renamed.toString()))
                    if (restored.skipped > 0) add(context.resources.getQuantityString(R.plurals.backup_restored_skipped, restored.skipped, restored.skipped.toString()))
                }
                resultTitle = context.getString(R.string.backup_restore_result_title)
                resultBody = parts.joinToString("\n\n")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                resultTitle = context.getString(R.string.backup_restore_result_title)
                resultBody = context.getString(R.string.backup_error_generic, e.message ?: e.javaClass.simpleName)
            } finally {
                workingTitle = null
            }
        }
    }

    Column(Modifier.padding(horizontal = 6.dp).fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(Am.HomePanel)) {
        SwitchRow(stringResource(R.string.backup_weekly), settings.weeklyBackup, enabled = true) { settings.weeklyBackup = it }
    }
    Spacer(Modifier.height(CardGap))
    LinkRow(stringResource(R.string.backup_all_projects)) {
        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        createBackup.launch("AbsentMotion-$stamp.${Backup.EXTENSION}")
    }
    Spacer(Modifier.height(CardGap))
    LinkRow(stringResource(R.string.backup_restore)) {
        openBackup.launch(arrayOf("*/*"))
    }

    workingTitle?.let { title ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text(title, color = Am.Navy) },
            text = { LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {},
            containerColor = Am.Card,
        )
    }
    resultTitle?.let { title ->
        AlertDialog(
            onDismissRequest = { resultTitle = null; resultBody = null },
            title = { Text(title, color = Am.Navy) },
            text = { Text(resultBody.orEmpty(), color = Am.HomeInk) },
            confirmButton = { TextButton({ resultTitle = null; resultBody = null }) { Text(stringResource(R.string.ok), color = Am.Navy) } },
            containerColor = Am.Card,
        )
    }
}

private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

suspend fun autoBackupIfDue(context: Context, settings: AppSettings) {
    if (!settings.weeklyBackup) return
    val now = System.currentTimeMillis()
    if (now - settings.lastAutoBackup < WEEK_MS) return
    withContext(Dispatchers.IO) {
        runCatching {
            val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
            val name = "AbsentMotion-auto-$stamp.${Backup.EXTENSION}"
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/AbsentMotion")
            }
            val uri = context.contentResolver.insert(MediaStore.Files.getContentUri("external"), values) ?: return@runCatching
            context.contentResolver.openOutputStream(uri)?.use { out ->
                Backup.write(context.filesDir, out, includeMedia = false)
            }
            settings.lastAutoBackup = now
            settings.autoBackupUri = uri.toString()
        }
    }
}
