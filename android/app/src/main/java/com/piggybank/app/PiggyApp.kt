package com.piggybank.app

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.room.Room
import com.piggybank.app.data.local.MIGRATION_1_2
import com.piggybank.app.data.local.PiggyDatabase
import com.piggybank.app.data.remote.ApiClient
import com.piggybank.app.data.session.SessionStore
import com.piggybank.app.data.sync.BackgroundSync
import com.piggybank.app.data.sync.ConnectionMonitor
import com.piggybank.app.data.sync.OutboxQueue
import com.piggybank.app.data.sync.RealtimeClient
import com.piggybank.app.data.sync.SyncEngine
import com.piggybank.app.update.DefaultUpdateSource
import com.piggybank.app.update.UpdateManager
import com.piggybank.app.update.UpdatePrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first

class PiggyApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
    }
}

/** 极简手工 DI：不引 Hilt，少一层构建复杂度；对象都是无状态/线程安全的。 */
class AppGraph(app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val session = SessionStore(app)
    val api = ApiClient()
    val db: PiggyDatabase = Room.databaseBuilder(app, PiggyDatabase::class.java, "piggy.db")
        .addMigrations(MIGRATION_1_2)
        .build()

    /** 离线草稿队列（C4） */
    val outbox = OutboxQueue(db)

    /** 连接状态机（C0 探测 + 指数退避） */
    val monitor = ConnectionMonitor(api, appScope) { session.session.first().baseUrl }

    /** 同步编排（C1 续期 → C2 推送 → C3 拉取） */
    val sync = SyncEngine(appScope, db, api, session, monitor, app)

    /**
     * 实时推送（WebSocket）：仅在主界面处于前台且已登录时由 MainShell 启停；
     * 握手连不上时叫醒同步引擎（探测网络 / 续期 token），不在这里自行刷新 token。
     */
    val realtime = RealtimeClient(session, appScope) { sync.triggerSync() }

    /** 应用内更新：独立 OkHttpClient 读 Gitee/GitHub Release，24h 节流，下载后走系统安装器 */
    val updatePrefs = UpdatePrefs(app)
    val updateSource = DefaultUpdateSource()
    val update = UpdateManager(app, updateSource, updatePrefs, appScope)

    init {
        monitor.start()
        sync.start()
        // 后台定时同步（P1-3）：15 分钟周期 + 有网约束；已在排期则保持不变
        BackgroundSync.schedulePeriodic(app)
        // 「回家连上 WiFi」立即探测：系统网络恢复时叫醒状态机，不等退避闹钟
        runCatching {
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    monitor.wake()
                }
            })
        }
    }
}
