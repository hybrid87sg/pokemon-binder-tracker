package com.hybrid87sg.bindertracker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.hybrid87sg.bindertracker.data.ExpansionOption
import com.hybrid87sg.bindertracker.ui.components.CollectingDropdown
import com.hybrid87sg.bindertracker.ui.components.holoTopStripe
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.hybrid87sg.bindertracker.data.Binder
import com.hybrid87sg.bindertracker.data.BinderResize
import com.hybrid87sg.bindertracker.data.BinderSize
import android.net.Uri
import com.hybrid87sg.bindertracker.ui.theme.appBackground
import com.hybrid87sg.bindertracker.ui.components.PrimaryButton
import com.hybrid87sg.bindertracker.ui.components.BottomBar
import com.hybrid87sg.bindertracker.ui.components.BackButton
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import com.hybrid87sg.bindertracker.ui.theme.PagePattern
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.hybrid87sg.bindertracker.data.CoverPicture
import com.hybrid87sg.bindertracker.data.CoverPlacement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.Role
import com.hybrid87sg.bindertracker.ui.components.BinderTurn
import com.hybrid87sg.bindertracker.ui.components.CoverLook
import com.hybrid87sg.bindertracker.ui.components.colorFromHex
import com.hybrid87sg.bindertracker.ui.components.coverPictureSize
import com.hybrid87sg.bindertracker.ui.components.drawCover
import com.hybrid87sg.bindertracker.ui.components.loadCoverBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Change an existing binder's name, spine colour, size, cover, collected
 * expansions and page pattern. Opened from Me > Your binders.
 *
 * It's the same form as "New binder", filled in with the binder's current
 * choices, plus the Page pattern section and Delete binder at the bottom.
 * Someone with a view-only binder gets just the Page pattern (it's theirs,
 * on their phone) and Leave binder. [filledPositions] lists the pocket numbers that hold a card
 * (across every page), so we can warn before a smaller size moves cards.
 */
