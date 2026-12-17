package com.hybrid87sg.bindertracker.ui.screens

import com.hybrid87sg.bindertracker.ui.theme.appBackground
import com.hybrid87sg.bindertracker.ui.theme.windowBackground
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.semantics.heading
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.ui.unit.dp
import com.hybrid87sg.bindertracker.R
import com.hybrid87sg.bindertracker.auth.AppUser
import com.hybrid87sg.bindertracker.ui.components.BackButton
import com.hybrid87sg.bindertracker.ui.components.holoBrush
import com.hybrid87sg.bindertracker.ui.components.pressSquish
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import java.time.LocalDate
import com.hybrid87sg.bindertracker.data.ArtWaiting
import com.hybrid87sg.bindertracker.data.OfflineArtStatus
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import com.hybrid87sg.bindertracker.ui.theme.ThemeMode
import com.hybrid87sg.bindertracker.ui.components.AppColourRow
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalConfiguration
import com.hybrid87sg.bindertracker.ui.components.SettingsGroup
import com.hybrid87sg.bindertracker.ui.components.SettingsRow
import com.hybrid87sg.bindertracker.ui.components.Motion
import com.hybrid87sg.bindertracker.ui.theme.AppShapes
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.saveable.rememberSaveable
import com.hybrid87sg.bindertracker.ui.components.TonalButton

/** Totals shown on the Account screen. */
data class CollectionStats(val cards: Int, val pages: Int, val binders: Int)

