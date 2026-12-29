package com.piggybank.app.ui.screen

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piggybank.app.AppGraph
import com.piggybank.app.data.local.ProductEntity
import com.piggybank.app.data.remote.ApiResult
import com.piggybank.app.data.remote.authedCall
import com.piggybank.app.data.sync.ConnState
import com.piggybank.app.ui.components.BtnKind
import com.piggybank.app.ui.components.CategoryIcon
import com.piggybank.app.ui.components.EmptyState
import com.piggybank.app.ui.components.GlassCard
import com.piggybank.app.ui.components.GradientButton
import com.piggybank.app.ui.components.PiggyIcon
import com.piggybank.app.ui.components.PiggyIcons
import com.piggybank.app.ui.components.PiggyPageHeader
import com.piggybank.app.ui.components.PiggyTextField
import com.piggybank.app.ui.components.StatusBadge
import com.piggybank.app.ui.theme.PiggyColors
import com.piggybank.app.ui.theme.PiggyFontSize
import com.piggybank.app.ui.theme.PiggyFonts
import com.piggybank.app.ui.theme.PiggyRadius
import com.piggybank.app.ui.theme.PiggySpace
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale

/** 商品分类图标（key 与服务端 PRODUCT_ICONS / Web categories.ts 一致，图形见 CategoryIcon.kt） */
private val PRODUCT_CATEGORIES: List<Pair<String, String>> = listOf(
    "snack" to "零食",
    "toy" to "玩具",
    "activity" to "活动",
    "game" to "游戏",
    "study" to "学习",
    "privilege" to "特权",
    "food" to "美食",
    "gift" to "其他",
)

/**
 * 家长商城页（对齐 Web parent/Shop.vue + ProductEditor.vue）：
 * 汇率卡 + 商品列表（长按商品卡弹竖向菜单：编辑 / 上下架 / 删除）+ 新增 / 编辑商品弹窗。
 * 商品的增删改与汇率设置都是低频管理操作，直连服务端 `POST/PATCH/DELETE /api/products`、
 * `PUT /api/products/cash-rate`，不进同步 outbox；操作成功后立刻触发一轮同步，刷新本地镜像。
 * 离线时列表照常展示（本地镜像），所有写操作置灰并提示先连回家里的 NAS。
 */
