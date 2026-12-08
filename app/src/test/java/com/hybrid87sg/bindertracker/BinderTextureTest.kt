package com.hybrid87sg.bindertracker

import com.hybrid87sg.bindertracker.data.Binder
import com.hybrid87sg.bindertracker.data.BinderTexture
import com.hybrid87sg.bindertracker.data.BinderTexture.Material
import com.hybrid87sg.bindertracker.data.BinderTexture.Strength
import org.junit.Assert.assertEquals
import org.junit.Test

class BinderTextureTest {
    @Test fun plainMediumIsSavedAsNothing() {
        assertEquals("", BinderTexture.Default.encode())
        assertEquals(Material.Plain, BinderTexture.Default.material)
        assertEquals(Strength.Medium, BinderTexture.Default.strength)
    }

    @Test fun everyChoiceComesBackTheSame() {
        for (m in Material.entries) for (s in Strength.entries) {
            val t = BinderTexture(m, s)
            assertEquals(t, BinderTexture.parse(t.encode()))
        }
        assertEquals("pebbled:strong", BinderTexture(Material.Pebbled, Strength.Strong).encode())
    }

    @Test fun unknownTextBecomesPlainMedium() {
        assertEquals(BinderTexture.Default, BinderTexture.parse(null))
        assertEquals(BinderTexture.Default, BinderTexture.parse(""))
        assertEquals(BinderTexture.Default, BinderTexture.parse("velvet:huge"))
        // A material from a newer app version keeps the strength it can read.
        assertEquals(BinderTexture(Material.Plain, Strength.Soft), BinderTexture.parse("velvet:soft"))
        assertEquals(BinderTexture(Material.Nylon, Strength.Medium), BinderTexture.parse(" NYLON "))
    }

    @Test fun newBindersStartPlain() {
        val b = Binder(ownerId = "local", name = "Kanto", colorHex = "#8C2F2F", columns = 3, rows = 3)
        assertEquals(BinderTexture.Default, b.coverTexture)
    }
}
