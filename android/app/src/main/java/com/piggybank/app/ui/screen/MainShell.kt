package com.piggybank.app.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.piggybank.app.AppGraph
import com.piggybank.app.BuildConfig
import com.piggybank.app.data.local.OutboxEntity
import com.piggybank.app.data.local.PointItemEntity
import com.piggybank.app.data.local.UserEntity
import com.piggybank.app.data.session.Session
import com.piggybank.app.data.sync.ConnState
import com.piggybank.app.data.sync.LocalPreview
import com.piggybank.app.data.sync.RealtimeEvent
import com.piggybank.app.data.sync.RealtimeTone
import com.piggybank.app.data.sync.SyncReport
import com.piggybank.app.ui.components.BtnKind
import com.piggybank.app.ui.components.CountBadge
import com.piggybank.app.ui.components.EmptyState
import com.piggybank.app.ui.components.GlassCard
import com.piggybank.app.ui.components.GradientButton
import com.piggybank.app.ui.components.NavIcon
import com.piggybank.app.ui.components.NavIconName
import com.piggybank.app.ui.components.PiggyBackground
import com.piggybank.app.ui.components.PiggyIcon
import com.piggybank.app.ui.components.PiggyIcons
import com.piggybank.app.ui.components.ZodiacAvatar
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggyMotion
import com.piggybank.app.ui.theme.PiggyRadius
import com.piggybank.app.ui.theme.PiggySpace
import com.piggybank.app.ui.theme.rememberReduceMotion
import com.piggybank.app.update.installApk
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 主壳页签：图标用与 Web 端 NavIcon 同一套线性 SVG（不再用 emoji，选中态颜色才能生效） */
enum class ShellTab(val label: String, val icon: NavIconName) {
    HOME("主页", NavIconName.HOME),
    DASHBOARD("总览", NavIconName.HOME),
    POINTS("积分", NavIconName.POINTS),
    GROWTH("成长", NavIconName.GROWTH),
    TASKS("任务", NavIconName.TASKS),
    SHOP("商城", NavIconName.SHOP),
}

// 家长端排布对齐 Web：审核不是页签（入口在总览页），底部放总览/任务/积分/成长/商城
private val PARENT_TABS = listOf(ShellTab.DASHBOARD, ShellTab.TASKS, ShellTab.POINTS, ShellTab.GROWTH, ShellTab.SHOP)
// 孩子端对齐 Web 孩子端 Layout：主页 → 任务 → 成长 → 商城（首屏「主页」= 积分概览）
private val CHILD_TABS = listOf(ShellTab.HOME, ShellTab.TASKS, ShellTab.GROWTH, ShellTab.SHOP)

/** 顶栏头像菜单打开的二层弹窗 */
private enum class ShellOverlay { NONE, SETTINGS, ACCOUNT, BACKUP, ABOUT }

/** 各页面统一读取会话（单一来源，避免多页面各读各的） */
@Composable
fun rememberEffectiveSession(graph: AppGraph): Session {
    val raw by graph.session.session.collectAsState(initial = Session())
    return raw
}

/**
 * 登录后主界面：按角色分流的底部导航 + 只读镜像页面。
 * 所有写操作仍走 outbox.enqueue + sync.triggerSync（M3 引擎），本壳只负责组装与导航。
 */