@Composable
fun ParentShopScreen(graph: AppGraph) {
    val scope = rememberCoroutineScope()
    val products by graph.db.mirrorDao().observeProducts().collectAsState(initial = emptyList())
    val rateSetting by graph.db.mirrorDao().observeSetting("cash_rate").collectAsState(initial = null)
    val conn by graph.monitor.state.collectAsState()
    val online = conn is ConnState.Online
    val rate = rateSetting?.toIntOrNull()?.let { if (it > 0) it else null } ?: 10

    var editorOpen by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<ProductEntity?>(null) }
    var rateOpen by remember { mutableStateOf(false) }
    var busyProductId by remember { mutableStateOf<Int?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var menuForId by remember { mutableStateOf<Int?>(null) } // 长按打开菜单的商品 id

    /** 上架 / 下架切换：只改 status，其余字段不动 */
    fun toggleStatus(p: ProductEntity) {
        if (!online || busyProductId != null) return
        busyProductId = p.id
        actionError = null
        val next = if (p.status == "active") "inactive" else "active"
        scope.launch {
            val r = authedCall(graph.api, graph.session) { b, t ->
                graph.api.updateProduct(b, t, p.id, JSONObject().put("status", next))
            }
            when (r) {
                is ApiResult.Ok -> graph.sync.triggerSync()
                is ApiResult.HttpError -> actionError = productError(r, "操作失败")
                is ApiResult.NetError -> actionError = "连不上服务器，操作未执行"
            }
            busyProductId = null
        }
    }

    fun deleteProduct(p: ProductEntity) {
        deleteTarget = null
        if (!online || busyProductId != null) return
        busyProductId = p.id
        actionError = null
        scope.launch {
            val r = authedCall(graph.api, graph.session) { b, t -> graph.api.deleteProduct(b, t, p.id) }
            when (r) {
                is ApiResult.Ok -> graph.sync.triggerSync()
                is ApiResult.HttpError -> actionError = productError(r, "删除失败")
                is ApiResult.NetError -> actionError = "连不上服务器，删除未执行"
            }
            busyProductId = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = PiggySpace.S20, vertical = PiggySpace.S20),
    ) {
        PiggyPageHeader(
            title = "积分商城",
            subtitle = "上架商品、设好积分和库存，小朋友就能兑换啦",
            trailing = {
                GradientButton(
                    "新增",
                    { editingProduct = null; editorOpen = true },
                    enabled = online && busyProductId == null,
                    kind = BtnKind.Primary,
                )
            },
        )

        if (!online) {
            Spacer(Modifier.height(PiggySpace.S12))
            ShopBubble("当前离线", "商品可正常查看；新增、编辑、上下架、删除和修改汇率需要连接家里的 NAS 后才能操作。")
        }

        Spacer(Modifier.height(PiggySpace.S16))

        // 汇率卡：整卡可点，打开兑换比例设置
        GlassCard(modifier = Modifier.fillMaxWidth(), onClick = { rateOpen = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PiggyIcon(PiggyIcons.Payments, size = 24.dp, tint = PiggyColors.textOnOrange)
                Spacer(Modifier.width(PiggySpace.S10))
                Column(modifier = Modifier.weight(1f)) {
                    Text("现金兑换", color = PiggyColors.textPrimary, fontSize = PiggyFontSize.md, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(PiggySpace.S2))
                    Text(
                        "$rate 积分 = 1 元，点击设置兑换比例",
                        color = PiggyColors.textMuted,
                        fontSize = PiggyFontSize.xs,
                        lineHeight = 18.sp,
                    )
                }
                PiggyIcon(PiggyIcons.ChevronRight, contentDescription = "设置兑换比例", size = 20.dp, tint = PiggyColors.textMuted)
            }
        }

        Spacer(Modifier.height(PiggySpace.S16))

        actionError?.let {
            Text(it, color = PiggyColors.textOnRed, fontSize = PiggyFontSize.sm, lineHeight = 21.sp)
            Spacer(Modifier.height(PiggySpace.S10))
        }

        if (products.isNotEmpty()) {
            HintText("长按商品卡片可编辑、上下架或删除")
            Spacer(Modifier.height(PiggySpace.S8))
        }

        if (products.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                EmptyState(PiggyIcons.Giftcard, "还没有商品", "点击右上角「新增」添加商品")
            }
        } else {
            products
                .sortedWith(compareBy<ProductEntity> { if (it.status == "active") 0 else 1 }.thenByDescending { it.createdAt })
                .forEach { p ->
                    Box(modifier = Modifier.fillMaxWidth()) {
                        ProductCard(product = p, onLongPress = { menuForId = p.id })
                        // 零尺寸锚点贴在卡片右上角：竖向菜单从卡片右侧下方展开（越界自动回收到屏内）
                        Box(modifier = Modifier.align(Alignment.TopEnd)) {
                            ProductMenu(
                                expanded = menuForId == p.id,
                                product = p,
                                enabled = online && busyProductId == null,
                                busy = busyProductId == p.id,
                                onDismiss = { if (menuForId == p.id) menuForId = null },
                                onEdit = { menuForId = null; editingProduct = p; editorOpen = true },
                                onToggle = { menuForId = null; toggleStatus(p) },
                                onDelete = { menuForId = null; deleteTarget = p },
                            )
                        }
                    }
                    Spacer(Modifier.height(PiggySpace.S10))
                }
        }
        Spacer(Modifier.height(PiggySpace.S80))
    }

    if (editorOpen) {
        ProductEditorDialog(
            graph = graph,
            product = editingProduct,
            online = online,
            onDismiss = { editorOpen = false; editingProduct = null },
            onSaved = {
                editorOpen = false
                editingProduct = null
                actionError = null
                graph.sync.triggerSync()
            },
        )
    }

    deleteTarget?.let { p ->
        PiggyDialog(title = "删除商品", onDismiss = { deleteTarget = null }) {
            Text(
                "确认删除「${p.name}」？删除后不可恢复；已提交的兑换申请仍会保留在审核记录里。",
                color = PiggyColors.textSecondary,
                fontSize = PiggyFontSize.sm,
                lineHeight = 21.sp,
            )
            Spacer(Modifier.height(PiggySpace.S16))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                GradientButton("取消", { deleteTarget = null }, Modifier.weight(1f), kind = BtnKind.Ghost)
                GradientButton(
                    "确认删除",
                    { deleteProduct(p) },
                    Modifier.weight(1f),
                    enabled = online && busyProductId == null,
                    kind = BtnKind.Danger,
                )
            }
        }
    }

    if (rateOpen) {
        CashRateDialog(
            graph = graph,
            current = rate,
            online = online,
            onDismiss = { rateOpen = false },
            onSaved = {
                rateOpen = false
                actionError = null
                graph.sync.triggerSync()
            },
        )
    }
}

