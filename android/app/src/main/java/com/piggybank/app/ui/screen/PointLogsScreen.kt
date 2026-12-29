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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piggybank.app.AppGraph
import com.piggybank.app.data.local.PointLogEntity
import com.piggybank.app.ui.components.BtnKind
import com.piggybank.app.ui.components.DeltaText
import com.piggybank.app.ui.components.EmptyState
import com.piggybank.app.ui.components.GlassCard
import com.piggybank.app.ui.components.GradientButton
import com.piggybank.app.ui.components.PiggyDateField
import com.piggybank.app.ui.components.PiggyIcons
import com.piggybank.app.ui.components.PiggyPageHeader
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggyRadius
import com.piggybank.app.ui.theme.PiggySpace
import java.time.LocalDate
import java.time.ZoneId

private const val LOG_PAGE_SIZE = 20

/**
 * 积分流水独立页（对齐 Web 端 parent/Logs.vue：
 * 按小朋友筛选 + 日期区间 + 分页 + 总数）。
 *
 * 数据取本地 point_logs 镜像（C3 全量同步），离线也能查；
 * 与 Web 的差异：Web 每次翻页请求服务端，APP 一次过滤镜像后本地翻页。
 */
@Composable
fun ParentPointLogsScreen(graph: AppGraph) {
    val logs by graph.db.mirrorDao().observePointLogs().collectAsState(initial = emptyList())
    val children by graph.db.mirrorDao().observeChildren().collectAsState(initial = emptyList())
    val users by graph.db.mirrorDao().observeUsers().collectAsState(initial = emptyList())

    var filterUserId by remember { mutableStateOf<Int?>(null) }
    var dateFrom by remember { mutableStateOf("") }
    var dateTo by remember { mutableStateOf("") }
    var page by remember { mutableStateOf(0) }

    val fromSec = parseDayStart(dateFrom)
    // 结束日期按「次日零点」取开区间，与服务端 dateStrToRange 同口径
    val toSecExclusive = parseDayStart(dateTo)?.let { runCatching { LocalDate.parse(dateTo).plusDays(1).atStartOfDay(ZoneId.systemDefault()).toEpochSecond() }.getOrNull() }

    val filtered = remember(logs, filterUserId, fromSec, toSecExclusive) {
        logs.filter { log ->
            (filterUserId == null || log.userId == filterUserId) &&
                (fromSec == null || log.createdAt >= fromSec) &&
                (toSecExclusive == null || log.createdAt < toSecExclusive)
        }
    }
    val pageCount = remember(filtered.size) { maxOf(1, (filtered.size + LOG_PAGE_SIZE - 1) / LOG_PAGE_SIZE) }
    val currentPage = remember(page, pageCount) { page.coerceIn(0, pageCount - 1) }
    val rows = remember(filtered, currentPage) {
        filtered.drop(currentPage * LOG_PAGE_SIZE).take(LOG_PAGE_SIZE)
    }
    val names = remember(users) { users.associate { it.id to it.name } }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = PiggySpace.S20, vertical = PiggySpace.S20)) {
        PiggyPageHeader(title = "积分流水", subtitle = "按小朋友 / 日期筛选 · 离线可查")

        Spacer(Modifier.height(PiggySpace.S12))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8),
        ) {
            FilterPill("全部", active = filterUserId == null, onClick = { filterUserId = null; page = 0 })
            children.forEach { c ->
                FilterPill(c.name, active = filterUserId == c.id, onClick = { filterUserId = c.id; page = 0 })
            }
        }

        Spacer(Modifier.height(PiggySpace.S8))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
            PiggyDateField(
                value = dateFrom,
                onValueChange = { dateFrom = it; page = 0 },
                modifier = Modifier.weight(1f),
                label = "开始日期",
                placeholder = "不限",
                allowClear = true,
            )
            PiggyDateField(
                value = dateTo,
                onValueChange = { dateTo = it; page = 0 },
                modifier = Modifier.weight(1f),
                label = "结束日期",
                placeholder = "不限",
                allowClear = true,
            )
        }

        Spacer(Modifier.height(PiggySpace.S8))
        Text(
            "共 ${filtered.size} 条 · 第 ${currentPage + 1} / $pageCount 页",
            color = PiggyColors.textMuted,
            fontSize = PiggyFontSize.xs, lineHeight = 18.sp,
        )
        Spacer(Modifier.height(PiggySpace.S10))

        if (filtered.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                EmptyState(PiggyIcons.Receipt, "还没有符合条件的流水", "换个小朋友或日期区间试试")
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(PiggySpace.S8),
            ) {
                items(rows, key = { it.id }) { log ->
                    LogRow(log, names[log.userId], names[log.createdBy])
                }
            }
        }

        if (filtered.isNotEmpty()) {
            Spacer(Modifier.height(PiggySpace.S8))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                GradientButton(
                    "上一页",
                    { page = (currentPage - 1).coerceAtLeast(0) },
                    Modifier.weight(1f),
                    enabled = currentPage > 0,
                    kind = BtnKind.Ghost,
                )
                GradientButton(
                    "下一页",
                    { page = (currentPage + 1).coerceAtMost(pageCount - 1) },
                    Modifier.weight(1f),
                    enabled = currentPage < pageCount - 1,
                    kind = BtnKind.Ghost,
                )
            }
        }
        Spacer(Modifier.height(PiggySpace.S8))
    }
}

@Composable
private fun FilterPill(text: String, active: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (active) PiggyColors.white else PiggyColors.glassBg, shape)
            .border(1.dp, if (active) PiggyColors.accentOrange else PiggyColors.glassBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = PiggySpace.S14, vertical = PiggySpace.S6),
    ) {
        Text(
            text,
            color = if (active) PiggyColors.textOnOrange else PiggyColors.textSecondary,
            fontSize = PiggyFontSize.sm,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
        )
    }
}

@Composable
private fun LogRow(log: PointLogEntity, userName: String?, creatorName: String?) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DeltaText(log.delta, modifier = Modifier.width(64.dp))
            Spacer(Modifier.width(PiggySpace.S8))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        userName ?: "小朋友 #${log.userId}",
                        color = PiggyColors.textPrimary,
                        fontSize = PiggyFontSize.sm,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(PiggySpace.S6))
                    Text(
                        log.note?.takeIf { it.isNotBlank() } ?: logSourceLabel(log.source),
                        color = PiggyColors.textSecondary,
                        fontSize = PiggyFontSize.sm,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(PiggySpace.S4))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(logSourceLabel(log.source), color = PiggyColors.textMuted, fontSize = PiggyFontSize.micro)
                    creatorName?.let {
                        Spacer(Modifier.width(PiggySpace.S8))
                        Text("操作人：$it", color = PiggyColors.textMuted, fontSize = PiggyFontSize.micro)
                    }
                    Spacer(Modifier.width(PiggySpace.S8))
                    Text(dateShort(log.createdAt), color = PiggyColors.textMuted, fontSize = PiggyFontSize.micro)
                }
            }
        }
    }
}

private fun logSourceLabel(source: String): String = when (source) {
    "daily" -> "日常"
    "adhoc" -> "临时任务"
    "exchange" -> "兑换"
    "adjust" -> "临时"
    else -> source
}

private fun parseDayStart(date: String): Long? {
    if (date.isBlank()) return null
    return runCatching {
        LocalDate.parse(date.trim()).atStartOfDay(ZoneId.systemDefault()).toEpochSecond()
    }.getOrNull()
}