@Composable
fun MainShell(graph: AppGraph, onLogout: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val session = rememberEffectiveSession(graph)
    val conn by graph.monitor.state.collectAsState()
    val report by graph.sync.report.collectAsState()

    // 应用内更新：进主界面 5 秒后检测（24h 节流）；下载完成 → 拉起系统安装器
    val updateInfo by graph.update.available.collectAsState()
    val updateProgress by graph.update.progress.collectAsState()
    val updateFailed by graph.update.failed.collectAsState()
    val updateDialog by graph.update.dialogVisible.collectAsState()
    val installRequest by graph.update.installRequest.collectAsState()
    LaunchedEffect(Unit) { graph.update.startCheckOnLaunch(BuildConfig.VERSION_CODE) }
    LaunchedEffect(installRequest) {
        installRequest?.let { path ->
            installApk(context, path)
            graph.update.consumeInstallRequest()
        }
    }

    val pendingReviewTasks by graph.db.mirrorDao().observePendingTaskCount().collectAsState(initial = 0)
    val pendingReviewExchanges by graph.db.mirrorDao().observePendingExchangeCount().collectAsState(initial = 0)
    val pendingDrafts by graph.db.outboxDao().observePendingCount().collectAsState(initial = 0)

    // 登录态失效（refresh 过期/被吊销 / 用户退出）→ 回登录页；草稿保留在 outbox，一条不丢
    LaunchedEffect(session.loaded, session.loggedIn) {
        if (session.loaded && !session.loggedIn) onLogout()
    }

    val tabs = if (session.isParent) PARENT_TABS else CHILD_TABS
    var selected by remember { mutableStateOf(tabs.first()) }
    // 二级页（都不占底部页签）：审核中心从总览进入；流水页从总览/积分页进入；「我的」从头像菜单进入。返回即关闭
    var reviewOpen by remember { mutableStateOf(false) }
    var logsOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    // 头像菜单打开的弹窗（我的 / 设置 / 备份与恢复 / 关于）
    var overlay by remember { mutableStateOf(ShellOverlay.NONE) }
    // 备份弹窗关闭后让总览页重新拉一次备份状态（新建备份后提醒条应立即消失）
    var backupRefresh by remember { mutableStateOf(0) }
    // 当前登录用户：优先取本地镜像 users 表（pull 后刷新，Web 端改头像/改名也会同步过来），会话字段兜底
    val me by graph.db.mirrorDao().observeUser(session.userId ?: 0).collectAsState(initial = null)
    LaunchedEffect(session.isParent) {
        selected = if (session.isParent) ShellTab.DASHBOARD else ShellTab.HOME
        reviewOpen = false
        logsOpen = false
        moreOpen = false
    }
    // 退出登录：清凭据但保留 baseUrl 与草稿（与「我的」页退出按钮同一条路径）
    val logout: () -> Unit = {
        scope.launch {
            graph.session.clearAuth()
            onLogout()
        }
    }

    // ── 系统返回键（手机返回 / 手势返回）──────────────────────────
    // 主壳内的二级页是 Compose 状态而非 NavHost 路由，不加拦截的话按返回会直接把 HOME 出栈、退出 APP。
    // 1) 二级页打开 → 先关二级页回到原页签；
    // 2) 否则若不在首屏页签（家长=总览，孩子=主页）→ 先回首屏页签；
    // 3) 已在首屏页签 → 不拦截，正常退出应用（符合安卓惯例）。
    // 说明：设置/账号管理/备份/关于/更新等弹窗都是 Dialog，自带返回键关闭，不会走到这里。
    BackHandler(enabled = reviewOpen || logsOpen || moreOpen) {
        when {
            reviewOpen -> reviewOpen = false
            logsOpen -> logsOpen = false
            moreOpen -> moreOpen = false
        }
    }
    BackHandler(enabled = !reviewOpen && !logsOpen && !moreOpen && selected != tabs.first()) {
        selected = tabs.first()
    }

    // ── 实时推送（WebSocket）：前台且已登录时保持连接，退后台断开省电 ──────
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, session.loggedIn) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (session.loggedIn) graph.realtime.start()
                Lifecycle.Event.ON_STOP -> graph.realtime.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (session.loggedIn && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            graph.realtime.start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            graph.realtime.stop()
        }
    }
    // 收到推送：顶部横幅提醒 + 立刻拉一轮镜像，让列表/角标/余额即时刷新（不等 15 分钟轮询）
    var notice by remember { mutableStateOf<RealtimeEvent?>(null) }
    var noticeSeq by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        graph.realtime.events.collect { ev ->
            notice = ev
            noticeSeq++
            graph.sync.triggerSync()
        }
    }
    LaunchedEffect(noticeSeq) {
        if (notice != null) {
            val seq = noticeSeq
            delay(4500)
            if (noticeSeq == seq) notice = null
        }
    }

    // 家长主界面用 Web parent/Layout.vue 的米橘渐变，孩子端保持全局粉色（对齐 Web 两端）
    PiggyBackground(warm = session.isParent) {
      Box(modifier = Modifier.fillMaxSize()) {
        // 顶栏避开状态栏；底部手势条区域交给 BottomNav 自己延伸背景（见 BottomNav）
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            // ── 顶栏：生肖头像（可点开账号菜单）+ 问候 + 连接状态 ──────
            TopBar(
                session = session,
                me = me,
                conn = conn,
                pendingDrafts = pendingDrafts,
                onOpenMore = { moreOpen = true },
                onOpenSettings = { overlay = ShellOverlay.SETTINGS },
                onOpenBackup = { overlay = ShellOverlay.BACKUP },
                onOpenAbout = { overlay = ShellOverlay.ABOUT },
                onLogout = logout,
            )

            // ── 内容区（可滚动）──────────────────────────────────────
            Box(modifier = Modifier.weight(1f)) {
                if (reviewOpen) {
                    SubPage(modifier = Modifier.fillMaxSize(), onBack = { reviewOpen = false }) {
                        ParentReviewScreen(graph)
                    }
                } else if (logsOpen) {
                    SubPage(modifier = Modifier.fillMaxSize(), onBack = { logsOpen = false }) {
                        ParentPointLogsScreen(graph)
                    }
                } else if (moreOpen) {
                    SubPage(modifier = Modifier.fillMaxSize(), onBack = { moreOpen = false }) {
                        MoreScreen(graph, report, onLogout, onSync = { scope.launch { graph.sync.syncNow() } })
                    }
                } else when (selected) {
                    ShellTab.HOME -> KidHomeScreen(graph)
                    ShellTab.DASHBOARD -> ParentDashboardScreen(
                        graph,
                        onOpenReview = { reviewOpen = true },
                        onOpenBackup = { overlay = ShellOverlay.BACKUP },
                        onOpenLogs = { logsOpen = true },
                        onOpenAccount = { overlay = ShellOverlay.ACCOUNT },
                        backupRefreshKey = backupRefresh,
                    )
                    ShellTab.POINTS -> ParentPointsScreen(graph, onOpenLogs = { logsOpen = true })
                    ShellTab.GROWTH -> if (session.isParent) ParentGrowthScreen(graph) else KidGrowthScreen(graph)
                    ShellTab.TASKS -> if (session.isParent) ParentTasksScreen(graph) else KidTasksScreen(graph)
                    ShellTab.SHOP -> if (session.isParent) ParentShopScreen(graph) else KidShopScreen(graph)
                }
            }

            // ── 底部导航（二级页隐藏，避免拥挤 / 误触）────────────────
            if (!reviewOpen && !logsOpen && !moreOpen) {
                BottomNav(tabs, selected, pendingReviewTasks + pendingReviewExchanges, session.isParent) { selected = it }
            }
        }
        // 实时提醒横幅：浮在顶栏上方，4.5s 自动消失，点一下也可关闭
        RealtimeBanner(
            event = notice,
            onDismiss = { notice = null },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = PiggySpace.S16, vertical = PiggySpace.S8),
        )
      }
    }

    when (overlay) {
        ShellOverlay.SETTINGS -> SettingsDialog(
            graph = graph,
            session = session,
            me = me,
            onDismiss = { overlay = ShellOverlay.NONE },
            onSaved = { overlay = ShellOverlay.NONE },
        )
        ShellOverlay.ACCOUNT -> AccountManagerDialog(
            graph = graph,
            session = session,
            connState = conn,
            onDismiss = { overlay = ShellOverlay.NONE },
            onChanged = { scope.launch { graph.sync.syncNow() } },
        )
        ShellOverlay.BACKUP -> BackupDialog(
            graph = graph,
            session = session,
            conn = conn,
            onDismiss = {
                overlay = ShellOverlay.NONE
                backupRefresh++
            },
            onWake = { graph.monitor.wake() },
            onRestored = {
                // 换库后服务端数据整体变了：关闭弹窗并立刻重拉镜像；若令牌随备份失效会被引导重新登录
                overlay = ShellOverlay.NONE
                backupRefresh++
                scope.launch { graph.sync.syncNow() }
            },
        )
        ShellOverlay.ABOUT -> AboutDialog(
            graph = graph,
            session = session,
            serverVersionHint = (conn as? ConnState.Online)?.version,
            onDismiss = { overlay = ShellOverlay.NONE },
        )
        ShellOverlay.NONE -> Unit
    }

    // 应用内更新弹窗：只在主页面（不在二级页 / 设置弹窗上）时出现，避免打断操作。
    // 检测完成时如果用户在看二级页，弹窗会等回到主页面再显示。
    val pendingUpdate = updateInfo
    if (updateDialog && pendingUpdate != null && !reviewOpen && !logsOpen && !moreOpen && overlay == ShellOverlay.NONE) {
        UpdateDialog(
            info = pendingUpdate,
            progress = updateProgress,
            failed = updateFailed,
            onDismiss = { graph.update.dismiss() },
            onDownload = { graph.update.download() },
            onRetry = { graph.update.retry() },
        )
    }
}