@Composable
private fun ProductCard(product: ProductEntity, onLongPress: () -> Unit) {
    val off = product.status != "active"
    GlassCard(modifier = Modifier.fillMaxWidth(), onLongClick = onLongPress) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.alpha(if (off) 0.6f else 1f)) {
                CategoryIcon(product.icon, size = 42.dp)
            }
            Spacer(Modifier.width(PiggySpace.S12))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        product.name,
                        color = if (off) PiggyColors.textMuted else PiggyColors.textPrimary,
                        fontSize = PiggyFontSize.md,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (off) {
                        Spacer(Modifier.width(PiggySpace.S6))
                        StatusBadge("inactive", "已下架")
                    }
                }
                Spacer(Modifier.height(PiggySpace.S4))
                Text(
                    if (product.stock < 0) "库存不限" else "库存 ${product.stock}",
                    color = if (product.stock in 0..3) PiggyColors.textOnRed else PiggyColors.textMuted,
                    fontSize = PiggyFontSize.xs,
                    lineHeight = 18.sp,
                )
            }
            Spacer(Modifier.width(PiggySpace.S8))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "${product.cost}",
                    color = if (off) PiggyColors.textMuted else PiggyColors.textOnOrange,
                    fontSize = PiggyFontSize.lg,
                    lineHeight = 28.sp,
                    fontFamily = PiggyFonts.Display,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(PiggySpace.S2))
                Text("分", color = PiggyColors.textMuted, fontSize = PiggyFontSize.xs, modifier = Modifier.padding(bottom = PiggySpace.S2))
            }
        }
    }
}

/**
 * 商品长按菜单（对齐 Web parent/Shop.vue 的竖三点下拉菜单）：竖向三项——编辑 / 上架或下架 / 删除。
 * 白玻璃底 + 圆角 + 暖阴影，与弹窗同一套观感；离线或处理中时各项置灰不可点。
 */
@Composable
private fun ProductMenu(
    expanded: Boolean,
    product: ProductEntity,
    enabled: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val off = product.status != "active"
    val shape = RoundedCornerShape(PiggyRadius.md)
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.width(168.dp),
        shape = shape,
        containerColor = Color(0xF7FFFFFF),
        tonalElevation = 0.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, PiggyColors.glassBorder),
    ) {
        ShopMenuItem(
            icon = PiggyIcons.Edit,
            label = "编辑",
            enabled = enabled,
            onClick = onEdit,
        )
        ShopMenuItem(
            icon = if (off) PiggyIcons.Visibility else PiggyIcons.VisibilityOff,
            label = if (off) "上架" else "下架",
            enabled = enabled,
            onClick = onToggle,
        )
        Box(
            modifier = Modifier
                .padding(horizontal = PiggySpace.S12, vertical = PiggySpace.S4)
                .fillMaxWidth()
                .height(1.dp)
                .background(PiggyColors.glassBorder),
        )
        ShopMenuItem(
            icon = PiggyIcons.Delete,
            label = if (busy) "删除中…" else "删除",
            enabled = enabled,
            danger = true,
            onClick = onDelete,
        )
    }
}

