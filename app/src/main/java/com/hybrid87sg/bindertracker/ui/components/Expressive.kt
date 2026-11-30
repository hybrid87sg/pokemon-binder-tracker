package com.hybrid87sg.bindertracker.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.PathMeasure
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

/**
 * The springy feel used by the expressive pieces: settles quickly with only a
 * hint of bounce. (A softer, bouncier spring made things feel slow and wobbly.)
 */
fun <T> expressiveSpring() = spring<T>(dampingRatio = 0.85f, stiffness = 900f)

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
 *
 * Kept light so it never slows other animations: the wave is worked out once
 * (only again if the size changes), and the growing only redraws the line,
 * it doesn't rebuild the screen around it.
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
    val target = fraction.coerceIn(0f, 1f)
    val anim = remember { Animatable(if (animate) 0f else target) }
    LaunchedEffect(target, animate) {
        if (animate) anim.animateTo(target, tween(Motion.Long, easing = Motion.Ease)) else anim.snapTo(target)
    }
    Spacer(
        modifier.fillMaxWidth().height(thickness * 2.5f).drawWithCache {
            val stroke = thickness.toPx()
            val mid = size.height / 2
            val amp = mid - stroke / 2
            val wave = 14.dp.toPx()
            val start = stroke / 2
            val end = size.width - stroke / 2
            // The whole wave, start to end, built once for this size.
            val wavePath = Path().apply {
                moveTo(start, mid)
                var x = start
                while (x < end) {
                    x = min(x + 3f, end)
                    lineTo(x, mid + amp * sin(2 * PI * (x - start) / wave).toFloat())
                }
            }
            val measure = PathMeasure().apply { setPath(wavePath, false) }
            val fill = brush ?: holoBrush(size.width)
            val style = Stroke(stroke, cap = StrokeCap.Round)
            val part = Path()
            onDrawBehind {
                val shown = anim.value
                val split = start + (end - start) * shown
                val gap = if (shown in 0.001f..0.999f) 6.dp.toPx() else 0f
                // The flat, empty part.
                if (split + gap < end) drawLine(track, Offset(split + gap, mid), Offset(end, mid), stroke, StrokeCap.Round)
                // The wiggly, filled part: just the first piece of the ready-made wave.
                if (shown > 0.001f) {
                    part.reset()
                    measure.getSegment(0f, measure.length * shown, part, true)
                    drawPath(part, fill, style = style)
                }
            }
        },
    )
}

/**
 * A round progress meter with a wavy filled edge and the percentage in the
 * middle, e.g. for each binder on the Missing tab.
 */
@Composable
fun WavyRing(fraction: Float, color: Color, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    val target = fraction.coerceIn(0f, 1f)
    // Starts full (no grow-in): in a scrolling list it would otherwise replay every
    // time it scrolls back into view. It still slides when [fraction] changes.
    val anim = remember { Animatable(target) }
    LaunchedEffect(target) { anim.animateTo(target, tween(Motion.Long, easing = Motion.Ease)) }
    val track = AppColors.Surface2
    Box(
        modifier.size(size).drawWithCache {
            val stroke = 4.5.dp.toPx()
            val amp = 1.6.dp.toPx()
            val r = this.size.minDimension / 2 - stroke / 2 - amp
            val c = Offset(this.size.width / 2, this.size.height / 2)
            // The whole wavy circle, built once for this size.
            val ring = Path().apply {
                var a = 0f
                while (a <= 360f) {
                    val t = Math.toRadians((a - 90f).toDouble())
                    val rr = r + amp * sin(Math.toRadians(a * 10.0)).toFloat()
                    val x = c.x + rr * cos(t).toFloat()
                    val y = c.y + rr * sin(t).toFloat()
                    if (a == 0f) moveTo(x, y) else lineTo(x, y)
                    a += 3f
                }
            }
            val measure = PathMeasure().apply { setPath(ring, false) }
            val style = Stroke(stroke, cap = StrokeCap.Round)
            val paint = SolidColor(color)
            val part = Path()
            onDrawBehind {
                drawCircle(track, r, c, style = Stroke(stroke))
                if (anim.value > 0.002f) {
                    part.reset()
                    measure.getSegment(0f, measure.length * anim.value, part, true)
                    drawPath(part, paint, style = style)
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "${(target * 100).toInt()}%",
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
 * The chosen one fills with the accent colour and turns into a pill.
 */
@Composable
fun ButtonGroup(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            val press = remember { MutableInteractionSource() }
            Box(
                Modifier.weight(1f)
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
