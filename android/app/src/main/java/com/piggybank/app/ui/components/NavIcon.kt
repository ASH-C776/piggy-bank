package com.piggybank.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.piggybank.app.ui.theme.PiggyColors
import java.util.Locale

/**
 * 线性导航图标，与 Web 端 `src/components/NavIcon.vue` 同一套：
 * 24×24 viewBox、stroke=currentColor（由调用方传色）、线宽 1.8、圆头圆角。
 * 路径逐条抄自 Web 端（home/tasks/points/growth/shop/log/review/settings/backup/about/logout）；
 * USER 是安卓「我的」页签专用（Web 无此页签），采用同风格的 Lucide `user` 画法。
 */
enum class NavIconName { HOME, TASKS, POINTS, GROWTH, SHOP, LOG, REVIEW, SETTINGS, BACKUP, ABOUT, LOGOUT, USER }

private fun n(v: Float): String {
    val s = String.format(Locale.US, "%.2f", v)
    return s.trimEnd('0').trimEnd('.')
}

/** SVG circle → path（两段半圆弧），保持所有图元都走同一套 stroke 渲染 */
private fun circleD(cx: Float, cy: Float, r: Float): String {
    val d = 2 * r
    return "M${n(cx - r)} ${n(cy)}a${n(r)} ${n(r)} 0 1 0 ${n(d)} 0a${n(r)} ${n(r)} 0 1 0 -${n(d)} 0"
}

private val GLYPHS: Map<NavIconName, List<Path>> by lazy {
    fun parse(vararg ds: String): List<Path> = ds.map { PathParser().parsePathString(it).toPath() }
    mapOf(
        NavIconName.HOME to parse(
            "M3.6 10.9 12 3.8l8.4 7.1",
            "M6.1 9.6V19a1.3 1.3 0 0 0 1.3 1.3h9.2A1.3 1.3 0 0 0 17.9 19V9.6",
            "M9.9 20.3v-4.6a1 1 0 0 1 1-1h2.2a1 1 0 0 1 1 1v4.6",
        ),
        NavIconName.TASKS to parse(
            "M14 3.6H7A2 2 0 0 0 5 5.6v12.8a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8.6z",
            "M14 3.6v5h5",
            "M8.6 12.6h6.8M8.6 16.2h4.4",
        ),
        NavIconName.POINTS to parse(
            "M12 3.4 14.29 8.85 20.18 9.34 15.71 13.2 17.05 18.96 12 15.9 6.95 18.96 8.29 13.2 3.82 9.34 9.71 8.85Z",
        ),
        NavIconName.GROWTH to parse(
            "M3.6 19.6h16.8",
            "M6.2 16.3 10.4 10.7 13.6 13.7 20 5.5",
            "M15.5 5.5H20v4.4",
        ),
        NavIconName.SHOP to parse(
            "M3.8 9.3h16.4v9.6a1.6 1.6 0 0 1-1.6 1.6H5.4a1.6 1.6 0 0 1-1.6-1.6z",
            "M2.7 5.4h18.6v3.9H2.7z",
            "M12 5.4v15.1",
            "M12 5.3c-2.3 0-4-.6-4-1.8 0-1.1 1-1.6 2-1.3 1.4.5 2 2.2 2 3.1",
            "M12 5.3c2.3 0 4-.6 4-1.8 0-1.1-1-1.6-2-1.3-1.4.5-2 2.2-2 3.1",
        ),
        NavIconName.LOG to parse(
            circleD(12f, 12f, 8.7f),
            "M12 7.6V12l3 1.9",
        ),
        NavIconName.REVIEW to parse(
            circleD(12f, 12f, 8.7f),
            "m8.2 12.3 2.7 2.7 5-5.5",
        ),
        NavIconName.SETTINGS to parse(
            "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z",
            circleD(12f, 12f, 3f),
        ),
        NavIconName.BACKUP to parse(
            "M19 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h11l5 5v11a2 2 0 0 1-2 2z",
            "M17 21v-8H7v8",
            "M7 3v5h8V3",
        ),
        NavIconName.ABOUT to parse(
            circleD(12f, 12f, 8.7f),
            "M12 11.2v5",
            "M12 7.9h.01",
        ),
        NavIconName.LOGOUT to parse(
            "M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4",
            "m16 17 5-5-5-5",
            "M21 12H9",
        ),
        // 安卓「我的」页签专用（Web NavIcon 无 user）：Lucide user 路径，同线宽同圆头
        NavIconName.USER to parse(
            circleD(12f, 7f, 4f),
            "M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2",
        ),
    )
}

@Composable
fun NavIcon(
    name: NavIconName,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    color: Color = PiggyColors.textSecondary,
    contentDescription: String? = null,
) {
    // 图标旁通常已有文字标签：默认清除自身语义，避免 TalkBack 重复朗读；
    // 独立图标场景可传 contentDescription 提供语义。
    val semanticModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier.clearAndSetSemantics { }
    }
    Canvas(modifier = modifier.size(size).then(semanticModifier)) {
        val s = this.size.minDimension / 24f
        val stroke = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(s, s, pivot = Offset.Zero) {
            GLYPHS[name].orEmpty().forEach { p ->
                drawPath(p, color = color, style = stroke)
            }
        }
    }
}
