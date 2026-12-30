package com.assetboard.ui.assistant

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.assetboard.R
import com.assetboard.ui.components.AmbientPage

/**
 * Editorial palette for the 日盈 AI tab ("松烟鎏金 · Pine & Warm Gold"), unified onto the app-wide
 * [AmbientPage] canvas so swiping across all five tabs has zero background or ambient-orb seam:
 * - High-contrast deep pine-emerald User bubbles
 * - Distinct slate-indigo Thinking/Reasoning cards with vertical accent bar
 * - Crisp elevated Model Reply cards with hairline borders and clean typography
 */
@Immutable
internal data class AssistantPalette(
    val canvas: Color,
    val orbGold: Color,
    val orbPine: Color,
    val orbIndigo: Color,
    val userBubbleStart: Color,
    val userBubbleEnd: Color,
    val userText: Color,
    val userMeta: Color,
    val replyCard: Color,
    val replyBorder: Color,
    val replyShadow: Color,
    val replyText: Color,
    val thinkingCard: Color,
    val thinkingHeader: Color,
    val thinkingBorder: Color,
    val thinkingAccent: Color,
    val thinkingText: Color,
    val thinkingMuted: Color,
    val codeBg: Color,
    val codeHeader: Color,
    val quoteBg: Color,
    val quoteBar: Color,
    val composerFill: Color,
    val composerBorder: Color,
    val composerFocusBorder: Color,
    val pillFill: Color,
    val pillBorder: Color,
    val pillActiveFill: Color,
    val pillActiveBorder: Color,
    val pillActiveText: Color,
    val brandGold: Color,
    val brandEmerald: Color,
    val actionMuted: Color,
    val starterAssetBg: Color,
    val starterAssetFg: Color,
    val starterTodoBg: Color,
    val starterTodoFg: Color,
    val starterDiaryBg: Color,
    val starterDiaryFg: Color,
    val starterNoteBg: Color,
    val starterNoteFg: Color,
)

private val LightAssistantPalette = AssistantPalette(
    canvas = Color(0xFFEFF3F1),
    orbGold = Color(0x1FE6B55E),
    orbPine = Color(0x141B5E4E),
    orbIndigo = Color(0x105A62B8),
    userBubbleStart = Color(0xFF1A5A4B),
    userBubbleEnd = Color(0xFF113F34),
    userText = Color(0xFFFFFFFF),
    userMeta = Color(0xCCD9EFE7),
    replyCard = Color(0xF7FFFFFF),
    replyBorder = Color(0x2214201C),
    replyShadow = Color(0x0D141816),
    replyText = Color(0xFF14201C),
    thinkingCard = Color(0xF2F2F4FA),
    thinkingHeader = Color(0xFFE8EBF7),
    thinkingBorder = Color(0xFFDADEEF),
    thinkingAccent = Color(0xFF535BB0),
    thinkingText = Color(0xFF3E4363),
    thinkingMuted = Color(0xFF666B8F),
    codeBg = Color(0xFFF3F6F4),
    codeHeader = Color(0xFFE7ECE9),
    quoteBg = Color(0xFFF5F7F5),
    quoteBar = Color(0xFFC28A32),
    composerFill = Color(0xFAFFFFFF),
    composerBorder = Color(0x2814201C),
    composerFocusBorder = Color(0xFF1B5E4E),
    pillFill = Color(0xEBFFFFFF),
    pillBorder = Color(0x2214201C),
    pillActiveFill = Color(0xFFE2F1EB),
    pillActiveBorder = Color(0xFF8CC2B0),
    pillActiveText = Color(0xFF104639),
    brandGold = Color(0xFFC28A32),
    brandEmerald = Color(0xFF185848),
    actionMuted = Color(0xFF55665F),
    starterAssetBg = Color(0xFFFCF3E2),
    starterAssetFg = Color(0xFFB37B20),
    starterTodoBg = Color(0xFFE5F3ED),
    starterTodoFg = Color(0xFF165C4B),
    starterDiaryBg = Color(0xFFFDEDE8),
    starterDiaryFg = Color(0xFFC25838),
    starterNoteBg = Color(0xFFECEEFB),
    starterNoteFg = Color(0xFF4D56B3),
)

private val DarkAssistantPalette = AssistantPalette(
    canvas = Color(0xFF0A110F),
    orbGold = Color(0x1AE8BC6B),
    orbPine = Color(0x1F23705C),
    orbIndigo = Color(0x166870D4),
    userBubbleStart = Color(0xFF1F6E5B),
    userBubbleEnd = Color(0xFF154F41),
    userText = Color(0xFFF7FBF9),
    userMeta = Color(0xCCBFE5D9),
    replyCard = Color(0xEB15211D),
    replyBorder = Color(0x22FFFFFF),
    replyShadow = Color(0x33000000),
    replyText = Color(0xFFECF2EE),
    thinkingCard = Color(0xEB171B2A),
    thinkingHeader = Color(0xFF1F2336),
    thinkingBorder = Color(0xFF2D334E),
    thinkingAccent = Color(0xFF969DF7),
    thinkingText = Color(0xFFC2C7E3),
    thinkingMuted = Color(0xFF8E94B6),
    codeBg = Color(0xFF182420),
    codeHeader = Color(0xFF202E29),
    quoteBg = Color(0xFF16221E),
    quoteBar = Color(0xFFE8BC6B),
    composerFill = Color(0xF215221D),
    composerBorder = Color(0x26FFFFFF),
    composerFocusBorder = Color(0xFF7AD6BB),
    pillFill = Color(0xE0172520),
    pillBorder = Color(0x22FFFFFF),
    pillActiveFill = Color(0xFF1B3B32),
    pillActiveBorder = Color(0xFF3C7663),
    pillActiveText = Color(0xFF8DE4C9),
    brandGold = Color(0xFFE8BC6B),
    brandEmerald = Color(0xFF74D7BA),
    actionMuted = Color(0xFF9BB0A7),
    starterAssetBg = Color(0xFF2E2516),
    starterAssetFg = Color(0xFFECC171),
    starterTodoBg = Color(0xFF162C25),
    starterTodoFg = Color(0xFF75DCB9),
    starterDiaryBg = Color(0xFF2E1E1A),
    starterDiaryFg = Color(0xFFF29C82),
    starterNoteBg = Color(0xFF1E2136),
    starterNoteFg = Color(0xFF9DA5F7),
)

internal val assistantPalette: AssistantPalette
    @Composable @ReadOnlyComposable get() =
        if (MaterialTheme.colorScheme.background.luminance() < 0.5f) DarkAssistantPalette else LightAssistantPalette

/**
 * Unified [AmbientPage] canvas for the AI tab so all five main tabs share one continuous ambient
 * backdrop and Liquid Glass controls refract the same ambient color fields without a seam.
 */
@Composable
internal fun AssistantCanvas(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AmbientPage(modifier = modifier, content = content)
}

/** Crisp 日盈 · Gain app icon avatar for the AI assistant header and welcome emblem. */
@Composable
internal fun GainBrandAvatar(
    size: Dp,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = size * 0.28f,
    elevated: Boolean = false,
) {
    val pal = assistantPalette
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .then(if (elevated) Modifier.shadow(6.dp, shape, ambientColor = pal.brandEmerald, spotColor = pal.brandEmerald) else Modifier)
            .clip(shape)
            .border(0.75.dp, pal.brandGold.copy(alpha = 0.42f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_gain_brand_icon),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
