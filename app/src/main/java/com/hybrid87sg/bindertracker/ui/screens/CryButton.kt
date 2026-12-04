package com.hybrid87sg.bindertracker.ui.screens

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hybrid87sg.bindertracker.R
import com.hybrid87sg.bindertracker.pokedex.Cries
import com.hybrid87sg.bindertracker.ui.components.SmallIcon
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private enum class CryState { Idle, Loading, Playing }

/**
 * The round speaker button next to the Pokémon's name on the card screen.
 * Tap: play the Pokémon's cry (tap again to stop). Hold: the old Game Boy
 * style cry, for Pokémon that have one. It never plays on its own.
 * [onPlay] runs each time a cry starts (the card gives a little wiggle).
 */
@Composable
fun CryButton(dexId: Int, name: String, onPlay: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var state by remember(dexId) { mutableStateOf(CryState.Idle) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun stop() {
        job?.cancel()
        player?.release()
        player = null
        state = CryState.Idle
    }
    // Swiping to another card, or leaving the screen, stops the sound.
    DisposableEffect(dexId) { onDispose { stop() } }

    fun play(classic: Boolean) {
        stop()
        state = CryState.Loading
        job = scope.launch {
            val file = runCatching { Cries.get(context, dexId, classic) }.getOrNull()
            if (file == null) {
                state = CryState.Idle
                Toast.makeText(context, "Connect to the internet once to hear $name's cry", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val mp = runCatching {
                MediaPlayer().apply {
                    // "Media" sound: follows the phone's media volume, like videos and music.
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    setDataSource(file.absolutePath)
                    prepare()
                }
            }.getOrNull()
            if (mp == null) {
                // A broken file: delete it so the next tap downloads it again.
                file.delete()
                state = CryState.Idle
                return@launch
            }
            player = mp
            mp.setOnCompletionListener { if (player === it) stop() }
            mp.start()
            state = CryState.Playing
            onPlay()
        }
    }

    val label = "Play $name's cry"
    Box(
        modifier.size(44.dp)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        // Rings pulse out from the button while the cry plays.
        if (state == CryState.Playing) {
            val pulse = rememberInfiniteTransition(label = "cryRings")
            listOf(0, 500).forEach { offset ->
                val t by pulse.animateFloat(
                    0f, 1f,
                    infiniteRepeatable(tween(1000, delayMillis = 0, easing = LinearEasing), RepeatMode.Restart, initialStartOffset = androidx.compose.animation.core.StartOffset(offset)),
                    label = "ring$offset",
                )
                Box(
                    Modifier.matchParentSize()
                        .graphicsLayer { scaleX = 1f + t * 0.9f; scaleY = 1f + t * 0.9f; alpha = (1f - t) * 0.7f }
                        .border(2.dp, AppColors.Accent, CircleShape),
                )
            }
        }
        Box(
            Modifier.matchParentSize().clip(CircleShape).background(AppColors.Accent)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = LocalIndication.current,
                    onClickLabel = if (state == CryState.Playing) "Stop the cry" else label,
                    onLongClickLabel = if (Cries.hasClassic(dexId)) "Play the classic cry" else null,
                    onClick = { if (state == CryState.Playing) stop() else play(classic = false) },
                    onLongClick = if (Cries.hasClassic(dexId)) {
                        {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            play(classic = true)
                        }
                    } else null,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (state == CryState.Loading) {
                CircularProgressIndicator(Modifier.size(22.dp), color = AppColors.White, strokeWidth = 2.5.dp)
            } else {
                SmallIcon(R.drawable.ic_volume, AppColors.White, size = 22.dp)
            }
        }
    }
}
