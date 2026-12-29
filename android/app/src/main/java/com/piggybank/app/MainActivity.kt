package com.piggybank.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.piggybank.app.ui.nav.AppNav
import com.piggybank.app.ui.theme.PiggyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 全面屏沉浸：窗口铺到状态栏/手势条下面，系统栏全透明；App 只有浅色主题，图标/手势条固定用深色
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        val graph = (application as PiggyApp).graph
        setContent {
            PiggyTheme {
                AppNav(graph)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val graph = (application as PiggyApp).graph
        // 回前台：立刻探测（打断退避等待）并触发一轮同步（若已在线且已登录）
        graph.monitor.wake()
        graph.sync.triggerSync()
    }
}
