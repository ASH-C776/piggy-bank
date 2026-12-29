package com.piggybank.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggyMotion
import com.piggybank.app.ui.theme.PiggyRadius
import com.piggybank.app.ui.theme.PiggySpace
import com.piggybank.app.ui.theme.rememberReduceMotion

/**
 * 当前界面是不是暖米橘底（家长端）。卡片读它决定阴影色：
 * 粉色阴影（shadowCard）落在米橘底上发脏，家长端改用暖褐 shadowHover。
 */
val LocalWarmSurface = staticCompositionLocalOf { false }

/**
 * 背景：等价于 Web 的渐变（135deg 三段线性 + 20%/10%、80%/90% 两个径向光斑）。
 * - 粉色（默认）：Web 全局 `--bg-gradient` / body::before，孩子端、登录页、设置页用。
 * - 暖橘（warm=true）：Web `parent/Layout.vue` 的 .parent-layout 覆盖色，家长主界面用。
 * Web 用固定层绘制，这里用根容器 background + drawBehind 一次画完。
 */
@Composable
fun PiggyBackground(
    modifier: Modifier = Modifier,
    floatSpots: Boolean = false,
    warm: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val top = if (warm) PiggyColors.parentBgTop else PiggyColors.bgTop
    val mid = if (warm) PiggyColors.parentBgMid else PiggyColors.bgMid
    val bottom = if (warm) PiggyColors.parentBgBottom else PiggyColors.bgBottom
    val spotA = if (warm) PiggyColors.parentSpotA else PiggyColors.radialSpotA
    val spotB = if (warm) PiggyColors.parentSpotB else PiggyColors.radialSpotB
    CompositionLocalProvider(LocalWarmSurface provides warm) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(top, mid, bottom),
                        start = Offset.Zero,
                        end = Offset.Infinite, // 左上 → 右下，对应 CSS 135deg
                    )
                ),
        ) {
            // 光斑单独一层：漂浮时用 graphicsLayer 平移整层，绝不每帧重算径向渐变
            if (floatSpots) FloatingSpots(spotA, spotB) else StaticSpots(spotA, spotB)
            content()
        }
    }
}

/** 静态光斑（默认），与原 Web 视觉一致。 */
@Composable
private fun BoxScope.StaticSpots(spotA: Color, spotB: Color) {
    Box(
        Modifier.fillMaxSize().drawBehind {
            val r = size.maxDimension * 0.55f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(spotA, Color.Transparent),
                    center = Offset(size.width * 0.20f, size.height * 0.10f), radius = r,
                ),
                radius = r, center = Offset(size.width * 0.20f, size.height * 0.10f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(spotB, Color.Transparent),
                    center = Offset(size.width * 0.80f, size.height * 0.90f), radius = r,
                ),
                radius = r, center = Offset(size.width * 0.80f, size.height * 0.90f),
            )
        }
    )
}

/** 漂浮光斑：两个光斑各自缓慢平移（相位相反），仅登录页启用；系统关闭动画时退化为静态。 */
@Composable
private fun BoxScope.FloatingSpots(spotA: Color, spotB: Color) {
    val reduce = rememberReduceMotion()
    val transition = rememberInfiniteTransition(label = "spotFloat")
    val driftA by transition.animateFloat(
        initialValue = -1f,
        targetValue = if (reduce) -1f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(PiggyMotion.FLOAT, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "spotDriftA",
    )
    // 第二光斑用不同时长，形成错落的呼吸感
    val driftB by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (reduce) 1f else -1f,
        animationSpec = infiniteRepeatable(
            animation = tween(PiggyMotion.FLOAT + 3000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "spotDriftB",
    )
    val amp = 18.dp
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { translationX = driftA * amp.toPx(); translationY = driftA * amp.toPx() * 0.6f }
            .drawBehind {
                val r = size.maxDimension * 0.55f
                drawCircle(
                    brush = Brush.radialGradient(
                    colors = listOf(spotA, Color.Transparent),
                    center = Offset(size.width * 0.20f, size.height * 0.10f), radius = r,
                    ),
                    radius = r, center = Offset(size.width * 0.20f, size.height * 0.10f),
                )
            }
    )
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { translationX = driftB * amp.toPx(); translationY = driftB * amp.toPx() * 0.6f }
            .drawBehind {
                val r = size.maxDimension * 0.55f
                drawCircle(
                    brush = Brush.radialGradient(
                    colors = listOf(spotB, Color.Transparent),
                    center = Offset(size.width * 0.80f, size.height * 0.90f), radius = r,
                    ),
                    radius = r, center = Offset(size.width * 0.80f, size.height * 0.90f),
                )
            }
    )
}