@Composable
fun AccountScreen(
    user: AppUser,
    version: String,
    updateMessage: String?,
    onCheckForUpdates: () -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onBack: () -> Unit,
    onSignOut: () -> Unit,
    backupMessage: String? = null,
    backupBusy: Boolean = false,
    onBackUp: (Uri) -> Unit = {},
    onRestore: (Uri) -> Unit = {},
    // Totals for the stat tiles; null hides them.
    stats: CollectionStats? = null,
    // True while binders are kept in the Google account; [syncProblem] says why not, if something's wrong.
    syncActive: Boolean = false,
    syncProblem: String? = null,
    // False on the Me tab, where the tab bar takes you back instead.
    showBack: Boolean = true,
    // Card pictures saved for offline use; null hides the section.
    offlineArt: OfflineArtStatus? = null,
    onSaveMissingArt: (Boolean) -> Unit = {},
    onArtOnMobileData: (Boolean) -> Unit = {},
    onDownloadArtAgain: () -> Unit = {},
    // Opens Me > Card back. Null hides the row.
    onOpenCardBack: (() -> Unit)? = null,
    // App updates: the version GitHub has, whether it's downloaded, and the two switches.
    updates: com.hybrid87sg.bindertracker.update.UpdateState? = null,
    onInstallUpdate: () -> Unit = {},
    onAutoUpdate: (Boolean) -> Unit = {},
    onUpdatesOnMobileData: (Boolean) -> Unit = {},
    // Me > Your binders: every binder on the shelf; tapping one opens Edit binder.
    binders: List<com.hybrid87sg.bindertracker.data.Binder> = emptyList(),
    onEditBinder: ((com.hybrid87sg.bindertracker.data.Binder) -> Unit)? = null,
) {
    // Android's own "Save to" and "Open" screens. The person picks where the
    // file goes (Google Drive, Downloads, ...); we get back a link to it.
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) onBackUp(uri)
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onRestore(uri)
    }

    val config = LocalConfiguration.current
    val unfolded = config.screenWidthDp >= 600 && config.screenHeightDp >= 480
    val clearance = com.hybrid87sg.bindertracker.ui.components.LocalTabBarClearance.current
    val sidePad = if (unfolded) 28.dp else 16.dp

    // ---- Which sub page is open ----
    // Folded: null shows the Me menu; a section slides its own page in over it.
    // Unfolded: the menu stays on the left and the chosen page sits on the right.
    var open by rememberSaveable { mutableStateOf<MeSection?>(null) }
    val showBinders = onEditBinder != null && binders.isNotEmpty()
    val sections = MeSection.entries.filter {
        when (it) {
            MeSection.Binders -> showBinders
            MeSection.Offline -> offlineArt != null
            else -> true
        }
    }
    // A page whose section went away (say, the last binder was deleted) closes.
    val current = open?.takeIf { it in sections }
    val shown = current ?: if (unfolded) MeSection.Appearance else null
    // Folded, the phone's back gesture closes the sub page before it leaves Me.
    BackHandler(enabled = !unfolded && current != null) { open = null }
    // Kept out here so the menu stays where you scrolled it after a sub page closes.
    val menuScroll = rememberScrollState()
    // Signing out asks first, so a stray tap can't do it.
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }

    // ---- What each sub page holds (the same settings as before, just moved) ----
    val appearance: @Composable () -> Unit = {
        SettingsGroup {
            Column(Modifier.fillMaxWidth().background(AppColors.Group).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemePicker(selected = themeMode, onSelect = onThemeModeChange)
                Text(
                    if (themeMode == ThemeMode.System) "Light or dark, matching your phone's own setting."
                    else "Always ${themeMode.label.lowercase()}, whatever your phone is set to.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.Muted,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
            // Your own app colours and background glitter (opens the colour sheet).
            AppColourRow()
            onOpenCardBack?.let { o -> CardBackRow(o) }
            NameTagsRow()
            ScanButtonRow()
            CatchRow()
        }
    }
    // Your binders: tap one to change its name, colour, size, cover and page pattern.
    val yourBinders: @Composable () -> Unit = {
        SettingsGroup {
            binders.forEach { b ->
                SettingsRow(
                    title = b.name,
                    subtitle = buildList {
                        add("${b.columns}×${b.rows}")
                        when {
                            !b.canEdit -> add("View only · page pattern")
                            !b.isOwner -> add("Shared by ${b.ownerName ?: "a friend"}")
                            b.memberCount > 1 -> add("Shared with ${b.memberCount - 1}")
                        }
                    }.joinToString(" · "),
                    leading = {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(14.dp))
                                .background(com.hybrid87sg.bindertracker.ui.components.colorFromHex(b.colorHex)),
                        )
                    },
                    onClick = { onEditBinder?.invoke(b) },
                )
            }
        }
    }
    val offline: @Composable () -> Unit = {
        offlineArt?.let { art -> OfflineArtSection(art, onSaveMissingArt, onArtOnMobileData, onDownloadArtAgain) }
    }
    val backups: @Composable () -> Unit = {
        Column {
            SettingsGroup {
                SettingsRow(
                    title = "Back up binders",
                    subtitle = "One file with every binder, page and photo. Keep it in Google Drive or Downloads.",
                    icon = R.drawable.ic_download,
                    onClick = if (backupBusy) null else { { saveBackup.launch("binder-backup-${LocalDate.now()}.zip") } },
                )
                SettingsRow(
                    title = "Restore from a backup",
                    subtitle = "If you change or reset your phone",
                    icon = R.drawable.ic_restore,
                    // Some file apps don't label zip files properly, so allow any file;
                    // the app checks it really is a backup before using it.
                    onClick = if (backupBusy) null else { { openBackup.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) } },
                )
            }
            if (backupMessage != null) {
                Text(
                    backupMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.Muted,
                    modifier = Modifier.padding(start = 6.dp, top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
    val fixes: @Composable () -> Unit = { ResetAnimationsSection() }
    val newer = updates?.available
    val versionRow: @Composable () -> Unit = {
        SettingsGroup {
            SettingsRow(
                title = "App version $version",
                subtitle = updateMessage ?: when {
                    newer != null && updates?.ready == true -> "Version ${newer.versionName} is ready · tap to install"
                    newer != null -> "Version ${newer.versionName} is out · tap to download"
                    else -> "Check for updates"
                },
                icon = R.drawable.ic_info,
                onClick = if (newer != null) onInstallUpdate else onCheckForUpdates,
                trailing = if (newer != null) { { NewBadge() } } else null,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (updates != null) {
                ArtSwitch(
                    "Download updates automatically",
                    "Checks every few hours, even when the app is closed. Installing still needs your tap.",
                    R.drawable.ic_download,
                    updates.autoDownload,
                    onAutoUpdate,
                )
                ArtSwitch(
                    "Use mobile data",
                    if (updates.useMobileData) "On: updates and the card list download on any connection."
                    else "Off: updates and the card list wait for Wi-Fi.",
                    R.drawable.ic_wifi,
                    updates.useMobileData,
                    onUpdatesOnMobileData,
                )
            }
        }
    }
    val pageContent: @Composable (MeSection) -> Unit = { s ->
        when (s) {
            MeSection.Binders -> yourBinders()
            MeSection.Offline -> offline()
            MeSection.Backups -> backups()
            MeSection.Appearance -> appearance()
            MeSection.Updates -> versionRow()
            MeSection.Fixes -> fixes()
        }
    }

    // ---- The one-line summary under each menu row ----
    val summary: (MeSection) -> String = { s ->
        when (s) {
            MeSection.Binders -> "${binders.size} ${if (binders.size == 1) "binder" else "binders"} · name, colour, size, cover, pattern"
            MeSection.Offline -> offlineArt?.let { artSummary(it) }.orEmpty()
            MeSection.Backups -> backupMessage ?: "Back up or restore your binders"
            MeSection.Appearance -> listOf(
                if (themeMode == ThemeMode.System) "Matches phone" else themeMode.label,
                (com.hybrid87sg.bindertracker.ui.theme.AppColourSetting.colours
                    ?: listOf(com.hybrid87sg.bindertracker.ui.theme.AppColourMath.CLASSIC))
                    .joinToString(" + ") { com.hybrid87sg.bindertracker.ui.theme.AppColourMath.labelFor(it) },
                com.hybrid87sg.bindertracker.ui.theme.NameTagSetting.style.let {
                    if (it == com.hybrid87sg.bindertracker.ui.theme.NameTagStyle.Off) "No name tags" else "Name tags: ${it.label.lowercase()}"
                },
            ).joinToString(" · ")
            MeSection.Updates -> when {
                newer != null && updates?.ready == true -> "Version ${newer.versionName} is ready to install"
                newer != null -> "Version ${newer.versionName} is out"
                else -> "Version $version"
            }
            MeSection.Fixes -> "Reset animations if something looks stuck"
        }
    }

    // ---- The Me menu: profile card, then two short groups of rows ----
    val menu: @Composable (Modifier) -> Unit = { mod ->
        Column(
            mod.verticalScroll(menuScroll).navigationBarsPadding()
                .padding(start = sidePad, end = if (unfolded) 14.dp else 16.dp, top = 8.dp, bottom = 16.dp + clearance),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // Sign out sits up here, top right, well away from where thumbs usually tap.
                // (2026-12 tidy: no eyebrow; your profile is the top of the page.)
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    if (user.isLocalOnly) SignInPill(onSignOut)
                    else SignOutPill { confirmSignOut = true }
                }
                if (showBack) Text("Account", style = MaterialTheme.typography.headlineLarge)
            }
            ProfileCard(user, stats, syncActive, syncProblem)
            listOf(
                "Collection" to listOf(MeSection.Binders, MeSection.Offline, MeSection.Backups),
                "App" to listOf(MeSection.Appearance, MeSection.Updates, MeSection.Fixes),
            ).forEach { (label, group) ->
                val rows = group.filter { it in sections }
                if (rows.isNotEmpty()) SettingsGroup(label = label) {
                    rows.forEach { s ->
                        SettingsRow(
                            title = s.title,
                            subtitle = summary(s),
                            icon = s.icon,
                            onClick = { open = s },
                            containerColor = if (unfolded && s == shown) AppColors.Tonal else Color.Transparent,
                            // A waiting update gets a badge, so it isn't missed now it's tucked away.
                            trailing = if (s == MeSection.Updates && newer != null) { { NewBadge(); MenuChevron() } } else null,
                            below = if (s == MeSection.Offline && offlineArt != null) { { ArtBar(artFraction(offlineArt)) } } else null,
                        )
                    }
                }
            }
            AboutCard(version)
        }
    }

    Column(Modifier.fillMaxSize().appBackground().statusBarsPadding()) {
        if (showBack) Box(Modifier.padding(start = 12.dp, top = 12.dp)) { BackButton("Shelf", onBack) }
        else Spacer(Modifier.height(28.dp))

        if (unfolded) {
            // Unfolded: menu on the left, the chosen page on the right.
            Row(Modifier.fillMaxSize()) {
                menu(Modifier.weight(0.44f))
                Box(Modifier.width(1.dp).fillMaxHeight().padding(bottom = clearance).background(AppColors.Border))
                Crossfade(targetState = shown ?: MeSection.Appearance, modifier = Modifier.weight(0.56f), label = "me page") { s ->
                    MeSubPage(s, showBack = false, onBack = {}, start = 14.dp, end = sidePad, clearance = clearance) { pageContent(s) }
                }
            }
        } else {
            // Folded: the sub page slides in from the right, over the menu.
            AnimatedContent(
                targetState = current,
                transitionSpec = {
                    val glide = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
                    if (targetState != null) ContentTransform(
                        slideInHorizontally(glide) { it },
                        slideOutHorizontally(glide) { -it / 4 } + fadeOut(),
                        targetContentZIndex = 1f,
                    ) else ContentTransform(
                        slideInHorizontally(glide) { -it / 4 } + fadeIn(),
                        slideOutHorizontally(glide) { it },
                        targetContentZIndex = -1f,
                    )
                },
                modifier = Modifier.fillMaxSize(),
                label = "me sub page",
            ) { s ->
                if (s == null) menu(Modifier.fillMaxSize())
                else MeSubPage(s, showBack = true, onBack = { open = null }, start = sidePad, end = sidePad, clearance = clearance) { pageContent(s) }
            }
        }
    }

    if (confirmSignOut) {
        SignOutSheet(
            onSignOut = { confirmSignOut = false; onSignOut() },
            onStay = { confirmSignOut = false },
        )
    }
}

/**
 * Top-right "Sign out" pill. A soft tinted pill (it used to be red on every visit);
 * the confirm sheet still asks before anything happens.
 */
@Composable
private fun SignOutPill(onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = press,
        shape = com.hybrid87sg.bindertracker.ui.components.morphingPill(press),
        color = AppColors.Tonal,
        contentColor = AppColors.OnTonal,
        modifier = Modifier.heightIn(min = 40.dp).pressSquish(press),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_logout), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Sign out", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}

/** When nobody is signed in, the same spot is an ordinary "Sign in" pill (nothing to warn about). */
@Composable
private fun SignInPill(onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = press,
        shape = AppShapes.Pill,
        color = AppColors.Tonal,
        contentColor = AppColors.OnTonal,
        modifier = Modifier.heightIn(min = 40.dp).pressSquish(press),
    ) {
        Text(
            "Sign in",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

/** "Sign out of this phone?" Asks before signing out. Tapping outside or "Stay signed in" cancels. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignOutSheet(onSignOut: () -> Unit, onStay: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onStay, sheetState = sheetState, containerColor = AppColors.Surface) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(AppColors.Danger.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_warning), contentDescription = null, tint = AppColors.Danger, modifier = Modifier.size(24.dp))
            }
            Text("Sign out of this phone?", style = MaterialTheme.typography.titleLarge, color = AppColors.Ink)
            Text(
                "Your binders stay safe in your Google account and come back when you sign in again. " +
                    "Shared binders stop updating on this phone until then.",
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.Muted,
            )
            Spacer(Modifier.height(4.dp))
            val press = remember { MutableInteractionSource() }
            androidx.compose.material3.Button(
                onClick = onSignOut,
                interactionSource = press,
                shape = AppShapes.Pill,
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Danger, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(52.dp).pressSquish(press),
            ) {
                Text("Sign out", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            TonalButton("Stay signed in", onStay)
        }
    }
}

/** The big rounded card at the top: your picture, name and collection totals. */
@Composable
private fun ProfileCard(user: AppUser, stats: CollectionStats?, syncActive: Boolean, syncProblem: String?) {
    // 2026-12 tidy: no card around it, just your foil picture, name and where your binders are kept.
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(64.dp).clip(androidx.compose.foundation.shape.CircleShape).drawBehind { drawRect(holoBrush(size.width)) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_person), contentDescription = null, tint = AppColors.Black, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (user.isLocalOnly) {
                    Text("Not signed in", style = MaterialTheme.typography.headlineSmall, color = AppColors.Ink)
                    Text("Using this phone only", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal), color = AppColors.Muted)
                } else {
                    Text(user.name ?: "Signed in with Google", style = MaterialTheme.typography.headlineSmall, color = AppColors.Ink)
                    user.email?.let { Text(it, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal), color = AppColors.Muted) }
                }
                // Your totals as one quiet line (they were three tiles).
                stats?.let { st ->
                    Text(
                        "${st.cards} ${if (st.cards == 1) "card" else "cards"} · ${st.pages} ${if (st.pages == 1) "page" else "pages"} · ${st.binders} ${if (st.binders == 1) "binder" else "binders"}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal),
                        color = AppColors.Muted,
                    )
                }
            }
        }
        SyncStrip(user, syncActive, syncProblem)
    }
}

