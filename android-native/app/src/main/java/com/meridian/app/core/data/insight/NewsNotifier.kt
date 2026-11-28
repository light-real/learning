package com.meridian.app.core.data.insight

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.meridian.app.MainActivity
import com.meridian.app.core.data.repository.AShareFavoritesRepository
import com.meridian.app.core.data.repository.AShareMarketRepository
import com.meridian.app.core.data.repository.FavoritesRepository
import com.meridian.app.core.data.repository.MarketRepository
import com.meridian.app.core.data.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 自选资讯提醒（第一版：App 进程存活期间轮询）。
 *
 * 只在「有重要新闻」且最近 12 小时内发布时发通知，最多一次 3 条；
 * 第一次运行只建立基线，不会把历史新闻一次性推出来。
 */
class NewsNotifier(
    context: Context,
    private val insightRepository: InsightRepository,
    private val favoritesRepository: FavoritesRepository,
    private val aShareFavoritesRepository: AShareFavoritesRepository,
    private val marketRepository: MarketRepository,
    private val aShareMarketRepository: AShareMarketRepository,
    private val settingsStore: SettingsStore,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext

    private data class Watch(
        val symbol: String,
        val displayName: String,
        val kind: InsightKind,
    )

    fun start() {
        createChannel()
        scope.launch {
            delay(START_DELAY_MS)
            while (isActive) {
                runCatching { checkOnce() }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private suspend fun checkOnce() {
        if (!settingsStore.newsNotifications.value) return
        if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) return

        val symbols = runCatching { marketRepository.symbols() }.getOrDefault(emptyList())
            .associateBy { it.symbol }
        val watches = ArrayList<Watch>()

        favoritesRepository.favorites.value.forEach { symbol ->
            val info = symbols[symbol] ?: return@forEach
            val kind = info.category.insightKind() ?: return@forEach
            watches += Watch(symbol, info.baseAsset, kind)
        }

        val aShareFavorites = aShareFavoritesRepository.favorites.value.take(4)
        if (aShareFavorites.isNotEmpty()) {
            val quotes = runCatching {
                aShareMarketRepository.quotes(aShareFavorites)
            }.getOrDefault(emptyList())
            val bySymbol = quotes.associateBy { it.symbol }
            aShareFavorites.forEach { symbol ->
                val name = bySymbol[symbol]?.name ?: symbol
                watches += Watch(symbol, name, InsightKind.ASHARE)
            }
        }

        val limited = watches
            .distinctBy { it.kind to it.symbol }
            .take(MAX_WATCHED)
        if (limited.isEmpty()) return

        val seen = settingsStore.newsSeenIds()
        val baseline = settingsStore.newsBaselineDone
        val newSeen = ArrayList<String>()
        val toNotify = ArrayList<Pair<Watch, InsightNewsItem>>()
        val cutoff = System.currentTimeMillis() - FRESH_WINDOW_MS

        limited.forEach { watch ->
            val feed = runCatching {
                insightRepository.news(
                    symbol = watch.symbol,
                    kind = watch.kind,
                    name = if (watch.kind == InsightKind.ASHARE) watch.displayName else "",
                )
            }.getOrNull() ?: return@forEach

            newSeen += feed.items.map { it.id }
            if (!baseline) return@forEach

            feed.items.asSequence()
                .filter { it.important && it.publishedAt >= cutoff && it.id !in seen }
                .take(2)
                .forEach { toNotify += watch to it }
        }

        settingsStore.addNewsSeenIds(newSeen)
        if (!baseline) {
            settingsStore.newsBaselineDone = true
            return
        }

        toNotify.take(MAX_NOTIFICATIONS).forEachIndexed { index, (watch, item) ->
            post(watch, item, index)
        }
    }

    private fun post(watch: Watch, item: InsightNewsItem, index: Int) {
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        val pending = PendingIntent.getActivity(
            appContext,
            index,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle("${watch.displayName} · 重要资讯")
            .setContentText(item.title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.title))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        manager.notify(item.id.hashCode(), notification)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "自选资讯",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "自选币种 / 股票的重要消息提醒"
            },
        )
    }

    private companion object {
        const val CHANNEL_ID = "news_alert"
        const val POLL_INTERVAL_MS = 10L * 60L * 1000L
        const val START_DELAY_MS = 30_000L
        const val FRESH_WINDOW_MS = 12L * 60L * 60L * 1000L
        const val MAX_WATCHED = 8
        const val MAX_NOTIFICATIONS = 3
    }
}
