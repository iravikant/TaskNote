@file:OptIn(ExperimentalMaterial3Api::class)

package com.tasknote

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class TabItem(val route: String, val label: String, val icon: ImageVector)

val Tabs = listOf(
    TabItem(Routes.HOME, "Home", Icons.Outlined.Home),
    TabItem(Routes.TASKS, "Tasks", Icons.Outlined.Check),
    TabItem(Routes.NOTES, "Notes", Icons.Outlined.Edit),
    TabItem(Routes.MATCHES, "Call Break", Icons.Outlined.Favorite),
    TabItem(Routes.SETTINGS, "Settings", Icons.Outlined.Settings)
)

@Composable
fun keyboardOpen(): Boolean = WindowInsets.ime.getBottom(LocalDensity.current) > 0

/** Space a list must leave at the bottom so its last item can scroll clear of the floating bar. */
@Composable
fun navClearance(): Dp = 104.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** Layout for a top-level screen: gradient title, optional actions, content, and a floating action button. */
@Composable
fun TabScreen(
    title: String,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    fab: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Box(Modifier.fillMaxSize().appBackground().statusBarsPadding().imePadding()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    GradientText(title, MaterialTheme.typography.headlineLarge)
                    if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
                }
                actions()
            }
            content()
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = navClearance())) { fab() }
    }
}

/** Layout for a pushed screen: top bar with a Back button, content, and an optional pinned bottom bar. */
@Composable
fun DetailScreen(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    val brand = LocalBrand.current
    Scaffold(
        Modifier.fillMaxSize().appBackground().imePadding(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack, modifier = Modifier.padding(start = 8.dp),
                        colors = IconButtonDefaults.iconButtonColors(containerColor = brand.start.copy(alpha = 0.14f), contentColor = MaterialTheme.colorScheme.primary)
                    ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        bottomBar = bottomBar,
        content = content
    )
}

/** A full-width primary action pinned to the bottom of a detail screen, above the keyboard. */
@Composable
fun BottomAction(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val bg = MaterialTheme.colorScheme.background
    Box(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, bg.copy(alpha = 0.92f), bg)))
            .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 12.dp)
    ) { GradientButton(text, onClick, Modifier.fillMaxWidth(), enabled) }
}

