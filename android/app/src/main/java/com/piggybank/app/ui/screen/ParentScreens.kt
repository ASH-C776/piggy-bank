package com.piggybank.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piggybank.app.AppGraph
import com.piggybank.app.data.local.GrowthRecordEntity
import com.piggybank.app.data.local.PointItemEntity
import com.piggybank.app.data.remote.ApiResult
import com.piggybank.app.data.remote.authedCall
import com.piggybank.app.data.session.Session
import com.piggybank.app.data.sync.ConnState
import com.piggybank.app.data.sync.LocalPreview
import com.piggybank.app.data.sync.Ops
import com.piggybank.app.ui.components.AvatarBubble
import com.piggybank.app.ui.components.BtnKind
import com.piggybank.app.ui.components.CardTier
import com.piggybank.app.ui.components.CategoryIcon
import com.piggybank.app.ui.components.CountBadge
import com.piggybank.app.ui.components.DeltaText
import com.piggybank.app.ui.components.EmptyState
import com.piggybank.app.ui.components.GlassCard
import com.piggybank.app.ui.components.GradientButton
import com.piggybank.app.ui.components.InfoRow
import com.piggybank.app.ui.components.PiggyDateField
import com.piggybank.app.ui.components.PiggyIcon
import com.piggybank.app.ui.components.PiggyIcons
import com.piggybank.app.ui.components.SectionTitle
import com.piggybank.app.ui.components.StatBlock
import com.piggybank.app.ui.components.StatusBadge
import com.piggybank.app.ui.growth.GrowthChartCard
import com.piggybank.app.ui.growth.GrowthPreview
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggyFonts
import com.piggybank.app.ui.theme.PiggyRadius
import com.piggybank.app.ui.theme.PiggySpace
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 家长总览：今日加分/扣分/笔数汇总 + 孩子卡片（头像/余额/今日得分）+ 待审核入口。
 * 数据全部来自本地镜像，离线照常展示；今日统计按 point_logs 的本地自然日口径现算。
 */
