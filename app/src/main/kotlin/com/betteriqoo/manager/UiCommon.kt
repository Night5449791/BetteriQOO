package com.betteriqoo.manager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Page padding matching KernelSU's Miuix pages: 12dp horizontal, 12dp top, extra bottom. */
@Composable
internal fun screenPadding(
    padding: PaddingValues,
    topExtra: Dp = 12.dp,
    bottomExtra: Dp = 24.dp,
): PaddingValues {
    val layoutDirection = LocalLayoutDirection.current
    return PaddingValues(
        start = padding.calculateStartPadding(layoutDirection) + 12.dp,
        end = padding.calculateEndPadding(layoutDirection) + 12.dp,
        top = padding.calculateTopPadding() + topExtra,
        bottom = padding.calculateBottomPadding() + bottomExtra,
    )
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    SmallTitle(
        text = text,
        modifier = modifier,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    )
}

@Composable
internal fun isMiuixDark(): Boolean =
    MiuixTheme.colorScheme.background.luminance() < 0.5f

@Composable
internal fun MetricCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Text(
            text = value,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurfaceContainer,
        )
    }
}

@Composable
internal fun RecentOutputSection(label: String, output: String) {
    val preview = remember(output) {
        val trimmed = output.trim()
        when {
            trimmed.isEmpty() -> "暂无输出，执行操作后会显示在这里。"
            else -> {
                val lines = trimmed.lines()
                val tail = if (lines.size > 8) lines.takeLast(8).joinToString("\n") else trimmed
                if (tail.length > 1200) "…" + tail.takeLast(1200) else tail
            }
        }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionTitle("最近输出")
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(16.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (label.isNotBlank()) {
                    Text(
                        text = label,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                SelectionContainer {
                    Text(
                        text = preview,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        }
    }
}

/** Light/dark helper colors for hero cards that stay stable across Miuix themes. */
internal object HeroColors {
    val LightGreen = Color(0xFFDFFAE4)
    val DarkGreen = Color(0xFF1A3825)
    val LightRed = Color(0xFFFFE7E5)
    val DarkRed = Color(0xFF3A1512)
}