/**
 * Where your binders are kept, shown inside the profile card under the email.
 * Turns red with the reason if syncing has a problem.
 */
@Composable
private fun SyncStrip(user: AppUser, syncActive: Boolean, syncProblem: String?) {
    val problem = !user.isLocalOnly && syncProblem != null
    val tint = if (problem) AppColors.Danger else AppColors.OnTonal
    Row(
        Modifier.fillMaxWidth().clip(AppShapes.Medium)
            .background(if (problem) AppColors.Danger.copy(alpha = 0.14f) else AppColors.Surface)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_cloud), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                when {
                    user.isLocalOnly -> "Saved on this phone only"
                    problem -> "Couldn't save to your Google account"
                    syncActive -> "Saved to your Google account"
                    else -> "Saved to this account on this phone"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (problem) AppColors.Danger else AppColors.Ink,
            )
            val sub = when {
                user.isLocalOnly -> "Sign in with Google to keep binders on every phone and share them"
                problem -> syncProblem
                syncActive -> "Comes back on any phone you sign in on"
                else -> null
            }
            sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (problem) AppColors.Danger else AppColors.Muted) }
        }
    }
}

/**
 * "Offline artwork": how many card pictures are saved on the phone, two
 * switches, and a way to start over. See OfflineArt for how saving works.
 */