@Composable
fun ParentDashboardScreen(
    graph: AppGraph,
    onOpenReview: () -> Unit,
    onOpenBackup: () -> Unit = {},
    onOpenLogs: () -> Unit = {},
    onOpenAccount: () -> Unit = {},
    backupRefreshKey: Int = 0,
) {
    val children by graph.db.mirrorDao().observeChildren().collectAsState(initial = emptyList())
    val logs by graph.db.mirrorDao().observePointLogs().collectAsState(initial = emptyList())
    val pendingTasks by graph.db.mirrorDao().observePendingTaskCount().collectAsState(initial = 0)
    val pendingExchange by graph.db.mirrorDao().observePendingExchangeCount().collectAsState(initial = 0)

    // 备份超期提醒（对齐 Web 总览页）：超过 3 天没备份或从未备份时在顶部挂一条可关闭的提示
    val conn by graph.monitor.state.collectAsState()
    val session by graph.session.session.collectAsState(initial = Session())
    var lastBackupAt by remember { mutableStateOf<Long?>(null) }
    var backupStatusLoaded by remember { mutableStateOf(false) }
    var backupDismissed by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(conn is ConnState.Online, session.token, backupRefreshKey) {
        if (conn !is ConnState.Online || session.token.isNullOrEmpty()) return@LaunchedEffect
        when (val r = authedCall(graph.api, graph.session) { b, t -> graph.api.backupStatus(b, t) }) {
            is ApiResult.Ok -> {
                val st = r.data.optJSONObject("status")
                lastBackupAt = st?.let {
                    if (!it.has("lastBackupAt") || it.isNull("lastBackupAt")) null
                    else it.optLong("lastBackupAt").takeIf { v -> v > 0 }
                }
                backupStatusLoaded = true
            }
            else -> Unit
        }
    }
    val backupStale = backupStatusLoaded && !backupDismissed &&
        (lastBackupAt == null || (System.currentTimeMillis() - (lastBackupAt ?: 0L)) > 3L * 24 * 60 * 60 * 1000)

    val dayStart = remember { todayStartSec() }
    val todayLogs = remember(logs, dayStart) { logs.filter { it.createdAt >= dayStart && it.source != "exchange" } }
    val gain = todayLogs.filter { it.delta > 0 }.sumOf { it.delta }
    val loss = todayLogs.filter { it.delta < 0 }.sumOf { it.delta }
    val totalReview = pendingTasks + pendingExchange

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = PiggySpace.S20, vertical = PiggySpace.S20),
    ) {
        if (backupStale) {
            val staleText = lastBackupAt?.let { "已经 ${((System.currentTimeMillis() - it) / (24 * 60 * 60 * 1000)).coerceAtLeast(0)} 天没有备份数据了" }
                ?: "还没有创建过数据备份"
            BackupStaleBanner(
                text = staleText,
                onOpen = onOpenBackup,
                onDismiss = { backupDismissed = true },
            )
            Spacer(Modifier.height(PiggySpace.S12))
        }

        SectionTitle("今日概览", subtitle = SimpleDateFormat("M月d日 EEEE", Locale.getDefault()).format(Date()))

        Spacer(Modifier.height(PiggySpace.S12))
        GlassCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenLogs) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                StatBlock("+$gain", "今日加分", PiggyColors.textOnMint, Modifier.weight(1f))
                StatBlock("$loss", "今日扣分", PiggyColors.textOnRed, Modifier.weight(1f))
                StatBlock("${todayLogs.size}", "记录笔数", PiggyColors.textOnOrange, Modifier.weight(1f))
            }
        }

        Spacer(Modifier.height(PiggySpace.S20))
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            onClick = onOpenReview,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PiggyIcon(PiggyIcons.Notifications, size = 24.dp, tint = PiggyColors.textOnOrange)
                Spacer(Modifier.width(PiggySpace.S10))
                Column(modifier = Modifier.weight(1f)) {
                    Text("待审核", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.md, fontWeight = FontWeight.SemiBold)
                    Text("任务完成 $pendingTasks · 兑换申请 $pendingExchange", color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs)
                }
                CountBadge(totalReview)
                Spacer(Modifier.width(PiggySpace.S6))
                PiggyIcon(PiggyIcons.ChevronRight, size = 20.dp, tint = PiggyColors.textMuted)
            }
        }

        Spacer(Modifier.height(PiggySpace.S20))
        SectionTitle(
            "我的小朋友",
            subtitle = "余额为服务端结算的权威值",
            trailing = {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(PiggyRadius.xs))
                        .clickable(onClick = onOpenAccount)
                        .padding(horizontal = PiggySpace.S4, vertical = PiggySpace.S10), // ≥44dp 触控区
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("账号管理", color = PiggyColors.textOnOrange, fontSize = PiggyFontSize.sm, fontWeight = FontWeight.SemiBold)
                    PiggyIcon(PiggyIcons.ChevronRight, size = 18.dp, tint = PiggyColors.textOnOrange)
                }
            },
        )
        Spacer(Modifier.height(PiggySpace.S12))

        if (children.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                EmptyState(PiggyIcons.ChildCare, "还没有小朋友", "在家联网同步一次后会出现")
            }
        } else {
            children.forEach { child ->
                val todayPoints = remember(dayStart, logs, child.id) {
                    logs.filter { it.userId == child.id && it.createdAt >= dayStart && it.source != "exchange" }.sumOf { it.delta }
                }
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarBubble(child.avatar)
                        Spacer(Modifier.width(PiggySpace.S12))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(child.name, color = PiggyColors.textPrimary, fontSize = PiggyFontSize.lg, fontWeight = FontWeight.SemiBold)
                            Text("今日 ${if (todayPoints >= 0) "+" else ""}$todayPoints 分", color = PiggyColors.textSecondary, fontSize = PiggyFontSize.xs)
                        }
                        Text("${child.totalPoints}", color = PiggyColors.textOnOrange, fontSize = PiggyFontSize.xl, lineHeight = 36.sp, fontFamily = PiggyFonts.Display, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(PiggySpace.S2))
                        Text("分", color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs)
                    }
                }
                Spacer(Modifier.height(PiggySpace.S12))
            }
        }
        Spacer(Modifier.height(PiggySpace.S80))
    }
}

@Composable
private fun BackupStaleBanner(text: String, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val shape = RoundedCornerShape(PiggyRadius.md)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(PiggyColors.accentYellow.copy(alpha = 0.22f), shape)
            .border(1.dp, PiggyColors.accentYellow.copy(alpha = 0.65f), shape)
            .padding(horizontal = PiggySpace.S12, vertical = PiggySpace.S10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PiggyIcon(PiggyIcons.Backup, size = 20.dp, tint = PiggyColors.textOnYellow)
        Spacer(Modifier.width(PiggySpace.S8))
        Text(
            text,
            color = PiggyColors.textOnYellow,
            fontSize = PiggyFontSize.sm,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(PiggySpace.S8))
        Text(
            "去备份",
            color = PiggyColors.textOnOrange,
            fontSize = PiggyFontSize.sm,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(PiggyRadius.xs))
                .clickable(onClick = onOpen)
                .padding(horizontal = PiggySpace.S8, vertical = PiggySpace.S12), // ≥44dp 触控区
        )
        Spacer(Modifier.width(PiggySpace.S4))
        PiggyIcon(
            PiggyIcons.Close,
            contentDescription = "关闭提示",
            size = 20.dp,
            tint = PiggyColors.textMuted,
            modifier = Modifier
                .clip(RoundedCornerShape(PiggyRadius.xs))
                .clickable(onClick = onDismiss)
                .padding(horizontal = PiggySpace.S12, vertical = PiggySpace.S12), // ≥44dp 触控区
        )
    }
}

