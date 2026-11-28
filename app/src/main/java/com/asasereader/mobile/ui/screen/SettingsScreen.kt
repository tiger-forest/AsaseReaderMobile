package com.asasereader.mobile.ui.screen

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.asasereader.mobile.data.local.AppSettings
import com.asasereader.mobile.data.local.LocalStorageHelper
import com.asasereader.mobile.data.model.ReaderStyle
import com.asasereader.mobile.data.model.RestorePolicy
import com.asasereader.mobile.data.model.ShelfSource
import com.asasereader.mobile.data.model.ShelfStats
import com.asasereader.mobile.data.model.ThemeMode
import com.asasereader.mobile.ui.LocalShelfUiState
import com.asasereader.mobile.ui.SyncUiState
import com.asasereader.mobile.ui.components.formatBytes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    initialPassword: String,
    stats: ShelfStats,
    syncState: SyncUiState,
    localShelfState: LocalShelfUiState,
    onThemeChange: (ThemeMode) -> Unit,
    onReaderStyleChange: (ReaderStyle) -> Unit,
    onShelfSourceChange: (ShelfSource) -> Unit,
    onLocalShelfPathChange: (String) -> Unit,
    onRefreshShelf: () -> Unit,
    onTestConnection: (String, String, String) -> Unit,
    onRestore: (String, String, String, RestorePolicy) -> Unit,
    onCancelRestore: () -> Unit,
    onClearOldBackups: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasStoragePerm by remember { mutableStateOf(LocalStorageHelper.hasAllFilesPermission(context)) }
    var pickerHintError by remember { mutableStateOf<String?>(null) }
    var showManualPathDialog by remember { mutableStateOf(false) }
    var manualPathInput by remember { mutableStateOf(settings.localShelfPath) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = LocalStorageHelper.hasAllFilesPermission(context)
                if (granted && !hasStoragePerm && settings.shelfSource == ShelfSource.LOCAL_FOLDER) {
                    onRefreshShelf()
                }
                hasStoragePerm = granted
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val legacyPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasStoragePerm = granted
        if (granted && settings.shelfSource == ShelfSource.LOCAL_FOLDER) {
            onRefreshShelf()
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val resolved = LocalStorageHelper.resolveTreeUriToPath(uri)
            if (resolved != null) {
                pickerHintError = null
                onLocalShelfPathChange(resolved)
            } else {
                pickerHintError = "无法将该目录解析为本地路径，请改用「手动输入路径」"
            }
        }
    }

    var url by remember { mutableStateOf(settings.webdavUrl) }
    var username by remember { mutableStateOf(settings.webdavUsername) }
    var password by remember { mutableStateOf(initialPassword) }
    var showPassword by remember { mutableStateOf(false) }

    var showRestoreDialog by remember { mutableStateOf(false) }
    var selectedPolicy by remember { mutableStateOf(settings.restorePolicy) }

    LaunchedEffect(settings.webdavUrl, settings.webdavUsername) {
        if (url.isEmpty() && settings.webdavUrl.isNotEmpty()) url = settings.webdavUrl
        if (username.isEmpty() && settings.webdavUsername.isNotEmpty()) username = settings.webdavUsername
    }
    LaunchedEffect(settings.localShelfPath) {
        if (manualPathInput.isEmpty() && settings.localShelfPath.isNotEmpty()) {
            manualPathInput = settings.localShelfPath
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 外观卡片
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("外观模式", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val modes = listOf(
                            ThemeMode.SYSTEM to "跟随系统",
                            ThemeMode.LIGHT to "日间纸感",
                            ThemeMode.DARK to "夜间炭黑"
                        )
                        modes.forEachIndexed { idx, (mode, label) ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
                                icon = {}
                            ) {
                                Text(label, maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    Text("阅读器风格", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val styles = listOf(
                            ReaderStyle.STANDARD to "标准风格",
                            ReaderStyle.PIXIV to "Pixiv 风格"
                        )
                        styles.forEachIndexed { idx, (style, label) ->
                            SegmentedButton(
                                selected = settings.readerStyle == style,
                                onClick = { onReaderStyleChange(style) },
                                shape = SegmentedButtonDefaults.itemShape(idx, styles.size),
                                icon = {}
                            ) {
                                Text(label, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }

            // 书库来源卡片
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("书库来源", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val sources = listOf(
                            ShelfSource.APP_WEBDAV to "WebDAV 同步",
                            ShelfSource.LOCAL_FOLDER to "手机本地目录"
                        )
                        sources.forEachIndexed { idx, (source, label) ->
                            SegmentedButton(
                                selected = settings.shelfSource == source,
                                onClick = { onShelfSourceChange(source) },
                                shape = SegmentedButtonDefaults.itemShape(idx, sources.size),
                                icon = {}
                            ) {
                                Text(label, maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    if (settings.shelfSource == ShelfSource.LOCAL_FOLDER) {
                        Text(
                            text = "直接读取手机存储中的 PC 端 shelf_dir 目录（需包含 library.json 与 chapters/），适合书库过大、不方便走 WebDAV 的场景。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (!hasStoragePerm) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "需要「所有文件访问权限」才能直接高速读取手机本地书库目录。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Button(
                                        onClick = {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                                runCatching {
                                                    context.startActivity(LocalStorageHelper.createManageAllFilesIntent(context))
                                                }.onFailure {
                                                    context.startActivity(LocalStorageHelper.createManageAllFilesFallbackIntent())
                                                }
                                            } else {
                                                legacyPermLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                                            }
                                        }
                                    ) {
                                        Text("前往授权")
                                    }
                                }
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = settings.localShelfPath.ifBlank { "尚未选择本地书库目录" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { folderPickerLauncher.launch(null) },
                                enabled = !localShelfState.isScanning,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("选择文件夹")
                            }
                            OutlinedButton(
                                onClick = onRefreshShelf,
                                enabled = !localShelfState.isScanning && settings.localShelfPath.isNotBlank(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (localShelfState.isScanning) "扫描中..." else "重新扫描")
                            }
                        }

                        TextButton(
                            onClick = {
                                manualPathInput = settings.localShelfPath
                                showManualPathDialog = true
                            }
                        ) {
                            Text("手动输入路径")
                        }

                        val displayMsg = pickerHintError ?: localShelfState.statusMessage
                        val isErr = pickerHintError != null || localShelfState.isError
                        if (!displayMsg.isNullOrBlank()) {
                            Surface(
                                color = if (isErr) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = displayMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isErr) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (settings.shelfSource == ShelfSource.APP_WEBDAV) {
                // WebDAV 云端同步卡片
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("WebDAV 云端恢复", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "固定从云端 AsaseReader/ 目录读取 latest.json 与最新备份包（单向只读拉取）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("WebDAV 地址") },
                        placeholder = { Text("https://example.com/dav") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("用户名") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("密码") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = "切换密码可见"
                                )
                            }
                        }
                    )

                    val busy = syncState.isTesting || syncState.isRestoring
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onTestConnection(url, username, password) },
                            enabled = !busy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (syncState.isTesting) "测试中..." else "测试连接")
                        }
                        Button(
                            onClick = {
                                selectedPolicy = settings.restorePolicy
                                showRestoreDialog = true
                            },
                            enabled = !busy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (syncState.isRestoring) "恢复中..." else "从云端恢复")
                        }
                    }

                    if (syncState.isRestoring) {
                        val p = syncState.progress
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (p != null && p.phase == "downloading" && p.totalBytes > 0) {
                                val fraction = (p.doneBytes.toFloat() / p.totalBytes.toFloat()).coerceIn(0f, 1f)
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "正在下载 ${p.detail}（${formatBytes(p.doneBytes)} / ${formatBytes(p.totalBytes)}）",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text(
                                    text = if (p?.phase == "extracting") "正在安全解压书库..." else "正在连接 WebDAV...",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            TextButton(onClick = onCancelRestore) {
                                Text("取消恢复")
                            }
                        }
                    }

                    if (!syncState.statusMessage.isNullOrBlank()) {
                        Surface(
                            color = if (syncState.isError) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = syncState.statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (syncState.isError) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            )
                        }
                    }
                }
            }
            }

            // 当前书库信息卡片
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("当前书库", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    val summaryLine = if (settings.shelfSource == ShelfSource.APP_WEBDAV) {
                        "作品 ${stats.workCount} 部 · 章节 ${stats.chapterCount} 个 · 占用 ${formatBytes(stats.totalBytes)}"
                    } else {
                        "作品 ${stats.workCount} 部 · 章节 ${stats.chapterCount} 个 · 本地直连模式"
                    }
                    Text(
                        text = summaryLine,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (settings.shelfSource == ShelfSource.APP_WEBDAV && settings.lastSyncTime.isNotEmpty()) {
                        Text(
                            text = "上次恢复：${settings.lastSyncTime}（${settings.lastSyncSummary}）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (stats.backupFolders.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "本地旧书架备份：${stats.backupFolders.size} 份",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = onClearOldBackups) {
                                Text("清理旧备份")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRestoreDialog) {
        AlertDialog(
            onDismissRequest = { showRestoreDialog = false },
            title = { Text("确认从云端恢复书库") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "将在下载并校验压缩包完整后再替换本地书架，请选择覆盖前对本地现有书架的处理方式：",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        RadioButton(
                            selected = selectedPolicy == RestorePolicy.CLEAR_AND_PULL,
                            onClick = { selectedPolicy = RestorePolicy.CLEAR_AND_PULL }
                        )
                        Column {
                            Text("清空重拉（推荐）", fontWeight = FontWeight.Medium)
                            Text(
                                "替换前删除旧书架，节省手机存储空间",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        RadioButton(
                            selected = selectedPolicy == RestorePolicy.BACKUP_BEFORE_PULL,
                            onClick = { selectedPolicy = RestorePolicy.BACKUP_BEFORE_PULL }
                        )
                        Column {
                            Text("覆盖前保留本地备份", fontWeight = FontWeight.Medium)
                            Text(
                                "将旧书架旁移留档为 shelf_backup_*，可在设置中清理",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRestoreDialog = false
                        onRestore(url, username, password, selectedPolicy)
                    }
                ) {
                    Text("开始恢复")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    if (showManualPathDialog) {
        AlertDialog(
            onDismissRequest = { showManualPathDialog = false },
            title = { Text("输入本地书库路径") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "请输入包含 library.json 的书库根目录完整路径（例如 /storage/emulated/0/Download/AsaseShelf）：",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = manualPathInput,
                        onValueChange = { manualPathInput = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("/storage/emulated/0/Download/AsaseShelf") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pickerHintError = null
                        showManualPathDialog = false
                        onLocalShelfPathChange(manualPathInput)
                    }
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualPathDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}