@Composable
fun EditBinderScreen(
    binder: Binder,
    pageCount: Int,
    filledPositions: List<Int>,
    onCancel: () -> Unit,
    onSave: (name: String, colorHex: String, size: BinderSize, collecting: List<String>, countSecretRares: Boolean, texture: com.hybrid87sg.bindertracker.data.BinderTexture) -> Unit,
    // Every expansion, for the "Collecting" section.
    expansions: List<ExpansionOption> = emptyList(),
    // This binder's cover picture (the owner's, shared with everyone in the binder), or null.
    cover: CoverPicture? = null,
    // Copies a picked photo to a temporary file; null if it couldn't be read.
    importCover: suspend (Uri) -> String? = { null },
    // Saves the cover picture (null path = remove it).
    onSaveCover: (path: String?, placement: CoverPlacement) -> Unit = { _, _ -> },
    // Throws away a picked photo that wasn't saved.
    discardCoverDraft: (String?) -> Unit = {},
    // This binder's page pattern on this phone, and where to save a changed one.
    initialPattern: PagePattern = PagePattern(),
    onSavePattern: (PagePattern) -> Unit = {},
    // Deletes the binder (owner) or leaves it (shared with you). Asks first.
    onDelete: () -> Unit = {},
) {
    var pattern by remember { mutableStateOf(initialPattern) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    if (confirmDelete) {
        DeleteBinderDialog(binder, onDismiss = { confirmDelete = false }, onConfirm = { confirmDelete = false; onDelete() })
    }
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp >= 600 && it.screenHeightDp >= 480 }
    if (!binder.canEdit) {
        PatternOnlyScreen(
            binder = binder,
            pattern = pattern,
            onChange = { pattern = it },
            wide = wide,
            onCancel = onCancel,
            onSave = { onSavePattern(pattern); onCancel() },
            onLeave = { confirmDelete = true },
        )
        return
    }
    // The cover picture being edited: nothing is kept until "Save changes".
    var coverPath by rememberSaveable { mutableStateOf(cover?.path) }
    var coverX by rememberSaveable { mutableStateOf(cover?.placement?.x ?: 0.5f) }
    var coverY by rememberSaveable { mutableStateOf(cover?.placement?.y ?: 0.5f) }
    var coverZoom by rememberSaveable { mutableStateOf(cover?.placement?.zoom ?: 1f) }
    var coverChanged by rememberSaveable { mutableStateOf(false) }
    var adjusting by rememberSaveable { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val picture by produceState<ImageBitmap?>(null, coverPath) {
        value = coverPath?.let { p -> withContext(Dispatchers.IO) { loadCoverBitmap(p) } }
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            reading = true
            scope.launch {
                val path = importCover(uri)
                reading = false
                if (path != null) {
                    if (coverPath != cover?.path) discardCoverDraft(coverPath)
                    coverPath = path
                    coverX = 0.5f; coverY = 0.5f; coverZoom = 1f
                    coverChanged = true
                    adjusting = true
                }
            }
        }
    }
    val leave = {
        if (coverPath != cover?.path) discardCoverDraft(coverPath)
        onCancel()
    }
    var collecting by rememberSaveable { mutableStateOf(binder.followedSetIds) }
    // The live page preview (inside the Page pattern section folded, on the right unfolded).
    val preview: @Composable (Int, Int, String) -> Unit = { cols, rows, hex ->
        PagePatternPreview(pattern, cols, rows, colorFromHex(hex))
    }
    val inlinePreview: @Composable () -> Unit = { preview(binder.columns, binder.rows, binder.colorHex) }
    var secret by rememberSaveable { mutableStateOf(binder.countSecretRares) }
    BinderForm(
        title = "Edit binder",
        initialName = binder.name,
        initialColorHex = binder.colorHex,
        initialSize = BinderSize.of(binder.columns, binder.rows),
        initialTexture = binder.coverTexture,
        saveText = "Save changes",
        onCancel = leave,
        onSave = { name, colorHex, size, texture ->
            if (coverChanged) onSaveCover(coverPath, CoverPlacement(coverX, coverY, coverZoom))
            if (pattern != initialPattern) onSavePattern(pattern)
            onSave(name, colorHex, size, collecting, secret, texture)
        },
        side = if (wide) preview else null,
        coverPreview = { n, hex, t, h -> StraightCover(n, hex, picture, CoverPlacement(coverX, coverY, coverZoom), height = h, texture = t) },
        sizeNote = { size -> SizeChangeNote(binder, size, pageCount, filledPositions) },
        extra = {
            CoverSection(
                binder = binder,
                picture = picture,
                placement = CoverPlacement(coverX, coverY, coverZoom),
                hasPicture = coverPath != null,
                reading = reading,
                onChoose = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onAdjust = { adjusting = true },
                onRemove = {
                    if (coverPath != cover?.path) discardCoverDraft(coverPath)
                    coverPath = null
                    coverChanged = true
                },
            )
            CollectingSection(
                expansions = expansions,
                names = collecting.map { id -> expansions.firstOrNull { it.id == id }?.name ?: id },
                ids = collecting,
                secret = secret,
                onChange = { collecting = it },
                onSecret = { secret = it },
            )
            PagePatternSection(
                pattern = pattern,
                onChange = { pattern = it },
                preview = if (wide) null else inlinePreview,
            )
            DeleteBinderButton(binder) { confirmDelete = true }
        },
    )
    val shown = picture
    if (adjusting && shown != null) {
        CoverAdjustSheet(
            picture = shown,
            color = colorFromHex(binder.colorHex),
            name = binder.name,
            initial = CoverPlacement(coverX, coverY, coverZoom),
            onDismiss = { adjusting = false },
            onDone = { p ->
                coverX = p.x; coverY = p.y; coverZoom = p.zoom
                coverChanged = true
                adjusting = false
            },
        )
    }
}

/** "Collecting": the expansions this binder follows, for the Missing cards page. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CollectingSection(
    expansions: List<ExpansionOption>,
    names: List<String>,
    ids: List<String>,
    secret: Boolean,
    onChange: (List<String>) -> Unit,
    onSecret: (Boolean) -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(AppColors.Surface).holoTopStripe().border(1.dp, AppColors.Border, shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column {
            Text("Collecting", style = MaterialTheme.typography.titleMedium)
            Text(
                "The Missing cards page lists the cards from these expansions that aren't in the binder yet.",
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.Muted,
            )
        }
        CollectingDropdown(expansions = expansions, selected = ids, onChange = onChange)
        // The ticked expansions as small chips (tap one to untick it).
        if (ids.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ids.zip(names).forEach { (id, name) ->
                    Surface(
                        onClick = { onChange(ids - id) },
                        shape = RoundedCornerShape(50),
                        color = AppColors.Surface2,
                        modifier = Modifier.semantics { contentDescription = "$name, tap to untick" },
                    ) {
                        Text("$name  ×", style = MaterialTheme.typography.bodySmall, color = AppColors.Ink, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Count secret rares", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text("Master set: cards numbered past the set size. Just on this phone.", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
            }
            com.hybrid87sg.bindertracker.ui.components.TickSwitch(checked = secret, onCheckedChange = onSecret)
        }
    }
}

/** Explains what a new size will do to the pages and cards already in the binder. */
@Composable
private fun SizeChangeNote(binder: Binder, size: BinderSize, pageCount: Int, filledPositions: List<Int>) {
    if (size.pockets == binder.pocketsPerPage || pageCount == 0) return
    val moving = filledPositions.count { it >= size.pockets }
    val lines = buildList {
        if (size.pockets > binder.pocketsPerPage) {
            add("Each page gets ${size.pockets - binder.pocketsPerPage} more empty pockets. No cards move.")
        } else if (moving == 0) {
            add("The pockets that go away are empty, so no cards move.")
        } else {
            val pages = BinderResize.pagesNeeded(moving, size.pockets)
            add(
                "${plural(moving, "card")} won't fit the smaller pages. They'll move, in order, " +
                    "onto ${plural(pages, "new page")} at the back. Every other card stays where it is.",
            )
        }
    }
    Text(
        lines.joinToString("\n\n"),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(14.dp),
    )
}

