package com.piggybank.app.update

/**
 * 应用内更新 · 版本模型与两个纯函数。
 *
 * 移植自《APP 更新说明方案》（fn-share-tv 已验证）：
 * 读 Gitee / GitHub 的公开 Release 列表 → 比较版本 → 弹窗 → 下载 APK → 系统安装器覆盖安装。
 * 这两个函数是全链路唯一的判据，必须和 app/build.gradle.kts 的算法逐字一致，
 * 否则「谁更新」会判反（永远弹 / 永远不弹）；对应单测见 UpdateRulesTest。
 */
data class UpdateInfo(
    /** "2.0.0"：tag 去掉前缀 v */
    val versionName: String,
    /** 与 build.gradle.kts 同算法：major*10000 + minor*100 + patch */
    val versionCode: Int,
    /** APK 直链（Release 附件的 browser_download_url） */
    val downloadUrl: String,
    /** "gitee" / "github"，仅用于日志与同版本优先级（Gitee 国内快，赢） */
    val source: String,
)

/**
 * tag → versionCode。
 * 容忍 v/V 前缀与 -beta、+build 后缀；多于三段、非数字、负数或 >9999 的段一律拒绝。
 * 公式：major*10000 + minor*100 + patch（与 build.gradle.kts 的 appVersionCode 一致）。
 */
fun parseVersionCode(raw: String): Int? {
    val trimmed = raw.trim().removePrefix("v").removePrefix("V")
    val core = trimmed.substringBefore('-').substringBefore('+')
    val parts = core.split('.')
    if (parts.isEmpty() || parts.size > 3) return null
    val nums = parts.map { it.toIntOrNull() ?: return null }
    if (nums.any { it < 0 || it > 9999 }) return null
    val major = nums[0]
    val minor = nums.getOrElse(1) { 0 }
    val patch = nums.getOrElse(2) { 0 }
    return major * 10000 + minor * 100 + patch
}

/**
 * 从两端候选里挑一个最新且高于当前版本的更新；没有则 null。
 * 同版本号时 Gitee 优先（国内可达、下载快）。
 */
fun pickLatestUpdate(candidates: List<UpdateInfo>, currentCode: Int): UpdateInfo? {
    val fresh = candidates.filter { it.versionCode > currentCode }
    if (fresh.isEmpty()) return null
    return fresh.maxWith(
        compareBy<UpdateInfo> { it.versionCode }
            .thenBy { it.source == "gitee" }
    )
}