/**
 * 实时提醒横幅（对齐 Web toast 的即时提醒，改成顶部浮层不挡操作）：
 * 图标按事件类型区分、强调色按语气（成功绿 / 提醒橙 / 警示红），点一下立即关闭，4.5s 自动消失。
 */
@Composable
private fun RealtimeBanner(event: RealtimeEvent?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val reduceMotion = rememberReduceMotion()
    // 淡出期间 event 已置空，缓存最后一条内容避免横幅先变空白再消失
    var last by remember { mutableStateOf<RealtimeEvent?>(event) }
    if (event != null) last = event
    AnimatedVisibility(
        visible = event != null,
        enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(PiggyMotion.BASE)) + slideInVertically(tween(PiggyMotion.BASE)) { -it / 2 },
        exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(PiggyMotion.BASE)) + slideOutVertically(tween(PiggyMotion.BASE)) { -it / 2 },
        modifier = modifier,
    ) {
        val ev = last ?: return@AnimatedVisibility
        val shape = RoundedCornerShape(PiggyRadius.lg)
        val icon = when (ev.type) {
            "new_exchange_request" -> PiggyIcons.Giftcard
            "task_completion_submitted" -> PiggyIcons.Assignment
            "growth_recorded" -> PiggyIcons.Straighten
            "data_restored" -> PiggyIcons.Backup
            "exchange_reviewed", "task_review" -> if (ev.tone == RealtimeTone.SUCCESS) PiggyIcons.CheckCircle else PiggyIcons.Close
            else -> PiggyIcons.Notifications
        }
        val tint = when (ev.tone) {
            RealtimeTone.SUCCESS -> PiggyColors.textOnMint
            RealtimeTone.WARN -> PiggyColors.textOnRed
            RealtimeTone.INFO -> PiggyColors.textOnOrange
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(12.dp, shape, ambientColor = PiggyColors.shadowPop, spotColor = PiggyColors.shadowPop)
                .clip(shape)
                .background(Color(0xF7FFFFFF), shape)
                .border(1.dp, PiggyColors.glassBorder, shape)
                .clickable(onClick = onDismiss)
                .padding(horizontal = PiggySpace.S14, vertical = PiggySpace.S12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PiggyIcon(icon, contentDescription = null, size = 22.dp, tint = tint)
            Spacer(Modifier.width(PiggySpace.S10))
            Text(
                ev.text,
                color = PiggyColors.textPrimary,
                fontSize = PiggyFontSize.sm,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 二级页通用壳：返回栏 + 内容区（审核中心 /「我的」共用），隐藏底栏时给内容补上手势条避让 */
@Composable
private fun SubPage(modifier: Modifier = Modifier, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = modifier.navigationBarsPadding()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onBack)
                .padding(horizontal = PiggySpace.S12, vertical = PiggySpace.S12), // ≥44dp 触控区
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PiggyIcon(PiggyIcons.ArrowBack, size = 22.dp, tint = PiggyColors.textOnOrange)
            Spacer(Modifier.width(PiggySpace.S4))
            Text("返回", color = PiggyColors.textSecondary, fontSize = PiggyFontSize.sm)
        }
        Column(modifier = Modifier.weight(1f), content = content)
    }
}

@Composable
private fun TopBar(
    session: Session,
    me: UserEntity?,
    conn: ConnState,
    pendingDrafts: Int,
    onOpenMore: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenAbout: () -> Unit,
    onLogout: () -> Unit,
) {
    val avatar = me?.avatar ?: session.avatar
    val displayName = me?.name ?: session.userName ?: "家人"
    var menuOpen by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth().padding(start = PiggySpace.S20, end = PiggySpace.S20, top = PiggySpace.S24)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // ── 生肖头像：点开账号菜单（对齐 Web 顶栏头像下拉）──────────
            Box {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .border(
                            width = if (menuOpen) 2.dp else 1.dp,
                            color = if (menuOpen) PiggyColors.accentYellow else PiggyColors.glassBorder,
                            shape = CircleShape,
                        )
                        .clickable { menuOpen = !menuOpen }
                        .padding(3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ZodiacAvatar(avatar, size = 38.dp)
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    modifier = Modifier.width(236.dp),
                    shape = RoundedCornerShape(PiggyRadius.lg),
                    containerColor = Color(0xF2FFFFFF),
                    shadowElevation = 14.dp,
                ) {
                    Column(modifier = Modifier.padding(horizontal = PiggySpace.S4)) {
                        // 菜单头：大头像（带光圈）+ 名字 + 角色/积分（家长显示「家长账号」，孩子显示分数）
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = PiggySpace.S6, vertical = PiggySpace.S10),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ZodiacAvatar(avatar, size = 48.dp, showRing = true)
                            Spacer(Modifier.width(PiggySpace.S14))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    displayName,
                                    color = PiggyColors.textPrimary,
                                    fontSize = PiggyFontSize.md,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(PiggySpace.S2))
                                Text(
                                    if (session.isParent) "家长账号" else "${me?.totalPoints ?: 0} 分",
                                    color = PiggyColors.textMuted,
                                    fontSize = PiggyFontSize.xs,
                                )
                            }
                        }
                        Box(Modifier.fillMaxWidth().padding(horizontal = PiggySpace.S6).height(1.dp).background(PiggyColors.glassBorder))
                        Spacer(Modifier.height(PiggySpace.S4))
                        AvatarMenuItem(NavIconName.USER, "我的") { menuOpen = false; onOpenMore() }
                        AvatarMenuItem(NavIconName.SETTINGS, "设置") { menuOpen = false; onOpenSettings() }
                        if (session.isParent) {
                            AvatarMenuItem(NavIconName.BACKUP, "备份与恢复") { menuOpen = false; onOpenBackup() }
                        }
                        AvatarMenuItem(NavIconName.ABOUT, "关于与检查更新") { menuOpen = false; onOpenAbout() }
                        Spacer(Modifier.height(PiggySpace.S4))
                        Box(Modifier.fillMaxWidth().padding(horizontal = PiggySpace.S6).height(1.dp).background(PiggyColors.glassBorder))
                        Spacer(Modifier.height(PiggySpace.S4))
                        AvatarMenuItem(NavIconName.LOGOUT, "退出登录", danger = true) { menuOpen = false; onLogout() }
                        Spacer(Modifier.height(PiggySpace.S4))
                    }
                }
            }
            Spacer(Modifier.width(PiggySpace.S10))
            Column(modifier = Modifier.weight(1f)) {
                Text("你好，$displayName", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.lg, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (session.isParent) "家长端" else "孩子端", color = PiggyColors.textSecondary, fontSize = PiggyFontSize.xs)
            }
            SyncDot(conn, pendingDrafts)
        }
    }
}

