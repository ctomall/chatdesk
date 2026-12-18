package com.ctomall.chatdesk

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.regex.Pattern

data class UpdateRelease(
    val tagName: String = "",
    val versionName: String = "",
    val versionCode: Long = 0L,
    val notes: String = "",
    val apkUrl: String = "",
    val apkFileName: String = "",
    val sha256: String = "",
    val sizeBytes: Long = 0L,
    val htmlUrl: String = "",
    val publishedAt: String = ""
)

data class UpdateUiState(
    val state: String = "idle",
    val message: String = "",
    val currentVersionName: String = BuildConfig.VERSION_NAME,
    val currentVersionCode: Long = BuildConfig.VERSION_CODE.toLong(),
    val checkedAt: Long = 0L,
    val progressBytes: Long = 0L,
    val progressTotal: Long = 0L,
    val latest: UpdateRelease? = null,
    val canInstall: Boolean = false
)

private class UpdateCancelled : IOException("cancelled")

/**
 * Native GitHub Releases updater for ChatDesk.
 *
 * Flow: GET releases/latest/download/update.json (API-free primary; API fallback)
 * -> read update.json + tag-pinned *.apk -> download to cacheDir/updates -> SHA-256, package, versionCode and signer
 * certificate verification -> system package installer. Android still requires
 * the user to confirm the install; there is no silent-install path.
 */