private fun plural(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"

/**
 * "Cover picture": a photo on the binder's cover, shown flat and straight
 * on. The owner's cover is shared with everyone in the binder, so only the
 * owner can change it; friends see a note saying who can.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoverSection(
    binder: Binder,
    picture: ImageBitmap?,
    placement: CoverPlacement,
    hasPicture: Boolean,
    reading: Boolean,
    onChoose: () -> Unit,
    onAdjust: () -> Unit,
    onRemove: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val owner = binder.isOwner
    val ownerName = binder.ownerName ?: "the owner"
    Column(
        Modifier.fillMaxWidth().clip(shape).background(AppColors.Surface).holoTopStripe().border(1.dp, AppColors.Border, shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column {
            Text("Cover picture", style = MaterialTheme.typography.titleMedium)
            Text(
                when {
                    !owner -> "$ownerName chose this cover. It's the same on every phone in this binder."
                    binder.isShared -> "Put your own picture on the cover. Everyone you share this binder with sees it too."
                    else -> "Put your own picture on the cover. The spine keeps its colour and label."
                },
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.Muted,
            )
        }
        val canAdjust = owner && hasPicture && picture != null
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            StraightCover(
                name = binder.name,
                colorHex = binder.colorHex,
                picture = picture,
                placement = placement,
                texture = binder.coverTexture,
                modifier = if (canAdjust) {
                    Modifier.clickable(onClickLabel = "Adjust cover picture", role = Role.Button, onClick = onAdjust)
                } else {
                    Modifier
                },
            )
            if (canAdjust) {
                Text("Tap the cover to adjust", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted, modifier = Modifier.padding(top = 6.dp))
            }
        }
        if (owner) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onChoose,
                    enabled = !reading,
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.White),
                ) { Text(if (reading) "Opening…" else if (hasPicture) "Change picture" else "Choose picture") }
                if (hasPicture) {
                    OutlinedButton(onClick = onAdjust, enabled = picture != null) { Text("Adjust", color = AppColors.Ink) }
                    OutlinedButton(onClick = onRemove) { Text("Remove", color = AppColors.Ink) }
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppColors.Surface2).padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LockIcon(AppColors.Muted)
                Text("Only $ownerName (the owner) can change the cover.", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
            }
        }
    }
}

/** A small padlock. */
@Composable
private fun LockIcon(tint: Color) {
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val line = 1.8.dp.toPx()
        // Shackle: a rounded arch over the body.
        drawRoundRect(tint, topLeft = Offset(w * 0.28f, w * 0.06f), size = Size(w * 0.44f, w * 0.6f), cornerRadius = CornerRadius(w * 0.22f), style = Stroke(line))
        drawRoundRect(tint, topLeft = Offset(w * 0.14f, w * 0.44f), size = Size(w * 0.72f, w * 0.5f), cornerRadius = CornerRadius(2.dp.toPx()))
    }
}

/**
 * The binder's front cover seen straight on, with a thin strip of spine on
 * the left: exactly how the picture sits on the cover.
 */
@Composable
internal fun StraightCover(
    name: String,
    colorHex: String,
    picture: ImageBitmap?,
    placement: CoverPlacement,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 260.dp,
    texture: com.hybrid87sg.bindertracker.data.BinderTexture = com.hybrid87sg.bindertracker.data.BinderTexture.Default,
) {
    val measurer = rememberTextMeasurer()
    val color = colorFromHex(colorHex)
    val spine = height * (22f / 260f)
    Box(modifier) {
        Canvas(
            Modifier
                .size(spine + height * BinderTurn.COVER_RATIO, height)
                .semantics { contentDescription = if (picture != null) "Cover of $name with a picture" else "Cover of $name" },
        ) {
            val s = spine.toPx()
            // Spine edge: rounded on the outside, shaded like a curved back.
            drawRoundRect(
                Brush.horizontalGradient(
                    0f to lerp(color, Color.Black, 0.45f),
                    0.45f to color,
                    1f to lerp(color, Color.Black, 0.3f),
                    startX = 0f,
                    endX = s,
                ),
                size = Size(s + 6.dp.toPx(), size.height),
                cornerRadius = CornerRadius(5.dp.toPx()),
            )
            drawRect(Color.Black.copy(alpha = 0.4f), topLeft = Offset(s - 1.dp.toPx(), 0f), size = Size(1.dp.toPx(), size.height))
            translate(left = s) {
                drawCover(Size(size.width - s, size.height), CoverLook(color, name, picture, placement, texture), hingeOnLeft = true, measurer = measurer)
            }
        }
    }
}

