package com.piggybank.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 商品分类图标，与 Web 端 `CategoryIcon.vue` 同一套：
 * 同 key（snack/toy/activity/game/study/privilege/food/gift，未知回退 gift）、同 SVG 路径与描边、同圆形渐变底与白描边。
 *
 * ⚠️ 本文件由 `.workbuddy/tools/sync-product-icons.mjs` 自动生成，请勿手改。
 * 真源：web/src/utils/categories.ts（key/名称/颜色）+ web/src/components/CategoryIcon.vue（图形）；
 * 服务端允许的 icon 取值：server/src/routes/products.ts 的 PRODUCT_ICONS。
 * 换图标：改 Web 端 → 推 GitHub → 跑脚本重新生成本文件 → 重新打安卓包。
 */

private val LINE = Color(0xFF5A4A42) // 扁平简笔图标统一描边色

private sealed interface Op
private data class PathOp(
    val d: String,
    val fill: Color? = null,
    val stroke: Color? = LINE,
    val strokeWidth: Float = 1.5f,
) : Op {
    val path: Path by lazy { PathParser().parsePathString(d).toPath() }
}

private data class CircleOp(
    val cx: Float, val cy: Float, val r: Float,
    val fill: Color? = null,
    val stroke: Color? = LINE,
    val strokeWidth: Float = 1.5f,
) : Op

private data class RectOp(
    val x: Float, val y: Float, val w: Float, val h: Float, val rx: Float,
    val fill: Color? = null,
    val stroke: Color? = LINE,
    val strokeWidth: Float = 1.5f,
) : Op

private data class Category(val key: String, val label: String, val color: Color, val ops: List<Op>)

private fun hex(v: Long) = Color(v or 0xFF000000L)

// 分类色按 Web categories.ts 原值落（snack 色 #ff9bb0 与 accentPink 同值，其余未进主 token 表）
private val CATEGORIES: List<Category> = listOf(
    Category(
        "snack", "零食", hex(0xff9bb0L), listOf(
            RectOp(8f, 3.5f, 8f, 11.5f, 3.5f, fill = hex(0xff9bb0L)),
            PathOp("M12 15v4.2", stroke = hex(0xb07b52L), strokeWidth = 1.8f),
            CircleOp(10.6f, 8.4f, 0.65f, fill = LINE, stroke = null),
            CircleOp(13.4f, 8.4f, 0.65f, fill = LINE, stroke = null),
            PathOp("M11 10.3c0.6 0.5 1.4 0.5 2 0", strokeWidth = 1.1f),
            PathOp("M9.3 6.2c0.8-0.7 1.6-0.9 2.4-0.9", stroke = hex(0xffd9e2L), strokeWidth = 1.1f),
        )
    ),
    Category(
        "toy", "玩具", hex(0x84c5ffL), listOf(
            RectOp(5f, 7.5f, 2.2f, 3.5f, 0.6f, fill = hex(0xff9bb0L)),
            RectOp(3f, 11f, 9.5f, 6f, 1.5f, fill = hex(0x84c5ffL)),
            RectOp(12.5f, 6.5f, 7f, 10.5f, 1.5f, fill = hex(0xaed8f8L)),
            RectOp(14.4f, 8.8f, 3.2f, 3f, 0.8f, fill = Color.White, stroke = null),
            CircleOp(6.5f, 18.6f, 1.7f, fill = Color.White),
            CircleOp(11.5f, 18.6f, 1.7f, fill = Color.White),
            CircleOp(16.5f, 18.6f, 1.7f, fill = Color.White),
            PathOp("M5 14.2h5", strokeWidth = 1.1f),
        )
    ),
    Category(
        "activity", "活动", hex(0xffb454L), listOf(
            PathOp("M12 4.5 21 19H3Z", fill = hex(0xffb454L)),
            PathOp("M12 10.5 16.6 19H7.4Z", fill = hex(0xe08f3cL), stroke = null),
            PathOp("M12 10.5V19", strokeWidth = 1.3f),
            PathOp("M4.5 19h15", strokeWidth = 1.2f),
        )
    ),
    Category(
        "game", "游戏", hex(0x7ed4b9L), listOf(
            PathOp("M8 8h8c2.8 0 5.5 2 5.5 5.2 0 2.4-1.3 4.8-3.2 4.8-1.3 0-2-1-2.8-2.2H8.5C7.7 17 7 18 5.7 18 3.8 18 2.5 15.6 2.5 13.2 2.5 10 5.2 8 8 8Z", fill = hex(0x7ed4b9L)),
            PathOp("M8 11v4M6 13h4", strokeWidth = 1.4f),
            CircleOp(15f, 11.8f, 0.9f, fill = LINE, stroke = null),
            CircleOp(17.2f, 14f, 0.9f, fill = LINE, stroke = null),
        )
    ),
    Category(
        "study", "学习", hex(0xb39ddbL), listOf(
            RectOp(4.5f, 13.6f, 13f, 3.4f, 1.2f, fill = hex(0xb39ddbL)),
            RectOp(6.5f, 10.1f, 13f, 3.4f, 1.2f, fill = hex(0x84c5ffL)),
            RectOp(4.5f, 6.6f, 13f, 3.4f, 1.2f, fill = hex(0xffd166L)),
            PathOp("M6.8 8.3h2.4M8.8 15.3h2.4", strokeWidth = 1.1f),
        )
    ),
    Category(
        "privilege", "特权", hex(0xffd166L), listOf(
            PathOp("M4.5 17.5V9l4 3 3.5-5 3.5 5 4-3v8.5Z", fill = hex(0xffd166L)),
            CircleOp(12f, 7f, 0.8f, fill = LINE, stroke = null),
            CircleOp(4.5f, 9f, 0.8f, fill = LINE, stroke = null),
            CircleOp(19.5f, 9f, 0.8f, fill = LINE, stroke = null),
            CircleOp(12f, 14.8f, 1f, fill = hex(0xff9bb0L), strokeWidth = 1f),
        )
    ),
    Category(
        "food", "美食", hex(0xffab91L), listOf(
            PathOp("M4.5 10c0-3.2 3.4-5.3 7.5-5.3S19.5 6.8 19.5 10Z", fill = hex(0xffcf8eL)),
            CircleOp(8.5f, 7.2f, 0.75f, fill = LINE, stroke = null),
            CircleOp(12f, 6.4f, 0.75f, fill = LINE, stroke = null),
            CircleOp(15.5f, 7.2f, 0.75f, fill = LINE, stroke = null),
            PathOp("M4.5 12.6c1.2 1 2.4 1 3.7 0 1.2 1 2.4 1 3.7 0 1.2 1 2.4 1 3.7 0 1.2 1 2.4 1 3.7 0", stroke = hex(0x7ed4b9L)),
            RectOp(4.5f, 15f, 15f, 2.3f, 1.15f, fill = hex(0xb07b52L)),
            PathOp("M4.5 19.8h15c0-1.3-1-2.1-2.4-2.1H6.9c-1.4 0-2.4 0.8-2.4 2.1Z", fill = hex(0xffcf8eL)),
        )
    ),
    Category(
        "gift", "其他", hex(0xe8b4c8L), listOf(
            RectOp(4.5f, 10f, 15f, 9.5f, 1.5f, fill = hex(0xe8b4c8L)),
            RectOp(3.5f, 7.4f, 17f, 3f, 1.2f, fill = hex(0xf6caddL)),
            CircleOp(10.2f, 6f, 1.6f, fill = hex(0xffd166L)),
            CircleOp(13.8f, 6f, 1.6f, fill = hex(0xffd166L)),
            PathOp("M10.7 13.6c0-2 3-2 3 0 0 1.4-1.5 1.3-1.5 2.6", stroke = Color.White, strokeWidth = 1.4f),
            CircleOp(12.2f, 17.8f, 0.8f, fill = Color.White, stroke = null),
        )
    ),
)

