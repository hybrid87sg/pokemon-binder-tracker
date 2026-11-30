package com.hybrid87sg.bindertracker.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hybrid87sg.bindertracker.R
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * Material 3 Expressive pieces (2026-11 refresh). Drawn by hand so they look
 * the same on every phone: a wavy progress line and ring, joined button
 * groups, a "cookie" shape, a switch with a tick, and buttons whose corners
 * change when pressed.
 */

/** The springy feel used by the expressive pieces: overshoots a little, then settles. */
fun <T> expressiveSpring() = spring<T>(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)

/**
 * A pill whose corners get less round while a finger is on it, then spring
 * back. Pass the same [press] you give the button.
 */
@Composable
fun morphingPill(press: InteractionSource, pressedPercent: Int = 28): Shape {
    val pressed by press.collectIsPressedAsState()
    val percent by animateIntAsState(if (pressed) pressedPercent else 50, expressiveSpring(), label = "morph")
    return RoundedCornerShape(percent = percent)
}

/**
 * A progress line that wiggles where it is filled and is flat where it isn't,
 * like the Material 3 Expressive progress bar. Grows from empty when first shown.
 * [brush] paints the filled part (null = the foil rainbow).
 */
@Composable
fun WavyProgress(
    fraction: Float,
    modifier: Modifier = Modifier,
    brush: Brush? = null,
    track: Color = AppColors.Surface2,
    thickness: Dp = 4.dp,
    animate: Boolean = true,
) {
    val anim = remember { Animatable(if (animate) 0f else fraction.coerceIn(0f, 1f)) }
    if (animate) LaunchedEffect(fraction) { anim.animateTo(fraction.coerceIn(0f, 1f), tween(Motion.Long, easing = Motion.Ease)) }
    val shown = if (animate) anim.value else fraction.coerceIn(0f, 1f)
    Canvas(modifier.fillMaxWidth().height(thickness * 2.5f)) {
        val stroke = thickness.toPx()
        val amp = size.height / 2 - stroke / 2
        val wave = 14.dp.toPx()
        val start = stroke / 2
        val end = size.width - stroke / 2
        val split = start + (end - start) * shown
        val gap = if (shown in 0.001f..0.999f) 6.dp.toPx() else 0f
        // The flat, empty part.
        if (split + gap < end) {
            drawLine(track, Offset(split + gap, size.height / 2), Offset(end, size.height / 2), stroke, StrokeCap.Round)
        }
        // The wiggly, filled part.
        if (shown > 0.001f) {
            val path = Path()
            var x = start
            path.moveTo(x, size.height / 2)
            while (x < split) {
                x = min(x + 1.5f, split)
                path.lineTo(x, size.height / 2 + amp * sin(2 * PI * (x - start) / wave).toFloat())
            }
            drawPath(path, brush ?: holoBrush(size.width), style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}

/**
 * A round progress meter with a wavy filled edge and the percentage in the
 * middle, e.g. for each binder on the Missing tab.
 */
@Composable
fun WavyRing(fraction: Float, color: Color, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(fraction) { anim.animateTo(fraction.coerceIn(0f, 1f), tween(Motion.Long, easing = Motion.Ease)) }
    val track = AppColors.Surface2
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = 4.5.dp.toPx()
            val amp = 1.6.dp.toPx()
            val r = this.size.minDimension / 2 - stroke / 2 - amp
            val c = Offset(this.size.width / 2, this.size.height / 2)
            drawCircle(track, r, c, style = Stroke(stroke))
            val sweep = 360f * anim.value
            if (sweep > 0.5f) {
                val path = Path()
                var a = 0f
                while (a <= sweep) {
                    val t = Math.toRadians((a - 90f).toDouble())
                    val rr = r + amp * sin(Math.toRadians(a * 10.0)).toFloat()
                    val p = Offset(c.x + rr * cos(t).toFloat(), c.y + rr * sin(t).toFloat())
                    if (a == 0f) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                    a += 2f
                }
                drawPath(path, SolidColor(color), style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        Text(
            "${(fraction.coerceIn(0f, 1f) * 100).toInt()}%",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.ExtraBold,
            color = AppColors.Ink,
            maxLines = 1,
        )
    }
}

/**
 * The "cookie": a circle with soft scalloped edges, one of the playful
 * Material 3 Expressive shapes. Used for the profile picture and Pokédex number.
 */
object CookieShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        val cx = size.width / 2
        val cy = size.height / 2
        val r = min(cx, cy)
        var a = 0
        while (a <= 360) {
            val t = Math.toRadians(a.toDouble())
            val rr = r * (0.92f + 0.08f * cos(9 * t).toFloat())
            val x = cx + rr * cos(t).toFloat()
            val y = cy + rr * sin(t).toFloat()
            if (a == 0) path.moveTo(x, y) else path.lineTo(x, y)
            a += 2
        }
        path.close()
        return Outline.Generic(path)
    }
}

/**
 * The shape of item [index] of [count] in a joined row: round outer ends,
 * small inner corners. A [selected] item becomes a full pill.
 */
@Composable
fun connectedShape(index: Int, count: Int, selected: Boolean): Shape {
    val inner by animateDpAsState(if (selected) 24.dp else 8.dp, expressiveSpring(), label = "inner")
    val first = index == 0
    val last = index == count - 1
    return RoundedCornerShape(
        topStart = if (first) 24.dp else inner, bottomStart = if (first) 24.dp else inner,
        topEnd = if (last) 24.dp else inner, bottomEnd = if (last) 24.dp else inner,
    )
}

/**
 * A Material 3 Expressive button group: a few choices joined in one row.
 * The chosen one fills with the accent colour, turns into a pill and gets a
 * little wider with a springy bounce.
 */
@Composable
fun ButtonGroup(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            val press = remember { MutableInteractionSource() }
            val weight by animateFloatAsState(if (on) 1.2f else 1f, expressiveSpring(), label = "groupWeight")
            Box(
                Modifier.weight(weight)
                    .heightIn(min = 44.dp)
                    .pressSquish(press)
                    .clip(connectedShape(i, options.size, on))
                    .background(if (on) AppColors.Accent else AppColors.Tonal)
                    .selectable(selected = on, interactionSource = press, indication = androidx.compose.material3.ripple(), role = Role.RadioButton) { onSelect(i) }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (on) AppColors.White else AppColors.OnTonal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** An on/off switch whose knob grows and shows a tick when it's on, as in Android 16. */
@Composable
fun TickSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        thumbContent = if (checked) {
            { Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
        } else null,
        colors = SwitchDefaults.colors(
            checkedTrackColor = AppColors.Accent,
            checkedThumbColor = AppColors.White,
            checkedIconColor = AppColors.Accent,
        ),
    )
}
