package com.piggybank.app.ui.screen

import androidx.compose.foundation.background
import java.util.Locale
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piggybank.app.AppGraph
import com.piggybank.app.data.sync.Ops
import com.piggybank.app.ui.components.BtnKind
import com.piggybank.app.ui.components.CardTier
import com.piggybank.app.ui.components.DeltaText
import com.piggybank.app.ui.components.EmptyState
import com.piggybank.app.ui.components.GlassCard
import com.piggybank.app.ui.components.GradientButton
import com.piggybank.app.ui.components.CategoryIcon
import com.piggybank.app.ui.growth.GrowthChartCard
import com.piggybank.app.ui.components.SectionTitle
import com.piggybank.app.ui.components.PiggyIcons
import com.piggybank.app.ui.components.PiggyPageHeader
import com.piggybank.app.ui.components.StatBlock
import com.piggybank.app.ui.components.StatusBadge
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggyFonts
import com.piggybank.app.ui.theme.PiggyRadius
import com.piggybank.app.ui.theme.PiggySpace
import kotlinx.coroutines.launch

/**
 * 孩子端任务页：我的任务 + 提交完成申请（走 outbox）。
 * 权限红线：孩子没有直接加分/审核入口，只有 task_submit。
 */
@Composable
fun KidTasksScreen(graph: AppGraph) {
    val scope = rememberCoroutineScope()
    val session = rememberEffectiveSession(graph)
    val tasks by graph.db.mirrorDao().observeAdhocTasksByUser(session.userId ?: -1).collectAsState(initial = emptyList())
    val comps by graph.db.mirrorDao().observeTaskCompletionsByUser(session.userId ?: -1).collectAsState(initial = emptyList())

    val tasksById = remember(tasks) { tasks.associateBy { it.id } }
    // 每个任务的最新完成状态
    val latestByTask = remember(comps) {
        comps.groupBy { it.taskId }.mapValues { entry -> entry.value.maxByOrNull { it.createdAt } }
    }

    fun submit(taskId: Int) {
        scope.launch {
            graph.outbox.enqueue(Ops.TASK_SUBMIT, Ops.taskSubmit(taskId, session.userId ?: 0))
            graph.sync.triggerSync()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = PiggySpace.S20, vertical = PiggySpace.S20),
    ) {
        // 积分概览已独立为「主页」页签（对齐 Web：主页 / 任务 / 成长 / 商城），这里只留任务列表
        PiggyPageHeader(title = "我的任务", subtitle = "完成任务可以赚积分哦~")
        Spacer(Modifier.height(PiggySpace.S16))

        val activeTasks = tasks.filter { it.status == "active" }
        if (activeTasks.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) { EmptyState(PiggyIcons.Assignment, "暂时没有任务", "让家长给你布置任务吧") }
        } else {
            activeTasks.forEach { task ->
                val latest = latestByTask[task.id]
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(task.name, color = PiggyColors.textPrimary, fontSize = PiggyFontSize.md, fontWeight = FontWeight.SemiBold)
                            task.description?.let {
                                Spacer(Modifier.height(PiggySpace.S2))
                                Text(it, color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs, lineHeight = 18.sp,)
                            }
                        }
                        Text("+${task.points} 分", color = PiggyColors.textOnMint, fontSize = PiggyFontSize.md, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(PiggySpace.S10))
                    val canSubmit = latest == null || latest.status == "rejected"
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (latest?.status) {
                            "pending" -> StatusBadge("pending", "待家长审核")
                            "approved" -> StatusBadge("approved", "已完成")
                            "rejected" -> StatusBadge("rejected", "需重新提交")
                            else -> Text("未提交", color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs)
                        }
                        Spacer(Modifier.weight(1f))
                        if (canSubmit) {
                            GradientButton("提交完成", { submit(task.id) }, kind = BtnKind.Success)
                        }
                    }
                }
                Spacer(Modifier.height(PiggySpace.S10))
            }
        }
        Spacer(Modifier.height(PiggySpace.S80))
    }
}

/**
 * 孩子端商城：商品列表 + 兑换申请（走 outbox）+ 现金兑换 + 我的兑换记录。
 * 扣分/减库存由服务端审核时结算，本地只提交申请。
 */