/**
 * 卡片层级（2.0.8 三档）：
 *   Hero    — 首页/成长页的 hero 大卡：圆角 28、strong 底、20dp 内边距、12dp 抬升
 *   Regular — 列表卡/提示卡：圆角 20（对齐 Web `.glass` 的 r-lg）、16dp 内边距、8dp 抬升
 *   Nested  — 卡内嵌套块：圆角 12、无阴影、12dp 内边距（替代卡内自绘"假卡"）
 */
enum class CardTier { Hero, Regular, Nested }

/**
 * 磨砂玻璃卡（Web `.glass` / `.glass-strong`）。
 *
 * 平台差异（规范 §4.2）：Web 用 `backdrop-filter: blur(12px) saturate(180%)`，
 * Compose 的真模糊需要 Android 12+ 的 RenderEffect 且只能模糊内容自身。
 * P0 阶段先用半透明白底 + 边框 + 阴影做等效观感（Web 自己也有
 * `prefers-reduced-transparency` 降级成实色卡的先例）。真模糊列为 P2 优化。
 *
 * 整卡可点时传 [onClick]（不要在外面 `.clickable`，否则涟漪不跟随圆角裁切）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    strong: Boolean = false,
    tier: CardTier = CardTier.Regular,
    padding: Dp = when (tier) {
        CardTier.Hero -> PiggySpace.S20
        CardTier.Regular -> PiggySpace.S16
        CardTier.Nested -> PiggySpace.S12
    },
    shape: RoundedCornerShape = RoundedCornerShape(
        when (tier) {
            CardTier.Hero -> PiggyRadius.xl
            CardTier.Regular -> PiggyRadius.lg
            CardTier.Nested -> PiggyRadius.sm
        }
    ),
    onClick: (() -> Unit)? = null,
    /** 长按回调（如商品卡长按弹操作菜单）；传了它就用 combinedClickable，涟漪同样跟随圆角裁切 */
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 家长端暖米橘底用暖褐阴影，粉色阴影在米橘底上发脏
    val shadowColor = if (LocalWarmSurface.current) PiggyColors.shadowHover else PiggyColors.shadowCard
    val elevation = when (tier) {
        CardTier.Hero -> 12.dp
        CardTier.Regular -> 8.dp
        CardTier.Nested -> 0.dp
    }
    val bg = when {
        tier == CardTier.Nested -> PiggyColors.glassBg.copy(alpha = 0.6f)
        strong || tier == CardTier.Hero -> PiggyColors.glassBgStrong
        else -> PiggyColors.glassBg
    }
    Column(
        modifier = modifier
            .then(
                if (elevation > 0.dp) Modifier.shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor,
                ) else Modifier
            )
            .clip(shape)
            .background(bg, shape)
            .border(1.dp, PiggyColors.glassBorder, shape)
            // 点击放在 clip 之后：涟漪跟随圆角裁切
            .then(
                when {
                    onLongClick != null -> Modifier.combinedClickable(
                        onClick = onClick ?: {},
                        onLongClick = onLongClick,
                    )
                    onClick != null -> Modifier.clickable(onClick = onClick)
                    else -> Modifier
                }
            )
            .padding(padding),
        content = content,
    )
}

/** 按钮变体（Web `.btn-primary` / `.btn-success` / `.btn-danger` / `.btn-ghost`） */
enum class BtnKind { Primary, Success, Danger, Ghost }

