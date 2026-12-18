package com.adoktl.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.adoktl.ui.theme.AdoktlColors
import com.adoktl.ui.theme.AdoktlMotion
import com.adoktl.ui.theme.LocalDarkMode
import com.adoktl.ui.theme.ThemePreset
import com.adoktl.ui.theme.presetColorScheme

private val CardGroupOuterCorner = 20.dp
private val CardGroupInnerCorner = 4.dp
private val CardGroupSpacing = 2.dp

private data class CardGroupEntry(
    val onClick: (() -> Unit)?,
    val headlineContent: (@Composable () -> Unit)?,
    val supportingContent: (@Composable () -> Unit)?,
    val leadingContent: (@Composable () -> Unit)?,
    val trailingContent: (@Composable () -> Unit)?,
    val containerColor: Color? = null,
    val formContent: (@Composable ColumnScope.() -> Unit)? = null
)

@DslMarker
private annotation class CardGroupDsl

@CardGroupDsl
interface CardGroupScope {
    fun item(
        onClick: (() -> Unit)? = null,
        supportingContent: (@Composable () -> Unit)? = null,
        leadingContent: (@Composable () -> Unit)? = null,
        trailingContent: (@Composable () -> Unit)? = null,
        containerColor: Color? = null,
        headlineContent: @Composable () -> Unit
    )

    fun formItem(
        headlineContent: (@Composable () -> Unit)? = null,
        supportingContent: (@Composable () -> Unit)? = null,
        leadingContent: (@Composable () -> Unit)? = null,
        trailingContent: (@Composable () -> Unit)? = null,
        content: @Composable ColumnScope.() -> Unit
    )
}

private class CardGroupScopeImpl : CardGroupScope {
    val items = mutableListOf<CardGroupEntry>()

    override fun item(
        onClick: (() -> Unit)?,
        supportingContent: (@Composable () -> Unit)?,
        leadingContent: (@Composable () -> Unit)?,
        trailingContent: (@Composable () -> Unit)?,
        containerColor: Color?,
        headlineContent: @Composable () -> Unit
    ) {
        items.add(
            CardGroupEntry(
                onClick = onClick,
                headlineContent = headlineContent,
                supportingContent = supportingContent,
                leadingContent = leadingContent,
                trailingContent = trailingContent,
                containerColor = containerColor
            )
        )
    }

    override fun formItem(
        headlineContent: (@Composable () -> Unit)?,
        supportingContent: (@Composable () -> Unit)?,
        leadingContent: (@Composable () -> Unit)?,
        trailingContent: (@Composable () -> Unit)?,
        content: @Composable ColumnScope.() -> Unit
    ) {
        items.add(
            CardGroupEntry(
                onClick = null,
                headlineContent = headlineContent,
                supportingContent = supportingContent,
                leadingContent = leadingContent,
                trailingContent = trailingContent,
                formContent = content
            )
        )
    }
}

fun CardGroupScope.switchItem(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    supportingContent: (@Composable () -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    headlineContent: @Composable () -> Unit
) = item(
    onClick = if (enabled) { { onCheckedChange(!checked) } } else null,
    supportingContent = supportingContent,
    leadingContent = leadingContent,
    trailingContent = {
        ExpressiveSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    },
    headlineContent = headlineContent
)

@Composable
fun CardGroup(
    modifier: Modifier = Modifier,
    title: (@Composable () -> Unit)? = null,
    content: CardGroupScope.() -> Unit
) {
    val scope = CardGroupScopeImpl().apply(content)
    val items = scope.items
    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
                ProvideTextStyle(MaterialTheme.typography.titleSmall) {
                    Box(modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 8.dp)) {
                        title()
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(CardGroupSpacing)) {
            items.forEachIndexed { index, entry ->
                val form = entry.formContent
                if (form != null) {
                    CardGroupFormSurface(entry, form, index, items.size)
                } else {
                    CardGroupRow(entry, index, items.size)
                }
            }
        }
    }
}