/** 头像菜单行：18dp 线性图标 + 14sp 文字；危险项（退出登录）红色 */
@Composable
private fun AvatarMenuItem(icon: NavIconName, label: String, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PiggyRadius.sm))
            .clickable(onClick = onClick)
            .padding(horizontal = PiggySpace.S10, vertical = PiggySpace.S10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavIcon(icon, size = 18.dp, color = if (danger) PiggyColors.textOnRed else PiggyColors.textSecondary)
        Spacer(Modifier.width(PiggySpace.S10))
        Text(label, color = if (danger) PiggyColors.textOnRed else PiggyColors.textPrimary, fontSize = PiggyFontSize.sm)
    }
}

@Composable
private fun SyncDot(conn: ConnState, pendingDrafts: Int) {
    val (color, text) = when (conn) {
        is ConnState.Online -> PiggyColors.success to (if (pendingDrafts > 0) "待同步 $pendingDrafts" else "已连接")
        is ConnState.Offline -> PiggyColors.dangerStrong to "离线"
        ConnState.Checking, ConnState.Idle -> PiggyColors.accentYellow to "检测中"
    }
    // 在线状态点呼吸；系统关闭动画时保持常亮
    val reduceMotion = rememberReduceMotion()
    val pulseAlpha by rememberInfiniteTransition(label = "syncPulse").animateFloat(
        initialValue = 1f,
        targetValue = if (reduceMotion) 1f else 0.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(PiggyMotion.PULSE, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "syncPulseAlpha",
    )
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(PiggyColors.glassBg)
            .border(1.dp, PiggyColors.glassBorder, RoundedCornerShape(percent = 50))
            .padding(horizontal = PiggySpace.S10, vertical = PiggySpace.S6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color).alpha(pulseAlpha))
        Spacer(Modifier.width(PiggySpace.S6))
        Text(text, color = PiggyColors.textSecondary, fontSize = PiggyFontSize.xs)
    }
}

