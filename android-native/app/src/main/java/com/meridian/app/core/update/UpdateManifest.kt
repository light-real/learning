package com.meridian.app.core.update

import java.net.URI
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 自托管更新清单。服务器在 APK 同目录放一份 JSON：
 *
 * ```
 * {
 *   "versionCode": 2,
 *   "versionName": "1.0.1",
 *   "url": "https://gbrilliant.xyz/meridian/meridian-1.0.1.apk",
 *   "sha256": "…64 位十六进制…",
 *   "size": 12740704,
 *   "notes": "更新说明"
 * }
 * ```
 *
 * 真正的信任锚是安装时的签名校验；sha256 只防止下载被截断或损坏。
 * 清单和 APK 都锁定到同一个 HTTPS 主机和路径前缀，清单被篡改也无法把下载引到别处。
 */
data class UpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val size: Long,
    val notes: String,
) {

    /** 严格大于本机 versionCode 才算新版本。 */
    fun isNewerThan(localVersionCode: Int): Boolean = versionCode > localVersionCode

    companion object {
        const val MANIFEST_URL = "https://gbrilliant.xyz/meridian/update.json"
        const val HOST = "gbrilliant.xyz"
        const val PATH_PREFIX = "/meridian/"
        const val MAX_APK_BYTES = 80L * 1024L * 1024L
        const val MAX_MANIFEST_BYTES = 64 * 1024
        private const val MAX_NOTES_CHARS = 4000

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        @Throws(IllegalArgumentException::class)
        fun parse(raw: String): UpdateManifest {
            val body = try {
                json.decodeFromString<UpdateManifestJson>(raw)
            } catch (error: Exception) {
                throw IllegalArgumentException("更新清单格式错误")
            }

            require(body.versionCode > 0) { "versionCode 无效" }
            val name = body.versionName.trim()
            require(name.isNotEmpty() && name.length <= 32) { "versionName 无效" }
            requireTrustedApkUrl(body.url.trim())

            val hash = body.sha256.trim().lowercase(Locale.ROOT)
            require(HEX_64.matches(hash)) { "sha256 无效" }

            require(body.size in 1..MAX_APK_BYTES) { "安装包大小无效" }

            val notes = body.notes.take(MAX_NOTES_CHARS)

            return UpdateManifest(
                versionCode = body.versionCode,
                versionName = name,
                apkUrl = body.url.trim(),
                sha256 = hash,
                size = body.size,
                notes = notes,
            )
        }

        /**
         * 下载地址必须是固定主机上的 HTTPS 地址，位于 `/meridian/` 下、以 `.apk` 结尾，
         * 且不允许查询参数、片段、用户名密码或非 443 端口。
         */
        @Throws(IllegalArgumentException::class)
        fun requireTrustedApkUrl(url: String) {
            val uri = try {
                URI(url)
            } catch (error: Exception) {
                throw IllegalArgumentException("更新地址无效")
            }
            val https = "https".equals(uri.scheme, ignoreCase = true)
            val host = HOST.equals(uri.host, ignoreCase = true)
            val port = uri.port == -1 || uri.port == 443
            val clean = uri.userInfo == null && uri.query == null && uri.fragment == null
            val path = uri.path.orEmpty()
            val located = path.startsWith(PATH_PREFIX) &&
                path.lowercase(Locale.ROOT).endsWith(".apk")

            require(https && host && port && clean && located) { "更新地址不受信任" }
        }

        private val HEX_64 = Regex("[0-9a-f]{64}")
    }
}

@Serializable
private data class UpdateManifestJson(
    val versionCode: Int = 0,
    val versionName: String = "",
    val url: String = "",
    val sha256: String = "",
    val size: Long = 0,
    val notes: String = "",
)
