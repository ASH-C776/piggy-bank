package com.piggybank.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piggybank.app.AppGraph
import com.piggybank.app.data.local.PointLogEntity
import com.piggybank.app.ui.components.BtnKind
import com.piggybank.app.ui.components.CardTier
import com.piggybank.app.ui.components.EmptyState
import com.piggybank.app.ui.components.GlassCard
import com.piggybank.app.ui.components.GradientButton
import com.piggybank.app.ui.components.PiggyIcon
import com.piggybank.app.ui.components.PiggyIcons
import com.piggybank.app.ui.components.SectionTitle
import com.piggybank.app.ui.components.ZodiacAvatar
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggyFonts
import com.piggybank.app.ui.theme.PiggyRadius
import com.piggybank.app.ui.theme.PiggySpace
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 孩子端「主页」（对齐 Web `views/child/Home.vue`，差异②补齐）：
 * hero 卡（生肖头像 + 当前积分 + 累计等级进度 + 今日净得分与临时评价）→ 可点开积分明细弹窗；
 * 下方是鼓励提示与最近 20 条积分记录。
 * 全部数据来自本地镜像（users + point_logs），离线可看；统计口径与服务端 `/dashboard/me` 一致：
 *   加分/扣分 = 非兑换且 delta>0 / delta<0 之和；兑换 = source='exchange' 之和（负数）。
 */
@Composable
fun KidHomeScreen(graph: AppGraph) {
    val session = rememberEffectiveSession(graph)
    val uid = session.userId ?: -1
    val me by graph.db.mirrorDao().observeUser(uid).collectAsState(initial = null)
    val allLogs by graph.db.mirrorDao().observePointLogsByUser(uid).collectAsState(initial = emptyList())
    var showDetail by rememberSaveable { mutableStateOf(false) }

    val logs = remember(allLogs) { allLogs.take(20) }
    // 「今天」按本地自然日切分（与 Web localDayRange 一致）；跨零点后重组会随日志刷新重算
    val stats = remember(allLogs) { computeChildStats(allLogs) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = PiggySpace.S20, vertical = PiggySpace.S20),
    ) {
        me?.let { user ->
            val level = levelFor(user.totalPoints)
            val todayNet = stats.todayGain + stats.todayLoss
            val rating = ratingFor(todayNet)
            GlassCard(
                strong = true,
                tier = CardTier.Hero,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "查看积分明细，当前积分 ${user.totalPoints} 分" },
                onClick = { showDetail = true },
            ) {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    ZodiacAvatar(user.avatar, size = 88.dp, showRing = true)
                    Spacer(Modifier.height(PiggySpace.S10))
                    Text("你好呀，${user.name}！", color = PiggyColors.textSecondary, fontSize = PiggyFontSize.lg, lineHeight = 28.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(PiggySpace.S4))
                    Text(
                        "${user.totalPoints}",
                        color = PiggyColors.textOnOrange,
                        fontSize = PiggyFontSize.hero,
                        lineHeight = 64.sp,
                        fontFamily = PiggyFonts.Display,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text("当前积分", color = PiggyColors.textMuted, fontSize = PiggyFontSize.sm)

                    Spacer(Modifier.height(PiggySpace.S16))
                    LevelBlock(level)
                    Spacer(Modifier.height(PiggySpace.S16))
                    TodayBar(
                        todayNet = todayNet,
                        todayGain = stats.todayGain,
                        todayLoss = stats.todayLoss,
                        ratingText = rating.first,
                        ratingColor = rating.second,
                    )
                    Spacer(Modifier.height(PiggySpace.S12))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("点卡片查看积分明细", color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs, lineHeight = 18.sp)
                        PiggyIcon(PiggyIcons.ChevronRight, contentDescription = null, size = 16.dp, tint = PiggyColors.textMuted)
                    }
                }
            }
            Spacer(Modifier.height(PiggySpace.S12))
        }

        // 鼓励提示（Web hint-card）
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PiggyIcon(PiggyIcons.Star, contentDescription = null, size = 20.dp, tint = PiggyColors.textOnOrange)
                Spacer(Modifier.width(PiggySpace.S10))
                Text(
                    "找爸爸妈妈给你加分吧！攒够了积分可以去兑换礼物哦~",
                    color = PiggyColors.textSecondary,
                    fontSize = PiggyFontSize.sm,
                    lineHeight = 21.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(PiggySpace.S20))
        SectionTitle("最近记录")
        Spacer(Modifier.height(PiggySpace.S12))

        if (logs.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                EmptyState(PiggyIcons.Receipt, "还没有积分记录", "让爸爸妈妈给你加分吧~")
            }
        } else {
            logs.forEachIndexed { index, log ->
                PointLogCard(log)
                if (index != logs.lastIndex) Spacer(Modifier.height(PiggySpace.S10))
            }
        }
        Spacer(Modifier.height(PiggySpace.S80))
    }

    if (showDetail && me != null) {
        val user = me!!
        PiggyDialog(title = "积分明细", onDismiss = { showDetail = false }) {
            DetailGroup(
                title = "今日数据",
                rows = listOf(
                    Triple("加分", "+${stats.todayGain} 分", PiggyColors.textOnMint),
                    Triple("扣分", "${stats.todayLoss} 分", PiggyColors.textOnRed),
                    Triple("兑换", "${stats.todayExchange} 分", PiggyColors.textOnSky),
                ),
            )
            Spacer(Modifier.height(PiggySpace.S12))
            Box(Modifier.fillMaxWidth().height(1.dp).background(PiggyColors.glassBorder))
            Spacer(Modifier.height(PiggySpace.S12))
            DetailGroup(
                title = "历史累计",
                rows = listOf(
                    Triple("累计加分", "+${stats.totalGain} 分", PiggyColors.textOnMint),
                    Triple("累计扣分", "${stats.totalLoss} 分", PiggyColors.textOnRed),
                    Triple("已兑换", "${stats.totalExchange} 分", PiggyColors.textOnSky),
                ),
            )
            Spacer(Modifier.height(PiggySpace.S16))
            GradientButton("关闭", { showDetail = false }, kind = BtnKind.Primary, modifier = Modifier.fillMaxWidth())
        }
    }
}