/** 菜单项：≥48dp 行高、左图标右文字，删除项用警示红 */
@Composable
private fun ShopMenuItem(
    icon: Int,
    label: String,
    enabled: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val fg = when {
        danger -> PiggyColors.textOnRed
        else -> PiggyColors.textPrimary
    }
    val iconTint = when {
        danger -> PiggyColors.textOnRed
        else -> PiggyColors.textSecondary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = PiggySpace.S16, vertical = PiggySpace.S12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PiggyIcon(icon, contentDescription = null, size = 20.dp, tint = iconTint)
        Spacer(Modifier.width(PiggySpace.S12))
        Text(label, color = fg, fontSize = PiggyFontSize.sm, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
    }
}

/** 新增 / 编辑商品弹窗（对齐 Web ProductEditor.vue：分类图标九宫格 + 名称 + 积分 + 不限库存） */
@Composable
private fun ProductEditorDialog(
    graph: AppGraph,
    product: ProductEntity?,
    online: Boolean,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val isEdit = product != null
    var icon by remember { mutableStateOf(product?.icon?.takeIf { k -> PRODUCT_CATEGORIES.any { it.first == k } } ?: "gift") }
    var name by remember { mutableStateOf(product?.name ?: "") }
    var costText by remember { mutableStateOf((product?.cost ?: 20).toString()) }
    var unlimited by remember { mutableStateOf(product == null || product.stock < 0) }
    var stockText by remember {
        mutableStateOf(if (product != null && product.stock >= 0) product.stock.toString() else "5")
    }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun save() {
        if (saving) return
        if (!online) {
            error = "需要连接服务器才能保存商品"
            return
        }
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            error = "请输入商品名称"
            return
        }
        if (trimmedName.length > 50) {
            error = "商品名称最多 50 个字"
            return
        }
        val cost = costText.trim().toIntOrNull()
        if (cost == null || cost <= 0 || cost > 99999) {
            error = "所需积分需为 1–99999 的整数"
            return
        }
        val stock = if (unlimited) -1 else stockText.trim().toIntOrNull()
        if (!unlimited && (stock == null || stock < 0 || stock > 99999)) {
            error = "库存需为 0–99999 的整数"
            return
        }
        saving = true
        error = null
        val payload = JSONObject()
            .put("name", trimmedName)
            .put("cost", cost)
            .put("stock", if (unlimited) -1 else stock!!)
            .put("icon", icon)
        scope.launch {
            val result: ApiResult<*> = if (isEdit) {
                val id = product!!.id
                authedCall(graph.api, graph.session) { b, t -> graph.api.updateProduct(b, t, id, payload) }
            } else {
                // 新增默认上架，与 Web ProductEditor（不传 status → 服务端默认 active）一致
                authedCall(graph.api, graph.session) { b, t -> graph.api.createProduct(b, t, payload) }
            }
            saving = false
            when (result) {
                is ApiResult.Ok -> onSaved()
                is ApiResult.HttpError -> error = productError(result, if (isEdit) "保存失败" else "新增失败")
                is ApiResult.NetError -> error = "连不上服务器，请回家连上 NAS 后再试"
            }
        }
    }

    PiggyDialog(title = if (isEdit) "编辑商品" else "新增商品", onDismiss = onDismiss) {
        FieldLabel("分类图标")
        Spacer(Modifier.height(PiggySpace.S8))
        ProductIconGrid(selected = icon, onSelect = { icon = it; error = null })

        Spacer(Modifier.height(PiggySpace.S14))
        FieldLabel("商品名称")
        Spacer(Modifier.height(PiggySpace.S6))
        PiggyTextField(
            value = name,
            onValueChange = { if (it.length <= 50) { name = it; error = null } },
            placeholder = "如：冰淇淋一次",
        )

        Spacer(Modifier.height(PiggySpace.S14))
        FieldLabel("所需积分")
        Spacer(Modifier.height(PiggySpace.S6))
        PiggyTextField(
            value = costText,
            onValueChange = { s -> costText = s.filter(Char::isDigit).take(5); error = null },
            placeholder = "20",
            keyboardType = KeyboardType.Number,
        )

        Spacer(Modifier.height(PiggySpace.S14))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(PiggyRadius.xs))
                .clickable {
                    unlimited = !unlimited
                    if (!unlimited && (stockText.isBlank() || stockText == "-1")) stockText = "5"
                    error = null
                }
                .padding(vertical = PiggySpace.S8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ShopCheckMark(checked = unlimited)
            Spacer(Modifier.width(PiggySpace.S8))
            Text("不限库存", color = PiggyColors.textSecondary, fontSize = PiggyFontSize.sm, fontWeight = FontWeight.Medium)
        }
        if (!unlimited) {
            Spacer(Modifier.height(PiggySpace.S6))
            PiggyTextField(
                value = stockText,
                onValueChange = { s -> stockText = s.filter(Char::isDigit).take(5); error = null },
                placeholder = "库存数量",
                keyboardType = KeyboardType.Number,
            )
            Spacer(Modifier.height(PiggySpace.S6))
            HintText("库存减到 0 后，小朋友就不能再兑换这件商品；可以随时回来补货。")
        }

        error?.let {
            Spacer(Modifier.height(PiggySpace.S10))
            Text(it, color = PiggyColors.textOnRed, fontSize = PiggyFontSize.sm, lineHeight = 21.sp)
        }

        Spacer(Modifier.height(PiggySpace.S16))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
            GradientButton("取消", onDismiss, Modifier.weight(1f), enabled = !saving, kind = BtnKind.Ghost)
            GradientButton(
                if (saving) "保存中…" else "保存",
                { save() },
                Modifier.weight(1f),
                enabled = !saving && online,
                kind = BtnKind.Primary,
            )
        }
    }
}