@Composable
private fun OfflineArtSection(
    art: OfflineArtStatus,
    onSaveMissing: (Boolean) -> Unit,
    onUseMobileData: (Boolean) -> Unit,
    onDownloadAgain: () -> Unit,
) {
    SettingsGroup {
        // Binder cards save on any connection, so they only ever wait for internet.
        ArtProgress(
            "Cards in your binders",
            art.binderSaved,
            art.binderTotal,
            art.waiting.takeIf { it == ArtWaiting.NoInternet && art.binderSaved < art.binderTotal },
            busy = art.busy,
        )
        ArtProgress(
            "Missing cards in your expansions",
            art.missingSaved,
            art.missingTotal,
            art.waiting.takeIf { art.missingSaved < art.missingTotal },
            busy = art.busy,
            off = !art.saveMissing,
        )
        ArtSwitch(
            "Save Missing cards too",
            "Pictures of cards you're still hunting for",
            R.drawable.ic_tab_missing,
            art.saveMissing,
            onSaveMissing,
        )
        ArtSwitch(
            "Use mobile data",
            if (art.useMobileData) "On: Missing cards also download on mobile data."
            else "Off: Missing cards wait for Wi-Fi. Binder cards always save.",
            R.drawable.ic_wifi,
            art.useMobileData,
            onUseMobileData,
        )
        SettingsRow(
            title = "Download again",
            subtitle = "Using ${megabytes(art.bytes)}. Starts over if pictures look wrong.",
            icon = R.drawable.ic_restore,
            onClick = onDownloadAgain,
        )
    }
}