@Composable
private fun BottomNav(
    tabs: List<ShellTab>,
    selected: ShellTab,
    reviewBadge: Int,
    isParent: Boolean,
    onSelect: (ShellTab) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 背景铺到手势条下面（全面屏沉浸），图标/文字用 navigationBarsPadding 抬到手势条之上
            .background(PiggyColors.glassBgStrong)
            .border(1.dp, PiggyColors.glassBorder, RoundedCornerShape(topStart = PiggyRadius.md, topEnd = PiggyRadius.md))
            .navigationBarsPadding()
            .padding(horizontal = PiggySpace.S8, vertical = PiggySpace.S8),
        horizontalArrangement = Arrangement.spacedBy(PiggySpace.S4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            val active = tab == selected
            // 待审核数量角标挂在「总览」页签上：审核入口在总览页，其他页面也能一眼看到待办
            val badge = if (isParent && tab == ShellTab.DASHBOARD) reviewBadge else 0
            // 选中态对齐 Web：浅黄底 + 图标转深橙 + 文字加粗深色 + 底部 18×3 黄色指示条
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(PiggyRadius.sm))
                    .background(if (active) PiggyColors.accentYellow.copy(alpha = 0.14f) else Color.Transparent)
                    .clickable { onSelect(tab) }
                    .padding(horizontal = PiggySpace.S4, vertical = PiggySpace.S10),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    NavIcon(
                        name = tab.icon,
                        size = 24.dp, // 图标规范：手机功能入口/列表 24dp
                        color = if (active) PiggyColors.textOnOrange else PiggyColors.textSecondary,
                    )
                    if (badge > 0) {
                        CountBadge(
                            badge,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 12.dp, y = (-8).dp),
                        )
                    }
                }
                Spacer(Modifier.height(PiggySpace.S2))
                Text(
                    tab.label,
                    color = if (active) PiggyColors.textPrimary else PiggyColors.textSecondary,
                    fontSize = PiggyFontSize.xs,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                )
                Spacer(Modifier.height(PiggySpace.S2))
                Box(
                    Modifier
                        .width(18.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(if (active) PiggyColors.accentYellow else Color.Transparent),
                )
            }
        }
    }
}

