package com.muvocal.app.ui

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import java.util.Locale

@Volatile
var lastUserActivityAtMs: Long = System.currentTimeMillis()

val HyperGreen = Color(0xFF34C759)
val HyperPurple = Color(0xFF7C5CFF)
val HyperTeal = Color(0xFF00A89D)
val HyperPink = Color(0xFFFF4D6D)
val HyperAmber = Color(0xFFFF9F0A)

/**
 * 全屏歌词页对遥控器是否可见（供 MainActivity 拦截方向键快退/快进与返回键）。
 */
var fullPlayerVisibleForRemote by mutableStateOf(false)

/**
 * 全屏歌词页关闭回调，供 MainActivity 的 KEYCODE_BACK 直接触发而不误退出 Activity。
 */
var fullPlayerCloseActionForRemote: (() -> Unit)? = null

/**
 * 当前是否处于有效电视/大屏遥控模式（供 MainActivity 判断媒体键）。
 */
var tvModeEnabledForRemote by mutableStateOf(false)

/** 屏保等强制深色界面：强制系统栏使用浅色图标（供 Theme 设置小白条/状态栏图标颜色）。 */
var forceLightSystemBars by mutableStateOf(false)

/** 屏保显示状态、任意键退出回调与媒体键唤出控制栏回调（供 MainActivity 分发按键）。 */
var tvScreensaverVisibleForRemote by mutableStateOf(false)
var tvScreensaverDismissAction: (() -> Unit)? = null
var tvScreensaverControlsAction: (() -> Unit)? = null

/** 小米遥控器菜单键 / 设置键 / 详情页菜单回调。 */
var tvMenuKeyAction: (() -> Boolean)? = null
var tvSettingsKeyAction: (() -> Boolean)? = null
var tvFullPlayerMenuAction: (() -> Boolean)? = null
var detailQuickSettingsOpenForRemote by mutableStateOf(false)

/** 手机遥控入口与设置页焦点请求器，供遥控二维码关闭后恢复焦点。 */
var tvRemoteEntryFocusRequester: FocusRequester? = null
var tvMainPageFocusRequester: FocusRequester? = null
var tvSettingsFocusRequester: FocusRequester? = null

/** 电视端设置页打开手机遥控二维码页面的回调。 */
var tvRemoteOpenAction: (() -> Unit)? = null

/**
 * 判断当前设备是否为电视（Android TV / 小米电视 / Leanback 设备）。
 */
fun isTvDevice(context: Context): Boolean {
    val appContext = context.applicationContext
    val uiModeManager = appContext.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    val isTelevisionUi = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    val hasLeanback = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    return isTelevisionUi || hasLeanback
}

/**
 * 电视遥控器焦点高亮 Modifier：聚焦时显示半透明浅蓝高亮、3dp HyperOS 蓝边框并放大 1.03 倍。
 * 点击优先使用 focusable + clickable 的单焦点目标实现，兼容 D-pad 中心键与触摸。
 */
@Composable
fun Modifier.tvFocusable(
    shape: Shape = RoundedCornerShape(18.dp),
    onClick: (() -> Unit)? = null,
): Modifier {
    val eink = LocalEinkMode.current
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        // 墨水屏模式不做聚焦放大动画
        targetValue = if (focused && !eink) 1.03f else 1f,
        label = "tvFocusScale",
    )
    val accentColor = MaterialTheme.colorScheme.primary
    val focusBackground = if (focused && !eink) accentColor.copy(alpha = 0.20f) else Color.Transparent
    val focusBorder = if (focused) accentColor else Color.Transparent

    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .zIndex(if (focused) 1f else 0f)
        .onFocusChanged { focused = it.isFocused }
        .clip(shape)
        .background(focusBackground)
        .border(
            width = if (focused) (if (eink) 2.dp else 3.dp) else 0.dp,
            color = focusBorder,
            shape = shape,
        )
        .then(
            if (onClick != null) {
                Modifier.clickable(onClick = onClick)
            } else {
                Modifier.focusable()
            },
        )
}