/** One line of progress: a label, "164 of 431" and a foil bar. */
@Composable
private fun ArtProgress(label: String, saved: Int, total: Int, waiting: ArtWaiting?, busy: Boolean, off: Boolean = false) {
    val fraction = if (total == 0) (if (off) 0f else 1f) else saved.toFloat() / total
    val shown by animateFloatAsState(fraction, tween(600), label = "art progress")
    val done = !off && saved >= total
    SettingsRow(
        title = label,
        subtitle = when {
            off -> "Off"
            total == 0 -> "Nothing to save"
            done -> if (total == 1) "Saved" else "All $total saved"
            waiting == ArtWaiting.NoInternet -> "$saved of $total · waiting for internet"
            waiting == ArtWaiting.Wifi -> "$saved of $total · waiting for Wi-Fi"
            busy -> "$saved of $total"
            // Finished, but a few cards have no picture on either website (brand-new sets).
            else -> "$saved of $total · ${total - saved} ${if (total - saved == 1) "has" else "have"} no picture online"
        },
        icon = R.drawable.ic_image,
        modifier = Modifier.semantics(mergeDescendants = true) {},
        below = {
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(AppShapes.Pill).background(AppColors.Surface2)) {
                Box(
                    Modifier.fillMaxWidth(shown.coerceIn(0f, 1f)).height(6.dp).clip(AppShapes.Pill)
                        .drawBehind { drawRect(holoBrush(size.width)) },
                )
            }
        },
    )
}

