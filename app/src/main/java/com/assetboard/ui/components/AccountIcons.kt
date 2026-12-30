package com.assetboard.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.CurrencyBitcoin
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.assetboard.R
import com.assetboard.data.Account
import com.assetboard.data.AccountGroup
import com.assetboard.data.AccountKind
import com.assetboard.ui.theme.NumberStyle

/**
 * Which picture an account gets. Brands come from the institutions' own marks; the name is
 * matched before the institution, so 余额宝 and 花呗 (both 支付宝) keep their own marks.
 */
object AccountIcons {
    enum class Fit {
        /** Artwork that is a whole square icon: fills the tile. */
        FILL,
        /** A logo on transparent ground: centered on a light frost tile. */
        MARK,
    }

    data class Brand(@DrawableRes val res: Int, val fit: Fit)

    /** One choice in the account's icon picker. [key] is what [Account.icon] stores. */
    data class Option(val key: String, val label: String, val vector: ImageVector)

    /**
     * The icons an account can wear instead of the automatic mark. Keys persist in the database
     * and in backups, so they never change; [label] is the picker's accessibility name.
     */
    val options: List<Option> = listOf(
        Option("wallet", "钱包", Icons.Rounded.AccountBalanceWallet),
        Option("card", "银行卡", Icons.Rounded.CreditCard),
        Option("bank", "银行", Icons.Rounded.AccountBalance),
        Option("savings", "储蓄", Icons.Rounded.Savings),
        Option("invest", "投资", Icons.AutoMirrored.Rounded.ShowChart),
        Option("trend", "趋势", Icons.AutoMirrored.Rounded.TrendingUp),
        Option("stock", "证券", Icons.Rounded.CandlestickChart),
        Option("pie", "理财", Icons.Rounded.PieChart),
        Option("cash", "现金", Icons.Rounded.Payments),
        Option("coin", "金币", Icons.Rounded.MonetizationOn),
        Option("vault", "定期", Icons.Rounded.Lock),
        Option("pay", "支付", Icons.Rounded.QrCodeScanner),
        Option("bag", "消费", Icons.Rounded.ShoppingBag),
        Option("food", "餐饮", Icons.Rounded.Restaurant),
        Option("coffee", "日常", Icons.Rounded.LocalCafe),
        Option("work", "薪资", Icons.Rounded.Work),
        Option("home", "房子", Icons.Rounded.Home),
        Option("car", "车", Icons.Rounded.DirectionsCar),
        Option("travel", "旅行", Icons.Rounded.Flight),
        Option("education", "教育", Icons.Rounded.School),
        Option("medical", "医疗", Icons.Rounded.LocalHospital),
        Option("insurance", "保险", Icons.Rounded.Shield),
        Option("gold", "黄金", Icons.Rounded.Diamond),
        Option("digital", "数字资产", Icons.Rounded.CurrencyBitcoin),
        Option("gift", "红包", Icons.Rounded.Redeem),
        Option("family", "家庭", Icons.Rounded.Favorite),
        Option("rocket", "梦想", Icons.Rounded.RocketLaunch),
        Option("other", "其他", Icons.Rounded.Star),
    )

    /** The icon stored under [key], or null when the account follows its name. */
    fun vectorOf(key: String?): ImageVector? = options.firstOrNull { it.key == key }?.vector

    private class Rule(val keys: List<String>, val brand: Brand, val investmentOnly: Boolean = false)

    private fun rule(vararg keys: String, res: Int, fit: Fit, investmentOnly: Boolean = false) =
        Rule(keys.toList(), Brand(res, fit), investmentOnly)

    // Most specific first: a product before the company behind it.
    private val rules = listOf(
        rule("花呗", res = R.drawable.brand_huabei, fit = Fit.MARK),
        rule("余额宝", res = R.drawable.brand_yuebao, fit = Fit.MARK),
        rule("白条", "京东", res = R.drawable.brand_jdjr, fit = Fit.FILL),
        rule("抖音", res = R.drawable.brand_douyin, fit = Fit.FILL),
        rule("美团", res = R.drawable.brand_meituan, fit = Fit.FILL),
        rule("微信", "零钱通", res = R.drawable.brand_weixinpay, fit = Fit.FILL),
        rule("支付宝", res = R.drawable.brand_zhifubao, fit = Fit.MARK),
        rule("农行", "农业银行", res = R.drawable.brand_abc, fit = Fit.MARK),
        rule("邮储", "邮政", res = R.drawable.brand_psbc, fit = Fit.MARK),
        rule("宁波银行", res = R.drawable.brand_nbcb, fit = Fit.MARK),
        rule("招商银行", "招行", res = R.drawable.brand_cmb, fit = Fit.MARK),
        rule("招商", res = R.drawable.brand_cmfund, fit = Fit.FILL, investmentOnly = true),
        rule("兴业银行", res = R.drawable.brand_cib, fit = Fit.MARK),
        rule("兴证", "兴全", res = R.drawable.brand_xqfund, fit = Fit.FILL),
        rule("SJTU", "交大", "交通大学", res = R.drawable.brand_sjtu, fit = Fit.MARK),
    )

