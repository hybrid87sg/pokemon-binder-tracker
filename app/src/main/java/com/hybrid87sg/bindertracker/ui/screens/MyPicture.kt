package com.hybrid87sg.bindertracker.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.hybrid87sg.bindertracker.data.Card
import com.hybrid87sg.bindertracker.scan.PictureCheck
import com.hybrid87sg.bindertracker.scan.PictureChecker
import com.hybrid87sg.bindertracker.ui.components.PictureFrom
import com.hybrid87sg.bindertracker.ui.components.PrimaryButton
import com.hybrid87sg.bindertracker.ui.components.TonalButton
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * "Use my picture" on the card screen: for a card with no picture anywhere,
 * pick one from your phone. The app checks it really is this card (card
 * shape, number and name, see PictureCheck) before using it.
 * Prototype: project files card-own-art/mockup.html.
 */
class MyPictureActions(
    val check: suspend (Card, Uri) -> PictureChecker.Checked?,
    val use: (cardId: String, picture: Bitmap) -> Unit,
    // Removes your picture and returns it, so Undo can put it back.
    val remove: (cardId: String) -> Bitmap?,
)

/** Everything "Use my picture" needs on screen for one card. */
class MyPictureState(
    val pick: () -> Unit,
    val askRemove: () -> Unit,
    internal val note: MutableState<Pair<String, (() -> Unit)?>?>,
)

/** The "Picture saved" / "removed, Undo" note. Call it last, so it sits on top of the screen. */
@Composable
fun MyPictureNote(state: MyPictureState?) {
    val current = state?.note?.value ?: return
    LaunchedEffect(current) {
        delay(4000)
        if (state.note.value === current) state.note.value = null
    }
    UndoNote(current.first, current.second?.let { undo -> { undo(); state.note.value = null } })
}

/**
 * Sets up the photo picker and the check for [card] (the check shows in its
 * own window). Show the note with [MyPictureNote].
 */
@Composable
fun rememberMyPicture(card: Card, actions: MyPictureActions?): MyPictureState? {
    if (actions == null) return null
    val scope = rememberCoroutineScope()
    // null = no check showing; checking = reading the picture; then the result.
    var checking by remember(card.id) { mutableStateOf(false) }
    var checked by remember(card.id) { mutableStateOf<PictureChecker.Checked?>(null) }
    var unreadable by remember(card.id) { mutableStateOf(false) }
    val noteState = remember(card.id) { mutableStateOf<Pair<String, (() -> Unit)?>?>(null) }
    var note by noteState
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            checking = true
            scope.launch {
                val result = actions.check(card, uri)
                checking = false
                if (result == null) unreadable = true else checked = result
            }
        }
    }
    val pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    if (checking || checked != null || unreadable) {
        PictureCheckDialog(
            card = card,
            checking = checking,
            checked = checked,
            unreadable = unreadable,
            onUse = { picture ->
                checked = null
                actions.use(card.id, picture)
                note = "Picture saved for this card" to null
            },
            onTryAgain = { checked = null; unreadable = false; pick() },
            onClose = { checked = null; unreadable = false },
        )
    }
    return MyPictureState(
        pick = pick,
        askRemove = {
            val old = actions.remove(card.id)
            note = "Your picture was removed" to old?.let { picture -> { actions.use(card.id, picture) } }
        },
        note = noteState,
    )
}

/** The button on a blank card. */
@Composable
fun UseMyPictureButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.White),
        ) { Text("+ Use my picture", style = MaterialTheme.typography.labelLarge) }
    }
}

/** "Your picture" on the card itself, bottom left. */
@Composable
fun YourPictureChip(from: PictureFrom, modifier: Modifier = Modifier) {
    val text = when (from) {
        PictureFrom.Mine -> "Your picture"
        PictureFrom.Friend -> "Friend's picture"
        else -> return
    }
    Box(modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.BottomStart) {
        Text(
            text,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xAA000000)).padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

/** Under the card: change or remove your picture (or replace a friend's with yours). */
@Composable
fun MyPictureRow(from: PictureFrom, state: MyPictureState, modifier: Modifier = Modifier) {
    if (from != PictureFrom.Mine && from != PictureFrom.Friend) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (from == PictureFrom.Mine) {
            TextButton(onClick = state.pick) { Text("Change picture") }
            TextButton(onClick = state.askRemove) { Text("Remove", color = AppColors.Danger) }
        } else {
            TextButton(onClick = state.pick) { Text("Use my picture") }
        }
    }
}