/**
 * 家长积分页：选孩子 → 一键加减分（日常积分项）/ 临时加减分 / 最近流水。
 * 所有操作入 outbox 草稿；本地余额显示"预计值"并与权威值分开标注。
 */
@Composable
fun ParentPointsScreen(graph: AppGraph, onOpenLogs: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val children by graph.db.mirrorDao().observeChildren().collectAsState(initial = emptyList())
    val items by graph.db.mirrorDao().observePointItems().collectAsState(initial = emptyList())
    val logs by graph.db.mirrorDao().observePointLogs().collectAsState(initial = emptyList())
    val outboxAll by graph.db.outboxDao().observeAll().collectAsState(initial = emptyList())

    var selectedChildId by rememberSaveable { mutableStateOf<Int?>(null) }
    androidx.compose.runtime.LaunchedEffect(children) {
        if (selectedChildId == null || children.none { it.id == selectedChildId }) {
            selectedChildId = children.firstOrNull()?.id
        }
    }
    val child = children.firstOrNull { it.id == selectedChildId }

    val itemsById = remember(items) { items.associateBy { it.id } }
    val deltas = remember(outboxAll, itemsById) { LocalPreview.pendingDeltas(outboxAll, itemsById) }
    val usableItems = remember(items, child) {
        items.filter { it.enabled == 1 && (it.ownerId == null || it.ownerId == child?.id) }
            .sortedWith(compareBy({ it.type }, { it.sortOrder }, { it.id }))
    }
    val childLogs = remember(logs, child) { logs.filter { it.userId == child?.id }.take(12) }

    fun submit(op: String, payload: org.json.JSONObject) {
        scope.launch {
            graph.outbox.enqueue(op, payload)
            graph.sync.triggerSync()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = PiggySpace.S20, vertical = PiggySpace.S20),
    ) {
        item {
            SectionTitle("记一笔", subtitle = "离线也能记，连上后自动结算")
            Spacer(Modifier.height(PiggySpace.S12))
        }

        if (children.isEmpty()) {
            item { GlassCard(modifier = Modifier.fillMaxWidth()) { EmptyState(PiggyIcons.ChildCare, "还没有小朋友", "先在家联网同步一次") } }
        } else {
            item {
                // 孩子选择
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                    children.forEach { c ->
                        val active = c.id == selectedChildId
                        val pill = RoundedCornerShape(percent = 50)
                        Box(
                            modifier = Modifier
                                .clip(pill)
                                .background(if (active) PiggyColors.white else PiggyColors.glassBg, pill)
                                .border(1.dp, if (active) PiggyColors.accentOrange else PiggyColors.glassBorder, pill)
                                .clickable { selectedChildId = c.id }
                                .padding(horizontal = PiggySpace.S16, vertical = PiggySpace.S8),
                        ) {
                            Text(c.name, color = if (active) PiggyColors.textOnOrange else PiggyColors.textSecondary, fontSize = PiggyFontSize.sm, fontWeight = if (active) FontWeight.Medium else FontWeight.Normal)
                        }
                    }
                }
            }

            child?.let { c ->
                val preview = deltas[c.id] ?: 0
                item {
                    Spacer(Modifier.height(PiggySpace.S12))
                    GlassCard(modifier = Modifier.fillMaxWidth(), tier = CardTier.Hero) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("${c.totalPoints}", color = PiggyColors.textOnOrange, fontSize = PiggyFontSize.hero, lineHeight = 64.sp, fontFamily = PiggyFonts.Display, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.width(PiggySpace.S6))
                            Text("权威余额", color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs, modifier = Modifier.padding(bottom = PiggySpace.S10))
                        }
                        if (preview != 0) {
                            Spacer(Modifier.height(PiggySpace.S4))
                            Text("预计 ${c.totalPoints + preview} 分（含 ${LocalPreview.signed(preview)} 待结算）", color = PiggyColors.textOnOrange, fontSize = PiggyFontSize.sm, lineHeight = 21.sp)
                        }
                    }

                    // 日常积分项
                    Spacer(Modifier.height(PiggySpace.S16))
                    SectionTitle("日常积分项", subtitle = "点一下即记一笔")
                    Spacer(Modifier.height(PiggySpace.S10))
                    if (usableItems.isEmpty()) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) { EmptyState(PiggyIcons.Assignment, "没有可用的积分项", "请让家长在 Web 端添加") }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                            usableItems.chunked(2).forEach { pair ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                                    pair.forEach { item ->
                                        PointItemChip(item, Modifier.weight(1f)) {
                                            submit(Ops.POINT_APPLY, Ops.pointApply(c.id, item.id))
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // 临时加减分
                    Spacer(Modifier.height(PiggySpace.S16))
                    AdjustCard(onAdjust = { delta, note -> submit(Ops.POINT_ADJUST, Ops.pointAdjust(c.id, delta, note)) })

                    // 最近流水标题（点「全部」进入独立流水页）
                    Spacer(Modifier.height(PiggySpace.S16))
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            SectionTitle("最近流水", subtitle = "该小朋友的点数变动记录")
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(PiggyRadius.xs))
                                .clickable(onClick = onOpenLogs)
                                .padding(horizontal = PiggySpace.S4, vertical = PiggySpace.S10),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("全部", color = PiggyColors.textOnOrange, fontSize = PiggyFontSize.sm, fontWeight = FontWeight.SemiBold)
                            PiggyIcon(PiggyIcons.ChevronRight, size = 18.dp, tint = PiggyColors.textOnOrange)
                        }
                    }
                    Spacer(Modifier.height(PiggySpace.S10))
                }

                if (childLogs.isEmpty()) {
                    item { GlassCard(modifier = Modifier.fillMaxWidth()) { EmptyState(PiggyIcons.Receipt, "还没有流水") } }
                } else {
                    items(childLogs, key = { it.id }) { log ->
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(log.note ?: sourceLabel(log.source), color = PiggyColors.textPrimary, fontSize = PiggyFontSize.sm, maxLines = 1)
                                    Text(dateShort(log.createdAt), color = PiggyColors.textMuted, fontSize = PiggyFontSize.micro)
                                }
                                DeltaText(log.delta)
                            }
                        }
                        Spacer(Modifier.height(PiggySpace.S8))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(PiggySpace.S80)) }
    }
}

