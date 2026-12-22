package com.hybrid87sg.bindertracker.data

import java.util.UUID

/**
 * A named part of a binder, like a divider in a real binder: "Duplicates",
 * "Trades" or any name you pick. A section is a run of whole pages. Every
 * binder starts with one section, "Main", holding all its pages; with only
 * Main, the app shows no sections at all.
 *
 * There's no table of sections: each page carries its section's details
 * (see [Page.sectionId]), so a section is simply "the pages that say so".
 * A section with no pages left is gone. The app never moves cards between
 * sections by itself.
 */
data class SectionInfo(
    val id: String,
    val name: String,
    val colorHex: String,
    val position: Int,
    val showMissing: Boolean,
) {
    val isMain: Boolean get() = id == MAIN_ID

    /** The name to show: a blank name is "Main". */
    val label: String get() = name.ifBlank { MAIN_NAME }

    /** True for a section for spare copies (see [holdsCopies]). */
    val forCopies: Boolean get() = holdsCopies(name)

    companion object {
        const val MAIN_ID = ""
        const val MAIN_NAME = "Main"
        const val MAX_NAME = 20

        /**
         * A section whose name has "duplicate" in it (any capitals, e.g. "Duplicates",
         * "My duplicates") is for spare copies: "Add copy to this section" keeps
         * the card you held where it is and puts a second copy in (Ril, 2026-12-22).
         */
        fun holdsCopies(name: String): Boolean = name.contains("duplicate", ignoreCase = true)

        /** A new section: grey missing cards start off (it's for extras, trades, ...). */
        fun new(name: String, colorHex: String, position: Int) =
            SectionInfo(UUID.randomUUID().toString(), name.trim().take(MAX_NAME), colorHex, position, showMissing = false)
    }
}

/** One section with its pages, in binder order. */
data class BinderSection(val info: SectionInfo, val pages: List<PageSummary>) {
    val id: String get() = info.id
    val label: String get() = info.label
    val cards: Int get() = pages.sumOf { it.identified }
}

object BinderSections {
    /** Quick names offered when making a section. */
    val QuickNames = listOf("Duplicates", "Trades", "Graded", "For sale")

    /** Tab colours to choose from ("" = the binder's own colour). */
    val Colors = listOf("#D9532B", "#2F9E6B", "#C2338A", "#2F7FD0", "#E0A21B", "#6B4FD8", "#5A6472")

    /**
     * The sections of a binder from its pages, which come in binder order
     * (section order, then oldest page first). The first page of a section
     * says its name and colour.
     */
    fun of(pages: List<PageSummary>): List<BinderSection> {
        val groups = LinkedHashMap<String, MutableList<PageSummary>>()
        pages.forEach { groups.getOrPut(it.sectionId) { mutableListOf() }.add(it) }
        return groups.values.map { list -> BinderSection(list.first().section, list) }
    }

    /** A colour for the next new section, one not used yet if possible. */
    fun nextColor(sections: List<BinderSection>): String {
        val used = sections.map { it.info.colorHex.uppercase() }.toSet()
        return Colors.firstOrNull { it.uppercase() !in used } ?: Colors[sections.size % Colors.size]
    }

    /** Section ids in their new order after moving [id] one place up (-1) or down (+1). */
    fun moved(sections: List<BinderSection>, id: String, by: Int): List<String> {
        val ids = sections.map { it.id }.toMutableList()
        val at = ids.indexOf(id)
        val to = at + by
        if (at < 0 || to !in ids.indices) return ids
        ids.removeAt(at)
        ids.add(to, id)
        return ids
    }
}