    fun brandOf(a: Account): Brand? {
        val investment = a.kind == AccountKind.INVESTMENT
        fun match(text: String?): Brand? = text?.let { t ->
            rules.firstOrNull { r -> (!r.investmentOnly || investment) && r.keys.any { t.contains(it, ignoreCase = true) } }?.brand
        }
        return match(a.name) ?: match(a.institution)
    }

    /** The user's icon first; otherwise a drawn symbol matched by name/kind, with a clean fallback. */
    fun glyphOf(a: Account): ImageVector = vectorOf(a.icon) ?: when {
        "现金" in a.name -> Icons.Rounded.Payments
        listOf("贷款", "助学", "学贷").any { it in a.name } -> Icons.Rounded.School
        listOf("信用卡", "月付", "分期", "白条", "花呗").any { it in a.name } -> Icons.Rounded.CreditCard
        listOf("储蓄", "存折", "定期", "存款").any { it in a.name } -> Icons.Rounded.Savings
        listOf("基金", "股票", "债券", "理财", "证券").any { it in a.name } || a.kind == AccountKind.INVESTMENT -> Icons.AutoMirrored.Rounded.TrendingUp
        listOf("钱包", "零钱", "支付").any { it in a.name } -> Icons.Rounded.AccountBalanceWallet
        listOf("银行", "卡").any { it in a.name } -> Icons.Rounded.AccountBalance
        listOf("黄金", "金条", "贵金属").any { it in a.name } -> Icons.Rounded.Diamond
        else -> Icons.Rounded.AccountBalanceWallet
    }

    /** Smart default vector for an [AccountGroup], overridden whenever the user picks a custom icon. */
    fun groupGlyphOf(g: AccountGroup, customKey: String? = null): ImageVector = vectorOf(customKey) ?: when {
        g.id == "default-cash" || "现金" in g.name -> Icons.Rounded.Payments
        g.id == "default-savings" || "储蓄" in g.name || "银行" in g.name -> Icons.Rounded.Savings
        g.id == "default-virtual" || "虚拟" in g.name || "钱包" in g.name || "支付" in g.name -> Icons.Rounded.AccountBalanceWallet
        g.id == "default-investment" || "投资" in g.name || "理财" in g.name || "基金" in g.name || "股" in g.name -> Icons.AutoMirrored.Rounded.TrendingUp
        g.isLiability || "负债" in g.name || "信用" in g.name || "借" in g.name || "贷" in g.name -> Icons.Rounded.CreditCard
        "房" in g.name -> Icons.Rounded.Home
        "车" in g.name -> Icons.Rounded.DirectionsCar
        "旅" in g.name || "出行" in g.name -> Icons.Rounded.Flight
        "金" in g.name -> Icons.Rounded.Diamond
        "学" in g.name || "教" in g.name -> Icons.Rounded.School
        "医" in g.name || "健" in g.name -> Icons.Rounded.LocalHospital
        "保" in g.name -> Icons.Rounded.Shield
        "礼" in g.name || "红" in g.name -> Icons.Rounded.Redeem
        "饮" in g.name || "食" in g.name -> Icons.Rounded.Restaurant
        else -> Icons.Rounded.AccountBalance
    }

    /** "农行①" → "1": accounts at the same institution keep apart by their number. */
    fun badgeOf(a: Account): String? {
        val last = a.name.trim().lastOrNull() ?: return null
        return if (last in '①'..'⑳') (last - '①' + 1).toString() else null
    }
}

private val grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/**
 * The account's tile: the institution's mark when it has one, else a symbol tinted by its group
 * color. In dark mode [AccountIcons.Fit.MARK] uses a calm mineral frost tile instead of glaring white.
 */