/** Gradient FAB that hides while the keyboard is open and collapses to an icon when the list is scrolled. */
@Composable
fun AddFab(text: String, icon: ImageVector, expanded: Boolean, onClick: () -> Unit) {
    val brand = LocalBrand.current
    val shape = RoundedCornerShape(20.dp)
    AnimatedVisibility(!keyboardOpen(), enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
        Row(
            Modifier.shadow(14.dp, shape, ambientColor = brand.start, spotColor = brand.start)
                .clip(shape).background(brand.brush)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 16.dp).animateContentSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = Color.White)
            if (expanded) Text(text, Modifier.padding(start = 10.dp), color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    OutlinedTextField(
        value, onChange, modifier.fillMaxWidth(),
        placeholder = { Text(hint) }, singleLine = true, shape = CircleShape,
        leadingIcon = { Icon(Icons.Filled.Search, null, tint = c.primary) },
        trailingIcon = { if (value.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Filled.Close, "Clear search") } },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = c.surface, unfocusedContainerColor = c.surface,
            focusedBorderColor = c.primary, unfocusedBorderColor = c.outlineVariant
        )
    )
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier) {
    val brand = LocalBrand.current
    Column(
        modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier.size(84.dp).clip(CircleShape).background(brand.brush(0.18f)).border(1.dp, brand.brush(0.35f), CircleShape),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, Modifier.size(38.dp), tint = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.height(4.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(body, color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Section heading with a small gradient bar in front of it. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 4.dp, height = 18.dp).clip(CircleShape).background(LocalBrand.current.brush))
        Text(text, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun StatusPill(text: String, color: Color) {
    Text(
        text, Modifier.clip(CircleShape).background(color.copy(alpha = 0.14f)).border(1.dp, color.copy(alpha = 0.25f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 3.dp),
        color = color, style = MaterialTheme.typography.labelMedium, maxLines = 1
    )
}

@Composable
fun Choices(options: List<String>, selected: String, pick: (String) -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { AppChip(it, it == selected, { pick(it) }) }
    }

/** Swipe a row left to delete it. The caller shows an Undo snackbar. */
@Composable
fun SwipeToDelete(onDelete: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState(confirmValueChange = {
        if (it == SwipeToDismissBoxValue.EndToStart) { onDelete(); true } else false
    })
    SwipeToDismissBox(
        state, modifier = modifier, enableDismissFromStartToEnd = false, enableDismissFromEndToStart = enabled,
        backgroundContent = {
            val armed = state.targetValue == SwipeToDismissBoxValue.EndToStart
            val color by animateColorAsState(if (armed) Color(0xFFE53935) else MaterialTheme.colorScheme.surfaceVariant, label = "swipe")
            Box(Modifier.fillMaxSize().clip(MaterialTheme.shapes.medium).background(color).padding(end = 24.dp), contentAlignment = Alignment.CenterEnd) {
                Icon(Icons.Filled.Delete, "Delete", tint = if (armed) Color.White else MaterialTheme.colorScheme.outline)
            }
        }
    ) {
        Box(Modifier.clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.background)) { content() }
    }
}

/**
 * Frosted-glass pill: a copper-to-gray tint, a bright rim and a soft sheen. The active tab is a
 * glowing copper rounded square that slides between tabs on a spring.
 */
@Composable
fun FloatingNav(selected: String?, pick: (String) -> Unit, modifier: Modifier = Modifier) {
    val brand = LocalBrand.current
    val barShape = RoundedCornerShape(36.dp)
    val tileShape = RoundedCornerShape(22.dp)
    val glow = Color(0xFFFFA24C)
    val gray = Color(0xFF7D7873)
    val index = Tabs.indexOfFirst { it.route == selected }.coerceAtLeast(0)
    val slide by animateFloatAsState(index.toFloat(), spring(dampingRatio = 0.68f, stiffness = 320f), label = "navSlide")
    val tint = Brush.horizontalGradient(listOf(brand.start.copy(alpha = 0.92f), lerp(brand.start, gray, 0.55f).copy(alpha = 0.86f), gray.copy(alpha = 0.84f)))
    val sheen = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.Transparent, Color.Black.copy(alpha = 0.10f)))
    val rim = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.70f)))

    BoxWithConstraints(modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp).widthIn(max = 520.dp)) {
        val pad = 6.dp
        val itemWidth = (maxWidth - pad * 2) / Tabs.size
        Box(
            Modifier.fillMaxWidth().height(72.dp)
                .shadow(22.dp, barShape, ambientColor = Color(0xFF7A3E1C), spotColor = Color(0xFFB4693A))
                .clip(barShape).background(tint).background(sheen)
                .border(1.5.dp, rim, barShape)
        ) {
            // The sliding active tile, with a warm glow along its lower edge
            Box(
                Modifier.offset { IntOffset((pad + itemWidth * slide).roundToPx(), 0) }
                    .padding(start = 2.dp, top = 6.dp).size(itemWidth - 4.dp, 60.dp)
                    .drawBehind {
                        drawOval(
                            Brush.radialGradient(listOf(glow.copy(alpha = 0.8f), Color.Transparent)),
                            topLeft = Offset(-size.width * 0.15f, size.height * 0.78f), size = Size(size.width * 1.3f, size.height * 0.5f)
                        )
                    }
                    .shadow(14.dp, tileShape, ambientColor = glow, spotColor = glow)
                    .background(Brush.verticalGradient(listOf(lerp(brand.mid, Color.White, 0.06f), lerp(brand.start, Color.Black, 0.28f))), tileShape)
                    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.65f), glow.copy(alpha = 0.55f))), tileShape)
            )
            Row(Modifier.fillMaxSize().padding(horizontal = pad)) {
                Tabs.forEach { tab -> NavItem(tab, tab.route == selected, Modifier.weight(1f)) { pick(tab.route) } }
            }
        }
    }
}

@Composable
private fun NavItem(tab: TabItem, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.fillMaxHeight().selectable(selected, remember { MutableInteractionSource() }, null, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(tab.icon, tab.label, Modifier.size(26.dp), tint = Color.White.copy(alpha = if (selected) 1f else 0.92f))
            // Only the active tab shows its name, which slides in under the icon
            AnimatedVisibility(selected) {
                Text(tab.label, Modifier.padding(top = 2.dp), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, softWrap = false)
            }
        }
    }
}