/**
 * 渐变按钮：圆角 r-md(16)、内边距 10×20、按下缩放 0.96（Web `:active`），
 * 触屏无 hover，故不做 hover 上浮（规范 §4.4）。
 */
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    kind: BtnKind = BtnKind.Primary,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = tween(durationMillis = PiggyMotion.FAST),
        label = "btnPressScale",
    )

    val shape = RoundedCornerShape(PiggyRadius.md)
    val brush = when (kind) {
        BtnKind.Primary -> Brush.linearGradient(listOf(PiggyColors.btnPrimaryFrom, PiggyColors.btnPrimaryTo))
        BtnKind.Success -> Brush.linearGradient(listOf(PiggyColors.accentMint, PiggyColors.accentSky))
        BtnKind.Danger -> Brush.linearGradient(listOf(PiggyColors.btnDangerFrom, PiggyColors.btnDangerTo))
        BtnKind.Ghost -> Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
    }
    val contentColor = when (kind) {
        BtnKind.Primary, BtnKind.Danger -> PiggyColors.white
        BtnKind.Success -> PiggyColors.textPrimary // Web: color: var(--text-primary)
        BtnKind.Ghost -> PiggyColors.textPrimary
    }
    val shadowColor = when (kind) {
        BtnKind.Primary -> Color(0x66B45309) // 暖橙阴影，跟压深后的主按钮同色相
        BtnKind.Success -> Color(0x597ED4B9) // rgba(126,212,185,.35)
        BtnKind.Danger -> Color(0x59BE2C33)  // 暖红阴影
        BtnKind.Ghost -> Color.Transparent
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (kind == BtnKind.Ghost) Modifier
                else Modifier.shadow(6.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
            )
            .clip(shape)
            .background(brush, shape)
            .then(if (kind == BtnKind.Ghost) Modifier.border(1.dp, PiggyColors.glassBorder, shape) else Modifier)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = PiggySpace.S20, vertical = PiggySpace.S10),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (enabled) contentColor else contentColor.copy(alpha = 0.6f),
            fontSize = PiggyFontSize.md,
            fontWeight = FontWeight.Medium,
        )
    }
}

/**
 * 输入框（Web input/select：玻璃底 + 圆角 r-sm(12) + 聚焦橙色边框）。
 */
@Composable
fun PiggyTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    label: String? = null,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        label = label?.let { { Text(it, fontSize = PiggyFontSize.sm) } },
        placeholder = { Text(placeholder, color = PiggyColors.textMuted, fontSize = PiggyFontSize.md) },
        shape = RoundedCornerShape(PiggyRadius.sm),
        textStyle = TextStyle(fontSize = PiggyFontSize.md, color = PiggyColors.textPrimary),
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = PiggyColors.accentOrange,
            unfocusedBorderColor = PiggyColors.glassBorder,
            focusedLabelColor = PiggyColors.textOnOrange,
            unfocusedLabelColor = PiggyColors.textMuted,
            cursorColor = PiggyColors.textOnOrange,
            focusedContainerColor = PiggyColors.glassBg,
            unfocusedContainerColor = PiggyColors.glassBg,
        ),
    )
}

/**
 * 分段选择胶囊（Web 分段 tab：--r-pill 外框 + 选中态白底胶囊 + --shadow-pill）。
 */
@Composable
fun PillSwitch(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pill = RoundedCornerShape(percent = 50)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(pill)
            .background(PiggyColors.glassBg, pill)
            .border(1.dp, PiggyColors.glassBorder, pill)
            .padding(PiggySpace.S4),
    ) {
        options.forEachIndexed { index, label ->
            val active = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (active) Modifier.shadow(4.dp, pill, ambientColor = PiggyColors.shadowPill, spotColor = PiggyColors.shadowPill)
                        else Modifier
                    )
                    .clip(pill)
                    .background(if (active) PiggyColors.white else Color.Transparent, pill)
                    .clickable { onSelect(index) }
                    .padding(vertical = PiggySpace.S8),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = PiggyFontSize.md,
                    color = if (active) PiggyColors.textPrimary else PiggyColors.textMuted,
                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                )
            }
        }
    }
}
