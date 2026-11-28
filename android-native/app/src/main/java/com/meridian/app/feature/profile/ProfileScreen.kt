package com.meridian.app.feature.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.meridian.app.BuildConfig
import com.meridian.app.core.data.settings.PriceColorConvention
import com.meridian.app.core.data.settings.ThemeMode
import com.meridian.app.core.designsystem.CsCard
import com.meridian.app.core.designsystem.CsChip
import com.meridian.app.core.designsystem.CsColors
import com.meridian.app.core.designsystem.CsDialog
import com.meridian.app.core.designsystem.CsDialogButton
import com.meridian.app.core.designsystem.CsDialogHeader
import com.meridian.app.core.designsystem.CsDivider
import com.meridian.app.core.designsystem.CsToast
import com.meridian.app.core.designsystem.CsTopBar
import com.meridian.app.core.domain.EquityPoint
import com.meridian.app.core.domain.EquityRange
import com.meridian.app.core.domain.calculateAssetStats
import com.meridian.app.core.domain.formatDateTime
import com.meridian.app.core.domain.formatHourMinute
import com.meridian.app.core.domain.formatMonthDay
import com.meridian.app.core.domain.formatTime
import com.meridian.app.core.domain.formatYearMonth
import com.meridian.app.core.domain.inRange
import com.meridian.app.core.domain.money
import com.meridian.app.core.domain.percent
import com.meridian.app.core.domain.signed
import com.meridian.app.core.update.UpdateInstaller
import com.meridian.app.core.update.UpdateState
import com.meridian.app.ui.LocalAppContainer
import com.meridian.app.ui.appViewModelFactory
import java.math.BigDecimal
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