@Composable
private fun PointItemChip(item: PointItemEntity, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PiggyRadius.sm)
    Row(
        modifier = modifier
            .clip(shape)
            .background(PiggyColors.glassBg, shape)
            .border(1.dp, PiggyColors.glassBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = PiggySpace.S12, vertical = PiggySpace.S10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(item.name, color = PiggyColors.textPrimary, fontSize = PiggyFontSize.sm, modifier = Modifier.weight(1f), maxLines = 1)
        Spacer(Modifier.width(PiggySpace.S6))
        DeltaText(item.points)
    }
}

@Composable
private fun AdjustCard(onAdjust: (Int, String?) -> Unit) {
    var deltaText by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text("临时加减分", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.lg, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(PiggySpace.S4))
        Text("无每日限额，负数扣分不会扣成负值。", color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs, lineHeight = 18.sp,)
        Spacer(Modifier.height(PiggySpace.S10))
        OutlinedTextField(
            value = deltaText,
            onValueChange = { deltaText = it.filter { ch -> ch.isDigit() || ch == '-' } },
            label = { Text("分值（如 5 或 -5）", fontSize = PiggyFontSize.sm) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(PiggyRadius.sm),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = PiggyFontSize.md, color = PiggyColors.textPrimary),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PiggyColors.accentOrange,
                unfocusedBorderColor = PiggyColors.glassBorder,
                cursorColor = PiggyColors.textOnOrange,
                focusedContainerColor = PiggyColors.glassBg,
                unfocusedContainerColor = PiggyColors.glassBg,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(PiggySpace.S8))
        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(100) },
            label = { Text("事由（选填）", fontSize = PiggyFontSize.sm) },
            singleLine = true,
            shape = RoundedCornerShape(PiggyRadius.sm),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = PiggyFontSize.md, color = PiggyColors.textPrimary),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PiggyColors.accentOrange,
                unfocusedBorderColor = PiggyColors.glassBorder,
                cursorColor = PiggyColors.textOnOrange,
                focusedContainerColor = PiggyColors.glassBg,
                unfocusedContainerColor = PiggyColors.glassBg,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(PiggySpace.S12))
        val delta = deltaText.toIntOrNull()
        GradientButton(
            text = "记一笔",
            enabled = delta != null && delta != 0,
            onClick = { delta?.let { onAdjust(it, note.ifBlank { null }) }; deltaText = ""; note = "" },
            kind = BtnKind.Success,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun sourceLabel(source: String): String = when (source) {
    "daily" -> "日常积分"; "adhoc" -> "任务奖励"; "exchange" -> "兑换消耗"
    "adjust" -> "手动调整"; else -> source
}

/**
 * 家长审核页：任务完成申请 + 兑换申请，通过/驳回走 outbox（离线只排队不生效）。
 * 结算权在服务端——UI 上明确提示"通过/驳回将在联网后由服务端生效"。
 */
/** 待驳回的目标：kind=task/exchange，id 为对应申请主键。 */
private data class RejectTarget(val kind: String, val id: Int)

@Composable
fun ParentReviewScreen(graph: AppGraph) {
    val scope = rememberCoroutineScope()
    val session by graph.session.session.collectAsState(initial = com.piggybank.app.data.session.Session())
    var tab by rememberSaveable { mutableStateOf(0) } // 0=任务完成 1=兑换申请
    var rejectTarget by remember { mutableStateOf<RejectTarget?>(null) }

    // 驳回统一走这里：理由由弹窗输入，入 outbox 等联网生效；通过仍走各 tab 的 review
    fun submitReject(target: RejectTarget, reason: String) {
        scope.launch {
            val payload = if (target.kind == "task")
                Ops.taskReject(target.id, session.userId ?: 0, reason)
            else
                Ops.exchangeReject(target.id, session.userId ?: 0, reason)
            graph.outbox.enqueue(
                if (target.kind == "task") Ops.TASK_REJECT else Ops.EXCHANGE_REJECT,
                payload,
            )
            graph.sync.triggerSync()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = PiggySpace.S20, vertical = PiggySpace.S20),
    ) {
        SectionTitle("待审核", subtitle = "通过/驳回在联网后由服务端生效")
        Spacer(Modifier.height(PiggySpace.S12))
        com.piggybank.app.ui.components.TabRow(listOf("任务完成", "兑换申请"), tab, { tab = it })
        Spacer(Modifier.height(PiggySpace.S16))

        Box(modifier = Modifier.weight(1f)) {
            if (tab == 0) TaskReviewTab(graph, scope, onReject = { rejectTarget = RejectTarget("task", it) })
            else ExchangeReviewTab(graph, scope, onReject = { rejectTarget = RejectTarget("exchange", it) })
        }
    }

    rejectTarget?.let { target ->
        RejectReasonDialog(
            onDismiss = { rejectTarget = null },
            onConfirm = { reason ->
                submitReject(target, reason)
                rejectTarget = null
            },
        )
    }
}

/** 驳回理由输入：孩子端可见，留空回退"未达标"，最长 100 字（与服务端 z.string().max(100) 对齐）。 */
@Composable
private fun RejectReasonDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("驳回申请", color = PiggyColors.textPrimary, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                Text("请填写驳回理由，孩子端可见", color = PiggyColors.textSecondary, fontSize = PiggyFontSize.sm)
                Spacer(Modifier.height(PiggySpace.S10))
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(100) },
                    label = { Text("驳回理由（选填）", fontSize = PiggyFontSize.sm) },
                    maxLines = 3,
                    shape = RoundedCornerShape(PiggyRadius.sm),
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = PiggyFontSize.md, color = PiggyColors.textPrimary),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PiggyColors.accentOrange,
                        unfocusedBorderColor = PiggyColors.glassBorder,
                        cursorColor = PiggyColors.textOnOrange,
                        focusedContainerColor = PiggyColors.glassBg,
                        unfocusedContainerColor = PiggyColors.glassBg,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(reason.ifBlank { "未达标" }) }) {
                Text("确认驳回", color = PiggyColors.accentOrange, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = PiggyColors.textSecondary) }
        },
        containerColor = PiggyColors.white,
    )
}