/** A setting with a short explanation under it and an on/off switch. The whole row is the switch. */
@Composable
private fun ArtSwitch(title: String, explain: String, icon: Int, on: Boolean, onChange: (Boolean) -> Unit) {
    SettingsRow(
        title = title,
        subtitle = explain,
        icon = icon,
        modifier = Modifier.toggleable(value = on, role = Role.Switch, onValueChange = onChange),
        // The whole row handles the tap, so the switch itself doesn't need to.
        trailing = { com.hybrid87sg.bindertracker.ui.components.TickSwitch(checked = on, onCheckedChange = null) },
    )
}

/** 14_200_000 bytes -> "14 MB"; small amounts in KB. */
private fun megabytes(bytes: Long): String = when {
    bytes < 1_000_000 -> "${(bytes + 999) / 1_000} KB"
    bytes < 10_000_000 -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1_000_000.0)
    else -> "${bytes / 1_000_000} MB"
}

/**
 * Follow phone / Light / Dark as one rounded switch: the picked one is a
 * filled pill; tapping another switches the whole app at once.
 */
@Composable
private fun ThemePicker(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    // A Material 3 Expressive button group: the chosen one widens into an accent pill.
    val modes = ThemeMode.entries
    com.hybrid87sg.bindertracker.ui.components.ButtonGroup(
        options = modes.map { if (it == ThemeMode.System) "Phone" else it.label },
        selected = modes.indexOf(selected),
        onSelect = { onSelect(modes[it]) },
    )
}

/**
 * "Name tags": the tint behind each card's name and number on binder pages.
 * One tag for both lines, a tag per line, or off; and how strong the tint is.
 */
@Composable
private fun NameTagsRow() {
    val context = LocalContext.current
    val style = com.hybrid87sg.bindertracker.ui.theme.NameTagSetting.style
    val strength = com.hybrid87sg.bindertracker.ui.theme.NameTagSetting.strength
    Column(Modifier.fillMaxWidth().background(AppColors.Group).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Name tags", style = MaterialTheme.typography.titleMedium, color = AppColors.Ink, modifier = Modifier.padding(horizontal = 6.dp))
        Text(
            "A tint of your app colour behind each card's name and number on binder pages.",
            style = MaterialTheme.typography.bodySmall, color = AppColors.Muted, modifier = Modifier.padding(horizontal = 6.dp),
        )
        val styles = com.hybrid87sg.bindertracker.ui.theme.NameTagStyle.entries
        com.hybrid87sg.bindertracker.ui.components.ButtonGroup(
            options = styles.map { it.label },
            selected = styles.indexOf(style),
            onSelect = { com.hybrid87sg.bindertracker.ui.theme.NameTagSetting.setStyle(context, styles[it]) },
        )
        if (style != com.hybrid87sg.bindertracker.ui.theme.NameTagStyle.Off) {
            val strengths = com.hybrid87sg.bindertracker.ui.theme.NameTagStrength.entries
            com.hybrid87sg.bindertracker.ui.components.ButtonGroup(
                options = strengths.map { it.label },
                selected = strengths.indexOf(strength),
                onSelect = { com.hybrid87sg.bindertracker.ui.theme.NameTagSetting.setStrength(context, strengths[it]) },
            )
        }
    }
}

