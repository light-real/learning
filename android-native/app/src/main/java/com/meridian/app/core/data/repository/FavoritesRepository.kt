package com.meridian.app.core.data.repository

import com.meridian.app.core.AppConstants
import com.meridian.app.core.data.settings.SettingsStore
import com.meridian.app.core.data.supabase.SupabaseClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class FavoritesRepository(
    private val settingsStore: SettingsStore,
    private val authRepository: AuthRepository,
    private val supabase: SupabaseClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _favorites = MutableStateFlow(settingsStore.favorites())
    val favorites: StateFlow<List<String>> = _favorites.asStateFlow()

    fun toggle(symbol: String) {
        val key = symbol.uppercase()
        val current = _favorites.value
        val next = if (current.contains(key)) current - key else current + key
        set(next)
    }

    /**
     * 只删除、不添加。手势取消收藏用这个：重复触发也不会把币加回去。
     *
     * 先 uppercase 再比较：[set] 落盘时统一转大写，若这里拿原始大小写去 contains，
     * 传入小写代码时会匹配不上，删了个寂寞。
     */
    fun remove(symbol: String) {
        val key = symbol.uppercase()
        val current = _favorites.value
        if (!current.contains(key)) return
        set(current - key)
    }

    fun set(symbols: List<String>) {
        val normalized = symbols.map { it.uppercase() }.distinct()
        settingsStore.setFavorites(normalized)
        _favorites.value = normalized
        syncAsync()
    }

    suspend fun restoreFromCloud(): Boolean {
        val session = authRepository.ensureValidSession() ?: return false
        return try {
            val cloud = supabase.loadFavorites(session)
            if (cloud != null) {
                val normalized = cloud.map { it.uppercase() }.distinct()
                settingsStore.setFavorites(normalized)
                _favorites.value = normalized
            } else {
                supabase.saveFavorites(session, _favorites.value)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun syncNow() {
        val session = authRepository.ensureValidSession() ?: return
        supabase.saveFavorites(session, _favorites.value)
    }

    fun resetToDefaults() {
        val defaults = AppConstants.DEFAULT_FAVORITES
        settingsStore.setFavorites(defaults)
        _favorites.value = defaults
    }

    private fun syncAsync() {
        scope.launch {
            runCatching { syncNow() }
        }
    }
}
