package com.meridian.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meridian.app.core.data.repository.AShareAccountRepository
import com.meridian.app.core.data.repository.AccountRepository
import com.meridian.app.core.data.settings.SettingsStore
import com.meridian.app.core.data.sync.TradeSyncRepository
import com.meridian.app.core.update.UpdateManager
import com.meridian.app.core.update.UpdateState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 设置页的状态：数据同步、重置账户、检查更新。
 * 这些操作和「看账户」无关，所以从原来的「我的」页拆出来单独成页。
 */
data class SettingsUiState(
    val lastSyncAt: Long = 0L,
    val syncing: Boolean = false,
    val restoring: Boolean = false,
    val resetting: Boolean = false,
    val message: String? = null,
)

class SettingsViewModel(
    private val accountRepository: AccountRepository,
    private val aShareAccountRepository: AShareAccountRepository,
    private val settingsStore: SettingsStore,
    private val tradeSyncRepository: TradeSyncRepository,
    private val updateManager: UpdateManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    /** 检查更新是独立状态，更新流程有自己的弹层。 */
    val updateState: StateFlow<UpdateState> = updateManager.state

    init {
        viewModelScope.launch {
            tradeSyncRepository.lastSyncAt.collect { at ->
                _uiState.update { it.copy(lastSyncAt = at) }
            }
        }
    }

    fun syncToServer() {
        if (_uiState.value.syncing) return
        viewModelScope.launch {
            _uiState.update { it.copy(syncing = true) }
            val result = tradeSyncRepository.syncNow()
            _uiState.update {
                it.copy(
                    syncing = false,
                    lastSyncAt = tradeSyncRepository.lastSyncAt.value,
                    message = if (result.isSuccess) {
                        "已同步到服务器"
                    } else {
                        result.exceptionOrNull()?.message ?: "同步失败"
                    },
                )
            }
        }
    }

    /** 用服务器备份覆盖本机账户（合约 + A 股）。界面上需要二次确认。 */
    fun restoreFromServer() {
        if (_uiState.value.restoring) return
        viewModelScope.launch {
            _uiState.update { it.copy(restoring = true) }
            val result = tradeSyncRepository.restoreFromServer()
            _uiState.update {
                it.copy(
                    restoring = false,
                    message = result.fold(
                        onSuccess = { "已从服务器恢复" },
                        onFailure = { error -> error.message ?: "恢复失败" },
                    ),
                )
            }
        }
    }

    fun resetContractAccount() {
        if (_uiState.value.resetting) return
        viewModelScope.launch {
            _uiState.update { it.copy(resetting = true) }
            runCatching { accountRepository.reset() }
                .onSuccess {
                    _uiState.update {
                        it.copy(resetting = false, message = "合约账户已重置")
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(resetting = false, message = error.message ?: "重置失败")
                    }
                }
        }
    }

    fun resetAShareAccount() {
        if (_uiState.value.resetting) return
        viewModelScope.launch {
            _uiState.update { it.copy(resetting = true) }
            runCatching { aShareAccountRepository.reset() }
                .onSuccess {
                    _uiState.update {
                        it.copy(resetting = false, message = "A 股账户已重置")
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(resetting = false, message = error.message ?: "重置失败")
                    }
                }
        }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    fun checkUpdate() = updateManager.check()

    fun downloadUpdate() = updateManager.download()

    fun cancelUpdateDownload() = updateManager.cancelDownload()

    fun retryUpdate() = updateManager.retry()
}
