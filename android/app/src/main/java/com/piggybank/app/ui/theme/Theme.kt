package com.piggybank.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.piggybank.app.R

/**
 * 字体落点（2.0.8 落地，对齐 Web `web/src/styles/main.css` 的两个 @font-face）：
 *   - Display = 站酷快乐体（--font-cute，中文标题/数字装饰体，静态 400）
 *   - Body    = Quicksand（--font-body，拉丁/数字正文，400/500/600/700 四个静态字重）
 * 两款字体均为 SIL OFL 1.1，可商用/嵌入/再分发；源文件由 Web 的 woff2 转成 ttf 后放入 res/font。
 * 中文字形不在 Quicksand / 站酷快乐体的覆盖范围时，系统会按 Android 字体回退链自动取系统中文字体。
 */
object PiggyFonts {
    val Display: FontFamily = FontFamily(
        Font(R.font.piggy_display, weight = FontWeight.Normal),
    )
    val Body: FontFamily = FontFamily(
        Font(R.font.piggy_body_regular, weight = FontWeight.Normal),
        Font(R.font.piggy_body_medium, weight = FontWeight.Medium),
        Font(R.font.piggy_body_semibold, weight = FontWeight.SemiBold),
        Font(R.font.piggy_body_bold, weight = FontWeight.Bold),
    )
}

/**
 * 字号映射（PiggyFontSize 7 档主阶梯 → sp）。行高沿用 Web body 的 line-height: 1.5 左右。
 * 语义命名按 Web 注释：md 正文 / lg 区块标题 / xl 页面标题 / …
 */
val PiggyTypography = Typography(
    bodyLarge = TextStyle(fontFamily = PiggyFonts.Body, fontSize = PiggyFontSize.md, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = PiggyFonts.Body, fontSize = PiggyFontSize.sm, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = PiggyFonts.Body, fontSize = PiggyFontSize.xs, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = PiggyFonts.Body, fontSize = PiggyFontSize.micro, lineHeight = 15.sp),
    labelLarge = TextStyle(fontFamily = PiggyFonts.Body, fontSize = PiggyFontSize.md, lineHeight = 24.sp),
    labelMedium = TextStyle(fontFamily = PiggyFonts.Body, fontSize = PiggyFontSize.sm, lineHeight = 21.sp),
    titleSmall = TextStyle(fontFamily = PiggyFonts.Display, fontSize = PiggyFontSize.md, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
    titleMedium = TextStyle(fontFamily = PiggyFonts.Display, fontSize = PiggyFontSize.lg, lineHeight = 28.sp, fontWeight = FontWeight.Normal),
    titleLarge = TextStyle(fontFamily = PiggyFonts.Display, fontSize = PiggyFontSize.lg, lineHeight = 28.sp, fontWeight = FontWeight.Normal),
    headlineSmall = TextStyle(fontFamily = PiggyFonts.Display, fontSize = PiggyFontSize.xl, lineHeight = 36.sp, fontWeight = FontWeight.Normal),
    headlineMedium = TextStyle(fontFamily = PiggyFonts.Display, fontSize = PiggyFontSize.xl, lineHeight = 36.sp, fontWeight = FontWeight.Normal),
)

/** 圆角映射（--r-xl → 28dp … 见 PiggyRadius） */
val PiggyShapes = Shapes(
    extraSmall = RoundedCornerShape(PiggyRadius.xs),
    small = RoundedCornerShape(PiggyRadius.sm),
    medium = RoundedCornerShape(PiggyRadius.lg),
    large = RoundedCornerShape(PiggyRadius.xl),
    extraLarge = RoundedCornerShape(PiggyRadius.xl),
)

/**
 * 全局主题。
 * 文字默认色统一为 --text-primary：Web 里 body { color: var(--text-primary) }，
 * 这里用 LocalContentColor 提供，Compose 的 Text() 不显式给色就会继承它。
 * 字体默认统一为 Body（Quicksand）：LocalTextStyle 里带 fontFamily，所有 Text() 自动继承，
 * 标题/大数字再显式指定 PiggyFonts.Display（站酷快乐体），与 Web 的 --font-cute 用法一致。
 */
@Composable
fun PiggyTheme(content: @Composable () -> Unit) {
    val colorScheme = lightColorScheme(
        primary = PiggyColors.textOnOrange, // 可交互前景用达标的深橙，而非装饰色
        onPrimary = Color.White,
        secondary = PiggyColors.accentPink,
        onSecondary = Color.White,
        background = PiggyColors.bgFallback,
        onBackground = PiggyColors.textPrimary,
        surface = PiggyColors.glassBgStrong,
        onSurface = PiggyColors.textPrimary,
        surfaceVariant = PiggyColors.glassBg,
        onSurfaceVariant = PiggyColors.textSecondary,
        error = PiggyColors.dangerStrong,
        onError = Color.White,
        outline = PiggyColors.textMuted,
    )
    CompositionLocalProvider(
        LocalContentColor provides PiggyColors.textPrimary,
        LocalTextStyle provides TextStyle(fontFamily = PiggyFonts.Body, color = PiggyColors.textPrimary),
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PiggyTypography,
            shapes = PiggyShapes,
            content = content,
        )
    }
}
