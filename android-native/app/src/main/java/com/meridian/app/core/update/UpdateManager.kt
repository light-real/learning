package com.meridian.app.core.update

import android.content.Context
import com.meridian.app.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val versionName: String) : UpdateState
    data class Available(val manifest: UpdateManifest) : UpdateState
    data class Downloading(val done: Long, val total: Long) : UpdateState
    data class Ready(val manifest: UpdateManifest, val file: File) : UpdateState
    data class Failed(
        val message: String,
        /** true 表示清单已拿到，重试时直接重新下载；false 表示需要重新检查。 */
        val retryDownload: Boolean = false,
    ) : UpdateState
}

/**
 * 自托管更新：检查 `gbrilliant.xyz/meridian/update.json`，下载并校验 APK。
 *
 * 网络逻辑和状态都在这里，界面只负责展示和把文件交给系统安装器。
 * 工作协程挂在应用级 scope 上，离开「我的」页面下载也不会中断。
 */
class UpdateManager(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        // 地址已锁定到固定主机；不跟随机房配置里的意外跳转。
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(true)
        .build()

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var job: Job? = null
    private var pending: UpdateManifest? = null

    fun check() {
        if (job?.isActive == true) return
        job = scope.launch {
            _state.value = UpdateState.Checking
            try {
                val manifest = withContext(Dispatchers.IO) { fetchManifest() }
                pending = manifest
                _state.value = if (manifest.isNewerThan(BuildConfig.VERSION_CODE)) {
                    UpdateState.Available(manifest)
                } else {
                    UpdateState.UpToDate(BuildConfig.VERSION_NAME)
                }
            } catch (error: CancellationException) {
                _state.value = UpdateState.Idle
                throw error
            } catch (error: Exception) {
                _state.value = UpdateState.Failed("检查更新失败：" + friendlyMessage(error))
            }
        }
    }

    fun download() {
        val manifest = pending ?: return
        if (job?.isActive == true) return
        job = scope.launch {
            _state.value = UpdateState.Downloading(0, manifest.size)
            try {
                val file = withContext(Dispatchers.IO) { downloadApk(manifest) }
                _state.value = UpdateState.Ready(manifest, file)
            } catch (error: CancellationException) {
                _state.value = UpdateState.Available(manifest)
                throw error
            } catch (error: Exception) {
                _state.value = UpdateState.Failed(
                    message = "下载失败：" + friendlyMessage(error),
                    retryDownload = true,
                )
            }
        }
    }

    fun cancelDownload() {
        val manifest = pending
        job?.cancel()
        job = null
        if (manifest != null) _state.value = UpdateState.Available(manifest)
    }

    /** 「重试」按钮：下载失败直接重下，检查失败重新检查。 */
    fun retry() {
        val failed = _state.value as? UpdateState.Failed
        if (failed?.retryDownload == true) download() else check()
    }

    private fun fetchManifest(): UpdateManifest {
        val request = Request.Builder()
            .url(UpdateManifest.MANIFEST_URL)
            .header("Accept", "application/json")
            .header("User-Agent", "Meridian-Android")
            .cacheControl(CacheControl.FORCE_NETWORK)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("服务器返回 HTTP ${response.code}")
            val body = response.body ?: throw IOException("服务器响应为空")
            if (body.contentLength() > UpdateManifest.MAX_MANIFEST_BYTES) {
                throw IOException("更新清单过大")
            }
            return UpdateManifest.parse(
                String(readLimited(body.byteStream(), UpdateManifest.MAX_MANIFEST_BYTES), Charsets.UTF_8),
            )
        }
    }

    private fun readLimited(input: InputStream, limit: Int): ByteArray {
        input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            while (true) {
                val count = stream.read(buffer)
                if (count == -1) break
                if (output.size() + count > limit) throw IOException("更新清单过大")
                output.write(buffer, 0, count)
            }
            return output.toByteArray()
        }
    }

    private suspend fun downloadApk(manifest: UpdateManifest): File {
        // 清单里的地址在解析时已校验过；下载前再校验一次，避免被误改。
        UpdateManifest.requireTrustedApkUrl(manifest.apkUrl)

        val directory = File(appContext.cacheDir, "updates")
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("无法创建更新目录")
        }

        val target = File(directory, "meridian-${manifest.versionCode}.apk")
        if (target.isFile && target.length() == manifest.size &&
            manifest.sha256.equals(sha256(target), ignoreCase = true)
        ) {
            return target
        }

        val part = File(directory, target.name + ".part")
        val request = Request.Builder()
            .url(manifest.apkUrl)
            .header("Accept", "application/vnd.android.package-archive")
            .header("User-Agent", "Meridian-Android")
            .cacheControl(CacheControl.FORCE_NETWORK)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("服务器返回 HTTP ${response.code}")
                val body = response.body ?: throw IOException("服务器响应为空")
                val declared = body.contentLength()
                if (declared > UpdateManifest.MAX_APK_BYTES) throw IOException("安装包过大")
                val total = if (declared > 0) declared else manifest.size

                val digest = MessageDigest.getInstance("SHA-256")
                var done = 0L
                var lastNotified = 0L

                body.byteStream().use { input ->
                    FileOutputStream(part).buffered().use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count == -1) break
                            output.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                            done += count
                            if (done > UpdateManifest.MAX_APK_BYTES) throw IOException("安装包过大")

                            val now = System.currentTimeMillis()
                            if (now - lastNotified >= 120L) {
                                lastNotified = now
                                _state.value = UpdateState.Downloading(done, total)
                            }
                        }
                    }
                }

                if (done != manifest.size) throw IOException("安装包大小不一致")
                val actual = digest.digest().joinToString("") {
                    String.format(Locale.ROOT, "%02x", it.toInt() and 0xff)
                }
                if (!actual.equals(manifest.sha256, ignoreCase = true)) {
                    throw IOException("安装包校验失败")
                }
            }

            if (target.exists() && !target.delete()) throw IOException("无法替换旧安装包")
            if (!part.renameTo(target)) throw IOException("无法保存安装包")
            return target
        } catch (error: Exception) {
            part.delete()
            throw error
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count == -1) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") {
            String.format(Locale.ROOT, "%02x", it.toInt() and 0xff)
        }
    }

    private fun friendlyMessage(error: Exception): String = when (error) {
        is UnknownHostException -> "网络不可用"
        is SocketTimeoutException -> "连接超时"
        is IOException -> error.message ?: "网络错误"
        is IllegalArgumentException -> error.message ?: "更新数据无效"
        else -> error.message ?: "未知错误"
    }
}
