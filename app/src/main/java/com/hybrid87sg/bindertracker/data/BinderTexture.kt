package com.hybrid87sg.bindertracker.data

/**
 * What a binder's cover is made of, and how strongly that shows.
 * Saved on the binder as text like "pebbled:medium" (see [encode]) and
 * shared with everyone in the binder, like its colour. Empty text = Plain.
 */
data class BinderTexture(val material: Material = Material.Plain, val strength: Strength = Strength.Medium) {

    /** The materials you can pick. [key] is what gets saved; never rename one. */
    enum class Material(val key: String, val label: String) {
        // Today's look: a fine grey speckle made in code.
        Plain("plain", "Plain"),
        // The rest are scans of real materials (free, CC0) from Poly Haven and ambientCG.
        Pebbled("pebbled", "Pebbled leather"),
        Fine("fine", "Fine leather"),
        Smooth("smooth", "Smooth faux leather"),
        Nylon("nylon", "Woven nylon"),
        Stretch("stretch", "Stretch nylon"),
    }

    /** How deep the texture looks. [amount] is how much of it is laid over the colour. */
    enum class Strength(val key: String, val label: String, val amount: Float) {
        Soft("soft", "Soft", 0.55f),
        Medium("medium", "Medium", 0.8f),
        Strong("strong", "Strong", 1f),
    }

    /** The text saved on the binder, e.g. "pebbled:medium". */
    fun encode(): String = if (this == Default) "" else "${material.key}:${strength.key}"

    companion object {
        /** New binders start Plain (Ril's choice). */
        val Default = BinderTexture()

        /** Reads saved text back; anything unknown (or empty) becomes Plain / Medium. */
        fun parse(text: String?): BinderTexture {
            if (text.isNullOrBlank()) return Default
            val parts = text.trim().lowercase().split(':')
            val material = Material.entries.firstOrNull { it.key == parts.getOrNull(0) } ?: Material.Plain
            val strength = Strength.entries.firstOrNull { it.key == parts.getOrNull(1) } ?: Strength.Medium
            return BinderTexture(material, strength)
        }
    }
}