@Composable
fun KidShopScreen(graph: AppGraph) {
    val scope = rememberCoroutineScope()
    val session = rememberEffectiveSession(graph)
    val products by graph.db.mirrorDao().observeProducts().collectAsState(initial = emptyList())
    val reqs by graph.db.mirrorDao().observeExchangeRequestsByUser(session.userId ?: -1).collectAsState(initial = emptyList())
    val me by graph.db.mirrorDao().observeUser(session.userId ?: -1).collectAsState(initial = null)
    // 汇率来自本地镜像 settings 表（C3 同步下发），改汇率后自动刷新；未同步到时回退 10
    val cashRateSetting by graph.db.mirrorDao().observeSetting("cash_rate").collectAsState(initial = null)
    val cashRate = cashRateSetting?.toIntOrNull()?.let { if (it > 0) it else null } ?: 10

    var showCash by rememberSaveable { mutableStateOf(false) }
    // 系统返回键先收起「换现金」表单，而不是退出应用
    androidx.activity.compose.BackHandler(enabled = showCash) { showCash = false }

    fun submitProduct(productId: Int, points: Int) {
        scope.launch {
            graph.outbox.enqueue(Ops.EXCHANGE_SUBMIT, Ops.exchangeSubmit(session.userId ?: 0, productId, points))
            graph.sync.triggerSync()
        }
    }
    fun submitCash(points: Int) {
        scope.launch {
            graph.outbox.enqueue(Ops.EXCHANGE_SUBMIT, Ops.exchangeSubmitCash(session.userId ?: 0, points, points.toDouble() / cashRate))
            graph.sync.triggerSync()
        }
        showCash = false
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = PiggySpace.S20, vertical = PiggySpace.S20),
    ) {
        item {
            me?.let {
                GlassCard(strong = true, tier = CardTier.Hero, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("可用积分", color = PiggyColors.textSecondary, fontSize = PiggyFontSize.sm)
                            Text("${it.totalPoints}", color = PiggyColors.textOnOrange, fontSize = PiggyFontSize.xl, lineHeight = 36.sp, fontFamily = PiggyFonts.Display, fontWeight = FontWeight.SemiBold)
                        }
                        GradientButton("换现金", { showCash = !showCash }, kind = BtnKind.Success)
                    }
                }
                Spacer(Modifier.height(PiggySpace.S16))
            }

            if (showCash) {
                CashExchangeCard(rate = cashRate, onSubmit = { submitCash(it) })
                Spacer(Modifier.height(PiggySpace.S16))
            }

            SectionTitle("积分商城", subtitle = "兑换申请需家长审核通过后扣分")
            Spacer(Modifier.height(PiggySpace.S12))
        }

        val activeProducts = products.filter { it.status == "active" }
        if (activeProducts.isEmpty()) {
            item { GlassCard(modifier = Modifier.fillMaxWidth()) { EmptyState(PiggyIcons.Giftcard, "商城暂时空空的", "等家长上架新商品再来看看吧") } }
        } else {
            items(activeProducts, key = { it.id }) { p ->
                val enough = (me?.totalPoints ?: 0) >= p.cost
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryIcon(p.icon, size = 40.dp)
                        Spacer(Modifier.width(PiggySpace.S12))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(p.name, color = PiggyColors.textPrimary, fontSize = PiggyFontSize.md, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (p.stock < 0) "${p.cost} 分 · 库存充足" else "${p.cost} 分 · 剩 ${p.stock} 件",
                                color = PiggyColors.textMuted,
                                fontSize = PiggyFontSize.xs,
                            )
                        }
                        GradientButton(
                            "兑换",
                            { submitProduct(p.id, p.cost) },
                            enabled = enough && p.stock != 0,
                            kind = BtnKind.Primary,
                        )
                    }
                    if (!enough) {
                        Spacer(Modifier.height(PiggySpace.S6))
                        Text("积分还不够，再攒攒～", color = PiggyColors.textOnRed, fontSize = PiggyFontSize.xs)
                    }
                }
                Spacer(Modifier.height(PiggySpace.S10))
            }
        }

        item {
            Spacer(Modifier.height(PiggySpace.S16))
            SectionTitle("我的兑换", subtitle = "申请状态")
            Spacer(Modifier.height(PiggySpace.S12))
        }

        if (reqs.isEmpty()) {
            item { GlassCard(modifier = Modifier.fillMaxWidth()) { EmptyState(PiggyIcons.Receipt, "还没有兑换记录") } }
        } else {
            items(reqs.take(12), key = { it.id }) { r ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (r.type == "cash") "现金 ¥${String.format(Locale.US, "%.1f", r.amount)}" else "商品兑换", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.sm)
                            Text("${r.points} 分 · ${dateShort(r.createdAt)}", color = PiggyColors.textMuted, fontSize = PiggyFontSize.micro)
                        }
                        StatusBadge(r.status, badgeLabel(r.status))
                    }
                }
                Spacer(Modifier.height(PiggySpace.S8))
            }
        }
        item { Spacer(Modifier.height(PiggySpace.S80)) }
    }
}

