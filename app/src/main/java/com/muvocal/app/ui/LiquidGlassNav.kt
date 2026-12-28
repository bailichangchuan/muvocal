package com.muvocal.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muvocal.app.R

/**
 * 液态玻璃胶囊表面：半透明渐变填充 + 顶部高光 + 渐变描边 + 柔和投影。
 * 仅用于普通安卓模式（电视/墨水屏使用各自独立界面）。
 */
@Composable
fun Modifier.liquidGlassSurface(shape: Shape): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val accent = colors.primary
    val shadowColor = Color.Black.copy(alpha = if (dark) 0.55f else 0.20f)
    val fill = remember(dark, accent) {
        if (dark) {
            Brush.linearGradient(
                listOf(
                    Color(0xFF3B4252).copy(alpha = 0.86f),
                    Color(0xFF222833).copy(alpha = 0.68f),
                    accent.copy(alpha = 0.20f),
                ),
            )
        } else {
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.90f),
                    Color(0xFFF3F7FD).copy(alpha = 0.66f),
                    accent.copy(alpha = 0.10f),
                ),
            )
        }
    }
    val sheen = remember(dark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (dark) 0.20f else 0.60f),
                Color.Transparent,
                Color.White.copy(alpha = if (dark) 0.05f else 0.14f),
            ),
        )
    }
    val borderBrush = remember(dark, accent) {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = if (dark) 0.45f else 0.98f),
                Color.White.copy(alpha = if (dark) 0.08f else 0.28f),
                accent.copy(alpha = 0.38f),
            ),
        )
    }
    return this
        .shadow(
            elevation = 14.dp,
            shape = shape,
            clip = false,
            ambientColor = shadowColor,
            spotColor = shadowColor,
        )
        .clip(shape)
        .background(fill)
        .background(sheen)
        .border(1.2.dp, borderBrush, shape)
}

@Composable
private fun LiquidGlassNavItem(
    destination: HyperNavDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val iconTint by animateColorAsState(
        targetValue = if (selected) colors.onPrimary else colors.onSurfaceVariant,
        animationSpec = tween(durationMillis = 220),
        label = "navIconTint",
    )
    val labelTint by animateColorAsState(
        targetValue = if (selected) colors.onPrimary else colors.onSurfaceVariant,
        animationSpec = tween(durationMillis = 220),
        label = "navLabelTint",
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = hyperNavIcon(destination),
            contentDescription = destination.label,
            tint = iconTint,
            modifier = Modifier.size(if (showLabel) 22.dp else 26.dp),
        )
        if (showLabel) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = destination.label,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = labelTint,
            )
        }
    }
}

@Composable
private fun navIndicatorFill(): Brush {
    val accent = MaterialTheme.colorScheme.primary
    return remember(accent) {
        Brush.verticalGradient(
            listOf(accent.copy(alpha = 0.96f), accent.copy(alpha = 0.72f)),
        )
    }
}

@Composable
private fun navIndicatorBorder(): Brush {
    return remember {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.58f), Color.White.copy(alpha = 0.08f)),
        )
    }
}

/** 手机/竖屏底部悬浮胶囊导航，选中高亮按钮横向滑动切换 */
@Composable
fun LiquidGlassBottomBar(
    selected: HyperNavDestination,
    onSelect: (HyperNavDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val entries = HyperNavDestination.entries
    val selectedIndex = entries.indexOf(selected).coerceAtLeast(0)
    val itemHeight = 54.dp
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, minOf(density.fontScale, 1.1f)),
    ) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .liquidGlassSurface(RoundedCornerShape(50))
                .padding(6.dp),
        ) {
            val itemWidth = maxWidth / entries.size
            val indicatorOffset by animateDpAsState(
                targetValue = itemWidth * selectedIndex,
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                label = "bottomNavIndicator",
            )
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(itemWidth)
                    .height(itemHeight)
                    .clip(RoundedCornerShape(50))
                    .background(navIndicatorFill())
                    .border(1.dp, navIndicatorBorder(), RoundedCornerShape(50)),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                entries.forEach { destination ->
                    LiquidGlassNavItem(
                        destination = destination,
                        selected = selected == destination,
                        onClick = { onSelect(destination) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

/** 平板/横屏左侧悬浮胶囊导航栏，选中高亮按钮纵向滑动切换 */
@Composable
fun LiquidGlassNavRail(
    selected: HyperNavDestination,
    onSelect: (HyperNavDestination) -> Unit,
    logoBgColor: Color,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val entries = HyperNavDestination.entries
    val selectedIndex = entries.indexOf(selected).coerceAtLeast(0)
    val itemHeight = 52.dp
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, minOf(density.fontScale, 1.1f)),
    ) {
        Column(
            modifier = modifier
                .width(72.dp)
                .liquidGlassSurface(RoundedCornerShape(38.dp))
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(logoBgColor),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = "MuVocal",
                    modifier = Modifier.requiredSize(56.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            Box(modifier = Modifier.fillMaxWidth()) {
                val indicatorOffset by animateDpAsState(
                    targetValue = itemHeight * selectedIndex,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                    label = "railNavIndicator",
                )
                Box(
                    modifier = Modifier
                        .offset(y = indicatorOffset)
                        .fillMaxWidth()
                        .height(itemHeight)
                        .clip(RoundedCornerShape(50))
                        .background(navIndicatorFill())
                        .border(1.dp, navIndicatorBorder(), RoundedCornerShape(50)),
                )
                Column(modifier = Modifier.fillMaxWidth()) {
                    entries.forEach { destination ->
                        LiquidGlassNavItem(
                            destination = destination,
                            selected = selected == destination,
                            onClick = { onSelect(destination) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(itemHeight),
                            showLabel = false,
                        )
                    }
                }
            }
        }
    }
}