/**
 * HyperOS 卡片：白底/深卡底、26dp 圆角、1dp 细描边、无厚重阴影。
 */
@Composable
fun HyperCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    focusRequester: FocusRequester? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        if (onClick != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .tvFocusable(shape = shape, onClick = onClick),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(contentPadding),
                    content = content,
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content,
            )
        }
    }
}

/**
 * HyperOS 设置行：34dp 圆角彩色图标徽章 + 16sp 主标题 + 灰色副标题 + 右侧控件。
 */
@Composable
fun HyperSettingRow(
    icon: ImageVector?,
    iconBg: Color,
    iconTint: Color,
    title: String,
    summary: String? = null,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    showDivider: Boolean = false,
    tvFocus: Boolean = false,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        val eink = LocalEinkMode.current
        // 墨水屏模式下图标徽章统一为高对比黑白，不再使用彩色底
        val badgeBg = if (eink) MaterialTheme.colorScheme.onSurface else iconBg
        val badgeTint = if (eink) MaterialTheme.colorScheme.surface else iconTint
        val rowInteractionModifier: Modifier = when {
            tvFocus && onClick != null -> Modifier.tvFocusable(
                shape = RoundedCornerShape(18.dp),
                onClick = onClick,
            )
            tvFocus -> Modifier.tvFocusable(shape = RoundedCornerShape(18.dp))
            onClick != null -> Modifier.clickable(onClick = onClick)
            else -> Modifier
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (tvFocus) 6.dp else 0.dp)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .then(rowInteractionModifier)
                .padding(
                    horizontal = if (tvFocus) 10.dp else 16.dp,
                    vertical = 13.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(badgeBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = badgeTint,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!summary.isNullOrBlank()) {
                    Spacer(Modifier.size(3.dp))
                    Text(
                        text = summary,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                Box(contentAlignment = Alignment.Center) {
                    trailing()
                }
            } else if (onClick != null) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(
                    start = if (icon != null) 64.dp else 16.dp,
                    end = 16.dp,
                ),
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }
    }
}

/**
 * 分组上方的小标题（13sp 灰色）。
 */
@Composable
fun HyperSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) trailing()
    }
}

/**
 * HyperOS 统一胶囊开关。
 */
@Composable
fun HyperPillSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val eink = LocalEinkMode.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            // 墨水屏模式下滑块使用底色，保证黑白反转后仍有清晰对比
            checkedThumbColor = if (eink) MaterialTheme.colorScheme.background else Color.White,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            checkedBorderColor = if (eink) MaterialTheme.colorScheme.primary else Color.Transparent,
            uncheckedThumbColor = if (eink) MaterialTheme.colorScheme.background else Color.White,
            uncheckedTrackColor = MaterialTheme.colorScheme.outline,
            uncheckedBorderColor = if (eink) MaterialTheme.colorScheme.outline else Color.Transparent,
        ),
    )
}

/**
 * HyperOS 胶囊分段选择器：浅灰圆角容器，选中浅蓝底 + 蓝字。
 */
