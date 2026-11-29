package com.meridian.app.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class RelativeTimeTest {

    /** 固定一个「现在」，所有断言都相对它计算，避免测试随真实时间漂移。 */
    private val now = 1_700_000_000_000L

    private fun at(offsetMs: Long): Long = now - offsetMs

    @Test
    fun `under a minute is just now`() {
        assertEquals("刚刚", formatRelativeTime(at(0L), now))
        assertEquals("刚刚", formatRelativeTime(at(59_000L), now))
    }

    @Test
    fun `minutes within the hour`() {
        assertEquals("1 分钟前", formatRelativeTime(at(60_000L), now))
        assertEquals("59 分钟前", formatRelativeTime(at(59L * 60_000L), now))
    }

    @Test
    fun `hours within the day`() {
        assertEquals("1 小时前", formatRelativeTime(at(60L * 60_000L), now))
        assertEquals("23 小时前", formatRelativeTime(at(23L * 3_600_000L), now))
    }

    @Test
    fun `days within a week`() {
        assertEquals("1 天前", formatRelativeTime(at(24L * 3_600_000L), now))
        assertEquals("6 天前", formatRelativeTime(at(6L * 86_400_000L), now))
    }

    @Test
    fun `beyond a week falls back to month-day`() {
        // 7 天整开始不再用「N 天前」，退回具体日期，避免「45 天前」这种没法快速换算的文案。
        val result = formatRelativeTime(at(7L * 86_400_000L), now)
        assertEquals(formatMonthDay(at(7L * 86_400_000L)), result)
    }

    @Test
    fun `future timestamp from clock skew shows just now`() {
        // 设备时钟比服务器慢时，publishedAt 可能落在「未来」。
        // 不能因此显示「-5 分钟前」。
        assertEquals("刚刚", formatRelativeTime(now + 300_000L, now))
    }

    @Test
    fun `invalid timestamp returns empty`() {
        assertEquals("", formatRelativeTime(0L, now))
        assertEquals("", formatRelativeTime(-1L, now))
    }
}
