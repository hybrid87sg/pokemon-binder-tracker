package com.hybrid87sg.bindertracker

import com.hybrid87sg.bindertracker.ui.components.MainTab
import com.hybrid87sg.bindertracker.ui.components.MainTabBar
import com.hybrid87sg.bindertracker.ui.components.MainTabRail
import com.hybrid87sg.bindertracker.ui.screens.MissingTabScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState

import android.net.Uri
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOf
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.navigation.NavBackStackEntry
import com.hybrid87sg.bindertracker.data.Checklist
import com.hybrid87sg.bindertracker.ui.components.CardFlight
import com.hybrid87sg.bindertracker.ui.components.LocalScreenAnimationScope
import com.hybrid87sg.bindertracker.ui.components.LocalSharedTransitionScope
import com.hybrid87sg.bindertracker.ui.screens.GlossaryPopup
import androidx.compose.ui.platform.LocalContext
import com.hybrid87sg.bindertracker.ui.theme.PagePatternSetting
import com.hybrid87sg.bindertracker.ui.screens.BrowseItem
import com.hybrid87sg.bindertracker.ui.screens.CardBrowse
import com.hybrid87sg.bindertracker.ui.screens.missingStatus
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.IntOffset
import com.hybrid87sg.bindertracker.data.PocketWithCard
import com.hybrid87sg.bindertracker.data.Page
import com.hybrid87sg.bindertracker.ui.components.Motion
import com.hybrid87sg.bindertracker.ui.components.colorFromHex
import com.hybrid87sg.bindertracker.ui.screens.CollectionStats
import androidx.compose.ui.graphics.asImageBitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import kotlinx.coroutines.delay
import androidx.compose.runtime.produceState
import com.hybrid87sg.bindertracker.ui.components.CardBackSetting
import com.hybrid87sg.bindertracker.ui.components.LocalBinderColor
import com.hybrid87sg.bindertracker.ui.components.LocalCardBack
import com.hybrid87sg.bindertracker.data.ExpansionCount
import com.hybrid87sg.bindertracker.data.ExpansionOption
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import com.hybrid87sg.bindertracker.ui.screens.MissingCardsScreen
import com.hybrid87sg.bindertracker.data.Card
import com.hybrid87sg.bindertracker.ui.components.rememberPagePhoto
import com.hybrid87sg.bindertracker.ui.screens.CardRoute
import com.hybrid87sg.bindertracker.ui.screens.MyPictureActions
import com.hybrid87sg.bindertracker.ui.screens.ExpansionPreset
import com.hybrid87sg.bindertracker.ui.screens.IndexStatus
import com.hybrid87sg.bindertracker.ui.screens.PageScreen
import com.hybrid87sg.bindertracker.ui.screens.LiveScanActions
import com.hybrid87sg.bindertracker.ui.screens.LiveScanRoute
import com.hybrid87sg.bindertracker.ui.screens.ScanTabRoute
import com.hybrid87sg.bindertracker.ui.screens.SearchRoute
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.hybrid87sg.bindertracker.permissions.Permissions
import com.hybrid87sg.bindertracker.ui.components.DownloadStrip
import com.hybrid87sg.bindertracker.update.BackgroundDownloads
import com.hybrid87sg.bindertracker.update.Notices
import com.hybrid87sg.bindertracker.ui.screens.PermissionsGate
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.navArgument
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.hybrid87sg.bindertracker.ui.screens.AccountScreen
import com.hybrid87sg.bindertracker.ui.screens.BinderScreen
import com.hybrid87sg.bindertracker.ui.screens.EditBinderScreen
import com.hybrid87sg.bindertracker.ui.screens.JoinScreen
import com.hybrid87sg.bindertracker.ui.screens.ShareScreen
import com.hybrid87sg.bindertracker.sync.InviteCodes
import android.content.Intent
import com.hybrid87sg.bindertracker.ui.screens.NewBinderScreen
import com.hybrid87sg.bindertracker.ui.screens.ShelfScreen
import com.hybrid87sg.bindertracker.ui.screens.SignInScreen
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import com.hybrid87sg.bindertracker.ui.theme.BinderTrackerTheme
import com.hybrid87sg.bindertracker.ui.theme.AppColourSetting
import com.hybrid87sg.bindertracker.ui.theme.paletteFor
import com.hybrid87sg.bindertracker.ui.theme.ThemeSetting

/** The app's single Activity (window). Every screen is drawn inside it. */
class MainActivity : ComponentActivity() {
    // A share code from a QR code scanned with the phone's own camera app
    // ("bindertracker://join/7Q4KM2PX"), waiting to open the Join screen.
    private var joinCode by mutableStateOf<String?>(null)

    // Opened from the "Update ready to install" notification: install once the app is showing.
    private var installRequested by mutableStateOf(false)