/** 分类图标选择网格：每行 4 个，选中项浅黄底 + 黄描边（对齐 Web ProductEditor `.icon-grid`） */
@Composable
private fun ProductIconGrid(selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
        PRODUCT_CATEGORIES.chunked(4).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
                row.forEach { (key, label) ->
                    val active = key == selected
                    val shape = RoundedCornerShape(PiggyRadius.sm)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(shape)
                            .background(if (active) PiggyColors.accentYellow.copy(alpha = 0.18f) else PiggyColors.glassBg, shape)
                            .border(
                                width = if (active) 2.dp else 1.dp,
                                color = if (active) PiggyColors.accentYellow else PiggyColors.glassBorder,
                                shape = shape,
                            )
                            .clickable { onSelect(key) }
                            .padding(vertical = PiggySpace.S8),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CategoryIcon(key, size = 40.dp)
                        Spacer(Modifier.height(PiggySpace.S4))
                        Text(
                            label,
                            color = if (active) PiggyColors.textOnYellow else PiggyColors.textSecondary,
                            fontSize = PiggyFontSize.xs,
                            lineHeight = 18.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

/** 兑换比例设置弹窗（对齐 Web parent/Shop.vue 的「兑换比例设置」Modal） */
@Composable
private fun CashRateDialog(
    graph: AppGraph,
    current: Int,
    online: Boolean,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var rateText by remember { mutableStateOf(current.toString()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val parsed = rateText.trim().toIntOrNull()
    val valid = parsed != null && parsed > 0

    fun save() {
        if (saving) return
        if (!online) {
            error = "需要连接服务器才能修改兑换比例"
            return
        }
        if (!valid) {
            error = "汇率必须是正整数"
            return
        }
        saving = true
        error = null
        scope.launch {
            val r = authedCall(graph.api, graph.session) { b, t -> graph.api.setCashRate(b, t, parsed!!) }
            saving = false
            when (r) {
                is ApiResult.Ok -> onSaved()
                is ApiResult.HttpError -> error = productError(r, "保存失败")
                is ApiResult.NetError -> error = "连不上服务器，请回家连上 NAS 后再试"
            }
        }
    }

    PiggyDialog(title = "兑换比例设置", onDismiss = onDismiss) {
        if (!online) {
            ShopBubble("当前离线", "可查看当前比例；修改需要连接家里的 NAS 后才能操作。")
            Spacer(Modifier.height(PiggySpace.S12))
        }
        Text("设置多少积分兑换 1 元", color = PiggyColors.textSecondary, fontSize = PiggyFontSize.sm, lineHeight = 21.sp)
        Spacer(Modifier.height(PiggySpace.S10))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.width(104.dp)) {
                PiggyTextField(
                    value = rateText,
                    onValueChange = { s -> rateText = s.filter(Char::isDigit).take(5); error = null },
                    placeholder = "10",
                    keyboardType = KeyboardType.Number,
                )
            }
            Spacer(Modifier.width(PiggySpace.S8))
            Text("积分 = 1 元", color = PiggyColors.textMuted, fontSize = PiggyFontSize.sm)
        }
        Spacer(Modifier.height(PiggySpace.S10))
        val previewShape = RoundedCornerShape(PiggyRadius.sm)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(previewShape)
                .background(PiggyColors.glassBg, previewShape)
                .padding(horizontal = PiggySpace.S12, vertical = PiggySpace.S10),
        ) {
            Text(
                if (valid) "预览：${parsed} 积分可兑 ${String.format(Locale.US, "%.2f", 1.0 / parsed!!)} 元" else "请输入正整数积分",
                color = if (valid) PiggyColors.textSecondary else PiggyColors.textOnRed,
                fontSize = PiggyFontSize.sm,
                lineHeight = 21.sp,
            )
        }

        error?.let {
            Spacer(Modifier.height(PiggySpace.S10))
            Text(it, color = PiggyColors.textOnRed, fontSize = PiggyFontSize.sm, lineHeight = 21.sp)
        }

        Spacer(Modifier.height(PiggySpace.S16))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PiggySpace.S8)) {
            GradientButton("取消", onDismiss, Modifier.weight(1f), enabled = !saving, kind = BtnKind.Ghost)
            GradientButton(
                if (saving) "保存中…" else "保存",
                { save() },
                Modifier.weight(1f),
                enabled = !saving && online && valid,
                kind = BtnKind.Primary,
            )
        }
    }
}