@Composable
fun ProfileScreen() {
    val container = LocalAppContainer.current
    val viewModel: ProfileViewModel = viewModel(
        factory = appViewModelFactory {
            ProfileViewModel(
                authRepository = container.authRepository,
                accountRepository = container.accountRepository,
                favoritesRepository = container.favoritesRepository,
                settingsStore = container.settingsStore,
                marketDataHub = container.marketDataHub,
                aShareAccountRepository = container.aShareAccountRepository,
                aShareMarketRepository = container.aShareMarketRepository,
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
        topBar = { CsTopBar(title = "我的") },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
            ProfileContractCard(state = state)

            ProfileAssetTrendCard(state = state)

            ProfileAShareCard(state = state)

            ProfileSection(title = "数据同步") {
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
                    CsDivider(modifier = Modifier.padding(start = 62.dp))
                    SettingRow(
                        icon = Icons.Outlined.CloudDownload,
                        title = "从服务器恢复",
                        subtitle = "用最近一次备份覆盖本机合约和 A 股账户",
                        iconTint = CsColors.Primary,
                        iconBackground = CsColors.Primary.copy(alpha = 0.12f),
                        loading = state.restoring,
                        onClick = { showRestoreDialog = true },
                    )
                }
            }

            ProfileSection(title = "偏好设置") {
                SettingsGroup {
                    SettingRow(
                        icon = Icons.Outlined.Palette,
                        title = "涨跌颜色",
                        subtitle = "当前：" + if (colorConvention == PriceColorConvention.RED_UP) {
                            "红涨绿跌"
                        } else {
                            "绿涨红跌"
                        },
                        iconTint = CsColors.Warning,
                        iconBackground = CsColors.WarningSoft,
                        onClick = { showColorDialog = true },
                    )
                    CsDivider(modifier = Modifier.padding(start = 62.dp))
                    SettingRow(
                        icon = Icons.Outlined.DarkMode,
                        title = "主题",
                        subtitle = "当前：" + themeMode.label,
                        iconTint = CsColors.Primary,
                        iconBackground = CsColors.Primary.copy(alpha = 0.12f),
                        onClick = { showThemeDialog = true },
                    )
                    CsDivider(modifier = Modifier.padding(start = 62.dp))
                    SettingRow(
                        icon = Icons.Outlined.NotificationsActive,
                        title = "后台监控",
                        subtitle = "有持仓或挂单时检查强平、止盈止损",
                        value = if (monitorEnabled) "已开启" else "已关闭",
                        valueColor = if (monitorEnabled) CsColors.Up else CsColors.TextMuted,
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
                    CsDivider(modifier = Modifier.padding(start = 62.dp))
                    SettingRow(
                        icon = Icons.Outlined.Notifications,
                        title = "资讯提醒",
                        subtitle = "自选出现重要消息时通知，App 运行期间生效",
                        value = if (newsNotifications) "已开启" else "已关闭",
                        valueColor = if (newsNotifications) CsColors.Up else CsColors.TextMuted,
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

            ProfileSection(title = "其他") {
                SettingsGroup {
                    SettingRow(
                        icon = Icons.Outlined.Refresh,
                        title = "重置合约账户",
                        subtitle = "清空合约持仓和记录，恢复 10,000 USDT",
                        danger = true,
                        onClick = { showResetDialog = true },
                    )
                    CsDivider(modifier = Modifier.padding(start = 62.dp))
                    SettingRow(
                        icon = Icons.Outlined.Refresh,
                        title = "重置 A 股账户",
                        subtitle = "清空 A 股持仓和记录，恢复 100,000 CNY",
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

            ProfileSection(title = "关于") {
                SettingsGroup {
                    SettingRow(
                        icon = Icons.Outlined.SystemUpdate,
                        title = "检查更新",
                        subtitle = "当前版本 ${BuildConfig.VERSION_NAME}",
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
                    CsDivider(modifier = Modifier.padding(start = 62.dp))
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
    }

    if (showColorDialog) {
        AlertDialog(
            onDismissRequest = { showColorDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text("涨跌颜色") },
            text = {
                Column {
                    Text(
                        text = "数字资产和美股习惯绿涨红跌，A 股习惯红涨绿跌。选一个你看得顺眼的。",
                        color = CsColors.TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    PriceColorOption(
                        title = "绿涨红跌",
                        hint = "加密货币 / 美股习惯",
                        upColor = CsColors.Green,
                        downColor = CsColors.Red,
                        selected = colorConvention == PriceColorConvention.GREEN_UP,
                        onClick = {
                            container.settingsStore.setColorConvention(PriceColorConvention.GREEN_UP)
                            showColorDialog = false
                        },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    PriceColorOption(
                        title = "红涨绿跌",
                        hint = "A 股习惯",
                        upColor = CsColors.Red,
                        downColor = CsColors.Green,
                        selected = colorConvention == PriceColorConvention.RED_UP,
                        onClick = {
                            container.settingsStore.setColorConvention(PriceColorConvention.RED_UP)
                            showColorDialog = false
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showColorDialog = false }) {
                    Text("关闭", color = CsColors.TextMuted)
                }
            },
            containerColor = CsColors.SurfaceElevated,
            titleContentColor = CsColors.TextPrimary,
            textContentColor = CsColors.TextSecondary,
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text("主题") },
            text = {
                Column {
                    Text(
                        text = "默认跟随手机系统，也可以固定亮色或暗色。",
                        color = CsColors.TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    ThemeOption(
                        title = "跟随系统",
                        hint = "跟随手机的深色设置",
                        selected = themeMode == ThemeMode.SYSTEM,
                        onClick = {
                            container.settingsStore.setThemeMode(ThemeMode.SYSTEM)
                            showThemeDialog = false
                        },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    ThemeOption(
                        title = "亮色",
                        hint = "始终使用浅色",
                        selected = themeMode == ThemeMode.LIGHT,
                        onClick = {
                            container.settingsStore.setThemeMode(ThemeMode.LIGHT)
                            showThemeDialog = false
                        },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    ThemeOption(
                        title = "暗色",
                        hint = "始终使用深色",
                        selected = themeMode == ThemeMode.DARK,
                        onClick = {
                            container.settingsStore.setThemeMode(ThemeMode.DARK)
                            showThemeDialog = false
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text("关闭", color = CsColors.TextMuted)
                }
            },
            containerColor = CsColors.SurfaceElevated,
            titleContentColor = CsColors.TextPrimary,
            textContentColor = CsColors.TextSecondary,
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text("重置合约账户") },
            text = {
                Text("将清空所有合约持仓和交易记录，余额恢复为 10,000 USDT。此操作不可撤销。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        viewModel.resetAccount()
                    },
                ) {
                    Text("确认重置", color = CsColors.Down)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("取消", color = CsColors.TextMuted)
                }
            },
            containerColor = CsColors.SurfaceElevated,
            titleContentColor = CsColors.TextPrimary,
            textContentColor = CsColors.TextSecondary,
        )
    }

    if (showResetAShareDialog) {
        AlertDialog(
            onDismissRequest = { showResetAShareDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text("重置 A 股账户") },
            text = {
                Text("将清空所有 A 股持仓和交易记录，余额恢复为 100,000 CNY。此操作不可撤销。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetAShareDialog = false
                        viewModel.resetAShareAccount()
                    },
                ) {
                    Text("确认重置", color = CsColors.Down)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetAShareDialog = false }) {
                    Text("取消", color = CsColors.TextMuted)
                }
            },
            containerColor = CsColors.SurfaceElevated,
            titleContentColor = CsColors.TextPrimary,
            textContentColor = CsColors.TextSecondary,
        )
    }

    if (showRestoreDialog) {
        AlertDialog(
            onDismissRequest = { showRestoreDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text("从服务器恢复") },
            text = {
                Text("将下载最近一次备份，覆盖本机的合约账户和 A 股账户（含持仓、挂单和记录）。本机尚未备份的数据会丢失。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRestoreDialog = false
                        viewModel.restoreFromServer()
                    },
                ) {
                    Text("确认恢复", color = CsColors.Primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false }) {
                    Text("取消", color = CsColors.TextMuted)
                }
            },
            containerColor = CsColors.SurfaceElevated,
            titleContentColor = CsColors.TextPrimary,
            textContentColor = CsColors.TextSecondary,
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text("Meridian") },
            text = {
                Column {
                    Text("USDT 永续合约 + A 股现货交易 App，支持做多/做空、杠杆、强平、止盈止损、A 股 T+1。所有数据仅保存在本机。")
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text("知道了", color = CsColors.Primary)
                }
            },
            containerColor = CsColors.SurfaceElevated,
            titleContentColor = CsColors.TextPrimary,
            textContentColor = CsColors.TextSecondary,
        )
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
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "安装后本机的账户和交易记录会保留。",
                color = CsColors.TextMuted,
                fontSize = 10.sp,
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
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "下载完成后会校验安装包完整性，校验失败不会安装。",
                color = CsColors.TextMuted,
                fontSize = 10.sp,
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
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "安装包已通过完整性校验，安装后账户和交易记录会保留。",
                color = CsColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 19.sp,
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
                subtitle = "没有更新到本机，可以重试",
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
                subtitle = "系统权限",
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

@Composable
private fun ProfileContractCard(state: ProfileUiState) {
    val account = state.account
    val totalAssets = account.totalAssets(state.marks)
    val totalPnl = account.totalPnl(state.marks)
    val pnlColor = if (totalPnl.signum() >= 0) CsColors.Up else CsColors.Down
    val pnlSoft = if (totalPnl.signum() >= 0) CsColors.UpSoft else CsColors.DownSoft

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = CsColors.Surface,
        border = BorderStroke(1.dp, CsColors.Border),
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(CsColors.HeroStart, CsColors.HeroEnd),
                    ),
                )
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "合约账户",
                    color = CsColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.weight(1f))
                if (state.loading) {
                    CircularProgressIndicator(
                        color = CsColors.Primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Text(
                        text = "USDT 永续",
                        color = CsColors.TextMuted,
                        fontSize = 10.sp,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "总资产 (USDT)",
                color = CsColors.TextMuted,
                fontSize = 11.sp,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = totalAssets.money(2),
                color = CsColors.TextPrimary,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(pnlSoft)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = totalPnl.signed(2) + " USDT",
                        color = pnlColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = "累计盈亏",
                    color = CsColors.TextMuted,
                    fontSize = 11.sp,
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                HeroMetric(
                    label = "持仓",
                    value = "${state.positions.size} 个",
                    modifier = Modifier.weight(1f),
                )
                HeroDivider()
                HeroMetric(
                    label = "占用保证金",
                    value = account.totalMargin().money(2),
                    modifier = Modifier.weight(1f),
                )
                HeroDivider()
                HeroMetric(
                    label = "可用余额",
                    value = account.availableCash().money(2),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * 资产走势：曲线由「成交记录还原的已实现权益 + 每 5 分钟总资产采样 + 实时点」组成，
 * 曲线下方是当前区间的收益率、最大回撤、已实现盈亏和胜率。
 */
@Composable
private fun ProfileAssetTrendCard(state: ProfileUiState) {
    var rangeName by rememberSaveable { mutableStateOf(EquityRange.ALL.name) }
    val range = EquityRange.entries.firstOrNull { it.name == rangeName } ?: EquityRange.ALL

    val now = state.equityPoints.lastOrNull()?.time ?: System.currentTimeMillis()
    val points = state.equityPoints.inRange(range, now)
    val stats = calculateAssetStats(
        points = points,
        trades = state.account.trades,
        currentEquity = BigDecimal.valueOf(
            points.lastOrNull()?.equity
                ?: state.account.totalAssets(state.marks).toDouble(),
        ),
        rangeStart = range.durationMs?.let { now - it },
    )
    val profit = stats.returnPercent.signum() >= 0
    val lineColor = if (profit) CsColors.Up else CsColors.Down

    CsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "资产走势",
                color = CsColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            EquityRange.entries.forEachIndexed { index, item ->
                if (index > 0) Spacer(modifier = Modifier.width(6.dp))
                CsChip(
                    text = item.label,
                    selected = item == range,
                    onClick = { rangeName = item.name },
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (points.isNotEmpty()) {
            EquityCurve(
                points = points,
                lineColor = lineColor,
                resetKey = range,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(166.dp),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssetStatTile(
                label = "收益率",
                value = stats.returnPercent.signed(2) + "%",
                valueColor = if (profit) CsColors.Up else CsColors.Down,
                modifier = Modifier.weight(1f),
            )
            AssetStatTile(
                label = "最大回撤",
                value = if (stats.maxDrawdownPercent.signum() > 0) {
                    "-" + stats.maxDrawdownPercent.percent(2)
                } else {
                    "0.00%"
                },
                valueColor = if (stats.maxDrawdownPercent.signum() > 0) {
                    CsColors.Warning
                } else {
                    CsColors.TextSecondary
                },
                modifier = Modifier.weight(1f),
            )
            AssetStatTile(
                label = "已实现盈亏",
                value = stats.realizedPnl.signed(2),
                valueColor = if (stats.realizedPnl.signum() >= 0) CsColors.Up else CsColors.Down,
                modifier = Modifier.weight(1f),
            )
            AssetStatTile(
                label = "胜率",
                value = stats.winRatePercent?.let { it.percent(1) } ?: "--",
                valueColor = CsColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * 资产曲线：带 X/Y 轴刻度和区间起点虚线；长按拖动显示十字线、时间和具体资产。
 * 点太多时按步长抽样画，但十字线始终对应真实数据点。
 */
@Composable
private fun EquityCurve(
    points: List<EquityPoint>,
    lineColor: Color,
    resetKey: Any?,
    modifier: Modifier = Modifier,
) {
    val gridColor = CsColors.Grid
    val axisColor = CsColors.Border
    val baselineColor = CsColors.TextFaint
    val crosshairColor = CsColors.TextFaint
    val tooltipSurface = CsColors.SurfaceElevated
    val tooltipBorder = CsColors.Border
    val textMeasurer = rememberTextMeasurer()
    val haptic = LocalHapticFeedback.current

    val chartPoints = remember(points) {
        if (points.size >= 2) {
            points
        } else {
            listOf(EquityPoint(points[0].time - 1, points[0].equity), points[0])
        }
    }
    val valuesMin = remember(chartPoints) { chartPoints.minOf { it.equity } }
    val valuesMax = remember(chartPoints) { chartPoints.maxOf { it.equity } }
    // 纵轴至少留出 1% 的视野：账户几乎没动时不要让几分钱的波动画成大斜坡。
    val rawSpan = remember(valuesMin, valuesMax) {
        maxOf(valuesMax - valuesMin, abs(valuesMax) * 0.01).coerceAtLeast(1.0)
    }
    val minValue = valuesMin - rawSpan * 0.12
    val maxValue = valuesMax + rawSpan * 0.12
    val valueSpan = (maxValue - minValue).coerceAtLeast(1e-9)
    val startTime = chartPoints.first().time
    val endTime = chartPoints.last().time
    val timeSpan = (endTime - startTime).coerceAtLeast(1L)
    val latestPoints by rememberUpdatedState(chartPoints)

    var selectedTime by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(resetKey) { selectedTime = null }

    val selectedPoint = selectedTime?.let {
        chartPoints[nearestEquityIndex(chartPoints, it)]
    }
    val startEquity = chartPoints.first().equity
    val selectedDelta = selectedPoint?.let { it.equity - startEquity }
    val selectedDeltaPercent = selectedPoint?.let {
        if (abs(startEquity) > 1e-9) (it.equity - startEquity) / startEquity * 100.0 else 0.0
    }
    val deltaColor = if ((selectedDelta ?: 0.0) >= 0) CsColors.Up else CsColors.Down

    val axisStyle = TextStyle(
        color = CsColors.TextFaint,
        fontSize = 9.sp,
        fontFeatureSettings = "tnum",
    )
    val hintStyle = TextStyle(
        color = CsColors.TextFaint.copy(alpha = 0.75f),
        fontSize = 8.sp,
    )
    val tooltipTimeStyle = TextStyle(color = CsColors.TextMuted, fontSize = 9.sp)
    val tooltipValueStyle = TextStyle(
        color = CsColors.TextPrimary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    )
    val tooltipDeltaStyle = TextStyle(
        color = deltaColor,
        fontSize = 9.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )

    val yAxisWidth = 58.dp
    val plotTopInset = 6.dp
    val xAxisHeight = 18.dp

    Canvas(
        modifier = modifier.pointerInput(resetKey) {
            fun selectAt(x: Float) {
                val data = latestPoints
                val first = data.first().time
                val span = (data.last().time - first).coerceAtLeast(1L)
                val plotWidth = (size.width.toFloat() - yAxisWidth.toPx()).coerceAtLeast(1f)
                val fraction = (x / plotWidth).coerceIn(0f, 1f)
                selectedTime = first + (span * fraction).toLong()
            }

            detectDragGesturesAfterLongPress(
                onDragStart = { offset ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    selectAt(offset.x)
                },
                onDrag = { change, _ ->
                    change.consume()
                    selectAt(change.position.x)
                },
            )
        },
    ) {
        val plotLeft = 0f
        val plotRight = (size.width - yAxisWidth.toPx()).coerceAtLeast(1f)
        val plotTop = plotTopInset.toPx()
        val plotBottom = (size.height - xAxisHeight.toPx()).coerceAtLeast(plotTop + 1f)
        val plotWidth = (plotRight - plotLeft).coerceAtLeast(1f)
        val plotHeight = (plotBottom - plotTop).coerceAtLeast(1f)

        fun xOf(time: Long): Float =
            plotLeft + (time - startTime).toFloat() / timeSpan * plotWidth

        fun yOf(value: Double): Float =
            plotTop + ((maxValue - value) / valueSpan * plotHeight).toFloat()

        // 横向网格和右侧资产刻度。
        for (i in 0..3) {
            val fraction = i / 3f
            val value = maxValue - valueSpan * fraction
            val y = plotTop + plotHeight * fraction
            drawLine(
                color = gridColor,
                start = Offset(plotLeft, y),
                end = Offset(plotRight, y),
                strokeWidth = 1.dp.toPx(),
            )
            val label = textMeasurer.measure(formatEquityAxis(value), axisStyle)
            drawText(
                textLayoutResult = label,
                topLeft = Offset(plotRight + 6.dp.toPx(), y - label.size.height / 2f),
            )
        }

        // 坐标轴和底部时间刻度。
        drawLine(
            color = axisColor,
            start = Offset(plotRight, plotTop),
            end = Offset(plotRight, plotBottom),
            strokeWidth = 1.dp.toPx(),
        )
        drawLine(
            color = axisColor,
            start = Offset(plotLeft, plotBottom),
            end = Offset(plotRight, plotBottom),
            strokeWidth = 1.dp.toPx(),
        )
        for (i in 0..3) {
            val fraction = i / 3f
            val time = startTime + (timeSpan * fraction).toLong()
            val label = textMeasurer.measure(formatAxisTime(time, timeSpan), axisStyle)
            val tickX = plotLeft + plotWidth * fraction
            val labelX = when (i) {
                0 -> tickX
                3 -> tickX - label.size.width
                else -> tickX - label.size.width / 2f
            }.coerceIn(plotLeft, (plotRight - label.size.width).coerceAtLeast(plotLeft))
            drawText(
                textLayoutResult = label,
                topLeft = Offset(labelX, plotBottom + 4.dp.toPx()),
            )
        }

        // 区间起点资产：虚线基准，方便看现在比期初高还是低。
        val baselineY = yOf(chartPoints.first().equity)
        if (baselineY in plotTop..plotBottom) {
            drawLine(
                color = baselineColor.copy(alpha = 0.55f),
                start = Offset(plotLeft, baselineY),
                end = Offset(plotRight, baselineY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(6.dp.toPx(), 5.dp.toPx()),
                ),
            )
        }

        // 采样点最多画约 240 个，避免长历史时每帧画几万个点。
        val stride = ceil(chartPoints.size / 240.0).toInt().coerceAtLeast(1)
        val sampled = ArrayList<EquityPoint>(chartPoints.size / stride + 2)
        var index = 0
        while (index < chartPoints.size) {
            sampled += chartPoints[index]
            index += stride
        }
        if (sampled.last().time != chartPoints.last().time) {
            sampled += chartPoints.last()
        }

        val linePath = Path()
        val areaPath = Path()
        sampled.forEachIndexed { i, point ->
            val x = xOf(point.time)
            val y = yOf(point.equity)
            if (i == 0) {
                linePath.moveTo(x, y)
                areaPath.moveTo(x, plotBottom)
            }
            linePath.lineTo(x, y)
            areaPath.lineTo(x, y)
        }
        areaPath.lineTo(xOf(sampled.last().time), plotBottom)
        areaPath.close()

        drawPath(
            path = areaPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.20f), Color.Transparent),
                startY = plotTop,
                endY = plotBottom,
            ),
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(
                width = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
        drawCircle(
            color = lineColor,
            radius = 3.dp.toPx(),
            center = Offset(xOf(chartPoints.last().time), yOf(chartPoints.last().equity)),
        )

        if (selectedPoint == null) {
            val hint = textMeasurer.measure("长按查看数值", hintStyle)
            drawText(
                textLayoutResult = hint,
                topLeft = Offset(plotLeft + 3.dp.toPx(), plotTop + 2.dp.toPx()),
            )
            return@Canvas
        }

        val point = selectedPoint
        val x = xOf(point.time).coerceIn(plotLeft, plotRight)
        val y = yOf(point.equity).coerceIn(plotTop, plotBottom)
        val dash = PathEffect.dashPathEffect(
            floatArrayOf(5.dp.toPx(), 4.dp.toPx()),
        )
        drawLine(
            color = crosshairColor.copy(alpha = 0.7f),
            start = Offset(x, plotTop),
            end = Offset(x, plotBottom),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dash,
        )
        drawLine(
            color = crosshairColor.copy(alpha = 0.7f),
            start = Offset(plotLeft, y),
            end = Offset(plotRight, y),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dash,
        )
        drawCircle(color = tooltipSurface, radius = 5.dp.toPx(), center = Offset(x, y))
        drawCircle(color = lineColor, radius = 3.dp.toPx(), center = Offset(x, y))

        val timeLayout = textMeasurer.measure(formatDateTime(point.time), tooltipTimeStyle)
        val valueLayout = textMeasurer.measure(
            BigDecimal.valueOf(point.equity).money(2) + " USDT",
            tooltipValueStyle,
        )
        val deltaLayout = textMeasurer.measure(
            "较起点 " + BigDecimal.valueOf(selectedDelta ?: 0.0).signed(2) + " (" +
                BigDecimal.valueOf(selectedDeltaPercent ?: 0.0).signed(2) + "%)",
            tooltipDeltaStyle,
        )
        val pad = 8.dp.toPx()
        val gap = 2.dp.toPx()
        val bubbleWidth = maxOf(
            timeLayout.size.width,
            valueLayout.size.width,
            deltaLayout.size.width,
        ) + pad * 2
        val bubbleHeight = timeLayout.size.height + valueLayout.size.height +
            deltaLayout.size.height + gap * 2 + pad * 2
        val bubbleLeft = (x - bubbleWidth / 2f)
            .coerceIn(plotLeft, (plotRight - bubbleWidth).coerceAtLeast(plotLeft))
        val bubbleTop = if (y - bubbleHeight - 12.dp.toPx() >= plotTop) {
            y - bubbleHeight - 12.dp.toPx()
        } else {
            (y + 12.dp.toPx()).coerceAtMost((plotBottom - bubbleHeight).coerceAtLeast(plotTop))
        }
        drawRoundRect(
            color = tooltipSurface,
            topLeft = Offset(bubbleLeft, bubbleTop),
            size = Size(bubbleWidth, bubbleHeight),
            cornerRadius = CornerRadius(10.dp.toPx()),
        )
        drawRoundRect(
            color = tooltipBorder,
            topLeft = Offset(bubbleLeft, bubbleTop),
            size = Size(bubbleWidth, bubbleHeight),
            cornerRadius = CornerRadius(10.dp.toPx()),
            style = Stroke(width = 1.dp.toPx()),
        )
        var textTop = bubbleTop + pad
        drawText(timeLayout, topLeft = Offset(bubbleLeft + pad, textTop))
        textTop += timeLayout.size.height + gap
        drawText(valueLayout, topLeft = Offset(bubbleLeft + pad, textTop))
        textTop += valueLayout.size.height + gap
        drawText(deltaLayout, topLeft = Offset(bubbleLeft + pad, textTop))
    }
}

private fun formatAxisTime(time: Long, spanMs: Long): String = when {
    spanMs <= 36L * 60L * 60L * 1000L -> formatHourMinute(time)
    spanMs <= 400L * 24L * 60L * 60L * 1000L -> formatMonthDay(time)
    else -> formatYearMonth(time)
}

private fun formatEquityAxis(value: Double): String =
    if (abs(value) >= 1000) {
        String.format(Locale.ROOT, "%,.0f", value)
    } else {
        String.format(Locale.ROOT, "%.2f", value)
    }

private fun nearestEquityIndex(points: List<EquityPoint>, time: Long): Int {
    if (points.isEmpty()) return 0
    var low = 0
    var high = points.lastIndex
    while (low < high) {
        val mid = (low + high) / 2
        if (points[mid].time < time) low = mid + 1 else high = mid
    }
    return if (low > 0 &&
        abs(points[low - 1].time - time) <= abs(points[low].time - time)
    ) {
        low - 1
    } else {
        low
    }
}

@Composable
private fun AssetStatTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            color = CsColors.TextMuted,
            fontSize = 9.sp,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ProfileAShareCard(state: ProfileUiState) {
    val account = state.aShareAccount
    val marketValue = state.aShareHoldings.fold(BigDecimal.ZERO) { acc, marked ->
        acc.add(marked.marketValue)
    }
    val totalAssets = account.cash.add(marketValue)
    val upnl = state.aShareHoldings.fold(BigDecimal.ZERO) { acc, marked ->
        acc.add(marked.unrealizedPnl)
    }
    val pnlColor = if (upnl.signum() >= 0) CsColors.Up else CsColors.Down

    CsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "A 股账户",
                color = CsColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "T+1 · CNY",
                color = CsColors.TextMuted,
                fontSize = 10.sp,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = totalAssets.money(2),
                color = CsColors.TextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "CNY",
                color = CsColors.TextMuted,
                fontSize = 11.sp,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "浮动盈亏 " + upnl.signed(2) + " CNY",
            color = pnlColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeroMetric(
                label = "可用资金",
                value = account.cash.money(2),
                modifier = Modifier.weight(1f),
            )
            HeroDivider()
            HeroMetric(
                label = "持仓市值",
                value = marketValue.money(2),
                modifier = Modifier.weight(1f),
            )
            HeroDivider()
            HeroMetric(
                label = "持仓",
                value = "${state.aShareHoldings.size} 只",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun HeroMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            color = CsColors.TextMuted,
            fontSize = 10.sp,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            color = CsColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HeroDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(28.dp)
            .background(CsColors.Border),
    )
}

@Composable
private fun ProfileSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            color = CsColors.TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 4.dp),
        )
        content()
    }
}

@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = CsColors.Surface,
        border = BorderStroke(1.dp, CsColors.Border),
    ) {
        Column(content = content)
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    value: String? = null,
    valueColor: Color = CsColors.TextMuted,
    danger: Boolean = false,
    iconTint: Color? = null,
    iconBackground: Color? = null,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    val resolvedTint = iconTint ?: if (danger) CsColors.Down else CsColors.Primary
    val resolvedBackground = iconBackground ?: if (danger) {
        CsColors.DownSoft
    } else {
        CsColors.Primary.copy(alpha = 0.10f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(resolvedBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = resolvedTint,
                modifier = Modifier.size(18.dp),
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (danger) CsColors.Down else CsColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = CsColors.TextMuted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (loading) {
            CircularProgressIndicator(
                color = CsColors.Primary,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp),
            )
        } else {
            if (value != null) {
                Text(
                    text = value,
                    color = valueColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = CsColors.TextFaint,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun ThemeOption(
    title: String,
    hint: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) {
                    CsColors.Primary.copy(alpha = 0.08f)
                } else {
                    Color.Transparent
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = CsColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = hint, color = CsColors.TextMuted, fontSize = 11.sp)
        }
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = CsColors.Primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun PriceColorOption(
    title: String,
    hint: String,
    upColor: Color,
    downColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) CsColors.Primary.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = CsColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = hint, color = CsColors.TextMuted, fontSize = 11.sp)
        }
        Text(
            text = "+3.24%",
            color = upColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "-1.08%",
            color = downColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.width(10.dp))
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = CsColors.Primary,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Spacer(modifier = Modifier.size(18.dp))
        }
    }
}