@Composable
private fun CashExchangeCard(rate: Int, onSubmit: (Int) -> Unit) {
    var points by rememberSaveable { mutableStateOf("") }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text("现金兑换", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.md, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(PiggySpace.S4))
        Text("$rate 分 = ¥1，请输入 $rate 的倍数", color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs, lineHeight = 18.sp,)
        Spacer(Modifier.height(PiggySpace.S10))
        OutlinedTextField(
            value = points,
            onValueChange = { points = it.filter { ch -> ch.isDigit() } },
            label = { Text("积分", fontSize = PiggyFontSize.sm) },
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
        Spacer(Modifier.height(PiggySpace.S10))
        val p = points.toIntOrNull()
        val valid = p != null && p > 0 && p % rate == 0
        if (p != null && p > 0) {
            if (valid) {
                Text(
                    "预计到账 ¥${String.format(Locale.US, "%.1f", p.toDouble() / rate)}（以家长审核通过为准）",
                    color = PiggyColors.textOnOrange,
                    fontSize = PiggyFontSize.xs, lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            } else {
                Text("需为 $rate 的倍数（$rate 分 = ¥1）", color = PiggyColors.textOnRed, fontSize = PiggyFontSize.xs, lineHeight = 18.sp,)
            }
            Spacer(Modifier.height(PiggySpace.S8))
        }
        Spacer(Modifier.height(PiggySpace.S8))
        GradientButton("申请兑换 ¥${if (valid) String.format(Locale.US, "%.1f", p.toDouble() / rate) else "0.0"}", { p?.let(onSubmit) }, enabled = valid, kind = BtnKind.Success, modifier = Modifier.fillMaxWidth())
    }
}

/**
 * 孩子端成长页：只读查看自己的身高/体重记录（成长录入是家长权限）。
 */
@Composable
fun KidGrowthScreen(graph: AppGraph) {
    val session = rememberEffectiveSession(graph)
    val records by graph.db.mirrorDao().observeGrowthRecordsByUser(session.userId ?: -1).collectAsState(initial = emptyList())
    val me by graph.db.mirrorDao().observeUser(session.userId ?: -1).collectAsState(initial = null)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = PiggySpace.S20, vertical = PiggySpace.S20),
    ) {
        me?.let {
            GlassCard(strong = true, tier = CardTier.Hero, modifier = Modifier.fillMaxWidth()) {
                Text("${it.name} 的成长", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.lg, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(PiggySpace.S12))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    val latest = records.lastOrNull()
                    StatBlock(if (latest?.heightCm != null) String.format(Locale.US, "%.1f", latest.heightCm) else "—", "最新身高 cm", PiggyColors.textOnSky, Modifier.weight(1f))
                    StatBlock(if (latest?.weightKg != null) String.format(Locale.US, "%.1f", latest.weightKg) else "—", "最新体重 kg", PiggyColors.textOnMint, Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(PiggySpace.S16))
        }

        if (records.any { it.heightCm != null || it.weightKg != null }) {
            GrowthChartCard(records, me?.birthday, me?.sex)
            Spacer(Modifier.height(PiggySpace.S16))
        }

        SectionTitle("成长记录", subtitle = "由家长记录，联网后同步")
        Spacer(Modifier.height(PiggySpace.S12))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            if (records.isEmpty()) {
                EmptyState(PiggyIcons.Straighten, "还没有成长记录", "让家长帮你记一次身高体重")
            } else {
                records.reversed().forEachIndexed { idx, r ->
                    if (idx > 0) Spacer(Modifier.height(PiggySpace.S12))
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dateOf(r.recordDate), color = PiggyColors.textPrimary, fontSize = PiggyFontSize.sm, fontWeight = FontWeight.SemiBold)
                            Text(
                                buildString {
                                    r.heightCm?.let { append("${String.format(Locale.US, "%.1f", it)}cm") }
                                    if (r.heightCm != null && r.weightKg != null) append(" · ")
                                    r.weightKg?.let { append("${String.format(Locale.US, "%.1f", it)}kg") }
                                },
                                color = PiggyColors.textSecondary, fontSize = PiggyFontSize.xs, lineHeight = 18.sp,
                            )
                        }
                        r.growCm?.let { g -> if (g != 0.0) DeltaText((g * 10).toInt() / 10) }
                    }
                }
            }
        }
        Spacer(Modifier.height(PiggySpace.S80))
    }
}

private fun badgeLabel(status: String): String = when (status) {
    "pending" -> "待审核"; "approved" -> "已通过"; "rejected" -> "已驳回"; else -> status
}
