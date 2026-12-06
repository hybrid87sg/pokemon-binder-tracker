package com.hybrid87sg.bindertracker.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.hybrid87sg.bindertracker.R
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

private val Navy = Color(0xFF0E1529)
private val NavyLight = Color(0xFF1D2A4E)
private val Track = Color(0xFF26314F)
private val Yellow = Color(0xFFFFCB05)

/**
 * The PokeBinder loading screen, shown once when the app opens.
 *
 * Android first shows the app icon on navy (the system start screen). Then
 * this takes over: the full PokeBinder picture grows out of the icon with a
 * soft yellow glow and a thin loading bar, and after about a second the
 * whole thing fades away to show the shelf underneath. A tap skips it.
 */
@Composable
fun PokeBinderLoading(onDone: () -> Unit) {
    val appear = remember { Animatable(0f) }
    val bar = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    val glow = rememberInfiniteTransition(label = "loadingGlow")
    val pulse by glow.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "loadingPulse",
    )
    LaunchedEffect(Unit) {
        coroutineScope {
            val grow = async { appear.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
            val load = async { bar.animateTo(1f, tween(850, easing = LinearEasing)) }
            grow.await(); load.await()
        }
        delay(120)
        fade.animateTo(0f, tween(320))
        onDone()
    }

    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = fade.value }
            .background(Brush.radialGradient(listOf(NavyLight, Navy)))
            // Catches taps so nothing underneath is pressed by accident; a tap skips the wait.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDone),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp)) {
            Box(contentAlignment = Alignment.Center) {
                // The soft glow behind the picture, gently breathing.
                Box(
                    Modifier.size(300.dp)
                        .graphicsLayer { alpha = appear.value * (0.35f + 0.35f * pulse) }
                        .background(Brush.radialGradient(listOf(Yellow.copy(alpha = 0.45f), Color.Transparent)), CircleShape),
                )
                Image(
                    painterResource(R.drawable.pokebinder_loading),
                    contentDescription = "PokeBinder",
                    modifier = Modifier.size(230.dp).graphicsLayer {
                        val s = 0.6f + 0.4f * appear.value + 0.015f * pulse
                        scaleX = s; scaleY = s
                        alpha = appear.value
                    },
                )
            }
            Box(Modifier.width(84.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Track)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(bar.value).clip(RoundedCornerShape(2.dp)).background(Yellow))
            }
        }
    }
}
