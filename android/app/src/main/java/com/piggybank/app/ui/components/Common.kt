package com.piggybank.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggyFonts
import com.piggybank.app.ui.theme.PiggyRadius
import com.piggybank.app.ui.theme.PiggySpace

/**
 * 页面标题栏（2.0.8 统一）：返回按钮（可选，44dp 触控区）+ 标题（28sp 站酷快乐体）+ 副标题 + 右侧操作。
 * 页面级一级标题统一走这里；卡内区块标题用 SectionTitle，别再各自拼 Row + Text。
 */
@Composable
fun PiggyPageHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (onBack != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(PiggyRadius.xs))
                    .clickable(onClick = onBack)
                    .padding(horizontal = PiggySpace.S8, vertical = PiggySpace.S12) // ≥44dp 触控区
                    .align(Alignment.Start),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PiggyIcon(PiggyIcons.ArrowBack, size = 22.dp, tint = PiggyColors.textOnOrange)
                Spacer(Modifier.width(PiggySpace.S4))
                Text("返回", color = PiggyColors.textSecondary, fontSize = PiggyFontSize.sm)
            }
            Spacer(Modifier.height(PiggySpace.S4))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    color = PiggyColors.textPrimary,
                    fontSize = PiggyFontSize.xl,
                    lineHeight = 36.sp,
                    fontFamily = PiggyFonts.Display,
                    fontWeight = FontWeight.SemiBold,
                )
                subtitle?.let {
                    Spacer(Modifier.height(PiggySpace.S2))
                    Text(it, color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs, lineHeight = 18.sp)
                }
            }
            trailing?.invoke()
        }
    }
}

/** 区块标题（大标题 + 可选副标题 + 右侧附加内容） */
@Composable
fun SectionTitle(
    title: String,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = PiggyColors.textPrimary,
                fontSize = PiggyFontSize.lg,
                lineHeight = 28.sp,
                fontFamily = PiggyFonts.Display,
                fontWeight = FontWeight.SemiBold,
            )
            subtitle?.let {
                Spacer(Modifier.height(PiggySpace.S4))
                Text(it, color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs, lineHeight = 18.sp)
            }
        }
        trailing?.invoke()
    }
}

/** 空状态：矢量图标 + 主文案 + 辅助文案（图标 48dp 暖橙，替代原 48sp emoji） */
@Composable
fun EmptyState(
    @DrawableRes icon: Int,
    title: String,
    hint: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = PiggySpace.S16), // 卡内再用 S16，避免双层 S32 过空
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PiggyIcon(icon, contentDescription = null, size = 48.dp, tint = PiggyColors.accentOrange)
        Spacer(Modifier.height(PiggySpace.S12))
        Text(title, color = PiggyColors.textSecondary, fontSize = PiggyFontSize.md)
        hint?.let {
            Spacer(Modifier.height(PiggySpace.S4))
            Text(it, color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs)
        }
    }
}

/**
 * 状态胶囊：status 文案 → 配色。
 * 语义全部走「文字用强调色」（text-on-*），不用装饰色直接做小字，守住对比度门禁 G5。
 */
@Composable
fun StatusBadge(status: String, label: String? = null, modifier: Modifier = Modifier) {
    val (text, fg, bg) = when (status) {
        "pending" -> Triple(label ?: "待审核", PiggyColors.textOnYellow, PiggyColors.softYellow)
        "approved", "applied" -> Triple(label ?: "已通过", PiggyColors.textOnMint, PiggyColors.softMint)
        "rejected", "failed", "conflict" -> Triple(label ?: "已驳回", PiggyColors.textOnRed, PiggyColors.softRed)
        "active" -> Triple(label ?: "进行中", PiggyColors.textOnMint, PiggyColors.softMint)
        "completed" -> Triple(label ?: "已完成", PiggyColors.textOnSky, PiggyColors.softSky)
        "expired" -> Triple(label ?: "已过期", PiggyColors.textMuted, PiggyColors.glassBorder)
        "inactive" -> Triple(label ?: "已下架", PiggyColors.textMuted, PiggyColors.glassBorder)
        else -> Triple(label ?: status, PiggyColors.textSecondary, PiggyColors.glassBorder)
    }
    val pill = RoundedCornerShape(percent = 50)
    Box(
        modifier = modifier
            .clip(pill)
            .background(bg, pill)
            .padding(horizontal = PiggySpace.S10, vertical = PiggySpace.S2),
    ) {
        Text(text, color = fg, fontSize = PiggyFontSize.micro, fontWeight = FontWeight.SemiBold)
    }
}

/** 数字徽章（待办数量角标），底色 danger、白字 */
@Composable
fun CountBadge(count: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(PiggyColors.badgeRed),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (count > 99) "99+" else "$count", color = PiggyColors.white, fontSize = PiggyFontSize.micro, fontWeight = FontWeight.Bold)
    }
}

/** 生肖头像（12 生肖配色/emoji 与 Web ZodiacAvatar 一致；未知回退小龙） */
@Composable
fun AvatarBubble(avatar: String?, size: Int = 44, modifier: Modifier = Modifier) {
    ZodiacAvatar(zodiac = avatar, size = size.dp, modifier = modifier)
}

/** 统计块：大数字 + 标签，可选强调色 */
@Composable
fun StatBlock(
    number: String,
    label: String,
    color: Color = PiggyColors.textPrimary,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(number, color = color, fontSize = PiggyFontSize.xl, fontFamily = PiggyFonts.Display, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(PiggySpace.S2))
        Text(label, color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs)
    }
}

/** 键值对行（详情展示） */
@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = PiggyColors.textMuted, fontSize = PiggyFontSize.sm, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(PiggySpace.S8))
        Text(value, color = PiggyColors.textPrimary, fontSize = PiggyFontSize.sm, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 加减分数字（带正负色）：加=薄荷深文字色，减=红色深文字色 */
@Composable
fun DeltaText(delta: Int, modifier: Modifier = Modifier) {
    Text(
        text = if (delta >= 0) "+$delta" else "$delta",
        color = if (delta >= 0) PiggyColors.textOnMint else PiggyColors.textOnRed,
        fontSize = PiggyFontSize.md,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier,
    )
}

/** 横向 tab 选择器（分段胶囊的简化版，用于子页签） */
@Composable
fun TabRow(
    tabs: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8),
    ) {
        tabs.forEachIndexed { index, label ->
            val active = index == selected
            val pill = RoundedCornerShape(percent = 50)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(pill)
                    .background(
                        if (active) Brush.linearGradient(listOf(PiggyColors.accentYellow, PiggyColors.accentPink))
                        else Brush.linearGradient(listOf(PiggyColors.glassBg, PiggyColors.glassBg)),
                        pill,
                    )
                    .border(1.dp, if (active) PiggyColors.accentOrange else PiggyColors.glassBorder, pill)
                    .clickable { onSelect(index) }
                    .padding(vertical = PiggySpace.S8),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (active) PiggyColors.textPrimary else PiggyColors.textSecondary,
                    fontSize = PiggyFontSize.sm,
                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                )
            }
        }
    }
}
