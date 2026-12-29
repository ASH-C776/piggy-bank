package com.piggybank.app.ui.growth

import android.graphics.Paint
import java.util.Locale
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piggybank.app.data.local.GrowthRecordEntity
import com.piggybank.app.ui.components.GlassCard
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggySpace

/**
 * 成长曲线卡片：身高/体重折线图 + 中国儿童生长标准 P3~P97 参考带（离线可用）。
 *
 * 口径对齐 Web 端 components/GrowthChart.vue：
 *  - 有生日才用「年龄」做 X 轴并画标准带；没生日退化为按记录顺序等距，只画实测线。
 *  - 标准带只在同时有生日 + 性别时画（否则无从查表）。
 *  - 数据全部来自 Room 镜像，断网照常渲染。
 */
@Composable
fun GrowthChartCard(
    records: List<GrowthRecordEntity>,
    birthday: String?,
    sex: String?,
    modifier: Modifier = Modifier,
) {
    var metric by rememberSaveable { mutableStateOf("height") }
    val sorted = remember(records) { records.sortedWith(compareBy({ it.recordDate }, { it.id })) }
    val heightPoints = remember(sorted) { sorted.mapNotNull { r -> r.heightCm?.let { r.recordDate to it } } }
    val weightPoints = remember(sorted) { sorted.mapNotNull { r -> r.weightKg?.let { r.recordDate to it } } }
    val points = if (metric == "height") heightPoints else weightPoints

    GlassCard(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "成长曲线",
                color = PiggyColors.textPrimary,
                fontSize = PiggyFontSize.md,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(PiggySpace.S6)) {
                MetricPill("身高", metric == "height") { metric = "height" }
                MetricPill("体重", metric == "weight") { metric = "weight" }
            }
        }
        Spacer(Modifier.height(PiggySpace.S12))

        if (points.isEmpty()) {
            Text(
                if (metric == "height") "还没有身高数据，记一次就能看到曲线" else "还没有体重数据，记一次就能看到曲线",
                color = PiggyColors.textMuted,
                fontSize = PiggyFontSize.xs,
                modifier = Modifier.padding(vertical = PiggySpace.S24),
            )
            return@GlassCard
        }

        GrowthLineChart(
            metric = metric,
            points = points,
            birthday = birthday,
            sex = sex,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(PiggySpace.S8))
        val latest = points.last()
        val age = GrowthStandards.ageInYears(birthday, latest.first)
        val pct = if (age != null) {
            if (metric == "height") GrowthStandards.heightPercentile(sex, age, latest.second)
            else GrowthStandards.weightPercentile(sex, age, latest.second)
        } else null
        val unit = if (metric == "height") "cm" else "kg"
        val label = if (metric == "height") "身高" else "体重"
        val summary = buildString {
            append("最新$label ${String.format(Locale.US, "%.1f", latest.second)}$unit")
            if (pct != null) {
                append(" · 第 ${Math.round(pct)} 百分位")
                if (metric == "height") {
                    append("（")
                    append(GrowthStandards.heightLevelTextChild(pct))
                    append("）")
                }
            }
        }
        Text(summary, color = PiggyColors.textSecondary, fontSize = PiggyFontSize.xs)

        Spacer(Modifier.height(PiggySpace.S6))
        Row(horizontalArrangement = Arrangement.spacedBy(PiggySpace.S12)) {
            LegendDot(PiggyColors.textOnOrange, "实测")
            if (pct != null) {
                LegendDot(PiggyColors.textMuted.copy(alpha = 0.7f), "P50 中位")
                LegendDot(PiggyColors.accentOrange.copy(alpha = 0.55f), "P3–P97 标准范围")
            }
        }
    }
}

@Composable
private fun MetricPill(label: String, active: Boolean, onClick: () -> Unit) {
    val pill = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier
            .clip(pill)
            .background(if (active) PiggyColors.glassBgStrong else PiggyColors.glassBg, pill)
            .border(1.dp, if (active) PiggyColors.accentOrange else PiggyColors.glassBorder, pill)
            .clickable { onClick() }
            .padding(horizontal = PiggySpace.S12, vertical = PiggySpace.S4),
    ) {
        Text(
            label,
            color = if (active) PiggyColors.textOnOrange else PiggyColors.textSecondary,
            fontSize = PiggyFontSize.xs,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PiggySpace.S4)) {
        Box(modifier = Modifier.size(8.dp).background(color, CircleShape))
        Text(label, color = PiggyColors.textMuted, fontSize = PiggyFontSize.micro)
    }
}