/** "Scan button": the look of the Poké Ball you tap to take the photo when scanning. */
@Composable
private fun ScanButtonRow() {
    val context = LocalContext.current
    val style = com.hybrid87sg.bindertracker.ui.theme.ScanButtonSetting.style
    Column(Modifier.fillMaxWidth().background(AppColors.Group).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Scan button", style = MaterialTheme.typography.titleMedium, color = AppColors.Ink)
                Text("The Poké Ball you tap to take the photo when scanning.", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
            }
            // A small preview on the camera's dark background, so the white outline shows too.
            Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0xFF121211)), contentAlignment = Alignment.Center) {
                PokeBall(style, ready = false, modifier = Modifier.size(40.dp))
            }
        }
        val styles = com.hybrid87sg.bindertracker.ui.theme.ScanButtonStyle.entries
        com.hybrid87sg.bindertracker.ui.components.ButtonGroup(
            options = styles.map { it.label },
            selected = styles.indexOf(style),
            onSelect = { com.hybrid87sg.bindertracker.ui.theme.ScanButtonSetting.setStyle(context, styles[it]) },
        )
    }
}

/** "Catch animation": the Poké Ball catch and tune after a scanned card goes in a binder. */
@Composable
private fun CatchRow() {
    val context = LocalContext.current
    val setting = com.hybrid87sg.bindertracker.ui.theme.CatchSetting
    Column(Modifier.fillMaxWidth().background(AppColors.Group).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.padding(horizontal = 6.dp)) {
            Text("Catch animation", style = MaterialTheme.typography.titleMedium, color = AppColors.Ink)
            Text(
                "A Poké Ball catches each card you scan into a binder. Short suits scanning a pile in a row.",
                style = MaterialTheme.typography.bodySmall, color = AppColors.Muted,
            )
        }
        val lengths = com.hybrid87sg.bindertracker.ui.theme.CatchLength.entries
        com.hybrid87sg.bindertracker.ui.components.ButtonGroup(
            options = lengths.map { it.label },
            selected = lengths.indexOf(setting.length),
            onSelect = { setting.setLength(context, lengths[it]) },
        )
        Text("Catch tune", style = MaterialTheme.typography.bodyMedium, color = AppColors.Ink, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
        com.hybrid87sg.bindertracker.ui.components.ButtonGroup(
            options = listOf("On", "Off"),
            selected = if (setting.sound) 0 else 1,
            onSelect = { setting.setSound(context, it == 0) },
        )
    }
}

/** "Card back": which back face-down cards show. Opens the Card back screen. */
@Composable
private fun CardBackRow(onOpen: () -> Unit) {
    val setting = com.hybrid87sg.bindertracker.ui.components.LocalCardBack.current
    SettingsRow(
        title = "Card back",
        subtitle = setting.choice.style.title,
        leading = {
            com.hybrid87sg.bindertracker.ui.components.CardBack(
                Modifier.width(28.dp).aspectRatio(63f / 88f).clip(RoundedCornerShape(4.dp)),
            )
        },
        onClick = onOpen,
    )
}

/**
 * "Fix problems > Reset animations": forgets the saved helpers behind the
 * animations (the page pictures and card spots the 3D binder lines up with,
 * and any card stuck mid-flight). Only press it if something looks stuck or
 * wrong; the openings relearn as each binder is opened again. Cards, offline
 * artwork, photos, covers and settings stay as they are.
 */