@Composable
private fun PictureCheckDialog(
    card: Card,
    checking: Boolean,
    checked: PictureChecker.Checked?,
    unreadable: Boolean,
    onUse: (Bitmap) -> Unit,
    onTryAgain: () -> Unit,
    onClose: () -> Unit,
) {
    Dialog(onDismissRequest = { if (!checking) onClose() }) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(AppColors.Surface).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            checked?.card?.let { picture ->
                Image(
                    picture.asImageBitmap(),
                    contentDescription = "The picture you chose",
                    // The whole card, at card shape (not cut off at the sides).
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.width(96.dp).aspectRatio(63f / 88f).clip(RoundedCornerShape(6.dp)),
                )
            }
            when {
                checking -> {
                    CircularProgressIndicator(color = AppColors.Accent)
                    Text("Checking the picture…", style = MaterialTheme.typography.titleMedium, color = AppColors.Ink)
                }
                unreadable -> {
                    Title("Couldn't open that picture")
                    Text("Try another one.", color = AppColors.Muted, textAlign = TextAlign.Center)
                    PrimaryButton("Try another picture", onTryAgain)
                    TextButton(onClick = onClose) { Text("Cancel") }
                }
                checked != null -> {
                    val r = checked.result
                    Title(
                        when (r.outcome) {
                            PictureCheck.Outcome.Match -> "This is the right card"
                            PictureCheck.Outcome.Unsure -> if (r.number == PictureCheck.Mark.Wrong) "Different number" else "Couldn't read everything"
                            PictureCheck.Outcome.NotThisCard -> "This isn't ${card.name}"
                        },
                    )
                    CheckLine("Card shape", r.shape, if (r.shape == PictureCheck.Mark.Ok) "Found" else "No card found in the picture")
                    CheckLine("Number", r.number, when (r.number) {
                        PictureCheck.Mark.Ok -> "Reads ${r.readNumber ?: card.number}"
                        PictureCheck.Mark.Wrong -> "Reads ${r.readNumber}, expected ${card.number}"
                        PictureCheck.Mark.Unread -> r.readNumber?.let { "Not clear (reads $it), expected ${card.number}" }
                            ?: "Couldn't read it, expected ${card.number}"
                        PictureCheck.Mark.Skipped -> "Not checked"
                    })
                    CheckLine("Name", r.name, when (r.name) {
                        PictureCheck.Mark.Ok -> "Reads \"${r.readName ?: card.name}\""
                        PictureCheck.Mark.Wrong -> "Reads \"${r.readName}\", expected \"${card.name}\""
                        PictureCheck.Mark.Unread -> "Couldn't read it, expected \"${card.name}\""
                        PictureCheck.Mark.Skipped -> "Not checked"
                    })
                    val picture = checked.card
                    when (r.outcome) {
                        PictureCheck.Outcome.Match -> {
                            if (picture != null) PrimaryButton("Use this picture", { onUse(picture) })
                            TextButton(onClick = onClose) { Text("Cancel") }
                        }
                        PictureCheck.Outcome.Unsure -> {
                            Text(
                                if (r.number == PictureCheck.Mark.Wrong) {
                                    "The name matches but the number is different. Reprint sets often show the original card's number. If this is the right card, use it."
                                } else {
                                    "Nothing disagrees, but one part is hard to read. Try a sharper picture, or use it anyway."
                                },
                                color = AppColors.Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
                            )
                            PrimaryButton("Try another", onTryAgain)
                            if (picture != null) TonalButton("Use anyway", { onUse(picture) })
                        }
                        PictureCheck.Outcome.NotThisCard -> {
                            Text(
                                "Pick a picture of this exact card, with its number showing.",
                                color = AppColors.Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
                            )
                            PrimaryButton("Try another picture", onTryAgain)
                            TextButton(onClick = onClose) { Text("Cancel") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = AppColors.Ink, textAlign = TextAlign.Center)
}

/** One check: a round tick, cross or dash, what was checked, and what was read. */
@Composable
private fun CheckLine(label: String, mark: PictureCheck.Mark, detail: String) {
    val (symbol, fill) = when (mark) {
        PictureCheck.Mark.Ok -> "✓" to AppColors.Success
        PictureCheck.Mark.Wrong -> "✕" to AppColors.Danger
        PictureCheck.Mark.Unread -> "?" to AppColors.Danger
        PictureCheck.Mark.Skipped -> "–" to AppColors.Border
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, AppColors.Border, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(fill), contentAlignment = Alignment.Center) {
            Text(symbol, color = if (mark == PictureCheck.Mark.Skipped) AppColors.Muted else Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label, color = AppColors.Ink, style = MaterialTheme.typography.bodyMedium)
            Text(detail, color = AppColors.Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** A short note at the bottom of the screen, with Undo when there's something to undo. */
@Composable
private fun UndoNote(text: String, onUndo: (() -> Unit)?) {
    Box(Modifier.fillMaxSize().navigationBarsPadding().padding(16.dp), contentAlignment = Alignment.BottomCenter) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF222222)).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, color = Color.White, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(vertical = 10.dp))
            if (onUndo != null) TextButton(onClick = onUndo) { Text("Undo", color = Color(0xFFB3A8FF)) }
        }
    }
}