@Composable
private fun ShopCheckMark(checked: Boolean) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .width(20.dp)
            .height(20.dp)
            .clip(shape)
            .background(if (checked) PiggyColors.accentOrange else PiggyColors.glassBg, shape)
            .border(1.dp, if (checked) PiggyColors.accentOrange else PiggyColors.glassBorder, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) PiggyIcon(PiggyIcons.Check, size = 14.dp, tint = PiggyColors.white)
    }
}

@Composable
private fun ShopBubble(title: String, text: String) {
    val shape = RoundedCornerShape(PiggyRadius.sm)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(PiggyColors.accentYellow.copy(alpha = 0.18f), shape)
            .border(1.dp, PiggyColors.accentYellow.copy(alpha = 0.6f), shape)
            .padding(horizontal = PiggySpace.S12, vertical = PiggySpace.S8),
    ) {
        Text(title, color = PiggyColors.textOnYellow, fontSize = PiggyFontSize.sm, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(PiggySpace.S2))
        Text(text, color = PiggyColors.textSecondary, fontSize = PiggyFontSize.xs, lineHeight = 18.sp)
    }
}

private fun productError(r: ApiResult.HttpError, fallback: String): String = when (r.error) {
    "invalid_input" -> "信息格式不对，请检查名称 / 积分 / 库存"
    "not_found" -> "商品不存在，可能已被删除"
    else -> r.message ?: "$fallback（${r.status}）"
}
