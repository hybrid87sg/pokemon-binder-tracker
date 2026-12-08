package com.hybrid87sg.bindertracker.ui.screens

import com.hybrid87sg.bindertracker.ui.theme.appBackground
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hybrid87sg.bindertracker.data.BinderSize
import com.hybrid87sg.bindertracker.data.BinderTexture
import com.hybrid87sg.bindertracker.ui.components.drawMaterial
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.Brush
import com.hybrid87sg.bindertracker.data.SpineColor
import com.hybrid87sg.bindertracker.ui.components.BackButton
import com.hybrid87sg.bindertracker.ui.components.BottomBar
import com.hybrid87sg.bindertracker.ui.components.ColorMath
import com.hybrid87sg.bindertracker.ui.components.ColourWheel
import com.hybrid87sg.bindertracker.data.CoverPlacement
import com.hybrid87sg.bindertracker.ui.theme.AppColourMath
import com.hybrid87sg.bindertracker.ui.theme.ColourChoice
import androidx.compose.foundation.clickable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import com.hybrid87sg.bindertracker.ui.components.PrimaryButton
import com.hybrid87sg.bindertracker.ui.components.ShelfPlank
import com.hybrid87sg.bindertracker.ui.components.SpineArt
import com.hybrid87sg.bindertracker.ui.components.colorFromHex
import com.hybrid87sg.bindertracker.ui.theme.AppColors

private const val MAX_NAME_LENGTH = 20

@Composable
fun NewBinderScreen(
    onCancel: () -> Unit,
    onCreate: (name: String, colorHex: String, size: BinderSize, texture: BinderTexture) -> Unit,
) {
    BinderForm(
        title = "New binder",
        initialName = "",
        initialColorHex = SpineColor.Red.hex,
        initialSize = BinderSize.Default,
        // New binders start Plain; pick a material below if you like.
        initialTexture = BinderTexture.Default,
        saveText = "Add to shelf",
        onCancel = onCancel,
        onSave = onCreate,
    )
}

/**
 * The form shared by "New binder" and "Edit binder": a live spine preview,
 * the name box, spine colour and binder size. [sizeNote] can show a line
 * under the sizes (Edit binder uses it to warn about cards that won't fit).
 */
@Composable
internal fun BinderForm(
    title: String,
    initialName: String,
    initialColorHex: String,
    initialSize: BinderSize,
    initialTexture: BinderTexture,
    saveText: String,
    onCancel: () -> Unit,
    onSave: (name: String, colorHex: String, size: BinderSize, texture: BinderTexture) -> Unit,
    sizeNote: @Composable (BinderSize) -> Unit = {},
    // More settings under the size (Edit binder adds "Collecting" here).
    extra: @Composable () -> Unit = {},
    // Unfolded: something to show on the right half (Edit binder's live page preview),
    // given the columns, rows and spine colour being chosen. Null = one column.
    side: (@Composable (columns: Int, rows: Int, colorHex: String) -> Unit)? = null,
    // The front cover beside the spine in the preview (Edit binder adds its cover picture).
    coverPreview: @Composable (name: String, colorHex: String, texture: BinderTexture, height: Dp) -> Unit = { n, hex, t, h ->
        StraightCover(n, hex, picture = null, placement = CoverPlacement(), height = h, texture = t)
    },
) {
    // "rememberSaveable" keeps what you typed even if the phone rotates.
    var name by rememberSaveable { mutableStateOf(initialName) }
    // The spine colour as text like "#8C2F2F", so it can be any colour, not just the six.
    var colorHex by rememberSaveable { mutableStateOf(initialColorHex) }
    var spineOpen by rememberSaveable { mutableStateOf(false) }
    // Where the spine colour sits on the three rings (kept, so a grey spine still remembers its hue).
    var rings by remember { mutableStateOf(ringsFor(colorHex)) }
    var columns by rememberSaveable { mutableStateOf(initialSize.columns) }
    var rows by rememberSaveable { mutableStateOf(initialSize.rows) }
    // The cover material and strength, kept as text like "pebbled:medium" so it survives a rotation.
    var textureText by rememberSaveable { mutableStateOf(initialTexture.encode()) }
    val texture = BinderTexture.parse(textureText)
    val size = BinderSize.of(columns, rows)
    val canSave = name.isNotBlank()

    Column(Modifier.fillMaxSize().appBackground().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton("Cancel", onCancel)
            Spacer(Modifier.weight(1f))
            Text(title, style = MaterialTheme.typography.titleLarge)
        }

        Row(Modifier.weight(1f)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Live preview of the spine and the front cover, side by side, as you choose.
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AppColors.ShelfBackground).padding(top = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Bottom) {
                    SpineArt(
                        name = name.trim().ifEmpty { "Name" },
                        tag = size.label,
                        color = colorFromHex(colorHex),
                        width = 72.dp,
                        height = 176.dp,
                        texture = texture,
                    )
                    coverPreview(name.trim().ifEmpty { "Name" }, colorHex, texture, 176.dp)
                }
                ShelfPlank(Modifier.padding(bottom = 14.dp), sideMargin = 12.dp)
            }

            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= MAX_NAME_LENGTH) name = it },
                label = { Text("Binder name") },
                placeholder = { Text("e.g. Vintage") },
                supportingText = { Text("${name.length} / $MAX_NAME_LENGTH") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = AppColors.Surface,
                    focusedContainerColor = AppColors.Surface,
                    unfocusedBorderColor = AppColors.BorderStrong,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            SpineColourSection(
                colorHex = colorHex,
                rings = rings,
                open = spineOpen,
                onToggle = { spineOpen = !spineOpen },
                onRings = { c -> rings = c; colorHex = ColorMath.toHex(ColorMath.spineColour(c.hue, c.strength, c.brightness)) },
                onHex = { hex -> colorHex = hex; rings = ringsFor(hex) },
            )

            MaterialSection(
                texture = texture,
                colorHex = colorHex,
                onChange = { textureText = it.encode() },
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("Binder size", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text("${size.pockets} cards a page", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                    SizeStepper("columns", columns) { columns = it }
                    Text("×", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Muted, modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp))
                    SizeStepper("rows", rows) { rows = it }
                }
                sizeNote(size)
            }

            extra()
        }
        if (side != null) {
            Box(Modifier.weight(1f).fillMaxHeight().padding(20.dp), contentAlignment = Alignment.Center) {
                side(size.columns, size.rows, colorHex)
            }
        }
        }

        BottomBar {
            PrimaryButton(
                text = if (canSave) saveText else "Name your binder to continue",
                enabled = canSave,
                onClick = { onSave(name, colorHex, size, texture) },
            )
        }
    }

}