@Composable
fun HyperSegmentedControl(
    options: List<Pair<String, Any>>,
    selected: Any?,
    onSelect: (Any) -> Unit,
    modifier: Modifier = Modifier,
    tvFocus: Boolean = false,
    focusRequester: FocusRequester? = null,
) {
    val selectedBg = MaterialTheme.colorScheme.primaryContainer
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEachIndexed { index, (label, value) ->
                val isSelected = value == selected
                val itemShape = RoundedCornerShape(11.dp)
                val interactionModifier: Modifier = if (tvFocus) {
                    Modifier.tvFocusable(
                        shape = itemShape,
                        onClick = { onSelect(value) },
                    )
                } else {
                    Modifier
                        .clip(itemShape)
                        .clickable { onSelect(value) }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(itemShape)
                        .background(if (isSelected) selectedBg else Color.Transparent)
                        .then(
                            if (index == 0 && focusRequester != null) {
                                Modifier.focusRequester(focusRequester)
                            } else {
                                Modifier
                            },
                        )
                        .then(interactionModifier)
                        .padding(horizontal = 6.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 12.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/**
 * HyperOS 小胶囊按钮（支持主次样式与电视焦点框）。
 */
@Composable
fun HyperPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    tvFocus: Boolean = false,
    focusRequester: FocusRequester? = null,
) {
    val eink = LocalEinkMode.current
    val shape = RoundedCornerShape(50)
    val containerColor = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant
        eink && primary -> MaterialTheme.colorScheme.primary
        eink -> MaterialTheme.colorScheme.background
        primary && tvFocus -> MaterialTheme.colorScheme.primaryContainer
        primary -> MaterialTheme.colorScheme.primary
        danger -> XiaomiOrange.copy(alpha = 0.12f)
        else -> MaterialTheme.colorScheme.background
    }
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        eink && primary -> MaterialTheme.colorScheme.onPrimary
        eink -> MaterialTheme.colorScheme.onSurface
        primary && !tvFocus -> MaterialTheme.colorScheme.onPrimary
        primary -> MaterialTheme.colorScheme.primary
        danger -> if (MaterialTheme.colorScheme.background.red < 0.3f) Color(0xFFFF8A4C) else Color(0xFFD9480F)
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when {
        eink && primary -> Color.Transparent
        eink -> MaterialTheme.colorScheme.outlineVariant
        primary && !tvFocus -> Color.Transparent
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    val interactionModifier: Modifier = when {
        !enabled -> Modifier
        tvFocus -> Modifier.tvFocusable(shape = shape, onClick = onClick)
        else -> Modifier.clickable(onClick = onClick)
    }

    Surface(
        modifier = modifier,
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 38.dp)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .then(interactionModifier)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = contentColor,
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                fontSize = 13.5.sp,
                fontWeight = if (primary || (eink && danger)) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun HyperBadge(
    text: String,
    color: Color = HyperBlue,
    backgroundColor: Color = HyperBlue.copy(alpha = 0.10f),
) {
    val eink = LocalEinkMode.current
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (eink) MaterialTheme.colorScheme.surfaceVariant else backgroundColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = if (eink) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (eink) MaterialTheme.colorScheme.onSurface else color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/**
 * 统一圆角封面组件，支持正方形、16:9 等任意外层尺寸约束。
 */
@Composable
fun HyperCover(
    url: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
) {
    val eink = LocalEinkMode.current
    val shape = RoundedCornerShape(cornerRadius)
    val grayscaleFilter = remember(eink) {
        if (eink) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null
    }
    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (eink) {
                    Modifier.background(MaterialTheme.colorScheme.surfaceVariant)
                } else {
                    Modifier.background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.surfaceVariant,
                            ),
                        ),
                    )
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isNullOrBlank()) {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                tint = if (eink) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    HyperBlue.copy(alpha = 0.65f)
                },
                modifier = Modifier.fillMaxSize(0.45f),
            )
        } else {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                colorFilter = grayscaleFilter,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun hyperTextFieldColors(): TextFieldColors {
    val eink = LocalEinkMode.current
    val focusColor = if (eink) MaterialTheme.colorScheme.primary else HyperBlue
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        focusedBorderColor = focusColor,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        cursorColor = focusColor,
        focusedLabelColor = focusColor,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        focusedLeadingIconColor = focusColor,
        unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * 登录过期提示卡（手机端顶部展示，电视端也可复用）。
 */
@Composable
fun SessionExpiredBanner(
    onReauth: () -> Unit,
    modifier: Modifier = Modifier,
    tvFocus: Boolean = false,
) {
    val eink = LocalEinkMode.current
    val dark = MaterialTheme.colorScheme.background.red < 0.3f
    val cardBg = when {
        eink -> MaterialTheme.colorScheme.surface
        dark -> Color(0xFF2B2116)
        else -> Color(0xFFFFF4E8)
    }
    val accent = when {
        eink -> MaterialTheme.colorScheme.onSurface
        dark -> Color(0xFFFFA45B)
        else -> Color(0xFFD9480F)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = cardBg,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(
            1.dp,
            if (eink) MaterialTheme.colorScheme.outlineVariant else XiaomiOrange.copy(alpha = 0.25f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        if (eink) MaterialTheme.colorScheme.surfaceVariant else XiaomiOrange.copy(alpha = 0.16f),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "登录已过期",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.width(10.dp))
            HyperPillButton(
                text = "重新扫码",
                onClick = onReauth,
                primary = true,
                tvFocus = tvFocus,
            )
        }
    }
}

enum class HyperNavDestination(val label: String) {
    PLAYLISTS("歌单"),
    SEARCH("搜索"),
    HISTORY("最近播放"),
    LOCAL("本地音乐"),
    SETTINGS("设置"),
}

fun hyperNavIcon(destination: HyperNavDestination): ImageVector = when (destination) {
    HyperNavDestination.PLAYLISTS -> Icons.Default.LibraryMusic
    HyperNavDestination.SEARCH -> Icons.Default.Search
    HyperNavDestination.HISTORY -> Icons.Default.History
    HyperNavDestination.LOCAL -> Icons.Default.MusicNote
    HyperNavDestination.SETTINGS -> Icons.Default.Settings
}

fun resolveHyperNav(state: AppUiState): HyperNavDestination = when (state.tab) {
    MainTab.SETTINGS -> HyperNavDestination.SETTINGS
    MainTab.SEARCH -> HyperNavDestination.SEARCH
    MainTab.LIBRARY -> when (state.libraryTab) {
        LibraryTab.PLAYLISTS -> HyperNavDestination.PLAYLISTS
        LibraryTab.HISTORY -> HyperNavDestination.HISTORY
        LibraryTab.LOCAL -> HyperNavDestination.LOCAL
    }
}

fun selectHyperNav(viewModel: AppViewModel, destination: HyperNavDestination) {
    val current = viewModel.state.value
    when (destination) {
        HyperNavDestination.PLAYLISTS -> {
            if (current.tab == MainTab.LIBRARY && current.libraryTab == LibraryTab.PLAYLISTS) {
                if (current.selectedPlaylist != null) viewModel.closePlaylist()
            } else {
                viewModel.openPlaylists()
            }
        }
        HyperNavDestination.SEARCH -> {
            if (current.tab != MainTab.SEARCH) viewModel.setTab(MainTab.SEARCH)
        }
        HyperNavDestination.HISTORY -> {
            if (current.tab != MainTab.LIBRARY || current.libraryTab != LibraryTab.HISTORY) {
                viewModel.selectLibraryTab(LibraryTab.HISTORY)
            }
        }
        HyperNavDestination.LOCAL -> {
            if (current.tab != MainTab.LIBRARY || current.libraryTab != LibraryTab.LOCAL) {
                viewModel.selectLibraryTab(LibraryTab.LOCAL)
            }
        }
        HyperNavDestination.SETTINGS -> {
            if (current.tab != MainTab.SETTINGS) viewModel.setTab(MainTab.SETTINGS)
        }
    }
}

fun hyperFormatSize(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    if (safe < 1024L) return "$safe B"
    if (safe < 1024L * 1024L) return String.format(Locale.CHINA, "%.1f KB", safe / 1024.0)
    if (safe < 1024L * 1024L * 1024L) {
        return String.format(Locale.CHINA, "%.1f MB", safe / (1024.0 * 1024.0))
    }
    return String.format(Locale.CHINA, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
}

fun hyperFormatDuration(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.CHINA, "%d:%02d", minutes, seconds)
}

/**
 * TV 专属 HyperOS 胶囊进度条：细轨道常态 → 聚焦加粗与蓝环手柄（按 OK 进入）→ 调节态橙色高亮、大圆头与目标时间气泡（左右步进，OK 确认，BACK/上下键脱离）。
 */
@Composable
fun TvHyperSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onEditingChanged: ((Boolean) -> Unit)? = null,
) {
    val eink = LocalEinkMode.current
    var focused by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var editFraction by remember { mutableFloatStateOf(0f) }

    val duration = durationMs.coerceAtLeast(1L)
    val baseFraction = (positionMs.toFloat() / duration).coerceIn(0f, 1f)
    val targetFraction = if (editing) editFraction else baseFraction
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (eink) snap() else tween(
            durationMillis = if (editing) 80 else 320,
            easing = FastOutSlowInEasing,
        ),
        label = "tv_seek_fraction",
    )
    val trackHeight by animateDpAsState(
        targetValue = when {
            editing -> 12.dp
            focused -> 8.dp
            else -> 5.dp
        },
        animationSpec = if (eink) snap() else tween(durationMillis = 200),
        label = "tv_seek_track_height",
    )
    val thumbSize by animateDpAsState(
        targetValue = when {
            editing -> 28.dp
            focused -> 20.dp
            else -> 0.dp
        },
        animationSpec = if (eink) snap() else tween(durationMillis = 200),
        label = "tv_seek_thumb_size",
    )
    val activeColor = if (eink) {
        MaterialTheme.colorScheme.primary
    } else if (editing) {
        XiaomiOrange
    } else {
        HyperBlue
    }

    fun enterEdit() {
        editFraction = baseFraction
        editing = true
        onEditingChanged?.invoke(true)
    }

    fun commitEdit() {
        onSeek((editFraction * duration).toLong())
        editing = false
        onEditingChanged?.invoke(false)
    }

    fun cancelEdit() {
        editing = false
        onEditingChanged?.invoke(false)
    }

    Column(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { state ->
                focused = state.isFocused
                if (!state.isFocused && editing) {
                    editing = false
                    onEditingChanged?.invoke(false)
                }
            }
            .onPreviewKeyEvent { event ->
                val down = event.type == KeyEventType.KeyDown
                val up = event.type == KeyEventType.KeyUp
                when (event.key) {
                    Key.DirectionCenter, Key.Enter -> {
                        if (down) {
                            if (!editing) enterEdit() else commitEdit()
                        }
                        down || up
                    }
                    Key.DirectionLeft, Key.DirectionRight -> {
                        if (editing) {
                            if (down) {
                                val repeat = event.nativeKeyEvent.repeatCount
                                val stepMs = if (repeat >= 4) 15_000L else 5_000L
                                val sign = if (event.key == Key.DirectionRight) 1f else -1f
                                editFraction = ((editFraction * duration + sign * stepMs) / duration)
                                    .coerceIn(0f, 1f)
                            }
                            true
                        } else {
                            false
                        }
                    }
                    Key.Back -> {
                        if (editing) {
                            if (down) cancelEdit()
                            true
                        } else {
                            false
                        }
                    }
                    Key.DirectionUp, Key.DirectionDown -> {
                        if (editing) {
                            if (down) commitEdit()
                            false
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            }
            .focusable(),
    ) {
        val badgeAlpha by animateFloatAsState(
            targetValue = if (focused || editing) 1f else 0f,
            animationSpec = if (eink) snap() else tween(durationMillis = 160),
            label = "tv_seek_badge_alpha",
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp),
        ) {
            if (badgeAlpha > 0.01f) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = badgeAlpha },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val badgeTextColor = if (eink) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else if (editing) {
                        XiaomiOrange
                    } else {
                        HyperBlue
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (eink) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else if (editing) {
                            XiaomiOrange.copy(alpha = 0.18f)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        border = if (eink) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                    ) {
                        Text(
                            text = if (editing) "进度调节中" else "按 OK 调节",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeTextColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                        )
                    }
                    if (editing) {
                        Text(
                            text = "目标 ${hyperFormatDuration((editFraction * duration).toLong())}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeTextColor,
                        )
                    }
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val maxTrackWidth = maxWidth
            val haloPadding = if (focused) 6.dp else 0.dp
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight + haloPadding * 2)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (focused) activeColor.copy(alpha = if (editing) 0.18f else 0.12f)
                        else Color.Transparent,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(trackHeight)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedFraction)
                            .height(trackHeight)
                            .then(
                                if (eink) {
                                    Modifier.background(activeColor)
                                } else {
                                    Modifier.background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                activeColor.copy(alpha = 0.72f),
                                                activeColor,
                                            ),
                                        ),
                                    )
                                },
                            ),
                    )
                }
            }

            if (thumbSize > 0.5.dp) {
                val thumbOffsetX = (maxTrackWidth * animatedFraction - thumbSize / 2)
                    .coerceIn(0.dp, (maxTrackWidth - thumbSize).coerceAtLeast(0.dp))
                Box(
                    modifier = Modifier
                        .offset(x = thumbOffsetX, y = 0.dp)
                        .size(thumbSize)
                        .shadow(
                            elevation = if (eink) 0.dp else if (editing) 8.dp else 3.dp,
                            shape = CircleShape,
                        )
                        .clip(CircleShape)
                        .background(if (eink) MaterialTheme.colorScheme.background else Color.White)
                        .border(width = if (editing) 5.dp else 3.5.dp, color = activeColor, shape = CircleShape),
                )
            }
        }

        Spacer(Modifier.height(2.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val shownPosition = if (editing) (editFraction * duration).toLong() else positionMs
            Text(
                text = hyperFormatDuration(shownPosition),
                fontSize = if (editing) 16.sp else 13.sp,
                fontWeight = if (editing) FontWeight.Bold else FontWeight.Normal,
                color = if (eink) {
                    if (editing) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                } else if (editing) {
                    XiaomiOrange
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Text(
                text = hyperFormatDuration(durationMs),
                fontSize = if (editing) 16.sp else 13.sp,
                fontWeight = if (editing) FontWeight.Medium else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 非原生 HyperOS 触控进度条（手机/平板播放页）：圆角细胶囊 + 蓝色渐变填充 + 白芯蓝环圆点，支持点按与横向拖拽。
 */
@Composable
fun HyperTouchSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    val eink = LocalEinkMode.current
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val duration = durationMs.coerceAtLeast(1L)
    val fraction = dragFraction ?: (positionMs.toFloat() / duration).coerceIn(0f, 1f)
    val dragging = dragFraction != null

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        val target = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeek((target * duration).toLong())
                    }
                }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            val value = dragFraction
                            if (value != null) onSeek((value * duration).toLong())
                            dragFraction = null
                        },
                        onDragCancel = { dragFraction = null },
                    ) { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val barHeight = if (dragging) 8.dp else 5.dp
            val thumbSize = if (dragging) 24.dp else 14.dp
            val maxTrackWidth = maxWidth

            val activeColor = if (eink) MaterialTheme.colorScheme.primary else HyperBlue
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .clip(RoundedCornerShape(50))
                    .background(
                        MaterialTheme.colorScheme.onSurface.copy(alpha = if (eink) 0.28f else 0.10f),
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .height(barHeight)
                        .then(
                            if (eink) {
                                Modifier.background(activeColor)
                            } else {
                                Modifier.background(
                                    Brush.horizontalGradient(
                                        listOf(HyperBlue.copy(alpha = 0.75f), HyperBlue),
                                    ),
                                )
                            },
                        ),
                )
            }

            val thumbOffsetX = (maxTrackWidth * fraction - thumbSize / 2)
                .coerceIn(0.dp, (maxTrackWidth - thumbSize).coerceAtLeast(0.dp))
            Box(
                modifier = Modifier
                    .offset(x = thumbOffsetX, y = 0.dp)
                    .size(thumbSize)
                    .shadow(
                        elevation = if (eink) 0.dp else if (dragging) 6.dp else 2.dp,
                        shape = CircleShape,
                    )
                    .clip(CircleShape)
                    .background(if (eink) MaterialTheme.colorScheme.background else Color.White)
                    .border(width = 3.5.dp, color = activeColor, shape = CircleShape),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val shownMs = if (dragging) (fraction * duration).toLong() else positionMs
            val timeSize = if (large) 12.sp else 11.sp
            Text(
                text = hyperFormatDuration(shownMs),
                fontSize = timeSize,
                fontWeight = if (dragging) FontWeight.SemiBold else FontWeight.Normal,
                color = if (dragging) {
                    if (eink) MaterialTheme.colorScheme.onSurface else HyperBlue
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Text(
                text = hyperFormatDuration(durationMs),
                fontSize = timeSize,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
