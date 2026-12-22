package com.hybrid87sg.bindertracker

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hybrid87sg.bindertracker.data.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Makes sure updating the app keeps people's binders.
 *
 * It builds a version-1 database exactly as the first app release did
 * (using the saved description in app/schemas/.../1.json), then opens it
 * with today's app code. Room upgrades it and checks every table matches
 * version 2; if anything were wrong, opening would fail.
 */
@RunWith(RobolectricTestRunner::class)
class DatabaseMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun upgradeFrom1To2KeepsBinders() = runTest {
        val file = context.getDatabasePath("migration-test.db").apply { parentFile?.mkdirs(); delete() }

        // 1. A version-1 database with one binder in it.
        val v1 = JSONObject(File("schemas/com.hybrid87sg.bindertracker.data.AppDatabase/1.json").readText())
            .getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = v1.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
            }
            val setup = v1.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL(
                "INSERT INTO binders (id, ownerId, name, colorHex, columns, rows, createdAt) " +
                    "VALUES ('b1', 'local', 'Vintage', '#8C2F2F', 3, 3, 1000)",
            )
            db.version = 1
        }

        // 2. Open it with the current app code (version 2). Room upgrades it here.
        val db = Room.databaseBuilder(context, AppDatabase::class.java, file.absolutePath)
            .addMigrations(*AppDatabase.MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        // 3. The binder survived, and the new tables work.
        val binders = db.binderDao().observeBinders("local").first()
        assertEquals(listOf("Vintage"), binders.map { it.name })
        assertEquals(0, db.cardDao().count())
        assertEquals(emptyList<Any>(), db.pageDao().observePages("b1").first())
        db.close()
    }

    /**
     * A phone on version 3 (before shared binders) updating straight to today:
     * the hand-written steps 3 -> 4 -> 5 must give exactly the tables Room expects.
     */
    @Test
    fun upgradeFrom3KeepsBindersAndAddsMissingCardsColumns() = runTest {
        val file = context.getDatabasePath("migration-test-3.db").apply { parentFile?.mkdirs(); delete() }
        val v3 = JSONObject(File("schemas/com.hybrid87sg.bindertracker.data.AppDatabase/3.json").readText())
            .getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = v3.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
                val indices = entity.optJSONArray("indices")
                if (indices != null) for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
                }
            }
            val setup = v3.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL(
                "INSERT INTO binders (id, ownerId, name, colorHex, columns, rows, createdAt) " +
                    "VALUES ('b1', 'local', 'Kanto', '#1F3A5F', 3, 3, 1000)",
            )
            db.execSQL("INSERT INTO pages (id, binderId, photoPath, guideLeft, guideTop, guideRight, guideBottom, createdAt) VALUES ('p1', 'b1', NULL, 0, 0, 1, 1, 2000)")
            db.execSQL("INSERT INTO pockets (pageId, position, cardId, isEmpty) VALUES ('p1', 0, 'base1-4', 0)")
            db.execSQL("INSERT INTO pockets (pageId, position, cardId, isEmpty) VALUES ('p1', 1, NULL, 0)")
            db.version = 3
        }

        // Room checks every table against today's version while opening; a mismatch would throw here.
        val db = Room.databaseBuilder(context, AppDatabase::class.java, file.absolutePath)
            .addMigrations(*AppDatabase.MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        val binder = db.binderDao().observeBinders("local").first().single()
        assertEquals("Kanto", binder.name)
        assertEquals("owner", binder.role)
        assertEquals("", binder.followedSets)
        assertEquals(false, binder.countSecretRares)
        db.binderDao().update(binder.copy(followedSets = "base1,sv03.5"))
        assertEquals(listOf("base1", "sv03.5"), db.binderDao().get("b1")!!.followedSetIds)
        // 6 -> 7: cards already in pockets are marked "before dates were kept"; empty pockets have no date.
        val pockets = db.pageDao().pocketsOf("p1").associateBy { it.position }
        assertEquals(0L, pockets[0]?.addedAt)
        assertEquals(null, pockets[1]?.addedAt)
        // 7 -> 8: binders made before textures stay Plain.
        assertEquals("", db.binderDao().get("b1")!!.texture)
        assertEquals(com.hybrid87sg.bindertracker.data.BinderTexture.Default, db.binderDao().get("b1")!!.coverTexture)
        // 8 -> 9: pages made before sections are in Main, which shows grey missing cards.
        val page = db.pageDao().getPage("p1")!!
        assertEquals(com.hybrid87sg.bindertracker.data.SectionInfo.MAIN_ID, page.sectionId)
        assertEquals("Main", page.section.label)
        assertEquals(0, page.sectionPos)
        assertEquals(true, page.sectionMissing)
        assertEquals(1, db.pageDao().pageNumber("b1", page.sectionPos, page.createdAt))
        db.close()
    }
}