private data class ChartGeometry(
    val xs: List<Double>,
    val ageAxis: Boolean,
    val xa: Double,
    val xb: Double,
    val p3: List<GrowthStandards.CurvePoint>,
    val p25: List<GrowthStandards.CurvePoint>,
    val p50: List<GrowthStandards.CurvePoint>,
    val p75: List<GrowthStandards.CurvePoint>,
    val p97: List<GrowthStandards.CurvePoint>,
    val hasBand: Boolean,
    val lo: Double,
    val hi: Double,
)

@Composable
private fun GrowthLineChart(
    metric: String,
    points: List<Pair<String, Double>>,
    birthday: String?,
    sex: String?,
    modifier: Modifier = Modifier,
) {
    // 曲线几何只依赖输入数据，与画布尺寸无关——提到 remember，避免每次 invalidate 重算 5×60 点插值
    val geo = remember(metric, points, birthday, sex) {
        val ages = points.map { GrowthStandards.ageInYears(birthday, it.first) }
        val ageAxis = !birthday.isNullOrBlank() && ages.all { it != null }
        val xs = if (ageAxis) ages.map { it!! } else points.indices.map { it.toDouble() }

        var xa = xs.min()
        var xb = xs.max()
        if (ageAxis) {
            if (xb - xa < 1.0) {
                val c = (xa + xb) / 2.0
                xa = c - 0.5; xb = c + 0.5
            }
            val pad = (xb - xa) * 0.08
            xa = maxOf(0.0, xa - pad)
            xb += pad
        } else if (xb - xa < 1.0) {
            xa -= 0.5; xb += 0.5
        }

        val hasStd = ageAxis && !sex.isNullOrBlank()
        val curve: (Int) -> List<GrowthStandards.CurvePoint> = { p ->
            if (!hasStd) emptyList()
            else if (metric == "height") GrowthStandards.percentileCurve(sex, p, xa, xb, 60)
            else GrowthStandards.weightPercentileCurve(sex, p, xa, xb, 60)
        }
        val p3 = curve(3); val p25 = curve(25); val p50 = curve(50); val p75 = curve(75); val p97 = curve(97)
        val hasBand = p3.size > 1 && p97.size > 1

        // Y 值域：实测点 + 标准带（无标准带时只看实测点）
        val yVals = ArrayList<Double>()
        points.forEach { yVals.add(it.second) }
        if (hasBand) {
            p3.forEach { yVals.add(it.value) }; p97.forEach { yVals.add(it.value) }
        }
        var lo = yVals.min()
        var hi = yVals.max()
        if (hi - lo < 1.0) {
            val c = (lo + hi) / 2.0
            lo = c - 0.5; hi = c + 0.5
        }
        val yPad = (hi - lo) * 0.12
        lo -= yPad; hi += yPad
        ChartGeometry(xs, ageAxis, xa, xb, p3, p25, p50, p75, p97, hasBand, lo, hi)
    }
    Canvas(modifier = modifier.height(200.dp)) {
        val padL = 36.dp.toPx()
        val padR = 12.dp.toPx()
        val padT = 14.dp.toPx()
        val padB = 24.dp.toPx()
        val plotW = size.width - padL - padR
        val plotH = size.height - padT - padB
        if (plotW <= 0f || plotH <= 0f) return@Canvas

        val xs = geo.xs
        val ageAxis = geo.ageAxis
        val xa = geo.xa
        val xb = geo.xb
        val p3 = geo.p3; val p25 = geo.p25; val p50 = geo.p50; val p75 = geo.p75; val p97 = geo.p97
        val hasBand = geo.hasBand
        val lo = geo.lo
        val hi = geo.hi

        fun sx(x: Double): Float = padL + ((x - xa) / (xb - xa)).toFloat() * plotW
        fun sy(y: Double): Float = padT + (1f - ((y - lo) / (hi - lo)).toFloat()) * plotH

        val labelColor = PiggyColors.textMuted.toArgb()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = labelColor
            textSize = 10.sp.toPx()
        }

        // 横向网格 + Y 轴刻度（3 档）
        val gridColor = PiggyColors.textMuted.copy(alpha = 0.14f)
        for (i in 0..2) {
            val yv = lo + (hi - lo) * (1.0 - i / 2.0)
            val y = sy(yv)
            drawLine(gridColor, Offset(padL, y), Offset(size.width - padR, y), strokeWidth = 1.dp.toPx())
            val txt = if (metric == "height" || hi < 20) String.format(Locale.US, "%.0f", yv) else String.format(Locale.US, "%.1f", yv)
            val w = paint.measureText(txt)
            drawContext.canvas.nativeCanvas.drawText(txt, padL - 6.dp.toPx() - w, y + 3.5.dp.toPx(), paint)
        }

        // 标准参考带：P3–P97 浅、P25–P75 稍深
        if (hasBand) {
            fun bandPath(upper: List<GrowthStandards.CurvePoint>, lower: List<GrowthStandards.CurvePoint>): Path {
                val path = Path()
                upper.forEachIndexed { idx, p ->
                    val off = Offset(sx(p.age), sy(p.value))
                    if (idx == 0) path.moveTo(off.x, off.y) else path.lineTo(off.x, off.y)
                }
                for (i in lower.indices.reversed()) {
                    path.lineTo(sx(lower[i].age), sy(lower[i].value))
                }
                path.close()
                return path
            }
            drawPath(bandPath(p97, p3), color = PiggyColors.accentOrange.copy(alpha = 0.16f))
            if (p25.size > 1 && p75.size > 1) {
                drawPath(bandPath(p75, p25), color = PiggyColors.accentOrange.copy(alpha = 0.20f))
            }
            if (p50.size > 1) {
                val median = Path().apply {
                    p50.forEachIndexed { idx, p ->
                        val x = sx(p.age); val y = sy(p.value)
                        if (idx == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                drawPath(
                    median,
                    color = PiggyColors.textMuted.copy(alpha = 0.65f),
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()), 0f),
                    ),
                )
            }
        }

        // X 轴刻度：首/尾必画，中间点按「离绘图区中心最近」挑，离两端太近则省略，避免标签叠字
        val tickIdx = ArrayList<Int>()
        tickIdx.add(0)
        if (points.size > 2) {
            val midPx = (padL + size.width - padR) / 2f
            var best = -1
            var bestDist = Float.MAX_VALUE
            for (i in 1 until points.size - 1) {
                val d = kotlin.math.abs(sx(xs[i]) - midPx)
                if (d < bestDist) { bestDist = d; best = i }
            }
            if (best > 0) {
                val minGap = 56.dp.toPx()
                if (kotlin.math.abs(sx(xs[best]) - sx(xs[0])) > minGap &&
                    kotlin.math.abs(sx(xs[points.size - 1]) - sx(xs[best])) > minGap
                ) tickIdx.add(best)
            }
        }
        if (points.size > 1) tickIdx.add(points.size - 1)
        tickIdx.forEach { idx ->
            val label = if (ageAxis) {
                GrowthStandards.fmtAgeLabel(xs[idx])
            } else {
                val parts = points[idx].first.split("-")
                if (parts.size >= 3) "${parts[1].toInt()}/${parts[2].toInt()}" else points[idx].first
            }
            val w = paint.measureText(label)
            val x = (sx(xs[idx]) - w / 2).coerceIn(padL, size.width - padR - w)
            drawContext.canvas.nativeCanvas.drawText(label, x, size.height - 6.dp.toPx(), paint)
        }

        // 实测折线
        val lineColor = if (metric == "height") PiggyColors.textOnOrange else PiggyColors.textOnSky
        if (points.size > 1) {
            val line = Path().apply {
                points.forEachIndexed { idx, p ->
                    val x = sx(xs[idx]); val y = sy(p.second)
                    if (idx == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            drawPath(
                line,
                color = lineColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        points.forEachIndexed { idx, p ->
            val center = Offset(sx(xs[idx]), sy(p.second))
            val latest = idx == points.size - 1
            drawCircle(PiggyColors.white, radius = if (latest) 5.dp.toPx() else 4.dp.toPx(), center = center)
            drawCircle(lineColor, radius = if (latest) 3.2.dp.toPx() else 2.4.dp.toPx(), center = center)
        }

        // 最新值标注
        val last = points.last()
        val lastCenter = Offset(sx(xs.last()), sy(last.second))
        val valueTxt = String.format(Locale.US, "%.1f", last.second)
        val valueW = paint.measureText(valueTxt)
        paint.color = lineColor.toArgb()
        val labelX = (lastCenter.x - valueW / 2).coerceIn(padL, size.width - padR - valueW)
        val labelY = (lastCenter.y - 8.dp.toPx()).coerceAtLeast(padT + 10.dp.toPx())
        drawContext.canvas.nativeCanvas.drawText(valueTxt, labelX, labelY, paint)
    }
}