/** The rings' position for a colour like "#8C2F2F". */
private fun ringsFor(hex: String): ColourChoice {
    val (h, st, b) = ColorMath.spineRings(ColorMath.parseHex(hex) ?: 0xFF8C2F2F.toInt())
    return ColourChoice(h, st, b)
}

/** The ready-made spine colours under the rings: White, then the six classic ones. */
private val SPINE_GEMS: List<Pair<String, String>> = listOf("White" to "#FFFFFF") + SpineColor.entries.map { it.label to it.hex }

/**
 * "Spine colour": a row with the colour that opens the same three rings as the
 * other colour pickers (colour, Plain to Vivid, dark to light), with gems under them.
 * The colour is shared with everyone in the binder.
 */
@Composable
private fun SpineColourSection(
    colorHex: String,
    rings: ColourChoice,
    open: Boolean,
    onToggle: () -> Unit,
    onRings: (ColourChoice) -> Unit,
    onHex: (String) -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val colour = colorFromHex(colorHex)
    val word = when {
        colorHex.equals("#FFFFFF", ignoreCase = true) -> "White"
        else -> SPINE_GEMS.firstOrNull { it.second.equals(colorHex, ignoreCase = true) }?.first ?: colorHex.uppercase()
    }
    Column(Modifier.fillMaxWidth().clip(shape).background(AppColors.Surface).border(1.dp, AppColors.Border, shape)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Close colour rings" else "Change spine colour", onClick = onToggle).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(colour).border(1.dp, AppColors.BorderStrong, CircleShape))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Spine colour", style = MaterialTheme.typography.titleMedium)
                Text("$word · ${if (open) "tap to close" else "tap to change"}", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
            }
            Text(if (open) "⌃" else "⌄", fontSize = 20.sp, color = AppColors.Muted)
        }
        if (open) {
            Column(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Middle ring: colour. Outer ring: Plain to Vivid. Inner ring: dark to light (white at the end).", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                ColourWheel(
                    choice = rings,
                    onChange = onRings,
                    snapHues = emptyList(),
                    strengthEnds = { hue -> Color(ColorMath.spineColour(hue, 0f, rings.brightness)) to Color(ColorMath.spineColour(hue, 1f, rings.brightness)) },
                    brightnessColour = { b -> Color(ColorMath.spineColour(rings.hue, rings.strength, b)) },
                    strengthLabels = "PLAIN" to "VIVID",
                    strengthWord = { if (it < 0.12f) "Plain" else AppColourMath.strengthWord(it) },
                    middle = { c, r -> drawCircle(colour, radius = r, center = c) },
                ) {
                    Text(
                        word,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = if (ColorMath.isLight(ColorMath.parseHex(colorHex) ?: 0)) Color(0xFF1B1B1F) else Color.White,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SPINE_GEMS.forEach { (label, hex) ->
                        val on = hex.equals(colorHex, ignoreCase = true)
                        Box(
                            Modifier.size(38.dp).clip(CircleShape)
                                .then(if (on) Modifier.border(2.dp, AppColors.Ink, CircleShape) else Modifier)
                                .clickable(onClickLabel = label) { onHex(hex) }
                                .semantics { contentDescription = "Spine colour $label"; selected = on; role = Role.RadioButton },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(30.dp).clip(CircleShape).background(colorFromHex(hex)).border(1.dp, AppColors.BorderStrong, CircleShape))
                        }
                    }
                }
            }
        }
    }
}