// 与 Web getCategory 回退一致：取最后一个分类（服务端 schema 默认值 gift）
private val DEFAULT_CATEGORY = CATEGORIES.last()

private fun categoryOf(icon: String?): Category =
    CATEGORIES.firstOrNull { it.key == icon } ?: DEFAULT_CATEGORY

/** 与 Web 端 `CategoryIcon` 同名的分类图标；size 默认 42.dp 对齐 Web 家长商城列表 */
@Composable
fun CategoryIcon(icon: String?, size: Dp = 42.dp, modifier: Modifier = Modifier) {
    val cat = categoryOf(icon)
    Canvas(modifier = modifier.size(size)) {
        val d = this.size.minDimension
        val c = cat.color
        // Web: radial-gradient(circle at 32% 26%, #fff 0%, c33 55%, c66 100%)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, c.copy(alpha = 0.20f), c.copy(alpha = 0.40f)),
                center = Offset(this.size.width * 0.32f, this.size.height * 0.26f),
                radius = d * 0.9f,
            ),
            radius = d / 2f,
        )
        // Web: border 2px solid rgba(255,255,255,.7)
        drawCircle(
            color = Color(0xB3FFFFFF),
            radius = d / 2f - 1.dp.toPx(),
            style = Stroke(width = 2.dp.toPx()),
        )
        // 内层 SVG 占 82%，按 viewBox 24x24 等比缩放并居中
        val inner = d * 0.82f
        val scale = inner / 24f
        val off = (d - inner) / 2f
        withTransform({
            translate(off, off)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            cat.ops.forEach { drawOp(it) }
        }
    }
}

private fun DrawScope.drawOp(op: Op) {
    when (op) {
        is PathOp -> {
            op.fill?.let { drawPath(op.path, it, style = Fill) }
            op.stroke?.let {
                drawPath(
                    op.path, it,
                    style = Stroke(width = op.strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
        is CircleOp -> {
            val center = Offset(op.cx, op.cy)
            op.fill?.let { drawCircle(it, radius = op.r, center = center) }
            op.stroke?.let {
                drawCircle(it, radius = op.r, center = center, style = Stroke(width = op.strokeWidth))
            }
        }
        is RectOp -> {
            val topLeft = Offset(op.x, op.y)
            val sz = Size(op.w, op.h)
            val cr = CornerRadius(op.rx, op.rx)
            op.fill?.let { drawRoundRect(it, topLeft, sz, cr) }
            op.stroke?.let {
                drawRoundRect(it, topLeft, sz, cr, style = Stroke(width = op.strokeWidth))
            }
        }
    }
}
