package com.piggybank.app.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * 应用内更新的数据源接口：UI 只认这个抽象，不认识 Gitee / GitHub 的域名与 JSON 结构。
 * 独立 OkHttpClient —— 不复用业务客户端（那里挂着 NAS 的 token 拦截与异常超时，
 * 拿去访问 Gitee 会带无关请求头，且更新检查是后台任务，超时必须短）。
 */
interface UpdateSource {
    /** 最新可下载版本；null = 无更新 */
    val available: StateFlow<UpdateInfo?>
    /** 0..100，null = 不在下载 */
    val progress: StateFlow<Int?>
    /** 下载失败（可重试） */
    val failed: StateFlow<Boolean>

    /** 并发请求两端 Release，失败静默（不抛、不弹错），结果写 available */
    suspend fun check(currentCode: Int)

    /** 下载 APK 到 dir，成功返回本地路径；失败置 failed=true 并返回 null */
    suspend fun download(info: UpdateInfo, dir: File): String?

    fun clearFailure()
}

private const val GITEE_RELEASES = "https://gitee.com/api/v5/repos/kijeye/piggy-bank/releases"
private const val GITHUB_RELEASES = "https://api.github.com/repos/ASH-C776/piggy-bank/releases"

class DefaultUpdateSource(
    private val giteeUrl: String = GITEE_RELEASES,
    private val githubUrl: String = GITHUB_RELEASES,
) : UpdateSource {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val _available = MutableStateFlow<UpdateInfo?>(null)
    override val available: StateFlow<UpdateInfo?> = _available

    private val _progress = MutableStateFlow<Int?>(null)
    override val progress: StateFlow<Int?> = _progress

    private val _failed = MutableStateFlow(false)
    override val failed: StateFlow<Boolean> = _failed

    override suspend fun check(currentCode: Int) = withContext(Dispatchers.IO) {
        val candidates = coroutineScope {
            val gitee = async { runCatching { fetchReleases(giteeUrl, "gitee") }.getOrDefault(emptyList()) }
            val github = async { runCatching { fetchReleases(githubUrl, "github") }.getOrDefault(emptyList()) }
            gitee.await() + github.await()
        }
        _available.value = pickLatestUpdate(candidates, currentCode)
        if (_available.value == null) _failed.value = false
    }

    /** 解析一个端的 Release 列表：跳过预发布/草稿，只认能解析出版本号的 tag 且带 .apk 附件 */
    private fun fetchReleases(url: String, source: String): List<UpdateInfo> {
        val req = Request.Builder().url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "piggybank-android")
            .build()
        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        if (body.isBlank()) return emptyList()
        val arr = JSONArray(body)
        val out = ArrayList<UpdateInfo>()
        for (i in 0 until arr.length()) {
            val release = arr.optJSONObject(i) ?: continue
            if (release.optBoolean("prerelease") || release.optBoolean("draft")) continue
            val tag = release.optString("tag_name")
            val code = parseVersionCode(tag) ?: continue
            val assets = release.optJSONArray("assets") ?: continue
            for (j in 0 until assets.length()) {
                val asset = assets.optJSONObject(j) ?: continue
                val name = asset.optString("name")
                if (!name.endsWith(".apk", ignoreCase = true)) continue // 排除自动生成的 source.zip/tar.gz
                val dl = asset.optString("browser_download_url")
                if (dl.isBlank()) continue
                out += UpdateInfo(
                    versionName = tag.trim().removePrefix("v").removePrefix("V"),
                    versionCode = code,
                    downloadUrl = dl,
                    source = source,
                )
            }
        }
        return out
    }

    override suspend fun download(info: UpdateInfo, dir: File): String? = withContext(Dispatchers.IO) {
        _failed.value = false
        _progress.value = 0
        val file = File(dir, "piggybank-${info.versionName}.apk")
        try {
            if (!dir.exists()) dir.mkdirs()
            if (file.exists()) file.delete()
            val req = Request.Builder().url(info.downloadUrl)
                .header("User-Agent", "piggybank-android")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    fail()
                    return@withContext null
                }
                val body = resp.body
                if (body == null) {
                    fail()
                    return@withContext null
                }
                val total = body.contentLength() // 无 Content-Length 时为 -1
                var lastPct = -1
                body.byteStream().use { input ->
                    FileOutputStream(file).use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0) {
                                val pct = ((done * 100) / total).toInt().coerceIn(0, 100)
                                if (pct != lastPct) { // 只在整数百分比变化时写 StateFlow，避免每 64KB 触发重组
                                    lastPct = pct
                                    _progress.value = pct
                                }
                            }
                        }
                    }
                }
                // 两道校验：有 Content-Length 时大小必须对得上（挡半截/CDN 错误页）；至少 1KB（挡 0 字节）
                if (total > 0 && file.length() != total) {
                    fail(file)
                    return@withContext null
                }
                if (file.length() < 1024) {
                    fail(file)
                    return@withContext null
                }
                _progress.value = 100
                file.absolutePath
            }
        } catch (e: Exception) {
            fail(file)
            null
        }
    }

    override fun clearFailure() {
        _failed.value = false
    }

    private fun fail(file: File? = null) {
        if (file != null && file.exists()) file.delete()
        _progress.value = null
        _failed.value = true
    }
}
