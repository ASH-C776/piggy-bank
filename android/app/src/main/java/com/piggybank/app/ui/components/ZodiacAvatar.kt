package com.piggybank.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 12 生肖头像，逐项对齐 Web 端 `src/utils/zodiac.ts` + `ZodiacAvatar.vue`：
 * 同 key / 名称 / emoji / 分类色；未知或为空回退 ZODIACS[4]（小龙），与 Web `getZodiac` 一致。
 * 底色是「中心 30%/25% 的白 → 生肖色 60% → 生肖色 80% 透明度」径向渐变 + 2dp 白色 70% 描边。
 */
data class Zodiac(val key: String, val name: String, val emoji: String, val color: Color)

val ZODIACS: List<Zodiac> = listOf(
    Zodiac("rat", "小鼠", "🐭", Color(0xFFC9A0DC)),
    Zodiac("ox", "小牛", "🐮", Color(0xFFD2B48C)),
    Zodiac("tiger", "小虎", "🐯", Color(0xFFFFB347)),
    Zodiac("rabbit", "小兔", "🐰", Color(0xFFFFC8DD)),
    Zodiac("dragon", "小龙", "🐲", Color(0xFF7ED4B9)),
    Zodiac("snake", "小蛇", "🐍", Color(0xFFA3D9A5)),
    Zodiac("horse", "小马", "🐴", Color(0xFFDEB887)),
    Zodiac("goat", "小羊", "🐑", Color(0xFFFEF0C1)),
    Zodiac("monkey", "小猴", "🐵", Color(0xFFFFD166)),
    Zodiac("rooster", "小鸡", "🐤", Color(0xFFFF9BB0)),
    Zodiac("dog", "小狗", "🐶", Color(0xFFB5A6C9)),
    Zodiac("pig", "小猪", "🐷", Color(0xFFFFB6C1)),
)

fun zodiacOf(key: String?): Zodiac = ZODIACS.firstOrNull { it.key == key } ?: ZODIACS[4]

/** Web `ZodiacAvatar`：showRing=true 时外圈多两层光环（头像菜单头部用） */
@Composable
fun ZodiacAvatar(
    zodiac: String?,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
    showRing: Boolean = false,
) {
    val z = zodiacOf(zodiac)
    val density = LocalDensity.current
    val sizePx = with(density) { size.toPx() }
    val emojiSize = with(density) { (sizePx * 0.78f).toSp() }

    Box(
        modifier = modifier
            .size(size)
            .then(
                if (showRing) Modifier.drawBehind {
                    // Web: 0 0 0 4px #ffffffaa, 0 0 0 7px 生肖色aa（阴影略）
                    val r = this.size.minDimension / 2f
                    drawCircle(color = z.color.copy(alpha = 0.67f), radius = r + 7.dp.toPx())
                    drawCircle(color = Color(0xAAFFFFFF), radius = r + 4.dp.toPx())
                } else Modifier
            ),
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .background(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0f to Color.White,
                            0.60f to z.color,
                            1f to z.color.copy(alpha = 0.8f),
                        ),
                        center = Offset(sizePx * 0.30f, sizePx * 0.25f),
                        radius = sizePx * 1.05f, // 对齐 CSS radial-gradient 默认 farthest-corner
                    ),
                    shape = CircleShape,
                )
                .border(2.dp, Color(0xB3FFFFFF), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = z.emoji,
                style = TextStyle(fontSize = emojiSize, lineHeight = emojiSize),
            )
        }
    }
}
