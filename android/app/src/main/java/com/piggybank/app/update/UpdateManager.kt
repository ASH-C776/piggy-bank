package com.piggybank.app.update

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * 应用内更新调度器（对应方案 §4.6 检测时机 + §4.7 弹窗三态）：
 * - 进主界面后延迟 5 秒避开启动高峰，再请求两端 Release；
 * - 24 小时最多查一次；失败全静默，绝不影响正常功能；
 * - 记住用户点过「取消」的版本，同一版本不再打扰。
 * 状态用 StateFlow 暴露，MainShell 直接 collectAsState（本项目是单 Activity + Compose 手写 DI，无 ViewModel）。
 */
class UpdateManager(
    private val app: Application,
    private val source: UpdateSource,
    private val prefs: UpdatePrefs,
    private val scope: CoroutineScope,
) {
    companion object {
        private const val CHECK_DELAY_MS = 5_000L
        private const val CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L
    }

    val available: StateFlow<UpdateInfo?> = source.available
    val progress: StateFlow<Int?> = source.progress
    val failed: StateFlow<Boolean> = source.failed

    private val _dialogVisible = MutableStateFlow(false)
    val dialogVisible: StateFlow<Boolean> = _dialogVisible

    /** 下载完成、待拉起系统安装器的 APK 路径（一次性事件；消费后置空） */
    private val _installRequest = MutableStateFlow<String?>(null)
    val installRequest: StateFlow<String?> = _installRequest

    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    /** 进主界面后调用：延迟 5 秒 → 24 小时节流 → 检测 → 有新版且未被取消过才弹窗 */
    fun startCheckOnLaunch(currentCode: Int) {
        if (checkJob?.isActive == true) return
        checkJob = scope.launch {
            delay(CHECK_DELAY_MS)
            val now = System.currentTimeMillis()
            val last = prefs.lastCheckMs
            if (last > 0 && now - last < CHECK_INTERVAL_MS) return@launch

            source.check(currentCode)
            prefs.lastCheckMs = now

            val found = source.available.value ?: return@launch
            if (found.versionCode == prefs.dismissedCode) return@launch
            _dialogVisible.value = true
        }
    }

    /** 点「取消」/返回：记住该版本不再弹，清掉失败态 */
    fun dismiss() {
        if (source.progress.value != null) return // 下载中不响应误触
        source.available.value?.let { prefs.dismissedCode = it.versionCode }
        source.clearFailure()
        _dialogVisible.value = false
    }

    /** 点「更新」：下载到 filesDir/update/，成功后关闭弹窗并发出安装请求 */
    fun download() {
        if (downloadJob?.isActive == true) return
        if (source.progress.value != null) return
        val info = source.available.value ?: return
        downloadJob = scope.launch {
            val path = source.download(info, File(app.filesDir, "update"))
            if (path != null) {
                _dialogVisible.value = false
                _installRequest.value = path
            }
        }
    }

    /** 失败态点「重试」：清失败标记再下 */
    fun retry() {
        source.clearFailure()
        download()
    }

    /** 拉起安装器后清空一次性事件，避免重组时重复拉起 */
    fun consumeInstallRequest() {
        _installRequest.value = null
    }
}
