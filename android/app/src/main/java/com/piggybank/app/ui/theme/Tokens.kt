package com.piggybank.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 设计 token —— 单一事实源：web/src/styles/main.css 的 :root。
 *
 * ⚠️ 铁律（见 deliverables/双端UI统一规范_v1.md §3.3 / 验收门禁 G1）：
 *    - 只允许从 :root 抄值，不允许自创、近似、微调。
 *    - 任一端要改 token，先改规范 → 同步两端 → 双端走查；不要只改这一份。
 *    - 注释里的对比度数字来自 Web 端实测脚本，改色前先重新实测。
 */

/** 色板：颜色名与 CSS token 一一对应（--text-primary → PiggyColors.textPrimary） */
object PiggyColors {
    // ── 背景（--bg-gradient 三段 + 两个光斑）────────────────────────
    val bgTop = Color(0xFFFFE5EC)
    val bgMid = Color(0xFFFFC8DD)
    val bgBottom = Color(0xFFFFB3D1)
    val radialSpotA = Color(0xFFFFD1E3) // radial-gradient circle at 20% 10%
    val radialSpotB = Color(0xFFFFC8DD) // radial-gradient circle at 80% 90%
    val bgFallback = Color(0xFFFFE5EC)  // body { background-color: #ffe5ec }

    // ── 家长端背景（--bg-gradient 的家长端覆盖）────────────────────
    // 来源：web/src/views/parent/Layout.vue:263-265 的 .parent-layout background。
    // 家长端不用全局粉色，而是自己覆盖成米白→奶油橘渐变 + 两个暖光斑；
    // 事实源在 parent/Layout.vue，改色先改那里再同步这两端，勿自创。
    val parentBgTop = Color(0xFFFAF5EC)    // linear 0%   #faf5ec
    val parentBgMid = Color(0xFFF4EAD9)    // linear 50%  #f4ead9
    val parentBgBottom = Color(0xFFECDCC6) // linear 100% #ecdcc6
    val parentSpotA = Color(0xFFFDF3E0)    // radial circle at 20% 10% #fdf3e0
    val parentSpotB = Color(0xFFF5E3CB)    // radial circle at 80% 90% #f5e3cb

    // ── 磨砂玻璃卡（--glass-*）──────────────────────────────────────
    val glassBg = Color(0xCCFFFFFF)       // rgba(255,255,255,.80)
    val glassBgStrong = Color(0xE0FFFFFF) // rgba(255,255,255,.88)
    val glassBorder = Color(0xB3FFFFFF)   // rgba(255,255,255,.70)

    // 阴影一律用主文字色相（暖褐紫）/ 粉相，禁止纯黑（在粉调玻璃上发脏）
    val shadowCard = Color(0x2EFF8CAA)     // rgba(255,140,170,.18)
    val shadowHover = Color(0x295A3A4A)    // rgba(90,58,74,.16)
    val shadowFloat = Color(0x2E5A3A4A)    // rgba(90,58,74,.18)
    val shadowPill = Color(0x2E5A3A4A)     // rgba(90,58,74,.18)
    val shadowPop = Color(0x3D5A3A4A)      // rgba(90,58,74,.24)
    val scrim = Color(0x8C1A1A2E)          // rgba(26,26,46,.55)

    // ── 文字色（实色，不带 alpha；对比度均为白底实测）────────────────
    val textPrimary = Color(0xFF5A3A4A)   // 9.82:1
    val textSecondary = Color(0xFF75505F) // 6.84:1
    val textMuted = Color(0xFF7D6373)     // 5.38:1 ← 辅助文字达标下限

    // ── 强调色（**仅装饰**：背景/边框/阴影/图标底，禁做小字号文字色）──
    val accentOrange = Color(0xFFFFB454)
    val accentOrangeRed = Color(0xFFF75000) // 用户指定色，唯一登记的对比度例外
    val accentPink = Color(0xFFFF9BB0)
    val accentYellow = Color(0xFFFFD166)
    val accentMint = Color(0xFF7ED4B9)
    val accentSky = Color(0xFF84C5FF)

    // ── 文字用强调色（同色相压暗，白底 ≥5.4:1）──────────────────────
    val textOnYellow = Color(0xFF8A6100) // 5.54:1
    val textOnOrange = Color(0xFF94551A) // 5.88:1
    val textOnPink = Color(0xFFB83C68)   // 5.41:1
    val textOnMint = Color(0xFF14705A)   // 6.01:1
    val textOnSky = Color(0xFF1A5F9E)    // 6.62:1
    val textOnRed = Color(0xFFB0314A)    // 6.21:1

    // ── 功能色 ────────────────────────────────────────────────────
    val success = Color(0xFF7ED4B9)
    val danger = Color(0xFFFF7A7A)
    val dangerStrong = Color(0xFFE5484D) // 徽章/小图形底色（3.91:1）
    val warning = Color(0xFFFFD166)
    val info = Color(0xFF84C5FF)
    val accentRed = danger // --accent-red: var(--danger)