/**
 * "Cover material": what the binder is made of (Plain, leathers, nylons), each
 * shown as a small swatch in the binder's own colour, then how strongly the
 * texture shows (Soft, Medium, Strong). Shared with everyone in the binder.
 */
@Composable
private fun MaterialSection(texture: BinderTexture, colorHex: String, onChange: (BinderTexture) -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val colour = colorFromHex(colorHex)
    val plain = texture.material == BinderTexture.Material.Plain
    Column(
        Modifier.fillMaxWidth().clip(shape).background(AppColors.Surface).border(1.dp, AppColors.Border, shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            Text("Cover material", style = MaterialTheme.typography.titleMedium)
            Text(texture.material.label, style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BinderTexture.Material.entries.forEach { m ->
                val on = m == texture.material
                val swatchShape = RoundedCornerShape(12.dp)
                Column(
                    Modifier.width(76.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClickLabel = m.label) { onChange(texture.copy(material = m)) }
                        .semantics { contentDescription = "Cover material ${m.label}"; selected = on; role = Role.RadioButton }
                        .padding(3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Canvas(
                        Modifier.size(70.dp, 52.dp)
                            .clip(swatchShape)
                            .border(if (on) 2.5.dp else 1.dp, if (on) AppColors.Accent else AppColors.BorderStrong, swatchShape),
                    ) {
                        drawRect(colour)
                        // Each swatch shows the material at the strength you've picked.
                        drawMaterial(BinderTexture(m, texture.strength), size, plainAlpha = 0.55f)
                        drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.Black.copy(alpha = 0.14f))))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        m.label,
                        fontSize = 11.5.sp,
                        lineHeight = 13.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        color = if (on) AppColors.Ink else AppColors.Muted,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        maxLines = 2,
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                if (plain) "Texture strength · pick a material first" else "Texture strength",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (plain) AppColors.Muted else AppColors.Ink,
            )
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(AppColors.Surface2).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BinderTexture.Strength.entries.forEach { st ->
                    val on = st == texture.strength
                    Box(
                        Modifier.weight(1f).heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (on && !plain) AppColors.Accent else Color.Transparent)
                            .clickable(enabled = !plain, onClickLabel = st.label) { onChange(texture.copy(strength = st)) }
                            .semantics { contentDescription = "Texture strength ${st.label}"; selected = on; role = Role.RadioButton },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            st.label,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                plain -> AppColors.Muted.copy(alpha = 0.6f)
                                on -> AppColors.White
                                else -> AppColors.Ink
                            },
                        )
                    }
                }
            }
        }
    }
}

/** A − number + stepper for the columns or rows (1 to 4). */
@Composable
private fun SizeStepper(label: String, value: Int, onChange: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.clip(RoundedCornerShape(50)).border(1.5.dp, AppColors.BorderStrong, RoundedCornerShape(50)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepButton("−", "Fewer $label", enabled = value > BinderSize.MIN) { onChange(value - 1) }
            Text(
                "$value",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = AppColors.Ink,
                modifier = Modifier.width(30.dp).semantics { contentDescription = "$value $label" },
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            StepButton("+", "More $label", enabled = value < BinderSize.MAX) { onChange(value + 1) }
        }
    }
}

@Composable
private fun StepButton(symbol: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .clickable(enabled = enabled, onClickLabel = description, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = if (enabled) AppColors.AccentText else AppColors.Border)
    }
}