/** 孩子端的"成长"页只读，入口在 GROWTH tab；家长的成长页可录入。 */

// ── 共享：我的 / 同步页 ──────────────────────────────────────────

@Composable
fun MoreScreen(graph: AppGraph, report: SyncReport, onLogout: () -> Unit, onSync: () -> Unit) {
    val scope = rememberCoroutineScope()
    val session by graph.session.session.collectAsState(initial = Session())
    val conn by graph.monitor.state.collectAsState()
    val pendingCount by graph.db.outboxDao().observePendingCount().collectAsState(initial = 0)
    val outboxAll by graph.db.outboxDao().observeAll().collectAsState(initial = emptyList())
    val problems by graph.db.outboxDao().observeProblems().collectAsState(initial = emptyList())
    val items by graph.db.mirrorDao().observePointItems().collectAsState(initial = emptyList())
    val children by graph.db.mirrorDao().observeChildren().collectAsState(initial = emptyList())

    val itemsById = remember(items) { items.associateBy { it.id } }
    val names = remember(children) { children.associate { it.id to it.name } }
    val pendingRows = remember(outboxAll) {
        outboxAll.filter { it.status == OutboxEntity.STATUS_PENDING || it.status == OutboxEntity.STATUS_SYNCING }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = PiggySpace.S20, vertical = PiggySpace.S20),
    ) {
        GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
            ConnDetail(conn)
            Spacer(Modifier.height(PiggySpace.S8))
            Text(
                text = buildString {
                    append("待同步草稿 $pendingCount 条")
                    append(" · ")
                    append(if (report.lastSyncAt > 0) "上次同步 ${hhmm(report.lastSyncAt)}" else "尚未同步")
                },
                color = PiggyColors.textPrimary,
                fontSize = PiggyFontSize.sm, lineHeight = 21.sp,
            )
            report.message?.let {
                Spacer(Modifier.height(PiggySpace.S6))
                Text(it, color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs, lineHeight = 18.sp)
            }
            Spacer(Modifier.height(PiggySpace.S16))
            Row(horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8), modifier = Modifier.fillMaxWidth()) {
                GradientButton(
                    text = if (report.phase == SyncReport.Phase.SYNCING) "同步中…" else "立即同步",
                    enabled = report.phase != SyncReport.Phase.SYNCING,
                    onClick = onSync,
                    kind = BtnKind.Primary,
                    modifier = Modifier.weight(1f),
                )
                GradientButton(
                    text = "退出登录",
                    onClick = {
                        scope.launch {
                            graph.session.clearAuth()
                            onLogout()
                        }
                    },
                    kind = BtnKind.Ghost,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (problems.isNotEmpty()) {
            Spacer(Modifier.height(PiggySpace.S16))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("需要处理（${problems.size} 条）", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.lg, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(PiggySpace.S4))
                Text("这些草稿服务端没有结算，不会自动重试；可重试或丢弃。", color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs, lineHeight = 18.sp,)
                problems.forEach { row ->
                    Spacer(Modifier.height(PiggySpace.S12))
                    ProblemRow(
                        row = row,
                        title = LocalPreview.describe(row, itemsById, names),
                        onRetry = { graph.sync.retry(row.clientOpId) },
                        onDiscard = { graph.sync.discard(row.clientOpId) },
                    )
                }
            }
        }

        if (pendingRows.isNotEmpty()) {
            Spacer(Modifier.height(PiggySpace.S16))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("待同步（${pendingRows.size} 条）", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.lg, fontWeight = FontWeight.SemiBold)
                pendingRows.take(10).forEach { row ->
                    Spacer(Modifier.height(PiggySpace.S8))
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(LocalPreview.describe(row, itemsById, names), color = PiggyColors.textPrimary, fontSize = PiggyFontSize.sm, modifier = Modifier.weight(1f))
                        Text(if (row.status == OutboxEntity.STATUS_SYNCING) "同步中…" else "待同步", color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs)
                    }
                }
            }
        }

        Spacer(Modifier.height(PiggySpace.S16))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("服务器地址", color = PiggyColors.textSecondary, fontSize = PiggyFontSize.sm)
            Text(session.baseUrl, color = PiggyColors.textPrimary, fontSize = PiggyFontSize.md)
            Spacer(Modifier.height(PiggySpace.S8))
            Text("离线时录入的操作会先存草稿，连上家里 NAS 后自动结算。", color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs, lineHeight = 18.sp,)
        }

        Spacer(Modifier.height(PiggySpace.S80))
    }
}

