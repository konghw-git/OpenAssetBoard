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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.assetboard.R

/**
 * Dedicated editorial palette for the 日盈 AI tab ("松烟鎏金 · Pine & Warm Gold"),
 * inspired by modern web AI workspaces (Claude / Gemini / ChatGPT / Cherry Studio) while
 * anchored in Gain's signature deep pine-emerald + warm sunrise-gold app icon:
 * - Warm porcelain / obsidian reading canvas (no muddy monochrome green wash)
 * - High-contrast deep pine-emerald User bubbles
 * - Distinct slate-indigo Thinking/Reasoning cards with vertical accent bar
 * - Crisp elevated Model Reply cards with warm hairline borders and clean typography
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
    canvas = Color(0xFFF6F5F0),
    orbGold = Color(0x26E6B55E),
    orbPine = Color(0x161B5E4E),
    orbIndigo = Color(0x125A62B8),
    userBubbleStart = Color(0xFF1A5A4B),
    userBubbleEnd = Color(0xFF113F34),
    userText = Color(0xFFFFFFFF),
    userMeta = Color(0xCCD9EFE7),
    replyCard = Color(0xFFFFFFFF),
    replyBorder = Color(0xFFE6E3DA),
    replyShadow = Color(0x0D141816),
    replyText = Color(0xFF181C1A),
    thinkingCard = Color(0xFFF2F3FA),
    thinkingHeader = Color(0xFFE9EBF7),
    thinkingBorder = Color(0xFFDDDFEF),
    thinkingAccent = Color(0xFF535BB0),
    thinkingText = Color(0xFF434768),
    thinkingMuted = Color(0xFF6B7094),
    codeBg = Color(0xFFF3F2EC),
    codeHeader = Color(0xFFE9E6DD),
    quoteBg = Color(0xFFF7F6F0),
    quoteBar = Color(0xFFC28A32),
    composerFill = Color(0xFFFFFFFF),
    composerBorder = Color(0xFFE1DDD2),
    composerFocusBorder = Color(0xFF185546),
    pillFill = Color(0xF5FFFFFF),
    pillBorder = Color(0xFFE4E0D5),
    pillActiveFill = Color(0xFFE6F2ED),
    pillActiveBorder = Color(0xFF9AC9B8),
    pillActiveText = Color(0xFF12463A),
    brandGold = Color(0xFFC28A32),
    brandEmerald = Color(0xFF155042),
    actionMuted = Color(0xFF636A66),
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
    canvas = Color(0xFF0E1211),
    orbGold = Color(0x1EE8BC6B),
    orbPine = Color(0x2223705C),
    orbIndigo = Color(0x1A6870D4),
    userBubbleStart = Color(0xFF1F6E5B),
    userBubbleEnd = Color(0xFF154F41),
    userText = Color(0xFFF7FBF9),
    userMeta = Color(0xCCBFE5D9),
    replyCard = Color(0xFF161C1A),
    replyBorder = Color(0xFF26302D),
    replyShadow = Color(0x33000000),
    replyText = Color(0xFFEEF3F0),
    thinkingCard = Color(0xFF181B29),
    thinkingHeader = Color(0xFF1F2336),
    thinkingBorder = Color(0xFF2D324C),
    thinkingAccent = Color(0xFF949BF5),
    thinkingText = Color(0xFFBFC4E0),
    thinkingMuted = Color(0xFF8C91B3),
    codeBg = Color(0xFF1C2421),
    codeHeader = Color(0xFF232D29),
    quoteBg = Color(0xFF1B2320),
    quoteBar = Color(0xFFE8BC6B),
    composerFill = Color(0xFF1A211F),
    composerBorder = Color(0xFF2D3834),
    composerFocusBorder = Color(0xFF6CD4B5),
    pillFill = Color(0xEE1B2320),
    pillBorder = Color(0xFF2B3632),
    pillActiveFill = Color(0xFF1B3A31),
    pillActiveBorder = Color(0xFF397260),
    pillActiveText = Color(0xFF8BE2C8),
    brandGold = Color(0xFFE8BC6B),
    brandEmerald = Color(0xFF6CD4B5),
    actionMuted = Color(0xFF93A19A),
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

/** Refined editorial AI canvas with restrained pine-emerald, champagne-gold, and twilight-indigo ambient glow. */
@Composable
internal fun AssistantCanvas(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val pal = assistantPalette
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(pal.canvas, size = Size(size.width, size.height))
                if (size.width <= 0f || size.height <= 0f) return@drawBehind
                fun glow(color: Color, x: Float, y: Float, r: Float) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to color,
                            0.55f to color.copy(alpha = color.alpha * 0.45f),
                            1f to Color.Transparent,
                            center = Offset(x, y),
                            radius = r,
                        ),
                        radius = r,
                        center = Offset(x, y),
                    )
                }
                glow(pal.orbGold, size.width * 0.88f, size.height * 0.08f, size.width * 0.72f)
                glow(pal.orbPine, size.width * 0.10f, size.height * 0.14f, size.width * 0.68f)
                glow(pal.orbIndigo, size.width * 0.12f, size.height * 0.72f, size.width * 0.60f)
            },
        content = { content() },
    )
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
