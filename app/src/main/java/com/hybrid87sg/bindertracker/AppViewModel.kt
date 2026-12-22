package com.hybrid87sg.bindertracker

import com.hybrid87sg.bindertracker.pokedex.Pokedex
import com.hybrid87sg.bindertracker.pokedex.PokedexInfo
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hybrid87sg.bindertracker.auth.AuthManager
import com.hybrid87sg.bindertracker.data.BinderMissing
import com.hybrid87sg.bindertracker.backup.BackupFile
import com.hybrid87sg.bindertracker.backup.BinderBackup
import com.hybrid87sg.bindertracker.data.AppDatabase
import com.hybrid87sg.bindertracker.data.SearchFilter
import com.hybrid87sg.bindertracker.data.SearchFilterCounts
import com.hybrid87sg.bindertracker.ui.components.isShinyRarity
import com.hybrid87sg.bindertracker.data.Binder
import com.hybrid87sg.bindertracker.data.BinderTexture
import com.hybrid87sg.bindertracker.data.BinderResize
import com.hybrid87sg.bindertracker.data.BinderSize
import com.hybrid87sg.bindertracker.data.Card
import com.hybrid87sg.bindertracker.data.ClassicNumbers
import com.hybrid87sg.bindertracker.prices.ExchangeRates
import com.hybrid87sg.bindertracker.prices.SgdRates
import com.hybrid87sg.bindertracker.data.CardSearch
import com.hybrid87sg.bindertracker.data.OwnedFirst
import com.hybrid87sg.bindertracker.data.ScanFiling
import com.hybrid87sg.bindertracker.data.Checklist
import com.hybrid87sg.bindertracker.data.ChecklistData
import com.hybrid87sg.bindertracker.data.ChecklistProgress
import com.hybrid87sg.bindertracker.data.ExpansionCount
import com.hybrid87sg.bindertracker.data.CardIndex
import com.hybrid87sg.bindertracker.data.Page
import com.hybrid87sg.bindertracker.data.PageSummary
import com.hybrid87sg.bindertracker.data.BinderSections
import com.hybrid87sg.bindertracker.data.SectionInfo
import com.hybrid87sg.bindertracker.data.BinderFill
import com.hybrid87sg.bindertracker.data.Pocket
import com.hybrid87sg.bindertracker.data.ViewPrefs
import com.hybrid87sg.bindertracker.data.ExpansionOption
import com.hybrid87sg.bindertracker.data.PocketWithCard
import com.hybrid87sg.bindertracker.data.OwnPhotos
import com.hybrid87sg.bindertracker.data.OfflineArtSaver
import com.hybrid87sg.bindertracker.data.OfflineArtStatus
import com.hybrid87sg.bindertracker.scan.CardMoves
import com.hybrid87sg.bindertracker.scan.CardRecognizer
import com.hybrid87sg.bindertracker.scan.ClassicStamp
import com.hybrid87sg.bindertracker.scan.LiveCheck
import com.hybrid87sg.bindertracker.scan.LiveStep
import com.hybrid87sg.bindertracker.scan.MoveMatcher
import com.hybrid87sg.bindertracker.scan.DetailMatcher
import com.hybrid87sg.bindertracker.scan.ExpansionStreak
import com.hybrid87sg.bindertracker.scan.GuessPicker
import com.hybrid87sg.bindertracker.scan.PageReader
import com.hybrid87sg.bindertracker.scan.PictureChecker
import com.hybrid87sg.bindertracker.scan.PocketMatcher
import com.hybrid87sg.bindertracker.scan.ReadCard
import com.hybrid87sg.bindertracker.sync.CardPictureSync
import com.hybrid87sg.bindertracker.sync.CloudSync
import com.hybrid87sg.bindertracker.sync.InviteCodes
import com.hybrid87sg.bindertracker.sync.InvitePreview
import com.hybrid87sg.bindertracker.sync.SharingInfo
import com.hybrid87sg.bindertracker.tcgdex.CardDetails
import com.hybrid87sg.bindertracker.tcgdex.Tcgdex
import androidx.room.withTransaction
import java.io.File
import androidx.work.WorkInfo
import com.hybrid87sg.bindertracker.ui.components.DownloadStripState
import com.hybrid87sg.bindertracker.ui.components.downloadStripFor
import com.hybrid87sg.bindertracker.ui.components.hideKey
import com.hybrid87sg.bindertracker.update.BackgroundDownloads
import com.hybrid87sg.bindertracker.update.UpdateCheck
import com.hybrid87sg.bindertracker.update.UpdateState
import com.hybrid87sg.bindertracker.update.UpdateStore
import com.hybrid87sg.bindertracker.update.Updater
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.distinctUntilChanged
import com.hybrid87sg.bindertracker.data.CardPictures
import com.hybrid87sg.bindertracker.ui.three.SheetLook
import com.hybrid87sg.bindertracker.ui.three.SheetPocket
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

/**
 * The "brain" behind the screens. Screens only draw things and report
 * taps; this class holds the data and does the work. It survives screen
 * rotation, so nothing is lost when the phone turns sideways.
 */