// ── 等级 / 评价 / 统计（口径对齐 Web utils/levels.ts 与 child/Home.vue）─────

private data class Level(val name: String, val min: Int)

private val LEVELS = listOf(
    Level("萌芽新手", 0),
    Level("小星星", 50),
    Level("小达人", 150),
    Level("小能手", 350),
    Level("小学者", 700),
    Level("传奇之星", 1200),
)

private data class LevelInfo(val current: Level, val next: Level?, val progress: Int, val need: Int)

private fun levelFor(points: Int): LevelInfo {
    var current = LEVELS[0]
    var next: Level? = null
    for (i in LEVELS.indices) {
        if (points >= LEVELS[i].min) {
            current = LEVELS[i]
            next = LEVELS.getOrNull(i + 1)
        }
    }
    if (next == null) return LevelInfo(current, null, 100, 0)
    val span = next.min - current.min
    val progress = (((points - current.min).toFloat() / span) * 100).toInt().coerceIn(0, 100)
    return LevelInfo(current, next, progress, next.min - points)
}

/** 今日表现评价（按今日净得分，与累计等级分开） */
private fun ratingFor(net: Int): Pair<String, Color> = when {
    net >= 120 -> "满分通关" to PiggyColors.textOnRed
    net >= 100 -> "超神了" to PiggyColors.textOnPink
    net >= 80 -> "太棒了" to PiggyColors.textOnOrange
    net >= 60 -> "不错哦" to PiggyColors.textOnYellow
    net >= 40 -> "还可以" to PiggyColors.textOnMint
    net >= 20 -> "一般般" to PiggyColors.textOnSky
    else -> "加油哦" to PiggyColors.textSecondary
}

private data class ChildStats(
    val todayGain: Int = 0,
    val todayLoss: Int = 0,
    val todayExchange: Int = 0,
    val totalGain: Int = 0,
    val totalLoss: Int = 0,
    val totalExchange: Int = 0,
)

private fun computeChildStats(logs: List<PointLogEntity>): ChildStats {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val start = cal.timeInMillis / 1000
    val end = start + 86_400
    var tg = 0
    var tl = 0
    var te = 0
    var g = 0
    var l = 0
    var e = 0
    for (log in logs) {
        val isExchange = log.source == "exchange"
        val isToday = log.createdAt >= start && log.createdAt < end
        when {
            isExchange -> {
                e += log.delta
                if (isToday) te += log.delta
            }
            log.delta > 0 -> {
                g += log.delta
                if (isToday) tg += log.delta
            }
            log.delta < 0 -> {
                l += log.delta
                if (isToday) tl += log.delta
            }
        }
    }
    return ChildStats(tg, tl, te, g, l, e)
}

// ── 子组件 ──────────────────────────────────────────────────────────