@Composable
private fun TaskReviewTab(graph: AppGraph, scope: kotlinx.coroutines.CoroutineScope, onReject: (Int) -> Unit) {
    val comps by graph.db.mirrorDao().observeTaskCompletions().collectAsState(initial = emptyList())
    val tasks by graph.db.mirrorDao().observeAdhocTasks().collectAsState(initial = emptyList())
    val children by graph.db.mirrorDao().observeChildren().collectAsState(initial = emptyList())
    val session by graph.session.session.collectAsState(initial = com.piggybank.app.data.session.Session())

    val tasksById = remember(tasks) { tasks.associateBy { it.id } }
    val names = remember(children) { children.associate { it.id to it.name } }
    val pending = remember(comps) { comps.filter { it.status == "pending" } }

    fun approve(completionId: Int) {
        scope.launch {
            graph.outbox.enqueue(Ops.TASK_APPROVE, Ops.taskApprove(completionId, session.userId ?: 0))
            graph.sync.triggerSync()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(PiggySpace.S12),
    ) {
        if (pending.isEmpty()) {
            item { GlassCard(modifier = Modifier.fillMaxWidth()) { EmptyState(PiggyIcons.CheckCircle, "没有待审核的任务", "孩子提交完成申请后会出现在这里") } }
        } else {
            item {
                Text("待处理（${pending.size}）", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.md, fontWeight = FontWeight.SemiBold)
            }
            items(pending, key = { it.id }) { c ->
                val task = tasksById[c.taskId]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(PiggyRadius.sm))
                        .background(PiggyColors.glassBg, RoundedCornerShape(PiggyRadius.sm))
                        .border(1.dp, PiggyColors.glassBorder, RoundedCornerShape(PiggyRadius.sm))
                        .padding(PiggySpace.S12),
                ) {
                    Text(task?.name ?: "任务 #${c.taskId}", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.md, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(PiggySpace.S4))
                    InfoRow("小朋友", names[c.userId] ?: "#${c.userId}")
                    task?.let { InfoRow("奖励", "+${it.points} 分") }
                    InfoRow("提交于", dateShort(c.createdAt))
                    Spacer(Modifier.height(PiggySpace.S10))
                    Row(horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                        GradientButton("通过", { approve(c.id) }, kind = BtnKind.Success, modifier = Modifier.weight(1f))
                        GradientButton("驳回", { onReject(c.id) }, kind = BtnKind.Ghost, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ExchangeReviewTab(graph: AppGraph, scope: kotlinx.coroutines.CoroutineScope, onReject: (Int) -> Unit) {
    val reqs by graph.db.mirrorDao().observeExchangeRequests().collectAsState(initial = emptyList())
    val products by graph.db.mirrorDao().observeProducts().collectAsState(initial = emptyList())
    val children by graph.db.mirrorDao().observeChildren().collectAsState(initial = emptyList())
    val session by graph.session.session.collectAsState(initial = com.piggybank.app.data.session.Session())

    val productsById = remember(products) { products.associateBy { it.id } }
    val names = remember(children) { children.associate { it.id to it.name } }
    val pending = remember(reqs) { reqs.filter { it.status == "pending" } }

    fun approve(requestId: Int) {
        scope.launch {
            graph.outbox.enqueue(Ops.EXCHANGE_APPROVE, Ops.exchangeApprove(requestId, session.userId ?: 0))
            graph.sync.triggerSync()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(PiggySpace.S12),
    ) {
        if (pending.isEmpty()) {
            item { GlassCard(modifier = Modifier.fillMaxWidth()) { EmptyState(PiggyIcons.Giftcard, "没有待审核的兑换", "孩子提交兑换申请后会出现在这里") } }
        } else {
            item {
                Text("待处理（${pending.size}）", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.md, fontWeight = FontWeight.SemiBold)
            }
            items(pending, key = { it.id }) { r ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(PiggyRadius.sm))
                        .background(PiggyColors.glassBg, RoundedCornerShape(PiggyRadius.sm))
                        .border(1.dp, PiggyColors.glassBorder, RoundedCornerShape(PiggyRadius.sm))
                        .padding(PiggySpace.S12),
                ) {
                    val title = if (r.type == "product") productsById[r.productId]?.name ?: "商品 #${r.productId}" else "现金兑换 ¥${String.format(Locale.US, "%.1f", r.amount)}"
                    Text(title, color = PiggyColors.textPrimary, fontSize = PiggyFontSize.md, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(PiggySpace.S4))
                    InfoRow("小朋友", names[r.userId] ?: "#${r.userId}")
                    InfoRow("消耗积分", "${r.points} 分")
                    InfoRow("申请于", dateShort(r.createdAt))
                    Spacer(Modifier.height(PiggySpace.S10))
                    Row(horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                        GradientButton("通过", { approve(r.id) }, kind = BtnKind.Success, modifier = Modifier.weight(1f))
                        GradientButton("驳回", { onReject(r.id) }, kind = BtnKind.Ghost, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/**
 * 家长成长页：选孩子 → 看身高/体重记录 → 新增记录（走 outbox）。
 * 奖励在服务端结算（同日覆盖差额 + 整段重算），本地不预览分值，标"以联网结算为准"。
 */
@Composable
fun ParentGrowthScreen(graph: AppGraph) {
    val scope = rememberCoroutineScope()
    val children by graph.db.mirrorDao().observeChildren().collectAsState(initial = emptyList())
    val records by graph.db.mirrorDao().observeGrowthRecords().collectAsState(initial = emptyList())
    val conn by graph.monitor.state.collectAsState()
    val online = conn is ConnState.Online

    var selectedChildId by rememberSaveable { mutableStateOf<Int?>(null) }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<GrowthRecordEntity?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf(false) }
    // 系统返回键先收起「记一次成长」录入表单，而不是退出应用
    androidx.activity.compose.BackHandler(enabled = showAdd) { showAdd = false }
    androidx.compose.runtime.LaunchedEffect(children) {
        if (selectedChildId == null || children.none { it.id == selectedChildId }) {
            selectedChildId = children.firstOrNull()?.id
        }
    }
    val child = children.firstOrNull { it.id == selectedChildId }
    val childRecords = remember(records, child) { records.filter { it.userId == child?.id } }
    // 成长奖励规则来自本地镜像 settings（服务端 PUT /growth/settings 下发）；未同步到时用服务端默认值
    val recordRewardSetting by graph.db.mirrorDao().observeSetting("growth_record_reward").collectAsState(initial = null)
    val perCmSetting by graph.db.mirrorDao().observeSetting("growth_reward_per_cm").collectAsState(initial = null)
    val recordReward = recordRewardSetting?.toIntOrNull() ?: 2
    val perCm = perCmSetting?.toIntOrNull() ?: 10

    fun submit(date: String, height: Double?, weight: Double?, note: String?) {
        scope.launch {
            graph.outbox.enqueue(Ops.GROWTH_RECORD, Ops.growthRecord(child!!.id, date, height, weight, note))
            graph.sync.triggerSync()
        }
        showAdd = false
    }

    // 删除成长记录不走 outbox：服务端要在同一个事务里收回已发积分、删流水、重刷长高量。
    fun deleteRecord(record: GrowthRecordEntity) {
        deleteTarget = null
        if (!online || deleting) return
        deleting = true
        actionError = null
        scope.launch {
            val r = authedCall(graph.api, graph.session) { b, t -> graph.api.deleteGrowthRecord(b, t, record.id) }
            when (r) {
                is ApiResult.Ok -> graph.sync.syncNow()
                is ApiResult.HttpError -> actionError = when (r.error) {
                    "not_found" -> "记录不存在，可能已被删除"
                    else -> r.message ?: "删除失败（${r.status}）"
                }
                is ApiResult.NetError -> actionError = "连不上服务器，删除未执行"
            }
            deleting = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = PiggySpace.S20, vertical = PiggySpace.S20),
    ) {
        SectionTitle("成长记录", subtitle = "身高体重由服务端结算奖励")
        actionError?.let {
            Spacer(Modifier.height(PiggySpace.S8))
            Text(it, color = PiggyColors.textOnRed, fontSize = PiggyFontSize.sm, lineHeight = 21.sp,)
        }
        Spacer(Modifier.height(PiggySpace.S12))

        if (children.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) { EmptyState(PiggyIcons.ChildCare, "还没有小朋友") }
            return@Column
        }

        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
            children.forEach { c ->
                val active = c.id == selectedChildId
                val pill = RoundedCornerShape(percent = 50)
                Box(
                    modifier = Modifier.clip(pill)
                        .background(if (active) PiggyColors.white else PiggyColors.glassBg, pill)
                        .border(1.dp, if (active) PiggyColors.accentOrange else PiggyColors.glassBorder, pill)
                        .clickable { selectedChildId = c.id }
                        .padding(horizontal = PiggySpace.S16, vertical = PiggySpace.S8),
                ) {
                    Text(c.name, color = if (active) PiggyColors.textOnOrange else PiggyColors.textSecondary, fontSize = PiggyFontSize.sm)
                }
            }
        }

        child?.let { c ->
            Spacer(Modifier.height(PiggySpace.S12))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                GradientButton("+ 记一次成长", { showAdd = !showAdd }, kind = BtnKind.Primary, modifier = Modifier.weight(1f))
            }

            if (showAdd) {
                Spacer(Modifier.height(PiggySpace.S12))
                GrowthForm(
                    records = childRecords,
                    recordReward = recordReward,
                    perCm = perCm,
                    onSubmit = { d, h, w, n -> submit(d, h, w, n) },
                )
            }

            if (childRecords.isNotEmpty()) {
                Spacer(Modifier.height(PiggySpace.S16))
                GrowthChartCard(childRecords, c.birthday, c.sex)
            }

            Spacer(Modifier.height(PiggySpace.S16))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                if (childRecords.isEmpty()) {
                    EmptyState(PiggyIcons.Straighten, "还没有成长记录", "点上方按钮记一次身高体重")
                } else {
                    Text("${c.name} 的记录（${childRecords.size}）", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.md, fontWeight = FontWeight.SemiBold)
                    childRecords.forEach { r ->
                        Spacer(Modifier.height(PiggySpace.S12))
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dateOf(r.recordDate), color = PiggyColors.textPrimary, fontSize = PiggyFontSize.sm, fontWeight = FontWeight.SemiBold)
                                Text(
                                    buildString {
                                        r.heightCm?.let { append("${String.format(Locale.US, "%.1f", it)}cm") }
                                        if (r.heightCm != null && r.weightKg != null) append(" · ")
                                        r.weightKg?.let { append("${String.format(Locale.US, "%.1f", it)}kg") }
                                        if (isEmpty()) append("未填数据")
                                    },
                                    color = PiggyColors.textSecondary,
                                    fontSize = PiggyFontSize.xs, lineHeight = 18.sp,
                                )
                            }
                                r.growCm?.let { g ->
                                    if (g != 0.0) DeltaText((g * 10).toInt() / 10)
                                }
                                Spacer(Modifier.width(PiggySpace.S8))
                                Text(
                                    if (deleting) "删除中" else "删除",
                                    color = PiggyColors.textOnRed,
                                    fontSize = PiggyFontSize.xs,
                                    modifier = Modifier
                                        .alpha(if (online && !deleting) 1f else 0.45f)
                                        .clickable(enabled = online && !deleting) { deleteTarget = r },
                                )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(PiggySpace.S80))
    }

    deleteTarget?.let { record ->
        PiggyDialog(title = "删除成长记录", onDismiss = { deleteTarget = null }) {
            Text(
                "确定删除 ${dateOf(record.recordDate)} 的身高体重记录吗？删除后不可恢复。",
                color = PiggyColors.textSecondary,
                fontSize = PiggyFontSize.sm, lineHeight = 21.sp,
            )
            val refund = record.awarded ?: 0
            if (refund != 0) {
                Spacer(Modifier.height(PiggySpace.S8))
                Text(
                    "服务端会同步收回这条记录已发放的 ${if (refund > 0) "+" else ""}$refund 分。",
                    color = PiggyColors.textOnOrange,
                    fontSize = PiggyFontSize.xs, lineHeight = 18.sp,
                )
            }
            Spacer(Modifier.height(PiggySpace.S16))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                GradientButton("取消", { deleteTarget = null }, Modifier.weight(1f), kind = BtnKind.Ghost)
                GradientButton(
                    if (deleting) "删除中…" else "确认删除",
                    { deleteRecord(record) },
                    Modifier.weight(1f),
                    enabled = !deleting,
                    kind = BtnKind.Danger,
                )
            }
        }
    }
}

@Composable
private fun GrowthForm(
    records: List<GrowthRecordEntity>,
    recordReward: Int,
    perCm: Int,
    onSubmit: (String, Double?, Double?, String?) -> Unit,
) {
    var date by rememberSaveable { mutableStateOf(todayStr()) }
    var height by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text("记录身高体重（至少填一项）", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.md, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(PiggySpace.S10))
        PiggyDateField(
            label = "记录日期",
            value = date,
            onValueChange = { date = it },
        )
        Spacer(Modifier.height(PiggySpace.S8))
        listOf(
            Pair("身高 cm（选填）", height) to { s: String -> height = s },
            Pair("体重 kg（选填）", weight) to { s: String -> weight = s },
            Pair("备注（选填）", note) to { s: String -> note = s },
        ).forEach { (field, setter) ->
            OutlinedTextField(
                value = field.second,
                onValueChange = setter,
                label = { Text(field.first, fontSize = PiggyFontSize.sm) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = if (field.first.contains("cm") || field.first.contains("kg")) KeyboardType.Decimal else KeyboardType.Text),
                shape = RoundedCornerShape(PiggyRadius.sm),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = PiggyFontSize.md, color = PiggyColors.textPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PiggyColors.accentOrange,
                    unfocusedBorderColor = PiggyColors.glassBorder,
                    cursorColor = PiggyColors.textOnOrange,
                    focusedContainerColor = PiggyColors.glassBg,
                    unfocusedContainerColor = PiggyColors.glassBg,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(PiggySpace.S8))
        }

        val h = height.toDoubleOrNull()
        val w = weight.toDoubleOrNull()
        val validDate = GrowthPreview.validDate(date)
        val heightBad = h != null && !GrowthPreview.validHeight(h)
        val weightBad = w != null && !GrowthPreview.validWeight(w)
        val canSubmit = validDate && !heightBad && !weightBad && (h != null || w != null)

        // 本地预告：与服务端 POST /growth/records 同口径（含同日覆盖差额）
        val preview = if (canSubmit) GrowthPreview.preview(date, h, records, recordReward, perCm) else null
        if (heightBad || weightBad) {
            Text(
                if (heightBad) "身高需在 30~250 cm 之间" else "体重需在 2~200 kg 之间",
                color = PiggyColors.textOnRed,
                fontSize = PiggyFontSize.xs, lineHeight = 18.sp,
            )
            Spacer(Modifier.height(PiggySpace.S8))
        }
        preview?.let { p ->
            val signed: (Int) -> String = { v -> if (v > 0) "+$v" else "$v" }
            val main = buildString {
                if (p.sameDay) {
                    append("同日覆盖：本次核算 ${p.newAward} 分，原记录已发 ${p.existingAwarded} 分，")
                    append("预计实际到账 ${signed(p.deltaAward)} 分")
                } else if (p.growCm != null) {
                    val g = p.growCm
                    if (g > 0) append("比上次（${p.baselineDate}）长高 ${String.format(Locale.US, "%.1f", g)}cm，")
                    else if (g < 0) append("比上次（${p.baselineDate}）回落 ${String.format(Locale.US, "%.1f", kotlin.math.abs(g))}cm，")
                    else append("与上次（${p.baselineDate}）身高相同，")
                    append("预计 ${signed(p.newAward)} 分")
                    if (p.newAward != recordReward) {
                        val growPart = p.newAward - recordReward
                        if (growPart >= 0) append("（记录奖励 $recordReward + 长高 +$growPart）")
                        else append("（记录奖励 $recordReward − 回落 ${-growPart}）")
                    }
                } else if (h != null) {
                    append("首次记录身高，预计 ${signed(p.newAward)} 分")
                } else {
                    append("本次只记体重，预计 ${signed(p.newAward)} 分")
                }
            }
            GlassCard(tier = CardTier.Nested, modifier = Modifier.fillMaxWidth()) {
                Text(main, color = PiggyColors.textOnOrange, fontSize = PiggyFontSize.xs, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(PiggySpace.S2))
                Text("预计值，以联网后服务端结算为准", color = PiggyColors.textMuted, fontSize = PiggyFontSize.micro, lineHeight = 15.sp)
            }
            Spacer(Modifier.height(PiggySpace.S10))
        }

        GradientButton(
            "保存记录",
            { onSubmit(date, h, w, note.ifBlank { null }) },
            enabled = canSubmit,
            kind = BtnKind.Success,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