@Composable
private fun ResetAnimationsSection() {
    val context = LocalContext.current
    var done by rememberSaveable { mutableStateOf(false) }
    SettingsGroup {
        SettingsRow(
            title = "Reset animations",
            subtitle = if (done) "Done."
            else "If a binder opening or a card looks stuck or wrong. Your cards and settings stay.",
            icon = if (done) R.drawable.ic_check else R.drawable.ic_restore,
            onClick = {
                com.hybrid87sg.bindertracker.ui.three.PageLanding.reset(context)
                com.hybrid87sg.bindertracker.ui.components.CardFlight.reset()
                com.hybrid87sg.bindertracker.ui.components.BinderOpen.reset()
                done = true
            },
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/**
 * "About" card at the bottom of Me: the PokeBinder logo, the app's name and
 * which version is on this phone.
 */
@Composable
private fun AboutCard(version: String) {
    Row(
        Modifier.fillMaxWidth().clip(AppShapes.Large).background(AppColors.Surface).padding(16.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Image(
            painterResource(R.drawable.pokebinder_logo),
            contentDescription = "PokeBinder logo",
            modifier = Modifier.size(64.dp),
        )
        Column {
            Text("PokeBinder", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, color = AppColors.Ink)
            Text("Version $version", style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted)
        }
    }
}

/** The six rows on the Me menu; each opens its own page. */
private enum class MeSection(val title: String, val intro: String, val icon: Int) {
    Binders("Your binders", "Tap a binder to change its name, colour, size, cover and page pattern.", R.drawable.ic_tab_binders),
    Offline("Offline artwork", "Card pictures saved on this phone, so binders look right without internet.", R.drawable.ic_image),
    Backups("Backups", "One file with every binder, page and photo.", R.drawable.ic_download),
    Appearance("Appearance", "How the whole app looks on this phone.", R.drawable.ic_brush),
    Updates("App updates", "Which version you have and how updates download.", R.drawable.ic_info),
    Fixes("Fix problems", "Only needed if something looks wrong.", R.drawable.ic_restore),
}

/** One sub page of Me: a "Me" back button (folded only), a big title, a line about it, then its settings. */
@Composable
private fun MeSubPage(
    section: MeSection,
    showBack: Boolean,
    onBack: () -> Unit,
    start: androidx.compose.ui.unit.Dp,
    end: androidx.compose.ui.unit.Dp,
    clearance: androidx.compose.ui.unit.Dp,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().then(if (showBack) Modifier.windowBackground() else Modifier)
            .verticalScroll(rememberScrollState()).navigationBarsPadding()
            .padding(start = start, end = end, top = 8.dp, bottom = 16.dp + clearance),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (showBack) BackButton("Me", onBack) else Spacer(Modifier.height(4.dp))
        Text(
            section.title,
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() },
        )
        Text(section.intro, style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp))
        content()
    }
}

/** Small accent "New" pill, shown when an app update is waiting. */
@Composable
private fun NewBadge() {
    Text(
        "New",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        modifier = Modifier.clip(AppShapes.Pill).background(AppColors.Accent).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** The ">" at the end of a menu row (drawn by hand when the row also has a badge). */
@Composable
private fun MenuChevron() {
    Spacer(Modifier.width(8.dp))
    Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = AppColors.Muted, modifier = Modifier.size(18.dp))
}

/** How much of the offline artwork is saved, counting Missing cards only when they're switched on. */
private fun artFraction(art: OfflineArtStatus): Float {
    val total = art.binderTotal + if (art.saveMissing) art.missingTotal else 0
    val saved = art.binderSaved + if (art.saveMissing) art.missingSaved else 0
    return if (total == 0) 1f else saved.toFloat() / total
}

/** "All 649 saved · 14 MB" or "212 of 649 saved · 11 MB" under the Offline artwork row. */
private fun artSummary(art: OfflineArtStatus): String {
    val total = art.binderTotal + if (art.saveMissing) art.missingTotal else 0
    val saved = art.binderSaved + if (art.saveMissing) art.missingSaved else 0
    val count = when {
        total == 0 -> "Nothing to save"
        saved >= total -> "All $total saved"
        else -> "$saved of $total saved"
    }
    return "$count · ${megabytes(art.bytes)}"
}

/** A thin foil progress bar (Offline artwork). */
@Composable
private fun ArtBar(fraction: Float) {
    val shown by animateFloatAsState(fraction, tween(600), label = "art bar")
    Spacer(Modifier.height(4.dp))
    Box(Modifier.fillMaxWidth().height(5.dp).clip(AppShapes.Pill).background(AppColors.Surface2)) {
        Box(
            Modifier.fillMaxWidth(shown.coerceIn(0f, 1f)).height(5.dp).clip(AppShapes.Pill)
                .drawBehind { drawRect(holoBrush(size.width)) },
        )
    }
}