fun cardGroupItemShape(index: Int, count: Int): Shape {
    val top = if (index == 0) CardGroupOuterCorner else CardGroupInnerCorner
    val bottom = if (index == count - 1) CardGroupOuterCorner else CardGroupInnerCorner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@Composable
fun CardGroupIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer
) {
    val animContainer by animateColorAsState(
        targetValue = containerColor,
        animationSpec = AdoktlMotion.defaultEffectsSpec()
    )
    val animContent by animateColorAsState(
        targetValue = contentColor,
        animationSpec = AdoktlMotion.defaultEffectsSpec()
    )
    Box(
        modifier = modifier
            .size(40.dp)
            .background(animContainer, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = animContent
        )
    }
}

@Composable
fun CardGroupBadge(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            maxLines = 1
        )
    }
}

@Composable
private fun CardGroupRow(
    entry: CardGroupEntry,
    index: Int,
    count: Int
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val cornerSpec = remember { AdoktlMotion.fastSpatialSpec<Dp>() }
    val topCorner by animateDpAsState(
        targetValue = if (pressed || count == 1 || index == 0) CardGroupOuterCorner else CardGroupInnerCorner,
        animationSpec = cornerSpec
    )
    val bottomCorner by animateDpAsState(
        targetValue = if (pressed || count == 1 || index == count - 1) CardGroupOuterCorner else CardGroupInnerCorner,
        animationSpec = cornerSpec
    )
    val bgColor = entry.containerColor ?: AdoktlColors.cardItemColor

    ListItem(
        headlineContent = {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                ProvideTextStyle(MaterialTheme.typography.bodyLarge, entry.headlineContent ?: {})
            }
        },
        supportingContent = entry.supportingContent?.let { sup ->
            {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium, sup)
                }
            }
        },
        leadingContent = entry.leadingContent,
        trailingContent = entry.trailingContent,
        colors = ListItemDefaults.colors(containerColor = bgColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(
                RoundedCornerShape(
                    topStart = topCorner,
                    topEnd = topCorner,
                    bottomStart = bottomCorner,
                    bottomEnd = bottomCorner
                )
            )
            .then(
                if (entry.onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClick = entry.onClick
                    )
                } else {
                    Modifier
                }
            )
    )
}

@Composable
private fun CardGroupFormSurface(
    entry: CardGroupEntry,
    formContent: @Composable ColumnScope.() -> Unit,
    index: Int,
    count: Int
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = cardGroupItemShape(index, count),
        color = entry.containerColor ?: AdoktlColors.cardItemColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (entry.headlineContent != null || entry.leadingContent != null || entry.trailingContent != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    entry.leadingContent?.invoke()
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        entry.headlineContent?.let { headline ->
                            ProvideTextStyle(
                                MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                headline
                            )
                        }
                        entry.supportingContent?.let { sup ->
                            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                                ProvideTextStyle(MaterialTheme.typography.bodyMedium, sup)
                            }
                        }
                    }
                    entry.trailingContent?.invoke()
                }
            }
            formContent()
        }
    }
}

/**
 * Material 3 Expressive connected choice button group modeled after RikkaHub's ConnectedChoiceButtons:
 * selected item smoothly grows wider with spring physics, morphs into a pill, and animates its icon.
 */