class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val db = AppDatabase.get(app)
    private val binderDao = db.binderDao()
    private val pageDao = db.pageDao()
    val auth = AuthManager(app)

    val user = auth.user

    private val _signInError = MutableStateFlow<String?>(null)
    val signInError: StateFlow<String?> = _signInError.asStateFlow()

    private val _signingIn = MutableStateFlow(false)
    val signingIn: StateFlow<Boolean> = _signingIn.asStateFlow()

    /** View choices kept on this phone only, like Main set / Master set (see ViewPrefs). */
    private val viewPrefs = ViewPrefs(app)

    /** How the binders stand on the shelf (Edit shelf), kept on this phone only. */
    private val shelfPrefs = com.hybrid87sg.bindertracker.data.ShelfPrefs(app)
    val shelfLook: StateFlow<com.hybrid87sg.bindertracker.data.ShelfLook> = shelfPrefs.look

    fun setShelfLook(look: com.hybrid87sg.bindertracker.data.ShelfLook) = shelfPrefs.set(look)

    /** Binder cover pictures. The owner's cover is shared with everyone in the binder (see CloudSync). */
    private val coverPictures = com.hybrid87sg.bindertracker.data.CoverPictures(app)
    val covers: StateFlow<Map<String, com.hybrid87sg.bindertracker.data.CoverPicture>> = coverPictures.all

    /** Copies a picked photo for the cover editor. Returns its temporary path, or null. */
    suspend fun importCover(uri: android.net.Uri): String? = coverPictures.importDraft(uri)

    // ---- Card back (Me > Card back): this phone's own setting ----

    private val cardBackPrefs = com.hybrid87sg.bindertracker.data.CardBackPrefs(app)
    val cardBack: StateFlow<com.hybrid87sg.bindertracker.data.CardBackChoice> = cardBackPrefs.choice

    fun setCardBackStyle(style: com.hybrid87sg.bindertracker.data.CardBackStyle) = cardBackPrefs.setStyle(style)

    /** Saves your own card back picture ([path] from [importCover]) and uses it. */
    fun saveCardBackPicture(path: String, placement: com.hybrid87sg.bindertracker.data.CoverPlacement) {
        viewModelScope.launch { cardBackPrefs.savePicture(path, placement) }
    }

    fun removeCardBackPicture() {
        viewModelScope.launch { cardBackPrefs.removePicture() }
    }

    fun discardCoverDraft(path: String?) = coverPictures.discardDraft(path)

    /** Saves (path + placement) or removes (null path) a binder's cover picture. */
    fun setCover(binderId: String, path: String?, placement: com.hybrid87sg.bindertracker.data.CoverPlacement) {
        viewModelScope.launch {
            // Only the owner chooses the cover; friends see the owner's.
            if (binderDao.get(binderId)?.isOwner == false) return@launch
            if (path == null) coverPictures.remove(binderId) else coverPictures.save(binderId, path, placement)
            // Shared binders: everyone sees the owner's cover.
            cloud.coverChanged(binderId)
        }
    }

    /** The signed-in person's binders. Switches automatically when the user changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val binders: StateFlow<List<Binder>> = user
        .flatMapLatest { u -> if (u == null) flowOf(emptyList()) else binderDao.observeBinders(u.uid) }
        // Swap in this phone's own Main/Master choice for each binder.
        .combine(viewPrefs.masterSets) { list, chosen -> list.map { viewPrefs.personal(it, chosen) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * "3 binders added to your account." Shown on the shelf after signing in
     * if binders made in "phone only" mode were moved to the account.
     * Null when there is nothing to show.
     */
    private val _movedBindersNotice = MutableStateFlow<String?>(null)
    val movedBindersNotice: StateFlow<String?> = _movedBindersNotice.asStateFlow()

    fun dismissMovedBindersNotice() {
        _movedBindersNotice.value = null
    }

    /** Keeps binders in the Google account and handles sharing (see CloudSync). */
    private val cloud = CloudSync(app, db, viewModelScope, coverPictures)

    /** Who each binder is shared with, by binder ID. */
    val sharing: StateFlow<Map<String, SharingInfo>> = cloud.sharing

    /** Your own card pictures, kept in your Google account (see CardPictureSync). */
    private val cardPictureSync = CardPictureSync(app, viewModelScope) { id ->
        OwnPhotos.isChosen(app, id) || cardIndex.get(id)?.imageUrl == null
    }

    /** Why online saving isn't working right now, or null. */
    val syncProblem: StateFlow<String?> = cloud.problem

    /** True while binders are kept online (signed in with Google and Firebase set up). */
    val syncActive: StateFlow<Boolean> = cloud.active

    init {
        // Whenever someone is signed in with Google, bring over any binders
        // made before signing in ("phone only" mode), so that work is never
        // hidden. This also rescues binders from before this update, for
        // people who already signed in and lost sight of them.
        // Then start keeping their binders online.
        viewModelScope.launch {
            user.collect { u ->
                if (u != null && !u.isLocalOnly) {
                    val moved = binderDao.moveBinders(fromOwner = AuthManager.LOCAL_USER.uid, toOwner = u.uid)
                    if (moved > 0) {
                        _movedBindersNotice.value =
                            if (moved == 1) "1 binder added to your account." else "$moved binders added to your account."
                    }
                    cloud.start(u)
                    cardPictureSync.start(u)
                    if (moved > 0) cloud.uploadMissing()
                } else {
                    cloud.stop()
                    cardPictureSync.stop()
                }
            }
        }
        // Pictures from everyone you share a binder with (yours still come first).
        viewModelScope.launch {
            combine(user, cloud.sharing) { u, sharing -> u to sharing }.collect { (u, sharing) ->
                if (u != null && !u.isLocalOnly) {
                    cardPictureSync.watchFriends(sharing.values.flatMap { info -> info.members.map { it.uid } }.toSet())
                }
            }
        }
    }

    // ---- App updates ----
    // The download itself runs in the background (BackgroundDownloads), so it
    // carries on when the app closes; this part shows its progress.

    private val updater = Updater(app)
    val currentVersion: String = updater.currentVersionName

    /** Me > App updates switches, the version GitHub has, and whether it's downloaded. */
    val updateState: StateFlow<UpdateState> = UpdateStore.state.also { UpdateStore.load(app) }

    /** Result of pressing "Check for updates" on the Account screen. */
    private val _updateCheckMessage = MutableStateFlow<String?>(null)
    val updateCheckMessage: StateFlow<String?> = _updateCheckMessage.asStateFlow()

    private var checking = false

    /**
     * Asks GitHub whether a newer version exists. Runs every time the app
     * comes to the front. [manual] = the person pressed "Check for updates".
     * A newer version starts downloading in the background by itself.
     */
    fun checkForUpdate(manual: Boolean = false) {
        if (checking) return
        checking = true
        viewModelScope.launch {
            if (manual) _updateCheckMessage.value = "Checking…"
            val newer = runCatching { UpdateCheck.run(getApplication()) }
            checking = false
            newer.onSuccess { info ->
                if (manual) _updateCheckMessage.value = if (info == null) "You have the latest version." else null
            }
            newer.onFailure {
                if (manual) _updateCheckMessage.value = "Couldn't check for updates. Check your internet connection and try again."
            }
        }
    }

    /** Install the downloaded update, or start downloading it now (on any connection). */
    fun installUpdate() {
        val file = UpdateStore.readyFile(getApplication())
        if (file != null) updater.install(file)
        else if (updateState.value.available != null) BackgroundDownloads.downloadUpdate(getApplication(), anyNetwork = true)
    }

    fun setAutoUpdate(on: Boolean) {
        UpdateStore.setAutoDownload(getApplication(), on)
        BackgroundDownloads.settingsChanged(getApplication())
    }

    fun setUpdatesOnMobileData(on: Boolean) {
        UpdateStore.setUseMobileData(getApplication(), on)
        BackgroundDownloads.settingsChanged(getApplication())
    }

    private val updateWork = BackgroundDownloads.updateDownload(app)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val cardListWork = BackgroundDownloads.cardList(app)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // The strip you tapped Hide on, so it stays hidden until something changes.
    private val hiddenStrip = MutableStateFlow<DownloadStripState?>(null)
    fun hideDownloadStrip(strip: DownloadStripState) { hiddenStrip.value = strip.hideKey() }

    /** What the small strip above the tabs shows, or null for nothing. */
    val downloadStrip: StateFlow<DownloadStripState?> =
        combine(updateState, updateWork, cardListWork, hiddenStrip) { update, work, cards, hidden ->
            downloadStripFor(update, work, cards).takeIf { it?.hideKey() != hidden }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun binder(id: String): Flow<Binder?> =
        binderDao.observeBinder(id).combine(viewPrefs.masterSets) { b, chosen -> b?.let { viewPrefs.personal(it, chosen) } }

    /**
     * Main set / Master set for one binder, on this phone only. Anyone can
     * pick it (owner, Editor or Viewer); it isn't sent online, so friends
     * sharing the binder keep their own choice.
     */
    fun setMasterSet(binderId: String, master: Boolean) = viewPrefs.setMasterSet(binderId, master)

    fun signIn(activityContext: Context) {
        viewModelScope.launch {
            _signingIn.value = true
            _signInError.value = auth.signInWithGoogle(activityContext)
            _signingIn.value = false
        }
    }

    fun useLocalOnly() = auth.useLocalOnly()

    fun signOut() {
        viewModelScope.launch { auth.signOut() }
    }

    fun createBinder(name: String, colorHex: String, size: BinderSize, texture: BinderTexture = BinderTexture.Default) {
        val owner = user.value ?: return
        val binder = Binder(
            ownerId = owner.uid,
            name = name.trim(),
            colorHex = colorHex,
            columns = size.columns,
            rows = size.rows,
            texture = texture.encode(),
        )
        viewModelScope.launch {
            binderDao.insert(binder)
            cloud.binderCreated(binder)
        }
    }

    /** Repaints a binder's spine. [colorHex] is text like "#F2C230". */
    fun setBinderColor(binder: Binder, colorHex: String) {
        if (!binder.isOwner) return
        viewModelScope.launch {
            binderDao.updateColor(binder.id, colorHex)
            cloud.binderSettingsChanged(binder.copy(colorHex = colorHex))
        }
    }

    /** Pocket numbers holding a card in this binder (for the Edit binder warning). */
    fun filledPositions(binderId: String): Flow<List<Int>> = pageDao.observeFilledPositions(binderId)

    /**
     * Saves the Edit binder screen: new name, colour and size.
     *
     * Bigger size: every page gets the extra (empty) pockets.
     * Smaller size: cards in pockets that no longer exist move, in order,
     * onto new pages added at the back (see [BinderResize]).
     *
     * "withTransaction" means all of these changes happen together or not
     * at all, so a crash halfway can never lose a card.
     */
    fun updateBinder(
        binder: Binder,
        name: String,
        colorHex: String,
        size: BinderSize,
        // What it collects (Missing cards). Null = leave as it is.
        collecting: List<String>? = null,
        countSecretRares: Boolean? = null,
        // Cover material and strength. Null = leave as it is.
        texture: BinderTexture? = null,
    ) {
        if (!binder.isOwner) return
        // Main/Master is this phone's own choice, so it's saved here, not on the shared binder.
        countSecretRares?.let { viewPrefs.setMasterSet(binder.id, it) }
        viewModelScope.launch {
            val stored = binderDao.get(binder.id) ?: binder
            val updated = stored.copy(
                name = name.trim(),
                colorHex = colorHex,
                columns = size.columns,
                rows = size.rows,
                followedSets = collecting?.let(Binder::joinSetIds) ?: stored.followedSets,
                texture = texture?.encode() ?: stored.texture,
            )
            db.withTransaction {
                val oldCount = binder.pocketsPerPage
                val newCount = size.pockets
                val pages = pagesInOrder(binder.id)
                if (newCount > oldCount) {
                    pages.forEach { page ->
                        pageDao.insertPocketsIfMissing((oldCount until newCount).map { Pocket(page.id, it) })
                    }
                } else if (newCount < oldCount) {
                    val before = pages.map { pageDao.pocketsOf(it.id) }
                    val moved = BinderResize.cardsThatDontFit(before, newCount)
                    // Each moved card keeps the date it went into the binder (same order as [moved]).
                    val movedDates = before.flatMap { pockets ->
                        pockets.filter { it.position >= newCount && it.cardId != null }.sortedBy { it.position }.map { it.addedAt }
                    }
                    pages.forEach { pageDao.deletePocketsFrom(it.id, newCount) }
                    // New pages go after the last existing page (in its section).
                    val extra = BinderResize.newPages(moved, newCount)
                    val newPages = blankPages(binder.id, pages.lastOrNull(), extra.size)
                    extra.forEachIndexed { i, cards ->
                        val page = newPages[i]
                        pageDao.createPage(page, newCount)
                        cards.forEachIndexed { position, cardId ->
                            val addedAt = movedDates.getOrNull(i * newCount + position) ?: Pocket.ADDED_BEFORE_DATES
                            pageDao.upsertPocket(Pocket(page.id, position, cardId = cardId, addedAt = addedAt))
                        }
                    }
                }
                binderDao.update(updated)
            }
            // Send the new settings; a new size changes pockets on every page, so send those too.
            if (size.pockets != binder.pocketsPerPage) cloud.binderResized(binder.id) else cloud.binderSettingsChanged(updated)
        }
    }

    /**
     * Your own binder: deletes it (for everyone it was shared with too).
     * A binder shared with you: takes it off your shelf, and you leave it.
     */
    fun deleteBinder(binder: Binder) {
        viewModelScope.launch {
            val pages = pageDao.pagesOf(binder.id)
            cloud.binderRemoved(binder, pages.map { it.id })
            // Remove the binder's pages and their photos too.
            pages.forEach { page ->
                page.photoPath?.let { File(it).delete() }
                pageDao.deletePage(page.id)
            }
            binderDao.delete(binder)
        }
    }

    // ---- Card index (checklist #7) ----

    val cardIndex = CardIndex(app, db.cardDao())

    /** Number of cards in the index on this phone (0 = not downloaded yet). */
    val cardCount: StateFlow<Int> = cardIndex.countFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    // The card list downloads in the background too (BackgroundDownloads.CardListWorker).
    val indexDownloading: StateFlow<Boolean> = cardListWork
        .map { it?.state == WorkInfo.State.RUNNING }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val indexError: StateFlow<String?> = cardListWork
        .map { work ->
            val failed = work?.state == WorkInfo.State.FAILED ||
                (work?.state == WorkInfo.State.ENQUEUED && work.runAttemptCount > 0)
            if (failed) "Couldn't download the card list. Check your internet connection and try again." else null
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Downloads the card list if it's missing or a week old. [force] = always. */
    fun refreshCardIndex(force: Boolean = false) {
        viewModelScope.launch {
            if (!force && !cardIndex.needsRefresh()) return@launch
            BackgroundDownloads.refreshCardList(getApplication(), force, hasCards = db.cardDao().count() > 0)
        }
        // The card pictures list (for recognising by picture): a newer one each month,
        // so new cards (like the 30th Classic Collection) can be recognised too.
        viewModelScope.launch { if (recognizer.isOld) recognizer.download(force = true) }
    }

    /** Card search, with the cards already in your binders listed first. */
    suspend fun searchCards(query: String, seriesId: String = "", setId: String = ""): CardSearch {
        // Look further than the 100 we show, so your own cards are found even
        // when lots of other cards match too.
        val found = cardIndex.search(query, seriesId, setId, limit = 2000)
        val places = runCatching { checklistDao.cardPlaces() }.getOrDefault(emptyList())
        return OwnedFirst.arrange(found, places)
    }

    /** The Search tab with its Filter (the box can be empty while a filter is on). Yours first, as above. */
    suspend fun searchFiltered(query: String, filter: SearchFilter): CardSearch {
        val found = cardIndex.filtered(query, filter, ::isShinyRarity, limit = 2000)
        val places = runCatching { checklistDao.cardPlaces() }.getOrDefault(emptyList())
        return OwnedFirst.arrange(found, places)
    }

    /** The numbers in the Search Filter menu. */
    suspend fun searchFilterCounts(query: String, filter: SearchFilter): SearchFilterCounts =
        cardIndex.filterCounts(query, filter, ::isShinyRarity)

    suspend fun expansionList(): List<ExpansionOption> = cardIndex.expansions()

    private val exchangeRates = ExchangeRates(app)

    /** Today's rates for showing card prices in Singapore dollars, or null if we have none. */
    suspend fun sgdRates(): SgdRates? = exchangeRates.get()

    suspend fun card(id: String): Card? = cardIndex.get(id)

    /** Card details and market prices, fetched live from TCGdex. */
    suspend fun cardDetails(id: String): Result<CardDetails> = runCatching { Tcgdex.cardDetails(id) }

    // ---- Missing cards (the checklist for binders that collect an expansion) ----

    private val checklistDao = db.checklistDao()

    /** Pokédex facts for the card screen (saved on the phone after the first look). */
    suspend fun pokedex(dexId: Int): Result<PokedexInfo> = runCatching { Pokedex.get(getApplication(), dexId) }

    /** The names of the cards in your binders, for the ✓ on the evolution line. */
    suspend fun ownedCardNames(): Set<String> = runCatching { checklistDao.ownedCardNames().toSet() }.getOrDefault(emptySet())

    // ---- Offline artwork (card pictures saved on the phone, see OfflineArt) ----

    private val offlineArt = OfflineArtSaver(app, checklistDao, viewModelScope)

    /** How many card pictures are saved for offline use, for the Me tab. */
    val offlineArtStatus: StateFlow<OfflineArtStatus> = offlineArt.status

    fun setSaveMissingArt(on: Boolean) = offlineArt.setSaveMissing(on)
    fun setArtOnMobileData(on: Boolean) = offlineArt.setUseMobileData(on)
    fun downloadArtAgain() = offlineArt.downloadAgain()

    /**
     * How many cards each collecting binder is still missing, by binder ID,
     * for the badges on the shelf. Binders that collect nothing aren't listed.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val missingCounts: StateFlow<Map<String, ChecklistProgress>> =
        combine(binders, checklistDao.observeOwnedCards(), cardCount) { list, owned, _ -> list to owned }
            .mapLatest { (list, owned) ->
                val collecting = list.filter { it.followedSetIds.isNotEmpty() }
                if (collecting.isEmpty()) return@mapLatest emptyMap<String, ChecklistProgress>()
                val cards = checklistDao.cardsInSets(collecting.flatMap { it.followedSetIds }.distinct())
                if (cards.isEmpty()) return@mapLatest emptyMap<String, ChecklistProgress>()
                val ownedBy = owned.groupBy({ it.binderId }, { it.cardId }).mapValues { it.value.toSet() }
                collecting.associate { b ->
                    val entries = Checklist.entries(cards, b.followedSetIds, ownedBy[b.id].orEmpty(), b.countSecretRares)
                    b.id to ChecklistProgress(missing = entries.count { !it.owned }, total = entries.size)
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /**
     * The Missing tab: every collecting binder with the cards it still
     * needs, in the binder's own order. Kept up to date like the badges.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val allMissing: StateFlow<List<BinderMissing>> =
        combine(binders, checklistDao.observeOwnedCards(), cardCount) { list, owned, _ -> list to owned }
            .mapLatest { (list, owned) ->
                val collecting = list.filter { it.followedSetIds.isNotEmpty() }
                if (collecting.isEmpty()) return@mapLatest emptyList<BinderMissing>()
                val cards = checklistDao.cardsInSets(collecting.flatMap { it.followedSetIds }.distinct())
                val ownedBy = owned.groupBy({ it.binderId }, { it.cardId }).mapValues { it.value.toSet() }
                collecting.map { b ->
                    val entries = Checklist.entries(cards, b.followedSetIds, ownedBy[b.id].orEmpty(), b.countSecretRares)
                    BinderMissing(b, entries.filter { !it.owned }, ChecklistProgress(entries.count { !it.owned }, entries.size))
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Everything the Missing cards page needs for one binder, kept up to date. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun checklist(binderId: String): Flow<ChecklistData?> =
        combine(binder(binderId), checklistDao.observeBinderPockets(binderId), cardCount) { b, pockets, _ -> b to pockets }
            .mapLatest { (b, pockets) ->
                if (b == null) return@mapLatest null
                val cards = if (b.followedSetIds.isEmpty()) emptyList() else checklistDao.cardsInSets(b.followedSetIds)
                ChecklistData(b, cards, pockets, pockets.mapNotNull { it.cardId }.toSet())
            }

    /** The expansion most of a binder's cards come from, to suggest collecting it. */
    suspend fun topExpansion(binderId: String): ExpansionCount? = checklistDao.topExpansion(binderId)

    /**
     * Saves which expansions a binder collects (shared, owner only).
     * Main/Master set is this phone's own choice, see [setMasterSet].
     */
    fun setCollecting(binder: Binder, setIds: List<String>) {
        if (!binder.isOwner) return
        viewModelScope.launch {
            val stored = binderDao.get(binder.id) ?: return@launch
            val updated = stored.copy(followedSets = Binder.joinSetIds(setIds))
            if (updated == stored) return@launch
            binderDao.update(updated)
            cloud.binderSettingsChanged(updated)
        }
    }

    // ---- Binder pages and pockets (checklist #4, #36) ----

    /** Where a card is in your binders, for sharing it as a picture (null = not in one). */
    suspend fun cardWhere(cardId: String): com.hybrid87sg.bindertracker.data.CardWhere? = runCatching {
        val uid = user.value?.uid ?: return null
        val spot = pageDao.findCard(cardId, uid) ?: return null
        com.hybrid87sg.bindertracker.data.CardWhere(spot, pageDao.pageNumber(spot.binderId, spot.pageSectionPos, spot.pageCreatedAt))
    }.getOrNull()

    fun pages(binderId: String): Flow<List<PageSummary>> = pageDao.observePages(binderId)

    /** How full each binder is, by binder ID, for the shelf and the Account totals. */
    val binderFill: StateFlow<Map<String, BinderFill>> = pageDao.observeBinderFill()
        .map { list -> list.associateBy { it.binderId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun page(pageId: String): Flow<Page?> = pageDao.observePage(pageId)

    /**
     * Each binder's first page as the 3D shelf shows it inside the binder
     * (the binder opens onto it): its cards, grey missing cards and empty
     * pockets, by binder ID. Binders with no pages aren't listed.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val firstPages: StateFlow<Map<String, SheetLook>> = binders
        .flatMapLatest { list ->
            if (list.isEmpty()) flowOf(emptyMap())
            else combine(list.map { b -> firstPage(b.id).map { b.id to it } }) { pairs ->
                pairs.mapNotNull { (id, sheet) -> sheet?.let { id to it } }.toMap()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private fun firstPage(binderId: String): Flow<SheetLook?> =
        combine(pageDao.observeBinderPockets(binderId), checklist(binderId)) { pockets, d ->
            val pageId = pockets.firstOrNull()?.pageId ?: return@combine null
            val b = d?.binder ?: return@combine null
            // The grey missing cards on this page, worked out just like the page screen does.
            val ghosts = if (b.followedSetIds.isEmpty()) emptyMap() else {
                val entries = Checklist.entries(d.cards, b.followedSetIds, d.owned, b.countSecretRares)
                Checklist.ghosts(entries, d.pockets).filterKeys { it.first == pageId }.mapKeys { it.key.second }
            }
            SheetLook(
                pageId = pageId,
                columns = b.columns,
                rows = b.rows,
                pockets = pockets.filter { it.pageId == pageId }.map { p ->
                    val ghost = ghosts[p.position]
                    when {
                        ghost != null -> SheetPocket(p.position, SheetPocket.Kind.Missing, ghost.id, ghost.thumbnailUrl, CardPictures.backupUrl(ghost.id, large = false))
                        p.isEmpty -> SheetPocket(p.position, SheetPocket.Kind.Empty)
                        p.cardId != null -> SheetPocket(p.position, SheetPocket.Kind.Card, p.cardId, p.imageUrl?.let { "$it/low.webp" }, CardPictures.backupUrl(p.cardId, large = false))
                        else -> SheetPocket(p.position, SheetPocket.Kind.Unknown)
                    }
                },
            )
        }.distinctUntilChanged().flowOn(Dispatchers.Default)

    fun pockets(pageId: String): Flow<List<PocketWithCard>> = pageDao.observePockets(pageId)

    suspend fun pageNumber(page: Page): Int = pageDao.pageNumber(page.binderId, page.sectionPos, page.createdAt)

    /** A binder's pages in binder order: section order, then oldest first. */
    private suspend fun pagesInOrder(binderId: String): List<Page> =
        pageDao.pagesOf(binderId).sortedWith(compareBy({ it.sectionPos }, { it.createdAt }))

    /**
     * [count] new empty pages (not saved yet) at the end of [like]'s section
     * (the binder's Main section when null). A millisecond apart, after every
     * page already in the binder, so they keep their order.
     */
    private suspend fun blankPages(binderId: String, like: Page?, count: Int = 1): List<Page> {
        val start = maxOf(System.currentTimeMillis(), (pageDao.pagesOf(binderId).maxOfOrNull { it.createdAt } ?: 0L) + 1)
        return List(count) { i ->
            val page = Page(binderId = binderId, photoPath = null, createdAt = start + i)
            like?.let { page.inSection(it.section) } ?: page
        }
    }

    /**
     * Adds [count] empty pages to the end of a section ([sectionId]; null = the
     * binder's last section). Each pocket is then filled by scanning its card
     * on its own (from the pocket's menu).
     */
    fun addPages(binder: Binder, count: Int, sectionId: String? = null) {
        viewModelScope.launch {
            val ordered = pagesInOrder(binder.id)
            val like = if (sectionId == null) ordered.lastOrNull() else ordered.lastOrNull { it.sectionId == sectionId }
            val pages = blankPages(binder.id, like, count)
            pages.forEach { pageDao.createPage(it, binder.pocketsPerPage) }
            cloud.pagesAdded(binder.id, pages)
        }
    }

    // ---- Sections inside a binder (see BinderSection) ----

    /** Sends these pages' section details (and order) online, so everyone in the binder sees the same sections. */
    private suspend fun sendSections(binderId: String) {
        cloud.pagesChanged(binderId, pageDao.pagesOf(binderId))
    }

    /** Makes a new section of [pages] empty pages at the end of the binder. */
    fun addSection(binder: Binder, name: String, colorHex: String, pages: Int) {
        if (!binder.canEdit || name.isBlank()) return
        viewModelScope.launch {
            val existing = pageDao.pagesOf(binder.id)
            val info = SectionInfo.new(name, colorHex, (existing.maxOfOrNull { it.sectionPos } ?: 0) + 1)
            val like = Page(binderId = binder.id, photoPath = null).inSection(info)
            val made = blankPages(binder.id, like, pages.coerceIn(1, 20))
            made.forEach { pageDao.createPage(it, binder.pocketsPerPage) }
            cloud.pagesAdded(binder.id, made)
        }
    }

    /** Renames a section and changes its tab colour. Cards stay where they are. */
    fun renameSection(binder: Binder, sectionId: String, name: String, colorHex: String) {
        if (!binder.canEdit) return
        viewModelScope.launch {
            val clean = name.trim().take(SectionInfo.MAX_NAME)
            // Main can be renamed; a blank name shows "Main" again. Others need a name.
            if (clean.isEmpty() && sectionId != SectionInfo.MAIN_ID) return@launch
            pageDao.renameSection(binder.id, sectionId, clean, colorHex)
            sendSections(binder.id)
        }
    }

    /** Grey missing cards in a section's free pockets, on or off. */
    fun setSectionMissing(binder: Binder, sectionId: String, on: Boolean) {
        if (!binder.canEdit) return
        viewModelScope.launch {
            pageDao.setSectionMissing(binder.id, sectionId, on)
            sendSections(binder.id)
        }
    }

    /**
     * Moves a section one place up (-1) or down (+1). Its pages go as one
     * block, and every card stays in its own pocket on its own page.
     */
    fun moveSection(binder: Binder, sectionId: String, by: Int) {
        if (!binder.canEdit) return
        viewModelScope.launch {
            val sections = BinderSections.of(pageDao.observePages(binder.id).first())
            val order = BinderSections.moved(sections, sectionId, by)
            db.withTransaction { order.forEachIndexed { i, id -> pageDao.setSectionPos(binder.id, id, i) } }
            sendSections(binder.id)
        }
    }

    /**
     * Moves one whole page, with its cards, to the end of another section.
     * No card leaves its pocket. A section left with no pages is gone.
     */
    fun movePageToSection(binder: Binder, pageId: String, sectionId: String) {
        if (!binder.canEdit) return
        viewModelScope.launch {
            val page = pageDao.getPage(pageId) ?: return@launch
            val target = pageDao.pagesOf(binder.id).firstOrNull { it.sectionId == sectionId } ?: return@launch
            val last = pageDao.pagesOf(binder.id).maxOfOrNull { it.createdAt } ?: 0L
            val moved = page.inSection(target.section).copy(createdAt = maxOf(System.currentTimeMillis(), last + 1))
            pageDao.updatePage(moved)
            cloud.pagesChanged(binder.id, listOf(moved))
        }
    }

    /**
     * Deletes a section and its pages, but only if none of its pages has a
     * card (checked again here, in case one went in meanwhile). Main stays,
     * and so does a binder's only section. [onDone] gets true if it went.
     */
    fun deleteSection(binder: Binder, sectionId: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val pages = pageDao.pagesOf(binder.id)
            val mine = pages.filter { it.sectionId == sectionId }
            val ok = binder.canEdit && sectionId != SectionInfo.MAIN_ID && mine.isNotEmpty() && mine.size < pages.size &&
                mine.none { p -> pageDao.pocketsOf(p.id).any { it.cardId != null } }
            if (ok) mine.forEach { page ->
                page.photoPath?.let { File(it).delete() }
                pageDao.deletePage(page.id)
                cloud.pageDeleted(binder.id, page.id)
            }
            onDone(ok)
        }
    }

    /**
     * What automatic card reading is doing, per page: "Reading the cards…"
     * while it works, then a short result. The page screen shows it.
     */
    private val _readingStatus = MutableStateFlow<Map<String, String>>(emptyMap())
    val readingStatus: StateFlow<Map<String, String>> = _readingStatus.asStateFlow()

    private fun setReadingStatus(pageId: String, text: String) {
        _readingStatus.value = _readingStatus.value + (pageId to text)
    }

    private val recognizer = CardRecognizer.get(app)

    /**
     * Best guesses for pockets the app wasn't sure about, by page then pocket
     * position, so the pocket's menu can offer them to tap. Kept while the
     * app is open.
     */
    private val _suggestions = MutableStateFlow<Map<String, Map<Int, List<Card>>>>(emptyMap())

    fun suggestions(pageId: String): Flow<Map<Int, List<Card>>> = _suggestions.map { it[pageId].orEmpty() }

    private fun setSuggestions(pageId: String, position: Int, cards: List<Card>) {
        val page = _suggestions.value[pageId].orEmpty()
        val updated = if (cards.isEmpty()) page - position else page + (position to cards)
        _suggestions.value = _suggestions.value + (pageId to updated)
    }

    /**
     * The bit of the photo the app looked at for each pocket, so the
     * pocket's menu can show "what the camera saw". Kept while the app is open.
     */
    private val _scanPictures = MutableStateFlow<Map<String, Map<Int, Bitmap>>>(emptyMap())

    fun scanPictures(pageId: String): Flow<Map<Int, Bitmap>> = _scanPictures.map { it[pageId].orEmpty() }

    private fun setScanPicture(pageId: String, position: Int, picture: Bitmap?) {
        val page = _scanPictures.value[pageId].orEmpty()
        _scanPictures.value = _scanPictures.value + (pageId to if (picture == null) page - position else page + (position to picture))
    }

    /**
     * Keeps the scan of this pocket (if it was just scanned) as the card's own
     * photo, straightened. It only shows when no website has a picture of the
     * card, e.g. brand-new sets (see OwnPhotos).
     */
    private suspend fun keepOwnPhoto(pageId: String, position: Int, cardId: String) {
        val picture = _scanPictures.value[pageId]?.get(position) ?: return
        withContext(Dispatchers.Default) {
            runCatching {
                val flat = DetailMatcher.straighten(picture) ?: picture
                OwnPhotos.save(getApplication(), cardId, flat)
            }
        }
        cardPictureSync.changed()
    }

    // ---- Use my picture (card screen) ----

    /**
     * Checks that the picture at [uri] really is [card] (card shape, number,
     * name; see PictureCheck). Null if the picture couldn't be opened.
     */
    suspend fun checkMyPicture(card: Card, uri: Uri): PictureChecker.Checked? =
        PictureChecker.check(getApplication(), uri, card.number, card.name)

    /** Keeps a checked picture as [cardId]'s picture, and in your account. */
    fun useMyPicture(cardId: String, picture: Bitmap) {
        viewModelScope.launch {
            withContext(Dispatchers.Default) { OwnPhotos.save(getApplication(), cardId, picture, chosen = true) }
            cardPictureSync.changed()
        }
    }

    /** Removes your picture of [cardId], here and in your account. Returns it, for Undo. */
    fun removeMyPicture(cardId: String): Bitmap? {
        val old = OwnPhotos.find(getApplication(), cardId)?.let { runCatching { android.graphics.BitmapFactory.decodeFile(it.path) }.getOrNull() }
        OwnPhotos.remove(getApplication(), cardId)
        cardPictureSync.changed()
        return old
    }

    /** A pocket whose menu should open by itself (after scanning one card it wasn't sure about). */
    private val _openPocket = MutableStateFlow<Pair<String, Int>?>(null)
    val openPocket: StateFlow<Pair<String, Int>?> = _openPocket.asStateFlow()

    fun pocketOpened() { _openPocket.value = null }

    /**
     * The cards the card screen can swipe through, set just before opening it
     * (a binder's cards, the Missing cards list, or search results).
     */
    var browse: com.hybrid87sg.bindertracker.ui.screens.CardBrowse? = null

    /** Which expansion the last cards put in each binder came from (see [ExpansionStreak]). */
    private val streaks = ExpansionStreak()

    private suspend fun binderIdOf(pageId: String): String? = pageDao.observePage(pageId).first()?.binderId

    private suspend fun recordCard(pageId: String, card: Card) {
        binderIdOf(pageId)?.let { streaks.record(it, card.setId) }
    }

    /**
     * The expansion to preset in "Choose card from list" for this page: set when
     * the last two or more cards put in its binder came from the same expansion.
     */
    suspend fun expansionStreak(pageId: String): ExpansionStreak.Streak? = binderIdOf(pageId)?.let(streaks::current)

    /** What recognising one pocket found: the card it's sure of, and/or guesses to pick from. */
    private data class Recognition(val card: Card?, val fromPicture: Boolean, val guesses: List<Card>)

    /**
     * Makes sure the card pictures list (for recognising by picture) is on the
     * phone, downloading it the first time. Returns false if it isn't.
     */
    private suspend fun ensurePicturesList(pageId: String): Boolean {
        if (recognizer.isDownloaded) return true
        setReadingStatus(pageId, "Downloading the card pictures list (one time, about 20 MB)…")
        return recognizer.download()
    }

    /**
     * Works out which card is in one pocket.
     * 1. Name and number both read and both match a card: surest.
     * 2. Otherwise the AI picture model finds the cards that look most like
     *    it. One is used if the text read agrees with it, or if it's clearly
     *    ahead; the rest are kept as guesses to pick from.
     */
    private suspend fun recognise(card: ReadCard, picture: Bitmap?): Recognition {
        val byNumber = card.number?.let { cardsWithNumber(it) }.orEmpty()
        val picked = PocketMatcher.pick(card, byNumber)
        // A Classic card and its old original both fit: the Pikachu logo decides.
        val twin = picked?.let { ClassicNumbers.twin(it, byNumber) }
        if (picked != null && twin == null) return Recognition(picked, false, emptyList())
        if (picture == null) return Recognition(null, false, twin?.toList().orEmpty())
        // Find the card's corners and flatten it, so it lines up with official pictures.
        val flat = DetailMatcher.straighten(picture) ?: picture
        if (twin != null) {
            val found = classicOrOld(twin, flat)
            return Recognition(found, found != null, twin.toList())
        }
        val (index, numbers) = recognizer.describe(flat) ?: return Recognition(null, false, emptyList())
        // 2. Shortlist about 20 look-alikes with the AI picture model: among
        //    cards with the name that was read if there is one, else all cards.
        val sameName = card.name?.let { cardsNamed(it) }.orEmpty()
        val ranked = if (sameName.isNotEmpty()) index.rank(numbers, sameName.map { it.id }) else emptyList()
        val shortlist = (ranked.ifEmpty { index.nearest(numbers, count = SHORTLIST) }).take(SHORTLIST)
            .mapNotNull { g -> db.cardDao().get(g.cardId) }
        // 3. Detail matching picks the exact card from the shortlist.
        val byDetails = DetailMatcher.pickByDetails(flat, shortlist.mapNotNull { c -> c.imageUrl?.let { c.id to it } })
        if (byDetails.isNotEmpty() && byDetails.first().matches > 0) {
            val byId = shortlist.associateBy { it.id }
            val confident = DetailMatcher.confident(byDetails)?.let(byId::get)
            val twinOf = confident?.let { ClassicNumbers.twin(it, sameName) }
            val chosen = if (twinOf != null) classicOrOld(twinOf, flat) else confident
            return Recognition(chosen, chosen != null, twinOf?.toList() ?: byDetails.take(5).mapNotNull { byId[it.cardId] })
        }
        // Detail matching couldn't run (no internet?): fall back to the picture model alone.
        if (ranked.isNotEmpty()) {
            val guess = GuessPicker.chooseAmongSameName(ranked)?.let { id -> shortlist.firstOrNull { it.id == id } }
            val twinOf = guess?.let { ClassicNumbers.twin(it, sameName) }
            val chosen = if (twinOf != null) classicOrOld(twinOf, flat) else guess
            return Recognition(chosen, chosen != null, twinOf?.toList() ?: shortlist.take(5))
        }
        val guesses = shortlist.take(5)
        val scored = index.rank(numbers, guesses.map { it.id }).mapNotNull { g -> guesses.firstOrNull { it.id == g.cardId }?.let { g to it } }
        val chosen = GuessPicker.choose(card, scored.map { (g, c) -> g to (c.name to c.number) })
        return Recognition(guesses.firstOrNull { it.id == chosen }, chosen != null, guesses)
    }

    /**
     * Scans one card on its own (from a pocket's menu) and puts it in that
     * pocket. A photo of a single card is much bigger and sharper than the
     * same card in a whole-page photo, so it's easier to recognise. If the
     * app isn't sure, the pocket's menu opens with its best guesses. The
     * photo is only used for recognising and is deleted afterwards.
     */
    fun scanPocket(pageId: String, position: Int, photo: File, guide: GuideRect) {
        setReadingStatus(pageId, "Recognising the card for pocket ${position + 1}…")
        viewModelScope.launch {
            val message = runCatching {
                if (cardCount.value == 0) return@runCatching "The card list isn't downloaded yet, so cards can't be recognised. Open search on the shelf and download it first."
                ensurePicturesList(pageId)
                setReadingStatus(pageId, "Recognising the card for pocket ${position + 1}…")
                val scanned = PageReader.read(photo.absolutePath, guide, columns = 1, rows = 1).firstOrNull()
                    ?: return@runCatching "Couldn't open the photo. Try scanning the card again."
                setScanPicture(pageId, position, scanned.picture)
                val found = recognise(scanned.read.copy(position = position), scanned.picture)
                val match = found.card
                when {
                    match != null -> {
                        setSuggestions(pageId, position, emptyList())
                        savePocket(Pocket(pageId, position, cardId = match.id))
                        keepOwnPhoto(pageId, position, match.id)
                        recordCard(pageId, match)
                        "Pocket ${position + 1}: ${match.name} (${match.setName} ${match.number})."
                    }
                    found.guesses.isNotEmpty() -> {
                        // Guesses from the expansion they've been scanning go first.
                        val streak = expansionStreak(pageId)?.setId
                        setSuggestions(pageId, position, ExpansionStreak.preferSet(found.guesses, streak) { it.setId })
                        _openPocket.value = pageId to position
                        "Not sure which card is in pocket ${position + 1}. Pick it from the best guesses."
                    }
                    else -> "Couldn't recognise the card for pocket ${position + 1}. Try again closer, with less glare, or choose it from the list."
                }
            }.getOrElse { "Couldn't read the card. Tap the pocket to choose it." }
            File(photo.absolutePath).delete()
            setReadingStatus(pageId, message)
        }
    }

    // ---- Live scanning (the camera reads the card a few times a second) ----

    private val cardMoves = CardMoves.get(app)
    private val scanPrefs = app.getSharedPreferences("scan", Context.MODE_PRIVATE)

    /** After a card is added, go straight on to the next empty pocket. */
    private val _autoNextPocket = MutableStateFlow(scanPrefs.getBoolean("auto_next", true))
    val autoNextPocket: StateFlow<Boolean> = _autoNextPocket.asStateFlow()

    fun setAutoNextPocket(on: Boolean) {
        _autoNextPocket.value = on
        scanPrefs.edit().putBoolean("auto_next", on).apply()
    }

    // ---- The Scan tab (scan any card, choose a binder, it goes in the right pocket) ----

    /** Quick mode: a card whose expansion a binder collects goes straight in, without asking. Off at first. */
    private val _quickFile = MutableStateFlow(scanPrefs.getBoolean("quick_file", false))
    val quickFile: StateFlow<Boolean> = _quickFile.asStateFlow()

    fun setQuickFile(on: Boolean) {
        _quickFile.value = on
        scanPrefs.edit().putBoolean("quick_file", on).apply()
    }

    /** Cards put in binders from the Scan tab since the app opened (newest last), for its tray and Undo. */
    val scanFiled = androidx.compose.runtime.mutableStateListOf<ScanFiling.Filed>()

    /** A card picked from the list for the Scan tab (when the scan wasn't sure), waiting to be filed. */
    private val _scanTabPicked = MutableStateFlow<Card?>(null)
    val scanTabPicked: StateFlow<Card?> = _scanTabPicked.asStateFlow()

    fun pickForScanTab(card: Card?) {
        _scanTabPicked.value = card
    }

    /** A pocket to make glow when its page opens next ("Show me where it is"). Taken once. */
    private var pocketGlow: Pair<String, Int>? = null

    fun glowPocket(pageId: String, position: Int) {
        pocketGlow = pageId to position
    }

    fun takePocketGlow(pageId: String): Pair<String, Int>? =
        pocketGlow?.takeIf { it.first == pageId }.also { pocketGlow = null }

    /** Which binders a scanned card can go in, the pocket in each, and where you already have it. */
    suspend fun scanOptions(card: Card): ScanFiling.Options = withContext(Dispatchers.IO) {
        val list = binders.value
        val targets = mutableListOf<ScanFiling.Target>()
        val places = mutableListOf<ScanFiling.Place>()
        val extras = mutableListOf<ScanFiling.Target>()
        for (b in list) {
            val pockets = pageDao.observeBinderPockets(b.id).first()
            val setCards = if (card.setId in b.followedSetIds) checklistDao.cardsInSets(b.followedSetIds) else emptyList()
            targets += ScanFiling.target(card, b, pockets, setCards)
            places += ScanFiling.placesOf(card.id, b, pockets)
            val sections = BinderSections.of(pageDao.observePages(b.id).first()).map { it.info }
            extras += ScanFiling.extraTargets(card, b, pockets, setCards, sections, scanPrefs.getString("extra_section_${b.id}", null))
        }
        ScanFiling.Options(card, ScanFiling.order(targets), places, ScanFiling.order(extras))
    }

    /** Puts a scanned card in the chosen binder's pocket. Null if that binder can't take it. */
    fun scanFile(target: ScanFiling.Target, card: Card, picture: Bitmap?): ScanFiling.Filed? {
        val spot = target.spot ?: return null
        if (!target.binder.canEdit) return null
        // An extra copy into a section: offer that section first next time.
        target.section?.let { scanPrefs.edit().putString("extra_section_${target.binder.id}", it.id).apply() }
        livePlace(spot.pageId, spot.position, card, picture)
        val filed = ScanFiling.Filed(card, target.binder, spot.pageId, spot.pageNumber, spot.position, target.wasEmpty)
        scanFiled += filed
        return filed
    }

    /** Undo on the Scan tab: takes the card back out of its pocket. */
    fun scanUndo(filed: ScanFiling.Filed) {
        scanFiled.remove(filed)
        setScanPicture(filed.pageId, filed.position, null)
        viewModelScope.launch {
            // Only if the card is still there (it may have been moved since).
            val now = pageDao.getPocket(filed.pageId, filed.position)
            if (now?.cardId == filed.card.id) savePocket(Pocket(filed.pageId, filed.position, isEmpty = filed.wasEmpty))
        }
    }

    /** True once the card pictures list (for the artwork step) is on the phone. */
    val picturesListReady: Boolean get() = recognizer.isDownloaded

    // Every card name, kept after the first time it's needed (only read when a name wasn't found directly).
    private var allCardNames: List<String>? = null

    /**
     * The cards called [readName], allowing for how the camera misreads names:
     * 1. the name as read ("Charizard ex"),
     * 2. just the Pokémon's own name, without endings or a Mega "M" stuck on
     *    ("MGardevoirEX" finds the cards with "Gardevoir" in the name),
     * 3. the real card names that are one letter off ("Charlzard").
     */
    /**
     * Every card with this number, plus reprints that show it as their old
     * number (30th Classic Charizard says 4/102, see [ClassicNumbers]).
     */
    private suspend fun cardsWithNumber(number: String): List<Card> {
        val dao = db.cardDao()
        val reprints = ClassicNumbers.idsWithNumber(number)
        return dao.allWithNumber(number) + if (reprints.isEmpty()) emptyList() else dao.getMany(reprints)
    }

    private suspend fun cardsNamed(readName: String): List<Card> {
        val dao = db.cardDao()
        PocketMatcher.sameName(readName, dao.searchByName(readName, limit = 400)).takeIf { it.isNotEmpty() }?.let { return it }
        val core = PocketMatcher.core(readName)
        if (core.length >= 3 && core != PocketMatcher.simplify(readName)) {
            PocketMatcher.sameName(readName, dao.searchByName(core, limit = 400)).takeIf { it.isNotEmpty() }?.let { return it }
        }
        val names = allCardNames ?: dao.allNames().also { if (it.isNotEmpty()) allCardNames = it }
        PocketMatcher.closestNames(readName, names).take(8)
            .flatMap { dao.searchByName(it, limit = 100) }
            .distinctBy { it.id }
            .let { PocketMatcher.sameName(readName, it) }
            .takeIf { it.isNotEmpty() }?.let { return it }
        // 4. A misread label stuck in front of the name ("Stagel Nidorina"): try without the first word(s).
        for (rest in PocketMatcher.withoutLeadingWords(readName)) {
            PocketMatcher.sameName(rest, dao.searchByName(rest, limit = 400)).takeIf { it.isNotEmpty() }?.let { return it }
        }
        return emptyList()
    }

    /**
     * The quick checks, run on every look: card number and set, then name,
     * then moves. Only reads the phone's card list (and TCGdex for moves the
     * first time a name is seen), so it's fast enough to run live.
     */
    // In the background: matching a misread name compares it with every card
    // name, which is too much work for the screen's own thread.
    suspend fun liveCheck(read: ReadCard): LiveCheck = withContext(Dispatchers.Default) { liveCheckHere(read) }

    private suspend fun liveCheckHere(read: ReadCard): LiveCheck {
        if (read.name == null && read.number == null) return LiveCheck.NoCard
        val dao = db.cardDao()
        // 1. Card number, with the set size after the slash ("025/198") to pick the set.
        var numberFound = false
        read.number?.let { number ->
            val withNumber = cardsWithNumber(number)
            numberFound = withNumber.isNotEmpty()
            val inSet = read.setTotal?.let { total -> withNumber.filter { ClassicNumbers.totalOf(it) == total } }.orEmpty()
            val pool = inSet.ifEmpty { withNumber }
            PocketMatcher.pick(read, pool)?.let { card ->
                // A Classic card and its old original both fit: the artwork step looks for
                // the Pikachu logo to tell them apart.
                ClassicNumbers.twin(card, pool)?.let { (reprint, original) ->
                    return LiveCheck.Unsure(read.name ?: card.name, listOf(reprint, original), 2, false, true)
                }
                return LiveCheck.Sure(card, LiveStep.Number)
            }
            // The name wasn't readable but only one set has this number and size.
            if (read.name == null && inSet.size == 1) return LiveCheck.Sure(inSet.first(), LiveStep.Number)
        }
        val name = read.name ?: return LiveCheck.Unsure(null, emptyList(), 0, false, numberFound)
        // 2. The name: which cards are called this.
        val named = cardsNamed(name)
        if (named.isEmpty()) return LiveCheck.Unsure(name, emptyList(), 0, false, numberFound)
        if (named.size == 1) return LiveCheck.Sure(named.first(), LiveStep.Name, 1)
        // If the set size was read, cards from sets of that size come first.
        val sameName = read.setTotal?.let { total -> named.filter { ClassicNumbers.totalOf(it) == total } }?.ifEmpty { null } ?: named
        if (sameName.size == 1) return LiveCheck.Sure(sameName.first(), LiveStep.Name, named.size)
        // 3. The moves: tell apart cards with the same name.
        if (sameName.size <= MAX_MOVE_LOOKUPS) {
            val moves = runCatching { cardMoves.movesOf(sameName) }.getOrDefault(emptyMap())
            val ids = MoveMatcher.narrow(read.text, moves)
            val narrowed = sameName.filter { it.id in ids }
            if (narrowed.size == 1) return LiveCheck.Sure(narrowed.first(), LiveStep.Moves, named.size)
            if (narrowed.isNotEmpty()) return LiveCheck.Unsure(name, narrowed, named.size, narrowed.size < sameName.size, numberFound)
        }
        return LiveCheck.Unsure(name, sameName, named.size, false, numberFound)
    }

    /**
     * 4. The artwork: compares the picture with the cards still in the
     * running (all cards if [shortlist] is empty). Slower, so it runs once
     * per card, not on every look. Null when it isn't sure.
     */
    suspend fun liveArtwork(read: ReadCard, picture: Bitmap, shortlist: List<Card>): Card? = withContext(Dispatchers.Default) { liveArtworkHere(read, picture, shortlist) }

    private suspend fun liveArtworkHere(read: ReadCard, picture: Bitmap, shortlist: List<Card>): Card? = runCatching {
        // Just a Classic card and its old original left: the Pikachu logo decides.
        ClassicNumbers.pairIn(shortlist)?.takeIf { shortlist.size == 2 }?.let { pair ->
            val flat = DetailMatcher.straighten(picture) ?: picture
            return@runCatching classicOrOld(pair, flat)
        }
        if (!recognizer.isDownloaded) recognizer.download()
        if (shortlist.isEmpty()) {
            val found = recognise(read, picture)
            return@runCatching found.card
        }
        val flat = withContext(Dispatchers.Default) { DetailMatcher.straighten(picture) } ?: picture
        val candidates = if (shortlist.size > SHORTLIST) {
            val described = recognizer.describe(flat)
            if (described == null) shortlist.take(SHORTLIST) else {
                val (index, numbers) = described
                index.rank(numbers, shortlist.map { it.id }).take(SHORTLIST).mapNotNull { g -> shortlist.firstOrNull { it.id == g.cardId } }
            }
        } else shortlist
        val byDetails = DetailMatcher.pickByDetails(flat, candidates.mapNotNull { c -> c.imageUrl?.let { c.id to it } })
        val chosen = DetailMatcher.confident(byDetails)?.let { id -> candidates.firstOrNull { it.id == id } }
        val twinOf = chosen?.let { ClassicNumbers.twin(it, shortlist) }
        if (twinOf != null) classicOrOld(twinOf, flat) else chosen
    }.getOrNull()

    /**
     * A 30th Classic card or the old card it copies ([pair] = reprint, original)?
     * Only the Pikachu "30" logo tells them apart (Ril, 2026-12-19), so the
     * straightened [card] is checked for it. Logo found: the Classic card.
     * Otherwise null, and the person picks from both: in tests an old card
     * never looked like it had the logo, but a blurry Classic card sometimes
     * hid it, so "no logo" isn't sure enough to file the old card.
     */
    private fun classicOrOld(pair: Pair<Card, Card>, card: Bitmap): Card? {
        val score = ClassicStamp.score(getApplication(), card) ?: return null
        return if (score >= ClassicStamp.FOUND) pair.first else null
    }

    /** Live scanning found the card: put it in the pocket. */
    fun livePlace(pageId: String, position: Int, card: Card, picture: Bitmap?) {
        setSuggestions(pageId, position, emptyList())
        setScanPicture(pageId, position, picture)
        viewModelScope.launch {
            savePocket(Pocket(pageId, position, cardId = card.id))
            keepOwnPhoto(pageId, position, card.id)
            recordCard(pageId, card)
            setReadingStatus(pageId, "Pocket ${position + 1}: ${card.name} (${card.setName} ${card.number}).")
            // Every scan that puts a card in a binder ends with the Poké Ball catch.
            showCatch(pageId, position, card)
        }
    }

    // Starts the Poké Ball catch for a card just put in a pocket (scanned or added by hand).
    private suspend fun showCatch(pageId: String, position: Int, card: Card) {
        val page = pageDao.getPage(pageId)
        val binderName = page?.let { binderDao.get(it.binderId)?.name }
        val where = listOfNotNull(binderName, page?.let { "page ${pageNumber(it)}" }, "pocket ${position + 1}").joinToString(", ")
        _caught.value = com.hybrid87sg.bindertracker.ui.components.Caught(card, where)
    }

    // The card the catch animation is showing (see CatchOverlay), or null.
    private val _caught = MutableStateFlow<com.hybrid87sg.bindertracker.ui.components.Caught?>(null)
    val caught: StateFlow<com.hybrid87sg.bindertracker.ui.components.Caught?> = _caught

    fun catchShown() {
        _caught.value = null
    }

    /**
     * Live scanning wasn't sure: keep the picture and best guesses for the
     * pocket, so the card picked in search keeps this scan as its picture
     * if no website has one (see [setPocketCard]).
     */
    fun liveUnsure(pageId: String, position: Int, picture: Bitmap?, guesses: List<Card>) {
        setScanPicture(pageId, position, picture)
        setSuggestions(pageId, position, guesses.take(5))
    }

    fun setPocketCard(pageId: String, position: Int, cardId: String) {
        // Guesses waiting here mean the pocket was just scanned and the app
        // wasn't sure, so the scan shows this card. Otherwise any scan kept
        // for this pocket may be of a different card.
        val justScanned = _suggestions.value[pageId]?.get(position).orEmpty().isNotEmpty()
        setSuggestions(pageId, position, emptyList())
        viewModelScope.launch {
            savePocket(Pocket(pageId, position, cardId = cardId))
            if (justScanned) keepOwnPhoto(pageId, position, cardId)
            cardIndex.get(cardId)?.let {
                recordCard(pageId, it)
                // Cards added by hand get the catch too (Ril, 2026-12-17).
                showCatch(pageId, position, it)
            }
        }
    }

    fun setPocketEmpty(pageId: String, position: Int) {
        viewModelScope.launch { savePocket(Pocket(pageId, position, isEmpty = true)) }
    }

    fun clearPocket(pageId: String, position: Int) {
        viewModelScope.launch { savePocket(Pocket(pageId, position)) }
    }

    /** Every pocket of a binder, grouped by page (pages in order). */
    fun binderPockets(binderId: String): Flow<Map<String, List<PocketWithCard>>> =
        pageDao.observeBinderPockets(binderId).map { list ->
            list.groupBy { it.pageId }.mapValues { (_, pockets) -> pockets.map { it.withoutPage() } }
        }

    /**
     * Swaps what two pockets hold: dragging a card onto another pocket, or
     * "Move to another page". Doing it again puts things back (that's Undo).
     * The best guesses and camera pictures of each pocket move with it.
     */
    fun swapPockets(pageA: String, positionA: Int, pageB: String, positionB: Int) {
        swapExtras(pageA, positionA, pageB, positionB)
        viewModelScope.launch { swapAndSync(pageA, positionA, pageB, positionB) }
    }

    /**
     * Adds a new empty page at the end of the binder and moves the card in
     * [position] of [pageId] into its first pocket. [onCreated] gets the new page's ID.
     */
    fun moveToNewPage(binder: Binder, pageId: String, position: Int, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            // The new page goes at the end of the card's own section.
            val page = blankPages(binder.id, pageDao.getPage(pageId)).single()
            pageDao.createPage(page, binder.pocketsPerPage)
            cloud.pagesAdded(binder.id, listOf(page))
            swapExtras(pageId, position, page.id, 0)
            swapAndSync(pageId, position, page.id, 0)
            onCreated(page.id)
        }
    }

    /**
     * Puts the cards in [from] (page ID, position) into a section's first free
     * "?" pockets, in page order, adding pages at the end of the section when
     * it runs out. [sectionId] null = first make a new section called [newName].
     *
     * A section for spare copies (a name with "duplicate" in it, see
     * [SectionInfo.holdsCopies]) gets a copy: each card stays in its own pocket
     * and a second copy of it goes in. Any other section: the cards move.
     * [onDone] gets where each card went, and whether they were copies.
     */
    fun cardsToSection(
        binder: Binder,
        from: List<Pair<String, Int>>,
        sectionId: String?,
        newName: String = "",
        newColor: String = "",
        onDone: (placed: List<Pair<String, Int>>, copies: Boolean) -> Unit,
    ) {
        if (!binder.canEdit || from.isEmpty()) return
        viewModelScope.launch {
            val cards = from.mapNotNull { (page, position) -> pageDao.getPocket(page, position)?.takeIf { it.cardId != null } }
            if (cards.isEmpty()) return@launch
            val ordered = pagesInOrder(binder.id)
            val pages: List<Page>
            val info: SectionInfo
            if (sectionId == null) {
                val name = newName.trim().take(SectionInfo.MAX_NAME)
                if (name.isEmpty()) return@launch
                info = SectionInfo.new(name, newColor, (ordered.maxOfOrNull { it.sectionPos } ?: 0) + 1)
                pages = emptyList()
            } else {
                pages = ordered.filter { it.sectionId == sectionId }
                info = pages.firstOrNull()?.section ?: return@launch
            }
            // Only "?" pockets: never one marked empty (same rule as moving cards).
            val free = ArrayDeque<Pair<String, Int>>()
            pages.forEach { page ->
                pageDao.pocketsOf(page.id).sortedBy { it.position }
                    .filter { it.cardId == null && !it.isEmpty }
                    .forEach { free.addLast(page.id to it.position) }
            }
            val short = cards.size - free.size
            if (short > 0) {
                val perPage = binder.pocketsPerPage.coerceAtLeast(1)
                val like = pages.lastOrNull() ?: Page(binderId = binder.id, photoPath = null).inSection(info)
                val made = blankPages(binder.id, like, (short + perPage - 1) / perPage)
                made.forEach { pageDao.createPage(it, perPage) }
                cloud.pagesAdded(binder.id, made)
                made.forEach { page -> repeat(perPage) { free.addLast(page.id to it) } }
            }
            val copies = info.forCopies
            val placed = cards.map { card ->
                val to = free.removeFirst()
                if (copies) {
                    savePocket(Pocket(to.first, to.second, cardId = card.cardId))
                } else {
                    swapExtras(card.pageId, card.position, to.first, to.second)
                    swapAndSync(card.pageId, card.position, to.first, to.second)
                }
                to
            }
            onDone(placed, copies)
        }
    }

    // ---- Batch edit on the binder page (Edit: pick several cards at once) ----

    /** Marks every one of these pockets (page ID, position) as an empty pocket. */
    fun markPocketsEmpty(pockets: List<Pair<String, Int>>) {
        viewModelScope.launch {
            pockets.forEach { (page, position) -> savePocket(Pocket(page, position, isEmpty = true)) }
        }
    }

    /**
     * Moves cards into free pockets: each pair is (from, to), as (page ID, position).
     * Done as swaps one after another, so each card's scan picture and guesses go with it
     * and the pocket it left becomes a normal "to scan" pocket.
     */
    fun movePockets(moves: List<Pair<Pair<String, Int>, Pair<String, Int>>>) {
        moves.forEach { (from, to) -> swapExtras(from.first, from.second, to.first, to.second) }
        viewModelScope.launch {
            moves.forEach { (from, to) -> swapAndSync(from.first, from.second, to.first, to.second) }
        }
    }

    /**
     * Adds a new page at the end of the binder and moves these cards into its first
     * pockets, in order. [onCreated] gets the new page's ID.
     */
    fun movePocketsToNewPage(binder: Binder, pockets: List<Pair<String, Int>>, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            // The new page goes at the end of the first card's section.
            val page = blankPages(binder.id, pockets.firstOrNull()?.let { pageDao.getPage(it.first) }).single()
            pageDao.createPage(page, binder.pocketsPerPage)
            cloud.pagesAdded(binder.id, listOf(page))
            pockets.forEachIndexed { i, (from, position) ->
                swapExtras(from, position, page.id, i)
                swapAndSync(from, position, page.id, i)
            }
            onCreated(page.id)
        }
    }

    /**
     * Puts pockets back the way they were (batch edit's Undo). Saved one after
     * another in this order, so if a pocket is listed twice the last one wins.
     */
    fun restorePockets(pockets: List<Pocket>) {
        viewModelScope.launch { pockets.forEach { savePocket(it) } }
    }

    private suspend fun swapAndSync(pageA: String, positionA: Int, pageB: String, positionB: Int) {
        val changed = pageDao.swapPockets(pageA, positionA, pageB, positionB)
        changed.forEach { pocket -> pageDao.getPage(pocket.pageId)?.let { cloud.pocketChanged(it.binderId, pocket) } }
    }

    private fun swapExtras(pageA: String, positionA: Int, pageB: String, positionB: Int) {
        _suggestions.value = swapEntries(_suggestions.value, pageA, positionA, pageB, positionB)
        _scanPictures.value = swapEntries(_scanPictures.value, pageA, positionA, pageB, positionB)
    }

    private fun <T> swapEntries(all: Map<String, Map<Int, T>>, pageA: String, positionA: Int, pageB: String, positionB: Int): Map<String, Map<Int, T>> {
        val a = all[pageA]?.get(positionA)
        val b = all[pageB]?.get(positionB)
        var result = all
        fun put(page: String, position: Int, value: T?) {
            val m = result[page].orEmpty()
            result = result + (page to if (value == null) m - position else m + (position to value))
        }
        put(pageA, positionA, b)
        put(pageB, positionB, a)
        return result
    }

    /** Saves one pocket on the phone, and online so everyone sharing the binder sees it. */
    private suspend fun savePocket(pocket: Pocket) {
        val saved = pageDao.upsertPocket(pocket)
        pageDao.getPage(pocket.pageId)?.let { cloud.pocketChanged(it.binderId, saved) }
    }

    // ---- Sharing ----

    /** Makes a share code for a binder you own; [role] is editor or viewer. */
    fun createInvite(binderId: String, role: String) {
        viewModelScope.launch { cloud.createInvite(binderId, role) }
    }

    fun setMemberRole(binderId: String, uid: String, role: String) = cloud.setRole(binderId, uid, role)

    fun removeMember(binderId: String, uid: String) = cloud.removeMember(binderId, uid)

    fun stopSharing(binderId: String) = cloud.stopSharing(binderId)

    /** The Join screen: looking up a code, then joining. */
    sealed interface JoinState {
        data object Idle : JoinState
        data object Busy : JoinState
        data class Found(val invite: InvitePreview) : JoinState
        data class Failed(val message: String) : JoinState
        data class Joined(val binderName: String) : JoinState
    }

    private val _join = MutableStateFlow<JoinState>(JoinState.Idle)
    val joinState: StateFlow<JoinState> = _join.asStateFlow()

    fun resetJoin() {
        _join.value = JoinState.Idle
    }

    /** Finds which binder a scanned or typed code belongs to. */
    fun lookUpInvite(text: String) {
        val code = InviteCodes.parse(text)
        if (code == null) {
            _join.value = JoinState.Failed("That isn't a binder code. Codes have 8 letters and numbers, like 7Q4K-M2PX.")
            return
        }
        if (!cloud.active.value) {
            _join.value = JoinState.Failed("Sign in with Google to join shared binders.")
            return
        }
        _join.value = JoinState.Busy
        viewModelScope.launch {
            _join.value = runCatching { cloud.lookupInvite(code) }.fold(
                onSuccess = { invite ->
                    when {
                        invite == null -> JoinState.Failed("No binder uses that code. Check it, or ask for a new one.")
                        invite.expired -> JoinState.Failed("That code has run out. Ask your friend for a new one.")
                        binderDao.get(invite.binderId) != null -> JoinState.Failed("“${invite.binderName}” is already on your shelf.")
                        else -> JoinState.Found(invite)
                    }
                },
                onFailure = { JoinState.Failed("Couldn't look up the code. Check your internet connection and try again.") },
            )
        }
    }

    fun joinBinder(invite: InvitePreview) {
        _join.value = JoinState.Busy
        viewModelScope.launch {
            _join.value = runCatching { cloud.join(invite) }.fold(
                onSuccess = { JoinState.Joined(invite.binderName) },
                onFailure = { JoinState.Failed("Couldn't join the binder. Check your internet connection, or ask for a new code.") },
            )
        }
    }

    // ---- Backups ----

    private val backup = BinderBackup(binderDao, pageDao, File(app.filesDir, "pages"))

    /** True while a backup is being saved or restored. */
    private val _backupBusy = MutableStateFlow(false)
    val backupBusy: StateFlow<Boolean> = _backupBusy.asStateFlow()

    /** The result of the last backup or restore, shown on the Account screen. */
    private val _backupMessage = MutableStateFlow<String?>(null)
    val backupMessage: StateFlow<String?> = _backupMessage.asStateFlow()

    /** Saves every binder into the file the person picked in Android's "Save to" screen. */
    fun backUpTo(uri: Uri) {
        val owner = user.value ?: return
        if (_backupBusy.value) return
        viewModelScope.launch {
            _backupBusy.value = true
            _backupMessage.value = "Saving your backup…"
            _backupMessage.value = runCatching {
                val out = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                    ?: error("Couldn't open the file")
                val result = out.use { backup.write(owner.uid, it) }
                "Backed up ${plural(result.binders, "binder")} with ${plural(result.pages, "page")}."
            }.getOrElse { "Couldn't save the backup. Try again, or pick a different place to save it." }
            _backupBusy.value = false
        }
    }

    /** Adds the binders from a backup file the person picked in Android's "Open" screen. */
    fun restoreFrom(uri: Uri) {
        val owner = user.value ?: return
        if (_backupBusy.value) return
        viewModelScope.launch {
            _backupBusy.value = true
            _backupMessage.value = "Restoring your backup…"
            _backupMessage.value = runCatching {
                val input = getApplication<Application>().contentResolver.openInputStream(uri)
                    ?: error("Couldn't open the file")
                val result = input.use { backup.restore(owner.uid, it) }
                cloud.uploadMissing()
                when {
                    result.binders == 0 && result.skipped > 0 -> "Everything in this backup is already on your shelf."
                    result.binders == 0 -> "This backup has no binders in it."
                    else -> "Restored ${plural(result.binders, "binder")} with ${plural(result.pages, "page")}." +
                        if (result.skipped > 0) " ${plural(result.skipped, "binder")} already on your shelf ${if (result.skipped == 1) "was" else "were"} left as ${if (result.skipped == 1) "it was" else "they were"}." else ""
                }
            }.getOrElse { e ->
                (e as? BackupFile.NotABackup)?.message ?: "Couldn't restore the backup. Try again."
            }
            _backupBusy.value = false
        }
    }

    private fun plural(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"

    /** Deletes one page, but only if it's still fully empty (no card in any pocket) and not the binder's last page. */
    fun deletePage(page: Page) {
        viewModelScope.launch {
            if (pageDao.pocketsOf(page.id).any { it.cardId != null }) return@launch
            if (pageDao.pageIdsOf(page.binderId).size <= 1) return@launch
            page.photoPath?.let { File(it).delete() }
            pageDao.deletePage(page.id)
            cloud.pageDeleted(page.binderId, page.id)
        }
    }

    /**
     * Edit pages in the Glossary: deletes the picked pages that are still fully
     * empty. Each page is checked again right before, so a card someone sharing
     * the binder just put in keeps its page. A binder always keeps one page.
     * [onDone] gets how many pages went and how many were kept.
     */
    fun deleteEmptyPages(binderId: String, pageIds: List<String>, onDone: (deleted: Int, kept: Int) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            var left = pageDao.pageIdsOf(binderId).size
            var deleted = 0
            pageIds.forEach { id ->
                val page = pageDao.getPage(id) ?: return@forEach
                if (page.binderId != binderId || left <= 1) return@forEach
                if (pageDao.pocketsOf(id).any { it.cardId != null }) return@forEach
                page.photoPath?.let { File(it).delete() }
                pageDao.deletePage(id)
                cloud.pageDeleted(binderId, id)
                left--
                deleted++
            }
            onDone(deleted, pageIds.size - deleted)
        }
    }
}

/** Where the page sat in the photo, as fractions (0.0–1.0) of its width and height. */
data class GuideRect(val left: Float, val top: Float, val right: Float, val bottom: Float)

// How many look-alikes the picture model hands to detail matching.
private const val SHORTLIST = 20

// Live scanning looks up moves only when this few cards share the name read.
private const val MAX_MOVE_LOOKUPS = 40
