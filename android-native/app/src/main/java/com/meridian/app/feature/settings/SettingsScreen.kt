package com.meridian.app.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.meridian.app.BuildConfig
import com.meridian.app.core.data.settings.PriceColorConvention
import com.meridian.app.core.data.settings.ThemeMode
import com.meridian.app.core.designsystem.CsColors
import com.meridian.app.core.designsystem.CsDialog
import com.meridian.app.core.designsystem.CsDialogButton
import com.meridian.app.core.designsystem.CsDialogHeader
import com.meridian.app.core.designsystem.CsDivider
import com.meridian.app.core.designsystem.CsToast
import com.meridian.app.core.domain.formatTime
import com.meridian.app.core.update.UpdateInstaller
import com.meridian.app.core.update.UpdateState
import com.meridian.app.ui.LocalAppContainer
import com.meridian.app.ui.appViewModelFactory
import java.util.Locale

/**
 * 「设置」tab：偏好、数据同步、账户重置、关于。
 *
 * 这一页替换了原来的「我的」。原来那个页面把资产卡片和四组设置项堆在一起，
 * 一屏放不下，主次也分不清。账户数据在「持仓」页已经有完整展示，这里就只放配置。
 */
@Composable
fun SettingsScreen() {
    val container = LocalAppContainer.current
    val viewModel: SettingsViewModel = viewModel(
        factory = appViewModelFactory {
            SettingsViewModel(
                accountRepository = container.accountRepository,
                aShareAccountRepository = container.aShareAccountRepository,
                settingsStore = container.settingsStore,
                tradeSyncRepository = container.tradeSyncRepository,
                updateManager = container.updateManager,
            )
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val update by viewModel.updateState.collectAsStateWithLifecycle()
    val colorConvention by container.settingsStore.colorConvention.collectAsStateWithLifecycle()
    val monitorEnabled by container.settingsStore.monitorEnabled.collectAsStateWithLifecycle()
    val themeMode by container.settingsStore.themeMode.collectAsStateWithLifecycle()
    val newsNotifications by container.settingsStore.newsNotifications.collectAsStateWithLifecycle()

    var showResetDialog by remember { mutableStateOf(false) }
    var showResetAShareDialog by remember { mutableStateOf(false) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showColorDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var showInstallPermissionDialog by remember { mutableStateOf(false) }
    var previousUpdate by remember { mutableStateOf<UpdateState?>(null) }
    var promptedUpdateCode by remember { mutableStateOf(0) }

    // 检查完成、下载完成或失败时自动弹出结果；取消/稍后关闭后只保留行尾文案。
    LaunchedEffect(update) {
        val previous = previousUpdate
        previousUpdate = update
        when (val current = update) {
            is UpdateState.Available -> {
                // 每个版本只自动弹一次；取消下载后回到 Available 不会反复打扰。
                if (current.manifest.versionCode != promptedUpdateCode) {
                    promptedUpdateCode = current.manifest.versionCode
                    showUpdateDialog = true
                }
            }
            is UpdateState.Ready -> showUpdateDialog = true
            is UpdateState.Failed -> {
                if (previous is UpdateState.Checking || previous is UpdateState.Downloading) {
                    showUpdateDialog = true
                }
            }
            else -> Unit
        }
    }

    val context = LocalContext.current
    // 从「安装未知应用」设置页返回后，如果权限已开就直接拉起安装器。
    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        val ready = viewModel.updateState.value as? UpdateState.Ready
            ?: return@rememberLauncherForActivityResult
        if (UpdateInstaller.canInstall(context)) {
            runCatching {
                context.startActivity(UpdateInstaller.installIntent(context, ready.file))
            }
        }
    }

    val launchInstall = {
        val ready = update as? UpdateState.Ready
        if (ready != null) {
            if (UpdateInstaller.canInstall(context)) {
                runCatching {
                    context.startActivity(UpdateInstaller.installIntent(context, ready.file))
                }
            } else {
                showInstallPermissionDialog = true
            }
        }
    }

    Scaffold(
        containerColor = CsColors.Background,
        snackbarHost = {
            CsToast(
                message = state.message,
                onDismiss = viewModel::consumeMessage,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                // 没有顶栏，edge-to-edge 下要自己让开状态栏。
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 10.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // 页头：设置页原来一进来就是第一组设置项，没有标题也没有定位感。
            Text(
                text = "设置",
                modifier = Modifier.padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
                color = CsColors.TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            )

            SettingsSection(title = "偏好设置") {
                SettingsGroup {
                    // 当前值放在行尾，不再用「当前：xxx」的副标题占一整行。
                    SettingRow(
                        icon = Icons.Outlined.Palette,
                        title = "涨跌颜色",
                        value = if (colorConvention == PriceColorConvention.RED_UP) {
                            "红涨绿跌"
                        } else {
                            "绿涨红跌"
                        },
                        iconTint = CsColors.Warning,
                        iconBackground = CsColors.WarningSoft,
                        onClick = { showColorDialog = true },
                    )
                    CsDivider(modifier = Modifier.padding(start = SettingsDividerStart))
                    SettingRow(
                        icon = Icons.Outlined.DarkMode,
                        title = "主题",
                        value = themeMode.label,
                        iconTint = CsColors.Primary,
                        iconBackground = CsColors.Primary.copy(alpha = 0.12f),
                        onClick = { showThemeDialog = true },
                    )
                    CsDivider(modifier = Modifier.padding(start = SettingsDividerStart))
                    SettingRow(
                        icon = Icons.Outlined.NotificationsActive,
                        title = "后台监控",
                        switch = monitorEnabled,
                        iconTint = if (monitorEnabled) CsColors.Up else CsColors.TextMuted,
                        iconBackground = if (monitorEnabled) {
                            CsColors.UpSoft
                        } else {
                            CsColors.SurfaceVariant
                        },
                        onClick = {
                            container.settingsStore.setMonitorEnabled(!monitorEnabled)
                        },
                    )
                    CsDivider(modifier = Modifier.padding(start = SettingsDividerStart))
                    SettingRow(
                        icon = Icons.Outlined.Notifications,
                        title = "资讯提醒",
                        switch = newsNotifications,
                        iconTint = if (newsNotifications) CsColors.Primary else CsColors.TextMuted,
                        iconBackground = if (newsNotifications) {
                            CsColors.Primary.copy(alpha = 0.12f)
                        } else {
                            CsColors.SurfaceVariant
                        },
                        onClick = {
                            container.settingsStore.setNewsNotificationsEnabled(
                                !newsNotifications,
                            )
                        },
                    )
                }
            }

            SettingsSection(title = "数据同步") {
                SettingsGroup {
                    SettingRow(
                        icon = Icons.Outlined.CloudUpload,
                        title = "备份到服务器",
                        subtitle = if (state.lastSyncAt > 0) {
                            "上次同步 " + formatTime(state.lastSyncAt)
                        } else {
                            "还没有同步过"
                        },
                        value = if (state.syncing) "同步中" else "立即同步",
                        valueColor = CsColors.Primary,
                        iconTint = CsColors.Primary,
                        iconBackground = CsColors.Primary.copy(alpha = 0.12f),
                        onClick = { viewModel.syncToServer() },
                    )
                    CsDivider(modifier = Modifier.padding(start = SettingsDividerStart))
                    SettingRow(
                        icon = Icons.Outlined.CloudDownload,
                        title = "从服务器恢复",
                        iconTint = CsColors.Primary,
                        iconBackground = CsColors.Primary.copy(alpha = 0.12f),
                        loading = state.restoring,
                        onClick = { showRestoreDialog = true },
                    )
                }
            }

            SettingsSection(title = "账户") {
                SettingsGroup {
                    SettingRow(
                        icon = Icons.Outlined.Refresh,
                        title = "重置合约账户",
                        danger = true,
                        onClick = { showResetDialog = true },
                    )
                    CsDivider(modifier = Modifier.padding(start = SettingsDividerStart))
                    SettingRow(
                        icon = Icons.Outlined.Refresh,
                        title = "重置 A 股账户",
                        danger = true,
                        onClick = { showResetAShareDialog = true },
                    )
                }
            }

            val updateValue = when (val current = update) {
                UpdateState.Idle -> "检查"
                UpdateState.Checking -> "检查中"
                is UpdateState.UpToDate -> "已是最新"
                is UpdateState.Available -> "v" + current.manifest.versionName
                is UpdateState.Downloading -> updatePercent(current).toString() + "%"
                is UpdateState.Ready -> "安装"
                is UpdateState.Failed -> "重试"
            }
            val updateValueColor = when (update) {
                is UpdateState.UpToDate -> CsColors.Green
                is UpdateState.Failed -> CsColors.Warning
                is UpdateState.Available, is UpdateState.Ready -> CsColors.Primary
                else -> CsColors.TextMuted
            }

            SettingsSection(title = "关于") {
                SettingsGroup {
                    SettingRow(
                        icon = Icons.Outlined.SystemUpdate,
                        title = "检查更新",
                        value = updateValue,
                        valueColor = updateValueColor,
                        iconTint = CsColors.Primary,
                        iconBackground = CsColors.PrimarySoft,
                        loading = update is UpdateState.Checking,
                        onClick = {
                            when (update) {
                                is UpdateState.Available,
                                is UpdateState.Ready,
                                is UpdateState.Failed,
                                -> showUpdateDialog = true
                                is UpdateState.Checking,
                                is UpdateState.Downloading,
                                -> Unit
                                else -> viewModel.checkUpdate()
                            }
                        },
                    )
                    CsDivider(modifier = Modifier.padding(start = SettingsDividerStart))
                    SettingRow(
                        icon = Icons.Outlined.Info,
                        title = "关于 Meridian",
                        iconTint = CsColors.TextSecondary,
                        iconBackground = CsColors.SurfaceVariant,
                        onClick = { showAboutDialog = true },
                    )
                }
            }
        }
    }

    if (showColorDialog) {
        SettingsChoiceDialog(
            title = "涨跌颜色",
            icon = Icons.Outlined.Palette,
            onDismiss = { showColorDialog = false },
            onClose = { showColorDialog = false },
        ) {
            SettingOptionRow(
                title = "绿涨红跌",
                selected = colorConvention == PriceColorConvention.GREEN_UP,
                onClick = {
                    container.settingsStore.setColorConvention(PriceColorConvention.GREEN_UP)
                    showColorDialog = false
                },
                trailing = { PriceColorPreview(upColor = CsColors.Green, downColor = CsColors.Red) },
            )
            SettingOptionRow(
                title = "红涨绿跌",
                selected = colorConvention == PriceColorConvention.RED_UP,
                onClick = {
                    container.settingsStore.setColorConvention(PriceColorConvention.RED_UP)
                    showColorDialog = false
                },
                trailing = { PriceColorPreview(upColor = CsColors.Red, downColor = CsColors.Green) },
            )
        }
    }

    if (showThemeDialog) {
        SettingsChoiceDialog(
            title = "主题",
            icon = Icons.Outlined.DarkMode,
            onDismiss = { showThemeDialog = false },
            onClose = { showThemeDialog = false },
        ) {
            ThemeMode.entries.forEach { mode ->
                SettingOptionRow(
                    title = mode.label,
                    selected = themeMode == mode,
                    onClick = {
                        container.settingsStore.setThemeMode(mode)
                        showThemeDialog = false
                    },
                )
            }
        }
    }

    if (showResetDialog) {
        SettingsConfirmDialog(
            title = "重置合约账户",
            message = "将清空所有合约持仓和交易记录，余额恢复为 10,000 USDT。此操作不可撤销。",
            icon = Icons.Outlined.Refresh,
            confirmText = "确认重置",
            danger = true,
            onConfirm = {
                showResetDialog = false
                viewModel.resetContractAccount()
            },
            onDismiss = { showResetDialog = false },
        )
    }

    if (showResetAShareDialog) {
        SettingsConfirmDialog(
            title = "重置 A 股账户",
            message = "将清空所有 A 股持仓和交易记录，余额恢复为 100,000 CNY。此操作不可撤销。",
            icon = Icons.Outlined.Refresh,
            confirmText = "确认重置",
            danger = true,
            onConfirm = {
                showResetAShareDialog = false
                viewModel.resetAShareAccount()
            },
            onDismiss = { showResetAShareDialog = false },
        )
    }

    if (showRestoreDialog) {
        SettingsConfirmDialog(
            title = "从服务器恢复",
            message = "将下载最近一次备份，覆盖本机的合约账户和 A 股账户（含持仓、挂单和记录）。本机尚未备份的数据会丢失。",
            icon = Icons.Outlined.CloudDownload,
            confirmText = "确认恢复",
            danger = false,
            onConfirm = {
                showRestoreDialog = false
                viewModel.restoreFromServer()
            },
            onDismiss = { showRestoreDialog = false },
        )
    }

    if (showAboutDialog) {
        CsDialog(onDismissRequest = { showAboutDialog = false }) {
            CsDialogHeader(
                title = "Meridian",
                subtitle = "v${BuildConfig.VERSION_NAME}",
                icon = Icons.Outlined.Info,
                iconTint = CsColors.TextSecondary,
                iconBackground = CsColors.SurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = CsColors.WarningSoft,
            ) {
                Text(
                    text = "所有交易均为本地虚拟记账，不涉及真实资金，不构成投资建议。",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    color = CsColors.Warning,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            CsDialogButton(
                text = "知道了",
                onClick = { showAboutDialog = false },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    val availableUpdate = update as? UpdateState.Available
    val downloadingUpdate = update as? UpdateState.Downloading
    val readyUpdate = update as? UpdateState.Ready
    val failedUpdate = update as? UpdateState.Failed

    if (showUpdateDialog && availableUpdate != null) {
        val manifest = availableUpdate.manifest
        CsDialog(onDismissRequest = { showUpdateDialog = false }) {
            CsDialogHeader(
                title = "发现新版本",
                subtitle = "当前 ${BuildConfig.VERSION_NAME} · 安装包 ${formatApkSize(manifest.size)}",
                icon = Icons.Outlined.SystemUpdate,
                trailing = { VersionBadge(manifest.versionName) },
            )
            if (manifest.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(16.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = CsColors.SurfaceVariant,
                ) {
                    Text(
                        text = manifest.notes,
                        modifier = Modifier.padding(12.dp),
                        color = CsColors.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 19.sp,
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CsDialogButton(
                    text = "稍后",
                    onClick = { showUpdateDialog = false },
                    modifier = Modifier.weight(1f),
                    primary = false,
                )
                CsDialogButton(
                    text = "下载更新",
                    onClick = {
                        showUpdateDialog = false
                        viewModel.downloadUpdate()
                    },
                    modifier = Modifier.weight(1.7f),
                )
            }
        }
    }

    if (downloadingUpdate != null) {
        val fraction = updateFraction(downloadingUpdate)
        CsDialog(onDismissRequest = {}) {
            CsDialogHeader(
                title = "正在下载更新",
                subtitle = "${(fraction * 100).toInt()}% · " +
                    formatApkSize(downloadingUpdate.done) + " / " +
                    formatApkSize(downloadingUpdate.total),
                icon = Icons.Outlined.CloudDownload,
                trailing = {
                    CircularProgressIndicator(
                        color = CsColors.Primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                },
            )
            Spacer(modifier = Modifier.height(18.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = CsColors.Primary,
                trackColor = CsColors.SurfaceVariant,
            )
            Spacer(modifier = Modifier.height(18.dp))
            CsDialogButton(
                text = "取消下载",
                onClick = { viewModel.cancelUpdateDownload() },
                modifier = Modifier.fillMaxWidth(),
                primary = false,
            )
        }
    }

    if (showUpdateDialog && readyUpdate != null) {
        CsDialog(onDismissRequest = { showUpdateDialog = false }) {
            CsDialogHeader(
                title = "下载完成",
                subtitle = "Meridian ${readyUpdate.manifest.versionName} 已就绪",
                icon = Icons.Outlined.CheckCircle,
                trailing = { VersionBadge(readyUpdate.manifest.versionName) },
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CsDialogButton(
                    text = "稍后",
                    onClick = { showUpdateDialog = false },
                    modifier = Modifier.weight(1f),
                    primary = false,
                )
                CsDialogButton(
                    text = "安装",
                    onClick = {
                        showUpdateDialog = false
                        launchInstall()
                    },
                    modifier = Modifier.weight(1.7f),
                )
            }
        }
    }

    if (showUpdateDialog && failedUpdate != null) {
        CsDialog(onDismissRequest = { showUpdateDialog = false }) {
            CsDialogHeader(
                title = if (failedUpdate.retryDownload) "下载失败" else "检查更新失败",
                icon = Icons.Outlined.ErrorOutline,
                iconTint = CsColors.Down,
                iconBackground = CsColors.DownSoft,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = failedUpdate.message,
                color = CsColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 19.sp,
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CsDialogButton(
                    text = "关闭",
                    onClick = { showUpdateDialog = false },
                    modifier = Modifier.weight(1f),
                    primary = false,
                )
                CsDialogButton(
                    text = "重试",
                    onClick = {
                        showUpdateDialog = false
                        viewModel.retryUpdate()
                    },
                    modifier = Modifier.weight(1.7f),
                )
            }
        }
    }

    if (showInstallPermissionDialog) {
        CsDialog(onDismissRequest = { showInstallPermissionDialog = false }) {
            CsDialogHeader(
                title = "允许安装更新",
                icon = Icons.Outlined.SystemUpdate,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "系统需要你允许 Meridian 安装应用。打开开关后返回，会继续安装。",
                color = CsColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 19.sp,
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CsDialogButton(
                    text = "取消",
                    onClick = { showInstallPermissionDialog = false },
                    modifier = Modifier.weight(1f),
                    primary = false,
                )
                CsDialogButton(
                    text = "去设置",
                    onClick = {
                        showInstallPermissionDialog = false
                        runCatching {
                            settingsLauncher.launch(UpdateInstaller.unknownSourcesIntent(context))
                        }
                    },
                    modifier = Modifier.weight(1.7f),
                )
            }
        }
    }
}

@Composable
private fun VersionBadge(version: String) {
    Text(
        text = "v$version",
        color = CsColors.Primary,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(CsColors.Primary.copy(alpha = 0.10f))
            .padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

private fun updateFraction(state: UpdateState.Downloading): Float =
    if (state.total > 0) {
        (state.done.toFloat() / state.total).coerceIn(0f, 1f)
    } else {
        0f
    }

private fun updatePercent(state: UpdateState.Downloading): Int =
    (updateFraction(state) * 100).toInt()

private fun formatApkSize(bytes: Long): String =
    if (bytes > 0) String.format(Locale.ROOT, "%.1f MB", bytes / 1024.0 / 1024.0) else "--"