@Composable
fun <T> ConnectedChoiceButtons(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    labelProvider: (T) -> String,
    modifier: Modifier = Modifier,
    iconProvider: ((T) -> ImageVector?)? = null,
    showCheckWhenNoIcon: Boolean = false,
    alwaysShowIcon: Boolean = false,
    containerColor: Color = AdoktlColors.unselectedControlContainerColor,
    minHeight: Dp = 46.dp
) {
    val pillRadius = minHeight / 2
    val innerRadius = 8.dp
    val pressedRadius = 10.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEachIndexed { idx, option ->
            val isSelected = option == selected
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()

            val weight by animateFloatAsState(
                targetValue = when {
                    !isSelected -> 1f
                    options.size == 2 -> 1.18f
                    options.size <= 4 -> 1.22f
                    else -> 1f
                },
                animationSpec = AdoktlMotion.fastSpatialSpec()
            )
            val startCorner by animateDpAsState(
                targetValue = when {
                    pressed -> pressedRadius
                    isSelected -> pillRadius
                    idx == 0 -> pillRadius
                    else -> innerRadius
                },
                animationSpec = AdoktlMotion.fastSpatialSpec()
            )
            val endCorner by animateDpAsState(
                targetValue = when {
                    pressed -> pressedRadius
                    isSelected -> pillRadius
                    idx == options.lastIndex -> pillRadius
                    else -> innerRadius
                },
                animationSpec = AdoktlMotion.fastSpatialSpec()
            )
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.primary else containerColor,
                animationSpec = AdoktlMotion.defaultEffectsSpec()
            )
            val fgColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = AdoktlMotion.defaultEffectsSpec()
            )

            val icon = iconProvider?.invoke(option) ?: if (showCheckWhenNoIcon) Icons.Default.Check else null

            Surface(
                onClick = { if (!isSelected) onSelect(option) },
                interactionSource = interaction,
                shape = RoundedCornerShape(
                    topStart = startCorner,
                    bottomStart = startCorner,
                    topEnd = endCorner,
                    bottomEnd = endCorner
                ),
                color = bgColor,
                contentColor = fgColor,
                modifier = Modifier
                    .weight(weight)
                    .defaultMinSize(minHeight = minHeight)
                    .semantics { role = Role.RadioButton }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (icon != null) {
                        if (alwaysShowIcon) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = fgColor
                            )
                            Spacer(Modifier.width(5.dp))
                        } else {
                            AnimatedVisibility(
                                visible = isSelected,
                                enter = expandHorizontally(AdoktlMotion.fastSpatialSpec()) +
                                    fadeIn(AdoktlMotion.fastEffectsSpec()),
                                exit = shrinkHorizontally(AdoktlMotion.fastSpatialSpec()) +
                                    fadeOut(AdoktlMotion.fastEffectsSpec())
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = fgColor
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                            }
                        }
                    }
                    Text(
                        text = labelProvider(option),
                        style = MaterialTheme.typography.labelLarge,
                        color = fgColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun <T> ConnectedSegmentedButtons(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    iconProvider: ((T) -> ImageVector?)? = null,
    showCheckWhenNoIcon: Boolean = false,
    alwaysShowIcon: Boolean = false
) {
    val labelMap = remember(options) { options.toMap() }
    ConnectedChoiceButtons(
        options = options.map { it.first },
        selected = selected,
        onSelect = onSelect,
        labelProvider = { labelMap[it].orEmpty() },
        modifier = modifier,
        iconProvider = iconProvider,
        showCheckWhenNoIcon = showCheckWhenNoIcon,
        alwaysShowIcon = alwaysShowIcon
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PresetThemeGrid(
    selectedPresetId: String,
    labelProvider: (ThemePreset) -> String,
    onSelectPreset: (ThemePreset) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 5
) {
    val presets = ThemePreset.entries
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = columns
    ) {
        presets.forEach { preset ->
            key(preset.id) {
                val selected = preset.id.equals(selectedPresetId, ignoreCase = true)
                PresetThemeSwatch(
                    preset = preset,
                    label = labelProvider(preset),
                    selected = selected,
                    onClick = { onSelectPreset(preset) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        repeat((columns - presets.size % columns) % columns) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun PresetThemeSwatch(
    preset: ThemePreset,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalDarkMode.current
    val scheme = remember(preset, isDark) { presetColorScheme(preset, isDark) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = AdoktlMotion.fastSpatialSpec()
    )
    val dotRadiusFactor by animateFloatAsState(
        targetValue = if (selected) 0.27f else 0.17f,
        animationSpec = AdoktlMotion.fastSpatialSpec()
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 8.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(
                modifier = Modifier
                    .clip(CircleShape)
                    .size(42.dp)
            ) {
                drawRect(color = scheme.primaryContainer, size = size)
                drawRect(
                    color = scheme.secondaryContainer,
                    size = size,
                    topLeft = Offset(size.width / 2f, 0f)
                )
                drawRect(
                    color = scheme.tertiaryContainer,
                    size = size,
                    topLeft = Offset(size.width / 2f, size.height / 2f)
                )
                drawCircle(
                    color = scheme.primary,
                    radius = size.minDimension * dotRadiusFactor,
                    center = Offset(size.width / 2f, size.height / 2f)
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = scheme.onPrimary
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> MaterialChoiceChips(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    iconProvider: ((T) -> ImageVector?)? = null
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            val chipIcon = if (isSelected) Icons.Default.Check else iconProvider?.invoke(value)
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(value) },
                label = { Text(label) },
                leadingIcon = chipIcon?.let { iconVector ->
                    {
                        Icon(
                            imageVector = iconVector,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize)
                        )
                    }
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            )
        }
    }
}
