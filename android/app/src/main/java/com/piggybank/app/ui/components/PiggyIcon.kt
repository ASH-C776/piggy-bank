package com.piggybank.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.piggybank.app.R
import com.piggybank.app.ui.theme.PiggyColors

/**
 * 统一矢量图标入口（方案 B：Material Design Icons 4.0.0，Apache 2.0）。
 *
 * 来源：本地 `material-design-icons-4.0.0/src/<分类>/<名称>/materialicons/24px.svg`
 * 转成 `res/drawable/ic_*.xml`（24dp 栅格、单色填充），由 `Icon(tint)` 跟随主题色。
 *
 * 约定：
 *  - 功能入口 / 状态提示一律用这里的矢量图标，不再用 emoji 或 › ‹ ✓ ✕ 等文本符号；
 *  - 跨端一致的导航图标（NavIcon）、商品分类彩色插画（CategoryIcon）、生肖头像（ZodiacAvatar）
 *    以及关于页品牌小猪是例外，保留原样；
 *  - 新增图标：从本地库拷 SVG → 生成 VectorDrawable XML → 在 [PiggyIcons] 登记，别引第三方图标库。
 */
object PiggyIcons {
    val Notifications = R.drawable.ic_notifications
    val Backup = R.drawable.ic_backup
    val Assignment = R.drawable.ic_assignment
    val Giftcard = R.drawable.ic_giftcard
    val Receipt = R.drawable.ic_receipt
    val Straighten = R.drawable.ic_straighten
    val Calendar = R.drawable.ic_calendar
    val Schedule = R.drawable.ic_schedule
    val Star = R.drawable.ic_star
    val CheckCircle = R.drawable.ic_check_circle
    val Check = R.drawable.ic_check
    val Close = R.drawable.ic_close
    val ChevronRight = R.drawable.ic_chevron_right
    val ArrowBack = R.drawable.ic_arrow_back
    val Add = R.drawable.ic_add
    val Payments = R.drawable.ic_payments
    val MenuBook = R.drawable.ic_menu_book
    val Home = R.drawable.ic_home
    val SportsSoccer = R.drawable.ic_sports_soccer
    val Palette = R.drawable.ic_palette
    val PushPin = R.drawable.ic_push_pin
    val Trophy = R.drawable.ic_trophy
    val Celebration = R.drawable.ic_celebration
    val ChildCare = R.drawable.ic_child_care
    val CloudOff = R.drawable.ic_cloud_off
    val Edit = R.drawable.ic_edit
    val Delete = R.drawable.ic_delete
    val Visibility = R.drawable.ic_visibility
    val VisibilityOff = R.drawable.ic_visibility_off
    val MoreVert = R.drawable.ic_more_vert
}

/** 单色矢量图标：默认 24dp、次要文字色，可用 size / tint 覆盖。 */
@Composable
fun PiggyIcon(
    @DrawableRes icon: Int,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    tint: Color = PiggyColors.textSecondary,
    size: Dp = 24.dp,
) {
    Icon(
        painter = painterResource(icon),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        tint = tint,
    )
}
