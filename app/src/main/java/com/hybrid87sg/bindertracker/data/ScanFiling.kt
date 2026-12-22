package com.hybrid87sg.bindertracker.data

/**
 * The Scan tab: after a card is scanned, which binders it can go in and
 * which pocket in each. Kept apart from the screen so tests can check it.
 *
 * A binder that collects the card's expansion puts it where it belongs in
 * the set (see [Checklist.suggestSpot]). Any other binder takes it in its
 * first free pocket. The app only ever fills free pockets: it never moves
 * other cards to make room.
 */
object ScanFiling {
    /**
     * One binder the card could go in. [spot] is null when the binder is full.
     * [collects] = the binder collects the card's expansion. [wasEmpty] = the
     * pocket was marked empty before (so Undo can put that back).
     */
    data class Target(
        val binder: Binder,
        val spot: Checklist.Spot?,
        val collects: Boolean,
        val wasEmpty: Boolean,
        // An extra copy going into one named section of the binder (null = the binder as a whole).
        val section: SectionInfo? = null,
        // That section was used last time an extra copy went in this binder.
        val lastUsed: Boolean = false,
    ) {
        /** You can put the card here (not a Viewer, and there's room). */
        val usable: Boolean get() = binder.canEdit && spot != null
    }

    /** Where you already have the card: [pageNumber] counts from 1, [position] from 0. */
    data class Place(val binder: Binder, val pageId: String, val pageNumber: Int, val position: Int)

    /** Everything the binder choice needs for one scanned card. */
    data class Options(
        val card: Card,
        val targets: List<Target>,
        val alreadyIn: List<Place>,
        // "Add it as an extra copy": a choice for each section of binders that have sections.
        val extraTargets: List<Target> = targets,
    ) {
        /** The binder the app suggests: the first one collecting the card's expansion that has room. */
        val best: Target? get() = targets.firstOrNull { it.collects && it.usable }
    }

    /** One card put in a binder from the Scan tab (for the tray and Undo). */
    data class Filed(val card: Card, val binder: Binder, val pageId: String, val pageNumber: Int, val position: Int, val wasEmpty: Boolean)

    /** Page numbers (1 = first) by page ID, in the order the pockets come in. */
    fun pageNumbers(pockets: List<PagePocket>): Map<String, Int> =
        pockets.map { it.pageId }.distinct().withIndex().associate { it.value to it.index + 1 }

    /**
     * The first free pocket. Pockets you marked empty are skipped unless
     * they're the only free ones left. Sections that show grey missing cards
     * (Main) come before ones that don't (like "Duplicates"), unless [section]
     * names one section to use. Null when there's no free pocket.
     */
    fun firstFree(pockets: List<PagePocket>, section: String? = null): Checklist.Spot? {
        val inScope = if (section != null) pockets.filter { it.sectionId == section } else pockets
        val preferred = if (section == null) inScope.filter { it.sectionMissing } else inScope
        val free = preferred.firstOrNull { it.cardId == null && !it.isEmpty } ?: preferred.firstOrNull { it.cardId == null }
            ?: inScope.firstOrNull { it.cardId == null && !it.isEmpty } ?: inScope.firstOrNull { it.cardId == null } ?: return null
        return Checklist.Spot(free.pageId, pageNumbers(pockets).getValue(free.pageId), free.position, null)
    }

    /**
     * Where an extra copy of [card] can go in [binder]: with only one section,
     * the same as [target]; with several, the first free pocket of each section,
     * the one used last time ([lastSection]) first.
     */
    fun extraTargets(card: Card, binder: Binder, pockets: List<PagePocket>, setCards: List<Card>, sections: List<SectionInfo>, lastSection: String?): List<Target> {
        if (sections.size <= 1) return listOf(target(card, binder, pockets, setCards))
        val ordered = sections.sortedBy { if (it.id == lastSection) 0 else 1 }
        return ordered.map { s ->
            val spot = firstFree(pockets, s.id)
            val wasEmpty = spot?.let { sp -> pockets.firstOrNull { it.pageId == sp.pageId && it.position == sp.position }?.isEmpty } ?: false
            Target(binder, spot, collects = false, wasEmpty = wasEmpty, section = s, lastUsed = s.id == lastSection)
        }
    }

    /** Every pocket holding [cardId], as places to show. */
    fun placesOf(cardId: String, binder: Binder, pockets: List<PagePocket>): List<Place> {
        val numbers = pageNumbers(pockets)
        return pockets.filter { it.cardId == cardId }.map { Place(binder, it.pageId, numbers.getValue(it.pageId), it.position) }
    }

    /**
     * Which pocket of one binder the card goes in. [setCards] = every card of
     * the expansions the binder collects (only needed when it collects the
     * card's expansion).
     */
    fun target(card: Card, binder: Binder, pockets: List<PagePocket>, setCards: List<Card>): Target {
        val collects = card.setId in binder.followedSetIds
        val spot = if (collects) {
            val owned = pockets.mapNotNull { it.cardId }.toSet()
            val entries = Checklist.entries(setCards, binder.followedSetIds, owned, binder.countSecretRares)
            Checklist.suggestSpot(card, entries, pockets.map { BinderPocket(it.pageId, 0L, it.position, it.cardId, it.sectionMissing) })
        } else firstFree(pockets)
        val wasEmpty = spot?.let { s -> pockets.firstOrNull { it.pageId == s.pageId && it.position == s.position }?.isEmpty } ?: false
        return Target(binder, spot, collects, wasEmpty)
    }

    /**
     * The order binders are listed in: ones collecting the card's expansion
     * first, then the rest; binders you can't use (full, or view only) last.
     * Otherwise the shelf's own order is kept.
     */
    fun order(targets: List<Target>): List<Target> =
        targets.sortedWith(compareBy({ !it.usable }, { !it.collects }))
}
