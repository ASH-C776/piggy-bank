package com.piggybank.app.update

import android.content.Context

/**
 * 应用内更新的节流记录（独立 prefs 文件，不混进业务配置）：
 * - lastCheckMs：上次检查时刻，0 = 从没查过（24 小时间隔用）
 * - dismissedCode：用户点「取消」时记住的版本号（同一版本不再反复弹）
 */
class UpdatePrefs(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("update_prefs", Context.MODE_PRIVATE)

    var lastCheckMs: Long
        get() = prefs.getLong("last_check_ms", 0L)
        set(value) {
            prefs.edit().putLong("last_check_ms", value).apply()
        }

    var dismissedCode: Int
        get() = prefs.getInt("dismissed_code", 0)
        set(value) {
            prefs.edit().putInt("dismissed_code", value).apply()
        }
}