@Composable
fun AccountAvatar(account: Account, color: Color, modifier: Modifier = Modifier, size: Dp = 40.dp, muted: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val tint = if (muted) cs.onSurfaceVariant else color
    val shape = RoundedCornerShape(size * 0.3f)
    // A picked icon replaces the automatic brand and glyph, but the number badge still applies.
    val custom = AccountIcons.vectorOf(account.icon)
    val brand = if (custom == null) AccountIcons.brandOf(account) else null
    Box(modifier.size(size)) {
        val tile = Modifier.size(size).clip(shape)
        when {
            brand?.fit == AccountIcons.Fit.FILL -> Image(
                painterResource(brand.res),
                null,
                contentScale = ContentScale.Crop,
                colorFilter = if (muted) grayscale else null,
                modifier = tile.alpha(if (muted) 0.55f else 1f),
            )
            brand != null -> {
                // Dark mode softens the mark well into a muted slate-sage capsule instead of a glaring white block.
                val markBg = if (dark) Color(0xFF283832) else Color.White
                val markBorder = if (dark) Color(0x33FFFFFF) else cs.outlineVariant.copy(alpha = 0.7f)
                val innerPad = if (dark) size * 0.08f else size * 0.06f
                Box(
                    tile
                        .background(markBg)
                        .border(0.85.dp, markBorder, shape)
                        .alpha(if (muted) 0.55f else 1f),
                    contentAlignment = Alignment.Center,
                ) {
                    if (dark) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .padding(2.5.dp)
                                .clip(RoundedCornerShape((size * 0.22f).coerceAtLeast(4.dp)))
                                .background(Color(0xD9D4E0DB)),
                        )
                    }
                    // The marks carry their own margin of about a sixth per side; this takes most of it back.
                    Image(
                        painterResource(brand.res),
                        null,
                        colorFilter = if (muted) grayscale else null,
                        modifier = Modifier.padding(innerPad).graphicsLayer { scaleX = 1.08f; scaleY = 1.08f },
                    )
                }
            }
            else -> StyledIconTile(
                icon = AccountIcons.glyphOf(account),
                color = tint,
                size = size,
                muted = muted,
            )
        }
        AccountIcons.badgeOf(account)?.let { n ->
            val d = (size * 0.46f).coerceAtLeast(16.dp)
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(d * 0.22f, d * 0.22f)
                    .size(d)
                    .clip(CircleShape)
                    .background(cs.surfaceContainer)
                    .padding(1.2.dp)
                    .clip(CircleShape)
                    .background(tint),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    n,
                    color = contrastingInkOn(tint),
                    style = NumberStyle,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    lineHeight = 11.sp,
                )
            }
        }
    }
}

/**
 * Glossy gradient squircle icon tile used for account groups and non-brand accounts: rich diagonal
 * color fill, subtle specular upper bevel rim and high-contrast glyph calibrated via [contrastingInkOn].
 */
@Composable
fun StyledIconTile(
    icon: ImageVector,
    color: Color,
    size: Dp = 32.dp,
    muted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(size * 0.30f)
    if (muted) {
        Box(
            modifier.size(size).clip(shape).background(cs.onSurfaceVariant.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(size * 0.54f))
        }
        return
    }
    val top = lerp(color, Color.White, 0.20f)
    val bottom = lerp(color, Color.Black, 0.16f)
    val fg = contrastingInkOn(color)
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(Brush.linearGradient(listOf(top, color, bottom)))
            .border(
                width = 0.85.dp,
                brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.48f), Color.White.copy(alpha = 0.06f))),
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(size * 0.54f))
    }
}

/** Account group glossy icon tile: custom icon override when set, otherwise a smart default glyph. */
@Composable
fun GroupAvatar(
    group: AccountGroup,
    customIconKey: String?,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
) {
    StyledIconTile(
        icon = AccountIcons.groupGlyphOf(group, customIconKey),
        color = color,
        size = size,
        modifier = modifier,
    )
}

/** Shared curated icon picker grid (Auto + 28 glossy candidate icons) for both accounts and groups. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CuratedIconPicker(
    selected: String?,
    tint: Color,
    onPick: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(13.dp)
    val selectedInk = contrastingInkOn(tint)
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        @Composable
        fun choice(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
            val source = remember { MutableInteractionSource() }
            val top = lerp(tint, Color.White, 0.18f)
            val bottom = lerp(tint, Color.Black, 0.14f)
            val iconTint by animateColorAsState(
                if (on) selectedInk else cs.onSurfaceVariant,
                tween(Motion.SHORT),
                label = "curatedIconTint",
            )
            Box(
                Modifier
                    .size(48.dp)
                    .clip(shape)
                    .clickable(
                        interactionSource = source,
                        indication = LocalIndication.current,
                        role = Role.RadioButton,
                        onClick = onClick,
                    )
                    .semantics {
                        contentDescription = label
                        this.selected = on
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .pressScale(source, 0.92f)
                        .clip(shape)
                        .then(
                            if (on) {
                                Modifier
                                    .background(Brush.linearGradient(listOf(top, tint, bottom)))
                                    .border(1.dp, Color.White.copy(alpha = 0.45f), shape)
                            } else {
                                Modifier
                                    .background(cs.onSurface.copy(alpha = 0.055f))
                                    .border(0.6.dp, cs.outlineVariant.copy(alpha = 0.55f), shape)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, null, tint = iconTint, modifier = Modifier.size(20.dp))
                }
            }
        }
        choice(Icons.Rounded.AutoAwesome, "自动", selected == null) { onPick(null) }
        AccountIcons.options.forEach { option ->
            choice(option.vector, option.label, selected == option.key) { onPick(option.key) }
        }
    }
}