    // ── 按钮渐变（2.0.7 对比度整改：压深暖橙→玫红，白字全程 ≥4.5:1）────
    // 原 accentOrange(#FFB454)→accentPink(#FF9BB0) 白字只有 1.76:1，主操作看不清。
    // 实测：白 on from 5.02:1 / mid 5.38:1 / to 5.51:1；危险 5.84 / 6.03 / 6.19。
    val btnPrimaryFrom = Color(0xFFB45309)
    val btnPrimaryTo = Color(0xFFBE3455)
    val btnDangerFrom = Color(0xFFBE2C33)
    val btnDangerTo = Color(0xFFB03052)

    // 角标深红底：白字 5.44:1（原 dangerStrong 白字仅 3.91:1）
    val badgeRed = Color(0xFFC62F36)

    // ── 状态胶囊浅底（强调色 30% 叠白；深字实测 ≥4.7:1）─────────────
    val softYellow = Color(0xFFFFF1D1) // textOnYellow 4.95:1
    val softMint = Color(0xFFD8F2EA)   // textOnMint 5.10:1
    val softSky = Color(0xFFDAEDFF)    // textOnSky 5.52:1
    val softRed = Color(0xFFFFD7D7)    // textOnRed 4.71:1

    // ── hero 数字渐变填充（已压暗到达标，见 main.css 注释）──────────
    val gradNumWarmFrom = Color(0xFFB07D12)
    val gradNumWarmTo = Color(0xFFA3611A)
    val gradNumCoolFrom = Color(0xFF2B8A6E)
    val gradNumCoolTo = Color(0xFF2F79B8)

    // 白色：按钮文字（--btn-primary color:#fff）
    val white = Color(0xFFFFFFFF)
}

/** 间距阶梯（--space-*，后缀即 px 值；2px 栅格） */
object PiggySpace {
    val S2 = 2.dp
    val S4 = 4.dp
    val S6 = 6.dp
    val S8 = 8.dp
    val S10 = 10.dp
    val S12 = 12.dp
    val S14 = 14.dp
    val S16 = 16.dp
    val S18 = 18.dp
    val S20 = 20.dp
    val S24 = 24.dp
    val S28 = 28.dp
    val S32 = 32.dp
    val S40 = 40.dp
    val S80 = 80.dp   // 滚动区底部留白：躲开底部导航
    val S100 = 100.dp // 移动端断点下导航更高
}

/** 圆角阶梯（--r-*） */
object PiggyRadius {
    val r2xs = 6.dp   // 滚动条滑块、图例色块
    val xs = 8.dp     // 状态胶囊、标签、小角标
    val sm = 12.dp    // 常规小卡、输入框、菜单项、嵌套卡
    val md = 16.dp    // 按钮、输入框、卡内小块（Web 页面内元素主力，36 处引用）
    val lg = 20.dp    // 卡片主力：对齐 Web `.glass` / `.glass-strong` 的 border-radius: var(--r-lg)
    val xl = 28.dp    // Hero 大卡、弹窗
    // --r-full:50% / --r-pill:999px 是形状而非数值：用 RoundedCornerShape(percent = 50) / CircleShape / RoundedCornerShape(50)
}

/**
 * 字号阶梯（2.0.8 收敛：13 档 → 7 档主阶梯 + 1 档微字例外）
 *   主阶梯：12 / 14 / 16 / 20 / 28 / 40 / 56。
 *   旧 token（fs2xs/xl2~xl8）一律移除，避免 18/20/22/26 这种"相邻都在当标题"的混用。
 *   micro(10) 只给角标、图表轴标这类不能换行的极短文本，是唯一登记例外。
 */
object PiggyFontSize {
    val micro = 10.sp // 微字例外：角标、必填胶囊、图表轴标
    val xs = 12.sp    // 辅助信息：hint / meta / 状态 / 底部导航标签
    val sm = 14.sp    // 表单标签、页面副标题、紧凑列表
    val md = 16.sp    // 正文、菜单项、按钮、输入框
    val lg = 20.sp    // 区块标题、弹窗标题、人名、中号数字
    val xl = 28.sp    // 页面标题、统计大数字
    val xxl = 40.sp   // 空状态 / 引导页装饰字
    val hero = 56.sp  // 首页余额等 hero 数字
}

/** 动效时长（--dur-*，毫秒） */
object PiggyMotion {
    const val FAST = 150  // hover / active 等即时反馈
    const val BASE = 200  // 默认过渡
    const val SLOW = 300  // 面板、列表等位移
    const val PULSE = 1500 // 环境动画：呼吸脉冲
    const val FLOAT = 12000 // 环境动画：登录页光斑漂浮
}