/**
 * Adjust picture: drag the picture to move it on the cover, and pinch or use
 * the slider to zoom. The stitching and crease are drawn on top so you
 * can see what they'll cover. The picture always fills the cover.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CoverAdjustSheet(
    picture: ImageBitmap,
    color: androidx.compose.ui.graphics.Color,
    name: String,
    initial: CoverPlacement,
    onDismiss: () -> Unit,
    onDone: (CoverPlacement) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var place by remember { mutableStateOf(initial) }
    val measurer = rememberTextMeasurer()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = AppColors.Surface) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Text("Adjust picture", style = MaterialTheme.typography.titleLarge)
                Text("Drag the picture to move it. Pinch or use the slider to zoom.", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
            }
            val frameH = 280.dp
            Canvas(
                Modifier
                    .size(frameH * BinderTurn.COVER_RATIO, frameH)
                    .semantics { contentDescription = "Cover picture. Drag to move, pinch to zoom." }
                    .pointerInput(picture) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val frame = Size(size.width.toFloat(), size.height.toFloat())
                            val z = (place.zoom * zoom).coerceIn(1f, CoverPlacement.MAX_ZOOM)
                            val (dw, dh) = coverPictureSize(picture, z, frame)
                            val overX = dw - frame.width
                            val overY = dh - frame.height
                            place = CoverPlacement(
                                x = if (overX > 0.5f) place.x - pan.x / overX else place.x,
                                y = if (overY > 0.5f) place.y - pan.y / overY else place.y,
                                zoom = z,
                            ).clamped()
                        }
                    },
            ) {
                drawCover(size, CoverLook(color, name, picture, place), hingeOnLeft = true, measurer = measurer)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("−", fontSize = 20.sp, color = AppColors.Muted)
                Slider(
                    value = place.zoom,
                    onValueChange = { place = place.copy(zoom = it).clamped() },
                    valueRange = 1f..CoverPlacement.MAX_ZOOM,
                    colors = SliderDefaults.colors(thumbColor = AppColors.Accent, activeTrackColor = AppColors.Accent, inactiveTrackColor = AppColors.Border),
                    modifier = Modifier.weight(1f).semantics { contentDescription = "Zoom" },
                )
                Text("+", fontSize = 20.sp, color = AppColors.Muted)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { place = CoverPlacement() }, modifier = Modifier.weight(1f)) { Text("Reset", color = AppColors.Ink) }
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancel", color = AppColors.Ink) }
                Button(
                    onClick = { onDone(place) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.White),
                ) { Text("Done") }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

/** "Delete binder" (owner) or "Leave binder", in red at the very bottom of Edit binder. */
@Composable
private fun DeleteBinderButton(binder: Binder, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        androidx.compose.material3.TextButton(onClick = onClick) {
            Text(
                if (binder.isOwner) "Delete binder" else "Leave binder",
                color = AppColors.Danger,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/**
 * Edit binder for a view-only binder: only the owner can change its name, colour
 * and size, but the page pattern is yours (it's kept on this phone).
 */
@Composable
private fun PatternOnlyScreen(
    binder: Binder,
    pattern: PagePattern,
    onChange: (PagePattern) -> Unit,
    wide: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onLeave: () -> Unit,
) {
    val preview: @Composable () -> Unit = { PagePatternPreview(pattern, binder.columns, binder.rows, colorFromHex(binder.colorHex)) }
    Column(
        Modifier.fillMaxSize().appBackground().statusBarsPadding().navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton("Cancel", onCancel)
            Spacer(Modifier.weight(1f))
            Text("Edit binder", style = MaterialTheme.typography.titleLarge)
        }
        Row(Modifier.weight(1f)) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Text(binder.name, style = MaterialTheme.typography.headlineSmall)
                Text(
                    "${binder.name} is view only, so only ${binder.ownerName ?: "the owner"} can change its name, colour and size. Your page pattern is just for you.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.Muted,
                )
                PagePatternSection(pattern = pattern, onChange = onChange, preview = if (wide) null else preview)
                DeleteBinderButton(binder, onLeave)
            }
            if (wide) {
                Box(Modifier.weight(1f).fillMaxHeight().padding(20.dp), contentAlignment = Alignment.Center) { preview() }
            }
        }
        BottomBar { PrimaryButton(text = "Save changes", onClick = onSave) }
    }
}
