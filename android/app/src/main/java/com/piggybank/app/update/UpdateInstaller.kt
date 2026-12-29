package com.piggybank.app.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/**
 * 拉起系统安装器（方案 §4.8）：targetSdk 30+ 必须走 FileProvider 的 content:// URI，
 * 传 file:// 会被 FileUriExposedException 拦下（用户看到「解析包错误」）。
 */
fun installApk(context: Context, path: String): Boolean {
    val file = File(path)
    if (!file.exists()) return false
    return runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.isSuccess
}