class UpdateController(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val packageName: String = appContext.packageName
    private val installedVersionCode: Long = BuildConfig.VERSION_CODE.toLong()
    private val installedVersionName: String = BuildConfig.VERSION_NAME

    var state by mutableStateOf(
        UpdateUiState(
            currentVersionName = installedVersionName,
            currentVersionCode = installedVersionCode,
            canInstall = hasInstallPermission()
        )
    )
        private set

    var hasChecked by mutableStateOf(false)

    val hasUpdate: Boolean
        get() = (state.latest?.versionCode ?: 0L) > state.currentVersionCode

    val releasePageUrl: String
        get() = state.latest?.htmlUrl?.takeIf { it.startsWith("https://github.com/") }
            ?: "https://github.com/${BuildConfig.OTA_OWNER}/${BuildConfig.OTA_REPO}/releases"

    private var downloadedApk: File? = null
    private var awaitingPermission = false
    @Volatile
    private var cancelRequested = false

    private fun isBusy(): Boolean = state.state in setOf(
        "checking", "downloading", "verifying", "installing", "needs_permission"
    )

    fun check(userInitiated: Boolean = false) {
        if (BuildConfig.BUILD_TYPE == "bridge") {
            hasChecked = true
            state = state.copy(state = "error", message = "离线桥测试包不接收正式版更新")
            return
        }
        if (isBusy()) return
        hasChecked = true
        state = state.copy(state = "checking", latest = null, message = "正在连接 GitHub Releases…", progressBytes = 0L)
        scope.launch {
            try {
                val remote = withContext(Dispatchers.IO) { fetchLatest() }
                val newer = remote.versionCode > installedVersionCode
                state = state.copy(
                    latest = remote,
                    checkedAt = System.currentTimeMillis(),
                    progressBytes = 0L,
                    progressTotal = remote.sizeBytes,
                    state = if (newer) "available" else "up_to_date",
                    message = if (newer) "发现新版本 v${remote.versionName}" else "当前已是最新版本",
                    currentVersionName = installedVersionName,
                    currentVersionCode = installedVersionCode,
                    canInstall = hasInstallPermission()
                )
            } catch (e: Exception) {
                state = state.copy(
                    state = "error",
                    message = friendlyError(e),
                    checkedAt = System.currentTimeMillis(),
                    canInstall = hasInstallPermission()
                )
            }
        }
    }

    fun downloadUpdate() {
        if (isBusy()) return
        val info = state.latest
        if (info == null || info.versionCode <= installedVersionCode) {
            state = state.copy(state = "error", message = "请先检查更新")
            return
        }
        cancelRequested = false
        state = state.copy(
            state = "downloading",
            message = "正在从 GitHub 下载安装包…",
            progressBytes = 0L,
            progressTotal = info.sizeBytes
        )
        scope.launch {
            try {
                val target = withContext(Dispatchers.IO) { downloadAndVerify(info) }
                downloadedApk = target
                beginInstall()
            } catch (e: Exception) {
                if (cancelRequested) {
                    state = state.copy(state = "available", message = "下载已取消", progressBytes = 0L)
                } else {
                    state = state.copy(state = "error", message = friendlyError(e))
                }
            } finally {
                cancelRequested = false
            }
        }
    }

    fun cancelDownload() {
        if (state.state == "downloading") cancelRequested = true
    }

    /** Re-open the package installer, or the permission page if permission is still missing. */
    fun installUpdate() {
        if (downloadedApk?.isFile != true) {
            state = state.copy(state = "error", message = "没有可安装的更新包，请重新检查更新")
            return
        }
        beginInstall()
    }

    private fun beginInstall() {
        val apk = downloadedApk
        if (apk == null || !apk.isFile) {
            state = state.copy(state = "error", message = "更新包不存在")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !hasInstallPermission()) {
            awaitingPermission = true
            state = state.copy(
                state = "needs_permission",
                message = "请允许本应用安装未知应用；授权后返回即可继续",
                canInstall = false
            )
            openPermissionSettings()
            return
        }
        state = state.copy(
            state = "installing",
            message = "已打开系统安装器，请确认安装",
            canInstall = hasInstallPermission()
        )
        launchInstaller(apk)
    }

    /** Called from MainActivity.onResume after the settings or installer screen returns. */
    fun onResume() {
        if (awaitingPermission) {
            awaitingPermission = false
            if (hasInstallPermission()) {
                state = state.copy(
                    state = "installing",
                    message = "已获得安装权限，正在打开系统安装器…",
                    canInstall = true
                )
                downloadedApk?.let { launchInstaller(it) }
            } else {
                state = state.copy(
                    state = "needs_permission",
                    message = "尚未允许安装未知应用；再次点击可继续授权",
                    canInstall = false
                )
            }
        } else if (state.state == "installing") {
            state = state.copy(
                state = "ready",
                message = "系统安装尚未完成，可再次打开安装器",
                canInstall = hasInstallPermission()
            )
        } else if (state.state !in setOf("checking", "downloading", "verifying")) {
            state = state.copy(canInstall = hasInstallPermission())
        }
    }

    private fun launchInstaller(apk: File) {
        try {
            val uri = FileProvider.getUriForFile(appContext, "$packageName.fileprovider", apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri("ChatDesk update", uri)
            }
            appContext.startActivity(intent)
        } catch (e: Exception) {
            state = state.copy(state = "error", message = "无法打开系统安装器：${e.message ?: "未知错误"}")
        }
    }

    private fun openPermissionSettings() {
        try {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:$packageName")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        } catch (_: Exception) {
            try {
                val fallback = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(fallback)
            } catch (e: Exception) {
                state = state.copy(state = "error", message = "无法打开安装权限设置：${e.message ?: "未知错误"}")
            }
        }
    }

    private fun hasInstallPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        return appContext.packageManager.canRequestPackageInstalls()
    }

    // ---------------------------------------------------------------------------------------
    // Network
    // ---------------------------------------------------------------------------------------

    private fun apiUrl(): String = "https://api.github.com/repos/${BuildConfig.OTA_OWNER}/${BuildConfig.OTA_REPO}/releases/latest"

    private fun releaseLatestDownloadBase(): String =
        "https://github.com/${BuildConfig.OTA_OWNER}/${BuildConfig.OTA_REPO}/releases/latest/download"

    private fun releaseTagDownloadBase(tag: String): String =
        "https://github.com/${BuildConfig.OTA_OWNER}/${BuildConfig.OTA_REPO}/releases/download/$tag"

    /**
     * Primary path avoids api.github.com entirely (shared-IP API quotas often return 403/429).
     * GitHub's public `releases/latest/download/update.json` redirects to the latest release asset;
     * the manifest contains APK name, size, SHA-256 and notes. Tag-pinned APK URL is used so a
     * concurrent newer release cannot redirect us to a different APK after verification.
     */
    private fun fetchLatest(): UpdateRelease {
        return try {
            fetchLatestFromManifest()
        } catch (direct: Exception) {
            try {
                fetchLatestViaApi()
            } catch (api: Exception) {
                throw IOException(
                    "更新检查失败：直连 Release 资产失败（${direct.message ?: "未知错误"}）；" +
                        "GitHub API 回退也失败（${api.message ?: "未知错误"}）"
                )
            }
        }
    }

    private fun fetchLatestFromManifest(): UpdateRelease {
        val manifest = JSONObject(httpGetText("${releaseLatestDownloadBase()}/update.json", "application/octet-stream"))
        val name = manifest.optString("versionName", "").trim()
        val code = manifest.optLong("versionCode", 0L)
        if (code <= 0 || name.isEmpty()) throw IOException("更新清单缺少有效的版本信息")
        if (manifest.optString("packageName") != BuildConfig.APPLICATION_ID) throw IOException("更新清单的包名不匹配")
        val sha = manifest.optString("sha256", "").lowercase(Locale.ROOT)
        if (!sha.matches(Regex("[0-9a-f]{64}"))) throw IOException("更新清单缺少有效的 SHA-256 校验值")
        val size = manifest.optLong("sizeBytes", 0L)
        if (size <= 0L) throw IOException("更新清单缺少有效的文件大小")
        val apkName = manifest.optString("apkAsset", "chatdesk-v$name.apk").trim()
        if (!apkName.matches(Regex("[A-Za-z0-9._-]+")) || !apkName.endsWith(".apk")) throw IOException("更新清单的 APK 文件名无效")
        val tag = "v$name"
        return UpdateRelease(
            tagName = tag,
            versionName = name,
            versionCode = code,
            notes = manifest.optString("notes", ""),
            apkUrl = "${releaseTagDownloadBase(tag)}/$apkName",
            apkFileName = apkName,
            sha256 = sha,
            sizeBytes = size,
            htmlUrl = "https://github.com/${BuildConfig.OTA_OWNER}/${BuildConfig.OTA_REPO}/releases/tag/$tag",
            publishedAt = manifest.optString("publishedAt", "")
        )
    }

    /** Fallback for environments where the direct release asset redirect is unavailable. */
    private fun fetchLatestViaApi(): UpdateRelease {
        val release = JSONObject(httpGetText(apiUrl(), "application/vnd.github+json"))
        val tag = release.optString("tag_name", "").trim()
        val assets = release.optJSONArray("assets") ?: JSONArray()
        var manifestAsset: JSONObject? = null
        val apkAssets = mutableListOf<JSONObject>()
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val name = a.optString("name", "")
            if (name.equals("update.json", ignoreCase = true)) manifestAsset = a
            if (name.lowercase(Locale.ROOT).endsWith(".apk")) apkAssets.add(a)
        }
        if (apkAssets.isEmpty()) throw IOException("最新 Release 中没有 APK 安装包")

        val manifest = manifestAsset?.let {
            JSONObject(httpGetText(it.optString("browser_download_url"), "application/octet-stream"))
        }
        if (manifest == null || manifest.optString("packageName") != BuildConfig.APPLICATION_ID) throw IOException("缺少匹配的更新清单")
        val expectedApkName = manifest.getString("apkAsset")
        if (expectedApkName != "chatdesk-$tag.apk" || tag != "v${manifest.getString("versionName")}") throw IOException("发布标签与清单不一致")
        val apkAsset = if (expectedApkName.isNotEmpty()) {
            apkAssets.firstOrNull { it.optString("name", "") == expectedApkName }
                ?: throw IOException("更新清单指定的 APK 不在该 Release 中")
        } else {
            apkAssets.first()
        }

        val info = UpdateRelease(
            tagName = tag,
            htmlUrl = release.optString("html_url", ""),
            publishedAt = release.optString("published_at", ""),
            notes = release.optString("body", ""),
            apkFileName = apkAsset.optString("name", "chatdesk-update.apk"),
            apkUrl = apkAsset.optString("browser_download_url", ""),
            sizeBytes = apkAsset.optLong("size", 0L)
        )
        run {
            val code = manifest.optLong("versionCode", 0L)
            val name = manifest.optString("versionName", "")
            if (code <= 0 || name.isEmpty()) throw IOException("更新清单缺少有效的版本信息")
            val sha = manifest.optString("sha256", "").lowercase(Locale.ROOT)
            if (!sha.matches(Regex("[0-9a-f]{64}"))) throw IOException("更新清单缺少有效的 SHA-256 校验值")
            val manifestSize = manifest.optLong("sizeBytes", 0L)
            if (manifestSize <= 0 || manifestSize != info.sizeBytes) {
                throw IOException("更新清单的文件大小与 Release 资产不一致")
            }
            val manifestNotes = manifest.optString("notes", "")
            val manifestDate = manifest.optString("publishedAt", "")
            return info.copy(
                versionName = name,
                versionCode = code,
                sha256 = sha,
                sizeBytes = if (manifestSize > 0) manifestSize else info.sizeBytes,
                notes = if (manifestNotes.isNotEmpty()) manifestNotes else info.notes,
                publishedAt = if (manifestDate.isNotEmpty()) manifestDate else info.publishedAt
            )
        }
    }

    private fun httpGetText(url: String, accept: String): String {
        if (!url.startsWith("https://")) throw IOException("更新地址必须使用 HTTPS")
        var conn: HttpURLConnection? = null
        try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept", accept)
            conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = if (stream == null) "" else String(readAll(stream), StandardCharsets.UTF_8)
            if (code !in 200..299) {
                throw IOException(when (code) {
                    404 -> "未找到公开的 Release"
                    403, 429 -> "GitHub 暂时限流（HTTP $code）"
                    else -> "GitHub 返回 HTTP $code"
                })
            }
            return body
        } finally {
            conn?.disconnect()
        }
    }

    private suspend fun downloadAndVerify(info: UpdateRelease): File {
        val dir = File(appContext.cacheDir, "updates")
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("无法创建更新缓存目录")
        val safeName = info.apkFileName.substringAfterLast('/').substringAfterLast('\\').ifBlank { "chatdesk-update.apk" }
        val target = File(dir, safeName)
        val part = File(dir, "$safeName.part")
        if (part.exists() && !part.delete()) throw IOException("无法清理旧的临时文件")
        var conn: HttpURLConnection? = null
        var input: InputStream? = null
        var output: FileOutputStream? = null
        try {
            if (!info.apkUrl.startsWith("https://")) throw IOException("更新地址必须使用 HTTPS")
            conn = URL(info.apkUrl).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept", "application/octet-stream")
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("下载安装包失败（HTTP $code）")
            val total = if (info.sizeBytes > 0) info.sizeBytes else conn.contentLengthLong
            scope.launch { state = state.copy(progressTotal = total, progressBytes = 0L) }
            input = conn.inputStream
            output = FileOutputStream(part)
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            var read = 0L
            var lastEmit = 0L
            while (true) {
                if (cancelRequested) throw UpdateCancelled()
                val n = input.read(buffer)
                if (n <= 0) break
                output.write(buffer, 0, n)
                digest.update(buffer, 0, n)
                read += n
                val now = System.currentTimeMillis()
                if (now - lastEmit > 120L) {
                    lastEmit = now
                    val snapshot = read
                    scope.launch { state = state.copy(progressBytes = snapshot, progressTotal = total) }
                }
            }
            output.flush()
            output.close()
            output = null
            input.close()
            input = null
            if (info.sizeBytes > 0 && read != info.sizeBytes) throw IOException("安装包大小与更新清单不一致")
            withContext(Dispatchers.Main.immediate) {
                state = state.copy(
                    state = "verifying",
                    message = "下载完成，正在校验安装包…",
                    progressBytes = read,
                    progressTotal = read
                )
            }
            val actualSha = hex(digest.digest())
            if (info.sha256.isNotEmpty() && !actualSha.equals(info.sha256, ignoreCase = true)) {
                throw SecurityException("SHA-256 校验失败，已拒绝安装")
            }
            if (target.exists() && !target.delete()) throw IOException("无法替换旧的更新包")
            if (!part.renameTo(target)) throw IOException("无法保存下载的安装包")
            verifyApk(target, info)
            return target
        } catch (e: Exception) {
            try { output?.close() } catch (_: Exception) {}
            try { input?.close() } catch (_: Exception) {}
            if (!cancelRequested && part.exists()) part.delete()
            throw e
        } finally {
            conn?.disconnect()
        }
    }

    private fun verifyApk(apk: File, info: UpdateRelease) {
        val pm = appContext.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(apk.absolutePath, flags) ?: throw SecurityException("无法读取安装包信息")
        if (packageName != archive.packageName) throw SecurityException("安装包包名与当前应用不一致")
        val archiveCode = versionCodeOf(archive)
        if (archiveCode != info.versionCode) throw SecurityException("安装包版本号与更新清单不一致")
        if (archiveCode <= installedVersionCode) throw SecurityException("安装包版本并不高于当前版本")
        val archiveSigners = signerDigests(archive)
        val own = pm.getPackageInfo(packageName, flags)
        val ownSigners = signerDigests(own)
        if (archiveSigners.isEmpty() || !archiveSigners.contentEquals(ownSigners)) {
            throw SecurityException("安装包签名与当前应用不一致，已拒绝安装")
        }
        if (info.sha256.isNotEmpty() && !sha256File(apk).equals(info.sha256, ignoreCase = true)) {
            throw SecurityException("安装包 SHA-256 校验失败，已拒绝安装")
        }
    }

    @Suppress("DEPRECATION")
    private fun signerDigests(info: PackageInfo): Array<String> {
        val signatures: Array<Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        }
        if (signatures == null) return emptyArray()
        return signatures.map { sig ->
            hex(MessageDigest.getInstance("SHA-256").digest(sig.toByteArray()))
        }.sorted().toTypedArray()
    }

    private fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()

    private fun sha256File(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n <= 0) break
                digest.update(buffer, 0, n)
            }
        }
        return hex(digest.digest())
    }

    private fun readAll(stream: InputStream): ByteArray {
        try {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val n = stream.read(buffer)
                if (n <= 0) break
                out.write(buffer, 0, n)
            }
            return out.toByteArray()
        } finally {
            stream.close()
        }
    }

    companion object {
        private val USER_AGENT = "ChatDesk/${BuildConfig.VERSION_NAME} (Android)"

        fun hex(bytes: ByteArray): String = buildString(bytes.size * 2) {
            for (b in bytes) append(String.format(Locale.ROOT, "%02x", b.toInt() and 0xff))
        }

        fun parseVersionCode(tag: String): Long {
            val m = Pattern.compile("(\\d+)\\.(\\d+)(?:\\.(\\d+))?").matcher(tag)
            if (!m.find()) return 0L
            val major = m.group(1).toLong()
            val minor = m.group(2).toLong()
            val patch = m.group(3)?.toLong() ?: 0L
            return major * 1_000_000L + minor * 1_000L + patch
        }

        fun friendlyError(e: Exception): String = when (e) {
            is UpdateCancelled -> "下载已取消"
            is UnknownHostException -> "网络不可用，请检查连接后重试"
            is SocketTimeoutException -> "网络超时，请稍后重试"
            else -> e.message?.takeIf { it.isNotBlank() } ?: "操作失败，请稍后重试"
        }
    }
}