@Composable
private fun LevelBlock(level: LevelInfo) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .background(PiggyColors.softYellow)
                    .padding(horizontal = PiggySpace.S10, vertical = PiggySpace.S4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PiggyIcon(PiggyIcons.Star, contentDescription = null, size = 14.dp, tint = PiggyColors.textOnOrange)
                Spacer(Modifier.width(PiggySpace.S4))
                Text(level.current.name, color = PiggyColors.textOnOrange, fontSize = PiggyFontSize.sm, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(1f))
            Text(
                if (level.next != null) "再得 ${level.need} 分升 ${level.next.name}" else "已达最高等级",
                color = PiggyColors.textMuted,
                fontSize = PiggyFontSize.xs,
                lineHeight = 18.sp,
            )
        }
        Spacer(Modifier.height(PiggySpace.S8))
        val pill = RoundedCornerShape(percent = 50)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(pill)
                .background(PiggyColors.glassBorder),
        ) {
            if (level.progress > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(level.progress / 100f)
                        .height(8.dp)
                        .clip(pill)
                        .background(Brush.horizontalGradient(listOf(PiggyColors.accentOrange, PiggyColors.accentPink))),
                )
            }
        }
    }
}

@Composable
private fun TodayBar(todayNet: Int, todayGain: Int, todayLoss: Int, ratingText: String, ratingColor: Color) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("今日", color = PiggyColors.textMuted, fontSize = PiggyFontSize.sm)
        Spacer(Modifier.width(PiggySpace.S8))
        Text(
            (if (todayNet >= 0) "+" else "") + "$todayNet",
            color = if (todayNet >= 0) PiggyColors.textOnMint else PiggyColors.textOnRed,
            fontSize = PiggyFontSize.lg,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(PiggySpace.S4))
        Text("分", color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs)
        Spacer(Modifier.width(PiggySpace.S10))
        Text(ratingText, color = ratingColor, fontSize = PiggyFontSize.md, fontFamily = PiggyFonts.Display)
        Spacer(Modifier.weight(1f))
        if (todayLoss < 0) {
            Text("(+$todayGain / $todayLoss)", color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs, lineHeight = 18.sp,)
        }
    }
}

@Composable
private fun DetailGroup(title: String, rows: List<Triple<String, String, Color>>) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(title, color = PiggyColors.textSecondary, fontSize = PiggyFontSize.sm, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(PiggySpace.S8))
        rows.forEach { (label, value, color) ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = PiggySpace.S4),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(label, color = PiggyColors.textSecondary, fontSize = PiggyFontSize.sm)
                Text(value, color = color, fontSize = PiggyFontSize.md, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun sourceLabel(source: String): String = when (source) {
    "daily" -> "日常"
    "adhoc" -> "任务"
    "exchange" -> "兑换"
    "adjust" -> "临时"
    else -> source
}

/** 相对时间：刚刚 / n分钟前 / n小时前 / 今天 HH:mm / M月D日（对齐 Web utils/time.ts） */
private fun fmtRelativeTime(ts: Long): String {
    if (ts <= 0) return ""
    val nowMs = System.currentTimeMillis()
    val diff = nowMs - ts * 1000
    val cal = Calendar.getInstance().apply { timeInMillis = ts * 1000 }
    val hhmm = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts * 1000))
    if (diff < 60_000) return "刚刚"
    if (diff < 3_600_000) return "${diff / 60_000}分钟前"
    if (diff < 86_400_000) return "${diff / 3_600_000}小时前"
    val nowCal = Calendar.getInstance()
    if (cal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) && cal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)) {
        return "今天 $hhmm"
    }
    return "${cal.get(Calendar.MONTH) + 1}月${cal.get(Calendar.DAY_OF_MONTH)}日"
}

@Composable
private fun PointLogCard(log: PointLogEntity) {
    GlassCard(modifier = Modifier.fillMaxWidth(), padding = PiggySpace.S12) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                (if (log.delta > 0) "+" else "") + "${log.delta}",
                color = if (log.delta > 0) PiggyColors.textOnMint else PiggyColors.textOnRed,
                fontSize = PiggyFontSize.lg,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(64.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    log.note ?: sourceLabel(log.source),
                    color = PiggyColors.textPrimary,
                    fontSize = PiggyFontSize.sm,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(PiggySpace.S4))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .background(PiggyColors.glassBg)
                            .border(1.dp, PiggyColors.glassBorder, RoundedCornerShape(percent = 50))
                            .padding(horizontal = PiggySpace.S8, vertical = PiggySpace.S2),
                    ) {
                        Text(sourceLabel(log.source), color = PiggyColors.textSecondary, fontSize = PiggyFontSize.micro)
                    }
                    Spacer(Modifier.width(PiggySpace.S8))
                    Text(fmtRelativeTime(log.createdAt), color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs)
                }
            }
        }
    }
}