@Composable
private fun ConnDetail(conn: ConnState) {
    val dot: Color
    val label: String
    val sub: String?
    when (conn) {
        is ConnState.Online -> {
            dot = PiggyColors.success
            label = "已连接 · 服务端 v${conn.version}"
            sub = "延迟 ${conn.latencyMs}ms"
        }
        is ConnState.Offline -> {
            dot = PiggyColors.dangerStrong
            label = "离线 · 连不上服务器"
            sub = "已重试 ${conn.attempt} 次，将自动重连（${conn.reason}）"
        }
        ConnState.Checking -> { dot = PiggyColors.accentYellow; label = "正在检测服务器…"; sub = null }
        ConnState.Idle -> { dot = PiggyColors.accentYellow; label = "准备中…"; sub = null }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(PiggySpace.S8))
        Column {
            Text(label, color = PiggyColors.textPrimary, fontSize = PiggyFontSize.md)
            sub?.let {
                Spacer(Modifier.height(PiggySpace.S2))
                Text(it, color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun ProblemRow(row: OutboxEntity, title: String, onRetry: () -> Unit, onDiscard: () -> Unit) {
    val isConflict = row.status == OutboxEntity.STATUS_CONFLICT
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PiggyRadius.sm))
            .background(PiggyColors.glassBg, RoundedCornerShape(PiggyRadius.sm))
            .border(1.dp, PiggyColors.glassBorder, RoundedCornerShape(PiggyRadius.sm))
            .padding(PiggySpace.S12),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (isConflict) "冲突" else "失败", color = if (isConflict) PiggyColors.textOnYellow else PiggyColors.textOnRed, fontSize = PiggyFontSize.xs, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(PiggySpace.S8))
            Text(title, color = PiggyColors.textPrimary, fontSize = PiggyFontSize.sm)
        }
        row.errorMessage?.let { Spacer(Modifier.height(PiggySpace.S4)); Text(it, color = PiggyColors.textSecondary, fontSize = PiggyFontSize.sm, lineHeight = 21.sp) }
        row.errorSuggestion?.let { Spacer(Modifier.height(PiggySpace.S2)); Text(it, color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs, lineHeight = 18.sp) }
        Spacer(Modifier.height(PiggySpace.S8))
        Row(horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
            GradientButton(text = "重试", onClick = onRetry, kind = BtnKind.Ghost)
            GradientButton(text = "丢弃", onClick = onDiscard, kind = BtnKind.Ghost)
        }
    }
}

// ── 日期工具 ────────────────────────────────────────────────────

fun todayStartSec(): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis / 1000
}

fun todayStr(): String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

fun hhmm(unixSec: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(unixSec * 1000))

fun dateShort(unixSec: Long): String = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(unixSec * 1000))

fun dateOf(recordDate: String): String = runCatching {
    recordDate.split("-").let { if (it.size == 3) "${it[1]}-${it[2]}" else recordDate }
}.getOrDefault(recordDate)