    // The PokeBinder loading screen shows once per fresh start, not when the
    // phone is turned or unfolded.
    private var showLoading by mutableStateOf(true)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readJoinLink(intent)
        readInstallTap(intent)
    }

    private fun readInstallTap(intent: Intent?) {
        if (intent?.action == Notices.ACTION_INSTALL) installRequested = true
    }

    private fun readJoinLink(intent: Intent?) {
        val link = intent?.data ?: return
        if (link.scheme == "bindertracker" && link.host == "join") {
            InviteCodes.parse(link.toString())?.let { joinCode = it }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Lets binder covers load their material pictures (leather, nylon...).
        com.hybrid87sg.bindertracker.ui.components.Textures.init(this)
        // Remember the day this phone started saving when cards go in (Sort by: Date collected).
        com.hybrid87sg.bindertracker.ui.screens.SortPrefs(this).datesSince
        if (savedInstanceState == null) { readJoinLink(intent); readInstallTap(intent) } else showLoading = false
        // App updates and the card list download in the background (WorkManager).
        BackgroundDownloads.schedule(this)
        // Light or dark: read the saved choice and pick the colours before
        // anything is drawn, so the first frame already has the right ones.
        ThemeSetting.load(this)
        com.hybrid87sg.bindertracker.ui.theme.NameTagSetting.load(this)
        com.hybrid87sg.bindertracker.ui.theme.ScanButtonSetting.load(this)
        com.hybrid87sg.bindertracker.ui.theme.CatchSetting.load(this)
        AppColourSetting.load(this)
        com.hybrid87sg.bindertracker.ui.theme.PagePatternSetting.load(this)
        val startDark = ThemeSetting.isDark(ThemeSetting.mode, ThemeSetting.phoneIsDark(this))
        AppColors.palette = paletteFor(startDark)
        drawBehindSystemBars(startDark)
        setContent {
            val dark = ThemeSetting.isDark(ThemeSetting.mode, isSystemInDarkTheme())
            // When the mode changes, flip the clock and battery icons too.
            LaunchedEffect(dark) { drawBehindSystemBars(dark) }
            BinderTrackerTheme(dark = dark) {
                Box(Modifier.fillMaxSize()) {
                    App(
                        activity = this@MainActivity, joinCode = joinCode, onJoinCodeUsed = { joinCode = null },
                        installRequested = installRequested, onInstallHandled = { installRequested = false },
                    )
                    if (showLoading) {
                        com.hybrid87sg.bindertracker.ui.components.PokeBinderLoading(onDone = { showLoading = false })
                    }
                    CatchLayer()
                }
            }
        }
    }

    /**
     * Draws the app behind the status bar, like modern apps do, with dark
     * icons on the light theme and white icons on the dark theme.
     */
    private fun drawBehindSystemBars(dark: Boolean) {
        val clear = android.graphics.Color.TRANSPARENT
        val style = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}

/**
 * The Poké Ball catch after a scanned card goes in a binder (Ril, 2026-12-17).
 * Sits above every screen so it plays wherever the scan happened.
 */
@Composable
private fun CatchLayer(vm: AppViewModel = viewModel()) {
    val caught by vm.caught.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val c = caught ?: return
    val length = com.hybrid87sg.bindertracker.ui.theme.CatchSetting.length
    val sound = com.hybrid87sg.bindertracker.ui.theme.CatchSetting.sound
    if (length == com.hybrid87sg.bindertracker.ui.theme.CatchLength.Off || com.hybrid87sg.bindertracker.ui.components.animationsOff(context)) {
        // No animation: just the tune (if it's on).
        LaunchedEffect(c) {
            if (sound) com.hybrid87sg.bindertracker.ui.components.CatchTune.play(context)
            vm.catchShown()
        }
        return
    }
    com.hybrid87sg.bindertracker.ui.components.CatchOverlay(c, length, sound, onDone = vm::catchShown)
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun App(
    activity: ComponentActivity,
    joinCode: String? = null,
    onJoinCodeUsed: () -> Unit = {},
    installRequested: Boolean = false,
    onInstallHandled: () -> Unit = {},
    vm: AppViewModel = viewModel(),
) {
    val user by vm.user.collectAsStateWithLifecycle()
    val signInError by vm.signInError.collectAsStateWithLifecycle()
    val signingIn by vm.signingIn.collectAsStateWithLifecycle()


    // Step 1: permissions. Checked again every time the app comes to the
    // front, e.g. after the person comes back from the Settings app.
    var cameraGranted by remember { mutableStateOf(Permissions.hasCamera(activity)) }
    var installGranted by remember { mutableStateOf(Permissions.canInstallUpdates(activity)) }
    LifecycleResumeEffect(Unit) {
        cameraGranted = Permissions.hasCamera(activity)
        installGranted = Permissions.canInstallUpdates(activity)
        vm.checkForUpdate() // also look for a new version each time
        onPauseOrDispose { }
    }
    if (!cameraGranted || !installGranted) {
        PermissionsGate(
            cameraGranted = cameraGranted,
            installGranted = installGranted,
            onCameraResult = { cameraGranted = Permissions.hasCamera(activity) },
        )
        return
    }

    // Step 2: updates download in the background now (a small strip shows
    // progress above the tabs). Tapping "Install" on the notification lands here.
    LaunchedEffect(installRequested) {
        if (installRequested) {
            onInstallHandled()
            vm.installUpdate()
        }
    }
    // Android 13+ asks once whether the app may show notifications ("Update ready to install").
    val askNotifications = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    LaunchedEffect(Unit) {
        val prefs = activity.getSharedPreferences("updates", android.content.Context.MODE_PRIVATE)
        if (android.os.Build.VERSION.SDK_INT >= 33 && !Notices.allowed(activity) && !prefs.getBoolean("asked_notifications", false)) {
            prefs.edit().putBoolean("asked_notifications", true).apply()
            askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Step 3: not signed in? Show only the sign-in screen.
    val current = user
    if (current == null) {
        SignInScreen(
            firebaseReady = vm.auth.isFirebaseConfigured,
            signingIn = signingIn,
            error = signInError,
            onGoogleSignIn = { vm.signIn(activity) },
            onUseLocalOnly = vm::useLocalOnly,
        )
        return
    }

    // Download the card list the first time (and refresh it weekly).
    LaunchedEffect(Unit) { vm.refreshCardIndex() }

    // Signed in: the NavHost swaps between screens. Each "route" is a screen's address.
    val nav = rememberNavController()
    // Opened from a binder's QR code: go to the Join screen with that code.
    LaunchedEffect(joinCode) {
        joinCode?.let {
            onJoinCodeUsed()
            nav.navigate("join/$it")
        }
    }
    val syncActive by vm.syncActive.collectAsStateWithLifecycle()
    // How many cards the card list has (changes when it's downloaded), so expansion lists reload.
    val cardCount by vm.cardCount.collectAsStateWithLifecycle()
    val syncProblem by vm.syncProblem.collectAsStateWithLifecycle()
    // Screens slide in from the right and back out to the right, with a fade.
    val slide = tween<IntOffset>(Motion.Medium, easing = Motion.Ease)
    val fade = tween<Float>(Motion.Medium, easing = Motion.Ease)
    // To and from the card screen, the screens only fade: the card itself flies
    // between its pocket and the card screen (see CardFlight).
    val flyFade = tween<Float>(CardFlight.FlyMillis, easing = Motion.Ease)
    // The 3D binder hands over to its page: the page screen fades in over the
    // binder's last picture (its cards are in the same spots, see PageLanding),
    // while the shelf stays put underneath until the page is fully there.
    val openFade = tween<Float>(300, easing = Motion.Ease)
    val openStay = tween<Float>(1, delayMillis = 300)
    // When the 3D binder lands on a picture of the page, the page screen waits
    // (hidden) until the binder has landed, then appears in an instant: it looks
    // exactly like the binder's last picture, so nothing seems to change. Only
    // the header and arrows come in, with a quick fade.
    fun openIn(): androidx.compose.animation.EnterTransition {
        val wait = com.hybrid87sg.bindertracker.ui.three.PageLanding.revealDelay()
        val fade = com.hybrid87sg.bindertracker.ui.three.PageLanding.revealFadeMillis()
        // (Not quite 0 while it waits: the page must still draw, as the opening binder
        // shows the page screen's own drawing of the binder, see BinderOpen.)
        return if (wait > 0) fadeIn(tween(fade, delayMillis = wait, easing = LinearEasing), initialAlpha = 0.004f) else fadeIn(openFade)
    }
    fun openOut(): androidx.compose.animation.ExitTransition {
        val wait = com.hybrid87sg.bindertracker.ui.three.PageLanding.revealDelay()
        val fade = com.hybrid87sg.bindertracker.ui.three.PageLanding.revealFadeMillis()
        return if (wait > 0) fadeOut(tween(1, delayMillis = wait + fade + 100)) else fadeOut(openStay)
    }
    // Opened from List view: the page fades in and slides up from the bottom by itself once
    // it has loaded (see the page route), while the shelf stays put underneath; Back slides
    // it down and fades it out.
    fun riseIn() = androidx.compose.animation.EnterTransition.None
    fun riseStay() = fadeOut(tween(1, delayMillis = 900))
    fun sinkOut() = androidx.compose.animation.slideOutVertically(tween(300, easing = Motion.Ease)) { it / 5 } + fadeOut(tween(260, easing = Motion.Ease))
    // Between tabs: the whole page slides across, with no fade. The old page and
    // the new one stay joined edge to edge and move together, at the same speed
    // as the holo pill. Tap a tab to the right and the new page comes in from the
    // right, pushing the old one out to the left (up and down on the unfolded
    // side rail, so the pages move the same way as the pill). [dir] is +1 or -1.
    val railTabs = LocalConfiguration.current.let { it.screenWidthDp >= 600 && it.screenHeightDp >= 480 }
    val tabSlide = tween<IntOffset>(420, easing = Motion.Ease)
    fun tabOut(dir: Int): androidx.compose.animation.ExitTransition =
        if (railTabs) androidx.compose.animation.slideOutVertically(tabSlide) { -dir * it }
        else slideOutHorizontally(tabSlide) { -dir * it }
    fun tabIn(dir: Int): androidx.compose.animation.EnterTransition =
        if (railTabs) slideInVertically(tabSlide) { dir * it }
        else slideInHorizontally(tabSlide) { dir * it }

    // The tab bar: shown only on the four main screens, along the bottom when
    // folded and down the left side when unfolded (same test as the two-page spread).
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val tab = MainTab.of(route)
    val config = LocalConfiguration.current
    val wide = config.screenWidthDp >= 600 && config.screenHeightDp >= 480
    val missingCounts by vm.missingCounts.collectAsStateWithLifecycle()
    val missingTotal = missingCounts.values.sumOf { it.missing }
    val goTab: (MainTab) -> Unit = { t ->
        if (t.route != route) {
            nav.navigate(t.route) {
                // One copy of each tab, and each keeps its place (scroll, typed search) when you come back.
                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }
    // Once the card screen has faded away, cards can fly again next time one opens.
    LaunchedEffect(route, CardFlight.closing) {
        if (CardFlight.closing && route != "card/{id}") {
            delay(Motion.Medium + 150L)
            CardFlight.closing = false
        }
    }
    // This phone's card back (Me > Card back), and your own picture for it if you chose one.
    val cardBackChoice by vm.cardBack.collectAsStateWithLifecycle()
    val cardBackPicture by produceState<android.graphics.Bitmap?>(null, cardBackChoice.picturePath, cardBackChoice.version) {
        value = cardBackChoice.picturePath?.let { path ->
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { decodeCardBack(path) }
        }
    }
    val cardBackSetting = remember(cardBackChoice, cardBackPicture) { CardBackSetting(cardBackChoice, cardBackPicture) }
    // The floating tab bar sits over the bottom of the main tab screens, so they
    // leave this much room under their last item (bar + gap + phone's nav bar).
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val barClearance = if (!wide && tab != null) 80.dp + navBarBottom else 0.dp
    Row(Modifier.fillMaxSize()) {
    if (wide && tab != null) MainTabRail(tab, missingTotal, goTab, onAdd = { nav.navigate("new") })
    Column(Modifier.weight(1f).fillMaxHeight()) {
    Box(
        Modifier.weight(1f).fillMaxWidth()
            // The floating bar already keeps clear of the phone's navigation bar.
            .then(if (!wide && tab != null) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier),
    ) {
    CompositionLocalProvider(com.hybrid87sg.bindertracker.ui.components.LocalTabBarClearance provides barClearance) {
    SharedTransitionLayout {
    CompositionLocalProvider(LocalSharedTransitionScope provides this, LocalCardBack provides cardBackSetting) {
    NavHost(
        navController = nav,
        startDestination = "shelf",
        // Switching tabs just cross-fades; going deeper slides in from the right.
        enterTransition = { if (tabHop()) tabIn(tabDir()) else if (cardHop()) fadeIn(flyFade) else if (riseHop()) riseIn() else if (openHop()) openIn() else slideInHorizontally(slide) { it / 3 } + fadeIn(fade) },
        exitTransition = { if (tabHop()) tabOut(tabDir()) else if (cardHop()) fadeOut(flyFade) else if (riseHop()) riseStay() else if (openHop()) openOut() else slideOutHorizontally(slide) { -it / 6 } + fadeOut(fade) },
        // Closing the card screen is a quick fade (no flight back).
        // Back from a binder's page to the shelf: the binder flies back onto the shelf over both
        // screens (see BinderOpen), so the shelf is simply there underneath and the page goes at once.
        popEnterTransition = { if (closeHop() || sinkHop()) androidx.compose.animation.EnterTransition.None else if (tabHop()) tabIn(tabDir()) else if (cardHop()) fadeIn(fade) else slideInHorizontally(slide) { -it / 6 } + fadeIn(fade) },
        popExitTransition = { if (closeHop()) fadeOut(tween(90)) else if (sinkHop()) sinkOut() else if (tabHop()) tabOut(tabDir()) else if (cardHop()) fadeOut(fade) else slideOutHorizontally(slide) { it / 3 } + fadeOut(fade) },
    ) {
        composable("shelf") {
            val binders by vm.binders.collectAsStateWithLifecycle()
            val fill by vm.binderFill.collectAsStateWithLifecycle()
            val movedNotice by vm.movedBindersNotice.collectAsStateWithLifecycle()
            val missing by vm.missingCounts.collectAsStateWithLifecycle()
            val look by vm.shelfLook.collectAsStateWithLifecycle()
            val covers by vm.covers.collectAsStateWithLifecycle()
            val firstPages by vm.firstPages.collectAsStateWithLifecycle()
            ShelfScreen(
                firstPages = firstPages,
                // The 3D binder opens onto its first page. The page list is now the
                // Glossary pop-up on the page itself, so Back goes straight to the shelf.
                onOpenPage = { _, pageId -> nav.navigate("page/$pageId") },
                missing = missing,
                look = look,
                covers = covers,
                // Edit shelf opens as a sheet over the shelf; changes save straight away (this phone only).
                onLookChange = vm::setShelfLook,
                binders = binders,
                fill = fill,
                notice = movedNotice,
                onDismissNotice = vm::dismissMovedBindersNotice,
                // A binder with pages opens on page 1 (its Glossary lists the rest);
                // an empty binder opens its page list, which has Add pages.
                onOpenBinder = { b ->
                    val first = firstPages[b.id]?.pageId
                    if (first != null) nav.navigate("page/$first") else nav.navigate("binder/${b.id}")
                },
                // Hold a binder: Edit binder (name, colour, size, cover picture).
                onEditBinder = { nav.navigate("edit/${it.id}") },
                onChangeColor = { binder, hex -> vm.setBinderColor(binder, hex) },
                onAddBinder = { nav.navigate("new") },
                // Search and Me are tabs now.
                onOpenAccount = null,
                onSearch = null,
                onJoin = if (current.isLocalOnly || !vm.auth.isFirebaseConfigured) null else { { nav.navigate("join") } },
                // Under Scan in the QR button's menu: pick one of your binders to invite friends to.
                onShare = { nav.navigate("share/${it.id}") },
            )
        }
        composable("new") {
            NewBinderScreen(
                onCancel = { nav.popBackStack() },
                onCreate = { name, color, size, texture ->
                    vm.createBinder(name, color, size, texture)
                    nav.popBackStack()
                },
            )
        }
        composable("binder/{id}") { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            val binder by remember(id) { vm.binder(id) }.collectAsStateWithLifecycle(initialValue = null)
            val pages by remember(id) { vm.pages(id) }.collectAsStateWithLifecycle(initialValue = emptyList())
            val missing by vm.missingCounts.collectAsStateWithLifecycle()
            val expansions by produceState(emptyList<ExpansionOption>(), cardCount) { value = vm.expansionList() }
            val covers by vm.covers.collectAsStateWithLifecycle()
            val coverPics = com.hybrid87sg.bindertracker.ui.components.rememberCoverBitmaps(covers.filterKeys { it == id })
            binder?.let { b ->
                BinderScreen(
                    binder = b,
                    coverPicture = coverPics[b.id],
                    pages = pages,
                    progress = missing[b.id],
                    collectingLabel = b.followedSetIds.joinToString(" + ") { sid -> expansions.firstOrNull { it.id == sid }?.name ?: sid },
                    onOpenMissing = { nav.navigate("missing/${b.id}") },
                    onBack = { nav.popBackStack() },
                    onDelete = {
                        vm.deleteBinder(b)
                        nav.popBackStack()
                    },
                    onAddPages = { count -> vm.addPages(b, count) },
                    onEdit = { nav.navigate("edit/${b.id}") },
                    onOpenPage = { nav.navigate("page/${it.id}") },
                    onShare = { nav.navigate("share/${b.id}") },
                )
            }
        }

        // ---- Sharing ----
        composable("share/{id}") { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            val binder by remember(id) { vm.binder(id) }.collectAsStateWithLifecycle(initialValue = null)
            val sharing by vm.sharing.collectAsStateWithLifecycle()
            binder?.let { b ->
                ShareScreen(
                    binder = b,
                    sharing = sharing[b.id],
                    online = syncActive,
                    problem = syncProblem,
                    onBack = { nav.popBackStack() },
                    onCreateInvite = { role -> vm.createInvite(b.id, role) },
                    onSetRole = { uid, role -> vm.setMemberRole(b.id, uid, role) },
                    onRemove = { uid -> vm.removeMember(b.id, uid) },
                    onStopSharing = {
                        vm.stopSharing(b.id)
                        nav.popBackStack()
                    },
                )
            }
        }
        composable("join") { JoinRoute(vm, startCode = null, onDone = { nav.popBackStack() }) }
        composable("join/{code}") { entry ->
            JoinRoute(vm, startCode = entry.arguments?.getString("code"), onDone = { nav.popBackStack() })
        }

        // ---- Card index ----
        // Edit binder: name, colour, size, cover, collecting and the page pattern.
        // Opened from Me > Your binders (or by holding a binder on the shelf).
        composable("edit/{id}") { entry ->
            val context = LocalContext.current
            val id = entry.arguments?.getString("id").orEmpty()
            val binder by remember(id) { vm.binder(id) }.collectAsStateWithLifecycle(initialValue = null)
            val pages by remember(id) { vm.pages(id) }.collectAsStateWithLifecycle(initialValue = emptyList())
            val filled by remember(id) { vm.filledPositions(id) }.collectAsStateWithLifecycle(initialValue = emptyList())
            val expansions by produceState(emptyList<ExpansionOption>(), cardCount) { value = vm.expansionList() }
            binder?.let { b ->
                EditBinderScreen(
                    binder = b,
                    pageCount = pages.size,
                    filledPositions = filled,
                    onCancel = { nav.popBackStack() },
                    expansions = expansions,
                    cover = vm.covers.collectAsStateWithLifecycle().value[b.id],
                    importCover = vm::importCover,
                    onSaveCover = { path, placement -> vm.setCover(b.id, path, placement) },
                    discardCoverDraft = vm::discardCoverDraft,
                    initialPattern = PagePatternSetting.of(b.id),
                    onSavePattern = { PagePatternSetting.save(context, b.id, it) },
                    onDelete = {
                        vm.deleteBinder(b)
                        nav.popBackStack()
                    },
                    onSave = { name, colorHex, size, collecting, secret, texture ->
                        vm.updateBinder(b, name, colorHex, size, collecting, secret, texture)
                        nav.popBackStack()
                    },
                )
            }
        }
        // Missing cards: the checklist for a binder that collects an expansion.
        composable("missing/{id}") { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            val data by remember(id) { vm.checklist(id) }.collectAsStateWithLifecycle(initialValue = null)
            val expansions by produceState(emptyList<ExpansionOption>(), cardCount) { value = vm.expansionList() }
            val suggestion by produceState<ExpansionCount?>(null, id, cardCount) { value = vm.topExpansion(id) }
            data?.let { d ->
                CompositionLocalProvider(LocalScreenAnimationScope provides this) {
                MissingCardsScreen(
                    data = d,
                    expansions = expansions,
                    suggestion = suggestion,
                    cardListMissing = cardCount == 0,
                    onBack = { nav.popBackStack() },
                    onSetCollecting = { sets -> vm.setCollecting(d.binder, sets) },
                    onSetMaster = { vm.setMasterSet(d.binder.id, it) },
                    onPutIn = { pageId, position, cardId -> vm.setPocketCard(pageId, position, cardId) },
                    onScanInto = { pageId, position -> nav.navigate("scancard/$pageId/$position") },
                    onOpenCards = { items, start, listName ->
                        vm.browse = CardBrowse(items, start, listName, checklistBinderId = d.binder.id)
                        nav.navigate("card/${Uri.encode(items[start].cardId)}")
                    },
                )
                }
            }
        }
        // The Missing tab: every collecting binder's missing cards together.
        composable("missing") {
            val all by vm.allMissing.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalScreenAnimationScope provides this) {
                MissingTabScreen(
                    binders = all,
                    onOpenCard = { b, index ->
                        val items = b.entries.map { BrowseItem(it.card.id, CardFlight.missingKey(it.card.id)) }
                        if (index in items.indices) {
                            vm.browse = CardBrowse(items, index, "missing from ${b.binder.name}", checklistBinderId = b.binder.id)
                            nav.navigate("card/${Uri.encode(items[index].cardId)}")
                        }
                    },
                    onOpenList = { nav.navigate("missing/$it") },
                )
            }
        }
        // The Scan tab: scan any card, choose a binder, and it goes in that binder's right pocket.
        composable("scan") {
            // Keeps the binder list up to date for the binder choice.
            vm.binders.collectAsStateWithLifecycle()
            val quick by vm.quickFile.collectAsStateWithLifecycle()
            val picked by vm.scanTabPicked.collectAsStateWithLifecycle()
            ScanTabRoute(
                picturesListReady = vm.picturesListReady,
                check = vm::liveCheck,
                artwork = vm::liveArtwork,
                options = vm::scanOptions,
                filed = vm.scanFiled,
                quick = quick,
                onQuickChange = vm::setQuickFile,
                picked = picked,
                onPickedTaken = { vm.pickForScanTab(null) },
                onFile = vm::scanFile,
                onUndo = vm::scanUndo,
                onShowWhere = { pageId, position ->
                    vm.glowPocket(pageId, position)
                    nav.navigate("page/$pageId")
                },
                onChooseFromList = { name -> nav.navigate("scanfind?q=${Uri.encode(name.orEmpty())}") },
            )
        }
        // Search, but tapping a card sends it back to the Scan tab to choose its binder.
        composable(
            "scanfind?q={q}",
            arguments = listOf(navArgument("q") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            SearchRoute(
                title = "Which card is it?",
                backLabel = "Scan",
                status = indexStatus(vm),
                search = vm::searchCards,
                loadExpansions = vm::expansionList,
                onBack = { nav.popBackStack() },
                initialQuery = entry.arguments?.getString("q").orEmpty(),
                onCardClick = { card ->
                    vm.pickForScanTab(card)
                    nav.popBackStack()
                },
                onRefreshIndex = { vm.refreshCardIndex(force = true) },
            )
        }
        composable("search") {
            // The results showing, so the card screen can swipe through them.
            var shown by remember { mutableStateOf<List<Card>>(emptyList()) }
            SearchRoute(
                title = "Search",
                backLabel = "Shelf",
                showBack = false,
                status = indexStatus(vm),
                search = vm::searchCards,
                filterSearch = vm::searchFiltered,
                filterCounts = vm::searchFilterCounts,
                loadExpansions = vm::expansionList,
                onBack = { nav.popBackStack() },
                onCardClick = { card ->
                    val start = shown.indexOfFirst { it.id == card.id }
                    vm.browse = if (start >= 0) CardBrowse(shown.map { BrowseItem(it.id) }, start, "in the search results") else null
                    nav.navigate("card/${Uri.encode(card.id)}")
                },
                onResults = { shown = it },
                onRefreshIndex = { vm.refreshCardIndex(force = true) },
            )
        }
        composable("card/{id}") { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            // What you can swipe through: set by the screen that opened this one.
            val browse = remember(id) {
                vm.browse?.takeIf { it.items.getOrNull(it.start)?.cardId == id } ?: CardBrowse(listOf(BrowseItem(id)))
            }
            // Opened from Missing cards: that binder's checklist, kept up to date for "Put it in".
            val checklist by remember(browse.checklistBinderId) {
                browse.checklistBinderId?.let { vm.checklist(it) } ?: flowOf(null)
            }.collectAsStateWithLifecycle(initialValue = null)
            val entries = remember(checklist) {
                checklist?.let { d -> Checklist.entries(d.cards, d.binder.followedSetIds, d.owned, d.binder.countSecretRares) }.orEmpty()
            }
            CompositionLocalProvider(LocalScreenAnimationScope provides this) {
                CardRoute(
                    browse = browse,
                    loadCard = { vm.card(it) },
                    loadDetails = vm::cardDetails,
                    loadRates = vm::sgdRates,
                    onBack = { item ->
                        // No flight back: the card screen fades and the card is already in its
                        // pocket. The binder still turns to the page of the card showing now.
                        CardFlight.closing = true
                        item.pageId?.let { nav.previousBackStackEntry?.savedStateHandle?.set("landingPage", it) }
                        nav.popBackStack()
                    },
                    missingStatus = { card -> checklist?.let { d -> missingStatus(d, entries, card) } },
                    onPutIn = { card, spot -> vm.setPocketCard(spot.pageId, spot.position, card.id) },
                    // A missing card only goes in by scanning (search is offered after 3 failed tries).
                    onScanInto = { card, spot -> nav.navigate("scancard/${spot.pageId}/${spot.position}?want=${Uri.encode(card.name)}") },
                    loadPokedex = vm::pokedex,
                    loadOwnedNames = vm::ownedCardNames,
                    loadWhere = vm::cardWhere,
                    myPicture = remember {
                        MyPictureActions(
                            check = { card, uri -> vm.checkMyPicture(card, uri) },
                            use = vm::useMyPicture,
                            remove = vm::removeMyPicture,
                        )
                    },
                )
            }
        }

        // ---- Pages ----
        composable("page/{pageId}") { entry ->
            // Which page is showing. Turning a page changes this in place,
            // so the page-turn animation flows straight into the new page.
            var pageId by rememberSaveable { mutableStateOf(entry.arguments?.getString("pageId").orEmpty()) }
            // Opened from List view: the page loads a moment after the screen opens, so the
            // screen change can't show it. Instead the page itself fades in and slides up
            // once it has loaded (the shelf stays underneath until then, see riseStay).
            var risen by rememberSaveable {
                mutableStateOf(!(com.hybrid87sg.bindertracker.ui.components.BinderOpen.rising && nav.previousBackStackEntry?.destination?.route == "shelf"))
            }
            val rise = remember { androidx.compose.animation.core.Animatable(if (risen) 1f else 0f) }
            // Back from the card screen after swiping to a card on another page: turn to that page,
            // so the card flies back into its own pocket.
            val landingPage by entry.savedStateHandle.getStateFlow<String?>("landingPage", null).collectAsStateWithLifecycle()
            landingPage?.let { landed ->
                if (landed != pageId) pageId = landed
                entry.savedStateHandle["landingPage"] = null
            }
            // Keep showing the last page we had until the new one arrives. (Starting
            // again from "no page" after a turn removed the whole screen for a
            // moment, so every card was rebuilt and popped in again.)
            var page by remember { mutableStateOf<Page?>(null) }
            LaunchedEffect(pageId) { vm.page(pageId).collect { page = it } }
            val binderId = page?.binderId
            val siblings by remember(binderId) { binderId?.let { vm.pages(it) } ?: flowOf(emptyList()) }
                .collectAsStateWithLifecycle(initialValue = emptyList())
            val index = siblings.indexOfFirst { it.id == pageId }
            // The binder's named sections (just "Main" until you add one).
            val sections = remember(siblings) { com.hybrid87sg.bindertracker.data.BinderSections.of(siblings) }
            val prevId = siblings.getOrNull(index - 1)?.takeIf { index > 0 }?.id
            val nextId = siblings.getOrNull(index + 1)?.takeIf { index >= 0 }?.id
            // Pockets for this page and its neighbours, kept ready so turning is instant.
            // Three pages either side, so an open binder (two pages side by side on an
            // unfolded phone) has this pair and the pairs before and after it ready too.
            val pocketsById = remember { mutableStateMapOf<String, List<PocketWithCard>>() }
            val nearby = if (index >= 0) siblings.subList((index - 3).coerceAtLeast(0), (index + 4).coerceAtMost(siblings.size)).map { it.id } else emptyList()
            // Forget pages that are no longer near: their pockets stop updating, so the
            // page screen falls back to the binder-wide (always current) pockets for them.
            SideEffect { pocketsById.keys.retainAll((nearby + pageId).toSet()) }
            (nearby + pageId).distinct().forEach { id ->
                key(id) { LaunchedEffect(id) { vm.pockets(id).collect { pocketsById[id] = it } } }
            }
            val pockets = pocketsById[pageId].orEmpty()
            // Back from a page goes straight to the shelf (the page list is the Glossary pop-up now).
            val closeScope = rememberCoroutineScope()
            val backToShelf: () -> Unit = {
                // Opened from the Scan tab ("Show me where it is"): back goes to the Scan tab.
                val fromScan = nav.previousBackStackEntry?.destination?.route == "scan"
                val pop = { if (fromScan || !nav.popBackStack("shelf", inclusive = false)) nav.popBackStack() }
                // Opened from the shelf: the binder closes and flies back onto it (see BinderOpen).
                if (com.hybrid87sg.bindertracker.ui.components.BinderOpen.canClose(page?.binderId, wide) &&
                    nav.previousBackStackEntry?.destination?.route == "shelf"
                ) {
                    closeScope.launch {
                        com.hybrid87sg.bindertracker.ui.components.BinderOpen.close()
                        pop()
                    }
                } else {
                    com.hybrid87sg.bindertracker.ui.components.BinderOpen.cancel()
                    pop()
                }
            }
            BackHandler { backToShelf() }
            // "Show me where it is" on the Scan tab: that pocket glows as the page opens.
            val pocketGlow = remember { vm.takePocketGlow(entry.arguments?.getString("pageId").orEmpty()) }
            var showGlossary by rememberSaveable { mutableStateOf(false) }
            page?.let { p ->
                val binder by remember(p.binderId) { vm.binder(p.binderId) }.collectAsStateWithLifecycle(initialValue = null)
                val number by produceState(0, p.id) { value = vm.pageNumber(p) }
                val photo by rememberPagePhoto(p.photoPath)
                val reading by vm.readingStatus.collectAsStateWithLifecycle()
                val suggestions by remember(pageId) { vm.suggestions(pageId) }.collectAsStateWithLifecycle(initialValue = emptyMap())
                val openPocket by vm.openPocket.collectAsStateWithLifecycle()
                val scanPictures by remember(pageId) { vm.scanPictures(pageId).map { m -> m.mapValues { it.value.asImageBitmap() } } }
                    .collectAsStateWithLifecycle(initialValue = emptyMap())
                // Every page's pockets, for the "Move to another page" picker.
                val allPockets by remember(p.binderId) { vm.binderPockets(p.binderId) }
                    .collectAsStateWithLifecycle(initialValue = emptyMap())
                // A binder collecting expansions: its missing cards, greyed out in the free
                // pockets in set order (this phone's Main/Master set choice decides which count).
                val checklist by remember(p.binderId) { vm.checklist(p.binderId) }.collectAsStateWithLifecycle(initialValue = null)
                val ghosts = remember(checklist) {
                    checklist?.takeIf { it.binder.followedSetIds.isNotEmpty() }?.let { d ->
                        val entries = Checklist.entries(d.cards, d.binder.followedSetIds, d.owned, d.binder.countSecretRares)
                        Checklist.ghosts(entries, d.pockets).entries
                            .groupBy({ it.key.first }, { it.key.second to it.value })
                            .mapValues { it.value.toMap() }
                    }.orEmpty()
                }
                binder?.let { b ->
                    LaunchedEffect(Unit) {
                        if (!risen) {
                            rise.animateTo(1f, tween(420, easing = Motion.Ease))
                            risen = true
                        }
                    }
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            alpha = rise.value
                            translationY = (1f - rise.value) * size.height * 0.2f
                        },
                    ) {
                    // The card backs in empty pockets can take on the binder's colour.
                    CompositionLocalProvider(LocalScreenAnimationScope provides this@composable, LocalBinderColor provides colorFromHex(b.colorHex)) {
                    PageScreen(
                        binderName = b.name,
                        pageNumber = if (index >= 0) index + 1 else number,
                        columns = b.columns,
                        rows = b.rows,
                        pockets = pockets,
                        photo = photo,
                        guide = GuideRect(p.guideLeft, p.guideTop, p.guideRight, p.guideBottom),
                        readingStatus = reading[p.id],
                        onBack = { backToShelf() },
                        onChooseCard = { position -> nav.navigate("pick/$pageId/$position") },
                        onViewCard = { atPage, atPosition ->
                            // Every card in the binder in pocket order, so the card screen can swipe through them
                            // (the grey missing cards too, so it reads like the whole set).
                            val items = siblings.withIndex().flatMap { (i, s) ->
                                (pocketsById[s.id] ?: allPockets[s.id]).orEmpty().sortedBy { it.position }.mapNotNull { pk ->
                                    val id = pk.cardId ?: ghosts[s.id]?.get(pk.position)?.id ?: return@mapNotNull null
                                    BrowseItem(id, CardFlight.pocketKey(s.id, pk.position), "Page ${i + 1}, pocket ${pk.position + 1}", s.id)
                                }
                            }
                            val start = items.indexOfFirst { it.flightKey == CardFlight.pocketKey(atPage, atPosition) }
                            val cardId = items.getOrNull(start)?.cardId
                                ?: (pocketsById[atPage] ?: allPockets[atPage])?.firstOrNull { it.position == atPosition }?.cardId
                                ?: ghosts[atPage]?.get(atPosition)?.id
                            if (cardId != null) {
                                // A collecting binder: the card screen says which cards are missing, with "Put it in".
                                val checklistId = b.id.takeIf { ghosts.isNotEmpty() }
                                vm.browse = if (start >= 0) CardBrowse(items, start, "in ${b.name}", checklistBinderId = checklistId) else null
                                nav.navigate("card/${Uri.encode(cardId)}")
                            }
                        },
                        onMarkEmpty = { position -> vm.setPocketEmpty(pageId, position) },
                        onClear = { position -> vm.clearPocket(pageId, position) },
                        onDeletePage = {
                            vm.deletePage(p)
                            nav.popBackStack()
                        },
                        onScanCard = { position -> nav.navigate("scancard/$pageId/$position") },
                        onScanMissing = { position, name -> nav.navigate("scancard/$pageId/$position?want=${Uri.encode(name)}") },
                        suggestions = suggestions,
                        onPickSuggestion = { position, cardId -> vm.setPocketCard(pageId, position, cardId) },
                        openPosition = openPocket?.takeIf { it.first == pageId }?.second,
                        onPocketOpened = vm::pocketOpened,
                        scanPictures = scanPictures,
                        pageId = pageId,
                        pageCount = siblings.size,
                        prevPageId = prevId,
                        nextPageId = nextId,
                        prevPockets = prevId?.let { pocketsById[it] },
                        nextPockets = nextId?.let { pocketsById[it] },
                        onTurn = { dir -> (if (dir > 0) nextId else prevId)?.let { pageId = it } },
                        canEdit = b.canEdit,
                        pageIds = siblings.map { it.id },
                        pageCards = allPockets,
                        onSwap = vm::swapPockets,
                        onMoveToNewPage = { position, onCreated -> vm.moveToNewPage(b, pageId, position, onCreated) },
                        onGoToPage = { pageId = it },
                        spreadPockets = pocketsById,
                        coverColor = colorFromHex(b.colorHex),
                        onAddPage = { vm.addPages(b, 1) },
                        ghosts = ghosts,
                        onOpenGlossary = { showGlossary = true },
                        landingBinderId = b.id,
                        glowSpot = pocketGlow,
                        // Main set / Master set: this phone's own choice (anyone can flip it).
                        masterSet = b.countSecretRares,
                        onMasterSet = { on -> vm.setMasterSet(b.id, on) },
                        onBatchEmpty = vm::markPocketsEmpty,
                        onBatchMove = vm::movePockets,
                        onBatchMoveToNewPage = { from, onCreated -> vm.movePocketsToNewPage(b, from, onCreated) },
                        onRestorePockets = vm::restorePockets,
                        // Look B: the section's name above the page, once the binder has more than one.
                        sectionBar = sections.takeIf { it.size > 1 }
                            ?.firstOrNull { sec -> sec.pages.any { it.id == pageId } }
                            ?.let { cur ->
                                @Composable {
                                    com.hybrid87sg.bindertracker.ui.screens.SectionLabel(
                                        sections = sections,
                                        current = cur,
                                        pageInSection = cur.pages.indexOfFirst { it.id == pageId } + 1,
                                        binderColorHex = b.colorHex,
                                        onJump = { id -> sections.firstOrNull { it.id == id }?.pages?.firstOrNull()?.let { pageId = it.id } },
                                    )
                                }
                            },
                        sectionOf = { id -> sections.indexOfFirst { s -> s.pages.any { it.id == id } }.coerceAtLeast(0) },
                        sections = sections,
                        binderColorHex = b.colorHex,
                        onCardsToSection = if (b.canEdit) {
                            { from, sectionId, name, colorHex, onDone -> vm.cardsToSection(b, from, sectionId, name, colorHex, onDone) }
                        } else null,
                    )
                    if (showGlossary) {
                        val missing by vm.missingCounts.collectAsStateWithLifecycle()
                        val expansions by produceState(emptyList<ExpansionOption>(), cardCount) { value = vm.expansionList() }
                        GlossaryPopup(
                            binder = b,
                            pages = siblings,
                            pockets = allPockets + pocketsById,
                            currentPageId = pageId,
                            progress = missing[b.id],
                            collectingLabel = b.followedSetIds.joinToString(" + ") { sid -> expansions.firstOrNull { it.id == sid }?.name ?: sid },
                            onDismiss = { showGlossary = false },
                            onJump = { id -> showGlossary = false; pageId = id },
                            onAddPages = { count -> vm.addPages(b, count) },
                            onOpenMissing = { showGlossary = false; nav.navigate("missing/${b.id}") },
                            onDeletePages = { ids, done ->
                                // On a page that's going: move to the page before it first (or the next one left).
                                if (pageId in ids) {
                                    val gone = ids.toSet()
                                    val at = siblings.indexOfFirst { it.id == pageId }
                                    val before = siblings.take(at.coerceAtLeast(0)).lastOrNull { it.id !in gone }
                                    val after = siblings.drop(at + 1).firstOrNull { it.id !in gone }
                                    (before ?: after)?.let { pageId = it.id }
                                }
                                vm.deleteEmptyPages(b.id, ids, done)
                            },
                            onAddPagesTo = { sectionId, count -> vm.addPages(b, count, sectionId) },
                            sectionActions = com.hybrid87sg.bindertracker.ui.screens.SectionActions(
                                add = { name, color, count -> vm.addSection(b, name, color, count) },
                                rename = { id, name, color -> vm.renameSection(b, id, name, color) },
                                move = { id, by -> vm.moveSection(b, id, by) },
                                delete = { id, done -> vm.deleteSection(b, id, done) },
                                missing = { id, on -> vm.setSectionMissing(b, id, on) },
                                movePage = { pid, sectionId -> vm.movePageToSection(b, pid, sectionId) },
                            ),
                        )
                    }
                    }
                    }
                }
            }
        }
        // Scan one card for one pocket, live (no photo needed); then back to the page.
        // ?want= : scanning a missing card in (its name), so it counts failed tries instead of jumping to search.
        composable(
            "scancard/{pageId}/{position}?want={want}",
            arguments = listOf(navArgument("want") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            val pageId = entry.arguments?.getString("pageId").orEmpty()
            val position = entry.arguments?.getString("position")?.toIntOrNull() ?: 0
            val wanted = entry.arguments?.getString("want").orEmpty().ifBlank { null }
            val pockets by remember(pageId) { vm.pockets(pageId) }.collectAsStateWithLifecycle(initialValue = emptyList())
            val autoNext by vm.autoNextPocket.collectAsStateWithLifecycle()
            LiveScanRoute(
                startPosition = position,
                pockets = pockets,
                autoNext = autoNext,
                onAutoNextChange = vm::setAutoNextPocket,
                picturesListReady = vm.picturesListReady,
                onBack = { nav.popBackStack() },
                wantedName = wanted,
                actions = LiveScanActions(
                    check = vm::liveCheck,
                    artwork = vm::liveArtwork,
                    place = { pos, card, picture -> vm.livePlace(pageId, pos, card, picture) },
                    unsure = { pos, name, picture, guesses ->
                        vm.liveUnsure(pageId, pos, picture, guesses)
                        nav.navigate("pick/$pageId/$pos?q=${Uri.encode(name)}") {
                            popUpTo("scancard/{pageId}/{position}?want={want}") { inclusive = true }
                        }
                    },
                    chooseFromList = { pos ->
                        nav.navigate("pick/$pageId/$pos") {
                            popUpTo("scancard/{pageId}/{position}?want={want}") { inclusive = true }
                        }
                    },
                    photo = { pos, file, guide ->
                        vm.scanPocket(pageId, pos, file, guide)
                        nav.popBackStack()
                    },
                    done = { nav.popBackStack() },
                ),
            )
        }
        // Search, but tapping a card puts it in a pocket.
        composable(
            "pick/{pageId}/{position}?q={q}",
            arguments = listOf(navArgument("q") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            val pageId = entry.arguments?.getString("pageId").orEmpty()
            val position = entry.arguments?.getString("position")?.toIntOrNull() ?: 0
            // The name live scanning read, when it wasn't sure which card it is.
            val typed = entry.arguments?.getString("q").orEmpty()
            // If the last cards came from one expansion, start the search on it.
            val preset by produceState<ExpansionPreset?>(null, pageId) {
                value = vm.expansionStreak(pageId)?.let { ExpansionPreset(it.setId, it.count) }
            }
            SearchRoute(
                title = "Which card is in pocket ${position + 1}?",
                backLabel = "Page",
                status = indexStatus(vm),
                search = vm::searchCards,
                loadExpansions = vm::expansionList,
                onBack = { nav.popBackStack() },
                // A typed-in name searches every expansion, so the right card isn't filtered out.
                preset = if (typed.isBlank()) preset else null,
                initialQuery = typed,
                onCardClick = { card ->
                    vm.setPocketCard(pageId, position, card.id)
                    nav.popBackStack()
                },
                onRefreshIndex = { vm.refreshCardIndex(force = true) },
            )
        }

        composable("account") {
            val updateMessage by vm.updateCheckMessage.collectAsStateWithLifecycle()
            val updates by vm.updateState.collectAsStateWithLifecycle()
            val backupMessage by vm.backupMessage.collectAsStateWithLifecycle()
            val backupBusy by vm.backupBusy.collectAsStateWithLifecycle()
            val binders by vm.binders.collectAsStateWithLifecycle()
            val fill by vm.binderFill.collectAsStateWithLifecycle()
            val offlineArt by vm.offlineArtStatus.collectAsStateWithLifecycle()
            AccountScreen(
                stats = CollectionStats(
                    cards = binders.sumOf { fill[it.id]?.filled ?: 0 },
                    pages = binders.sumOf { fill[it.id]?.pages ?: 0 },
                    binders = binders.size,
                ),
                user = current,
                version = vm.currentVersion,
                updateMessage = updateMessage,
                onCheckForUpdates = { vm.checkForUpdate(manual = true) },
                themeMode = ThemeSetting.mode,
                onThemeModeChange = { ThemeSetting.set(activity, it) },
                onBack = { nav.popBackStack() },
                onSignOut = vm::signOut,
                backupMessage = backupMessage,
                backupBusy = backupBusy,
                onBackUp = vm::backUpTo,
                onRestore = vm::restoreFrom,
                syncActive = syncActive,
                syncProblem = syncProblem,
                showBack = false,
                offlineArt = offlineArt,
                onSaveMissingArt = vm::setSaveMissingArt,
                onArtOnMobileData = vm::setArtOnMobileData,
                onDownloadArtAgain = vm::downloadArtAgain,
                onOpenCardBack = { nav.navigate("card-back") },
                // Me > Your binders: tap one to edit it (and its page pattern).
                binders = binders,
                onEditBinder = { nav.navigate("edit/${it.id}") },
                updates = updates,
                onInstallUpdate = vm::installUpdate,
                onAutoUpdate = vm::setAutoUpdate,
                onUpdatesOnMobileData = vm::setUpdatesOnMobileData,
            )
        }
        // Me > Card back: the back of every face-down card, set for this phone.
        composable("card-back") {
            val choice by vm.cardBack.collectAsStateWithLifecycle()
            val binders by vm.binders.collectAsStateWithLifecycle()
            com.hybrid87sg.bindertracker.ui.screens.CardBackScreen(
                choice = choice,
                binders = binders.map { com.hybrid87sg.bindertracker.ui.screens.CardBackBinder(it.name, colorFromHex(it.colorHex)) },
                onBack = { nav.popBackStack() },
                onPick = vm::setCardBackStyle,
                importPicture = vm::importCover,
                discardDraft = vm::discardCoverDraft,
                onSavePicture = vm::saveCardBackPicture,
                onRemovePicture = vm::removeCardBackPicture,
            )
        }
    }
    }
    }
    }
    // The floating tab bar, over the bottom of the four main screens. It slides
    // away when you open a binder or a card, and back when you return.
    androidx.compose.animation.AnimatedVisibility(
        visible = !wide && tab != null,
        enter = androidx.compose.animation.slideInVertically(tween(260, easing = Motion.Ease)) { it } + fadeIn(tween(200)),
        exit = androidx.compose.animation.slideOutVertically(tween(200)) { it } + fadeOut(tween(150)),
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        // Keep showing the last tab while the bar slides away.
        val lastTab = remember { arrayOf(MainTab.Binders) }
        if (tab != null) lastTab[0] = tab
        // (The box above has used up the navigation bar's space, so pass it in.)
        MainTabBar(lastTab[0], missingTotal, goTab, bottomInset = navBarBottom)
    }
    // App update / card list progress, just above the tab bar on the main screens.
    val strip by vm.downloadStrip.collectAsStateWithLifecycle()
    androidx.compose.animation.AnimatedVisibility(
        visible = tab != null && strip != null,
        enter = androidx.compose.animation.slideInVertically(tween(260, easing = Motion.Ease)) { it / 2 } + fadeIn(tween(200)),
        exit = fadeOut(tween(150)),
        modifier = Modifier.align(Alignment.BottomCenter)
            .padding(start = 16.dp, end = 16.dp, bottom = if (wide) navBarBottom + 16.dp else barClearance + 4.dp),
    ) {
        // Keep showing the last message while it fades away.
        val last = remember { arrayOfNulls<com.hybrid87sg.bindertracker.ui.components.DownloadStripState>(1) }
        strip?.let { last[0] = it }
        last[0]?.let { shown ->
            DownloadStrip(
                state = shown,
                onInstall = vm::installUpdate,
                onDownloadNow = vm::installUpdate,
                onHide = { vm.hideDownloadStrip(shown) },
            )
        }
    }
    // A binder opening from the shelf (or closing back onto it), over everything.
    com.hybrid87sg.bindertracker.ui.components.BinderOpenOverlay()
    }
    }
    }
}

/** Reads your own card back picture at about the size a card is shown (it can be a big photo). */
private fun decodeCardBack(path: String): android.graphics.Bitmap? = runCatching {
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 900) sample *= 2
    android.graphics.BitmapFactory.decodeFile(path, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()

/** Switching between two of the main tabs. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabHop(): Boolean =
    MainTab.of(initialState.destination.route) != null && MainTab.of(targetState.destination.route) != null

/** Which way a tab switch goes: +1 to a tab further along (right, or down the rail), -1 back. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabDir(): Int {
    val from = MainTab.of(initialState.destination.route)?.ordinal ?: 0
    val to = MainTab.of(targetState.destination.route)?.ordinal ?: 0
    return if (to >= from) 1 else -1
}

/** A 3D binder opening onto its first page: the page fades in where the binder's page was. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.openHop(): Boolean =
    initialState.destination.route == "shelf" && targetState.destination.route == "page/{pageId}"

/** A binder opening from List view: its page fades in and slides up (no flight). */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.riseHop(): Boolean =
    openHop() && com.hybrid87sg.bindertracker.ui.components.BinderOpen.rising

/** Back to List view from a binder opened there: the page slides down and fades out. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.sinkHop(): Boolean =
    initialState.destination.route == "page/{pageId}" && targetState.destination.route == "shelf" &&
        com.hybrid87sg.bindertracker.ui.components.BinderOpen.rising &&
        com.hybrid87sg.bindertracker.ui.components.BinderOpen.phase != com.hybrid87sg.bindertracker.ui.components.BinderOpen.Phase.Closing

/** Back from a binder's page to the shelf while the binder flies back onto it (see BinderOpen). */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.closeHop(): Boolean =
    initialState.destination.route == "page/{pageId}" && targetState.destination.route == "shelf" &&
        com.hybrid87sg.bindertracker.ui.components.BinderOpen.phase == com.hybrid87sg.bindertracker.ui.components.BinderOpen.Phase.Closing

/** Going to or from the card screen, where a card flies instead of the screens sliding. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.cardHop(): Boolean =
    initialState.destination.route == "card/{id}" || targetState.destination.route == "card/{id}"

/** The Join screen, joined up to the app's data. */
@Composable
private fun JoinRoute(vm: AppViewModel, startCode: String?, onDone: () -> Unit) {
    val state by vm.joinState.collectAsStateWithLifecycle()
    JoinScreen(
        state = state,
        startCode = startCode,
        onBack = onDone,
        onLookUp = vm::lookUpInvite,
        onJoin = vm::joinBinder,
        onReset = vm::resetJoin,
        onJoined = {
            vm.resetJoin()
            onDone()
        },
    )
}

/** The card list's status, for the search screen. */
@Composable
private fun indexStatus(vm: AppViewModel): IndexStatus {
    val count by vm.cardCount.collectAsStateWithLifecycle()
    val downloading by vm.indexDownloading.collectAsStateWithLifecycle()
    val error by vm.indexError.collectAsStateWithLifecycle()
    return IndexStatus(count, vm.cardIndex.lastUpdated, downloading, error)
}
