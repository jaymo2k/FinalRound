package com.finalround.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * Schema migrations keep existing data (Req 6.2).
 *
 * Builds a real database from the checked-in v1 schema export, then opens it with the current
 * [FinalRoundDatabase]. Room runs the migrations on open and fails if the migrated schema does
 * not match the current entities.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MigrationTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbFile get() = context.getDatabasePath(DB)

    @Before
    fun setUp() {
        context.deleteDatabase(DB)
        dbFile.parentFile?.mkdirs()
    }

    @After
    fun tearDown() {
        context.deleteDatabase(DB)
    }

    @Test
    fun v1ToV2_keepsSessionsAndAddsEmptySessionName() = runTest {
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
            createFromSchema(db, version = 1)
            db.execSQL(
                "INSERT INTO sessions (id, source_profile_id, game_name, round_mode, round_count, " +
                    "win_rule, status, created_at_epoch_ms) " +
                    "VALUES (1, NULL, 'Wingspan', 'SINGLE_TALLY', NULL, 'HIGHEST_WINS', 'IN_PROGRESS', 42)",
            )
        }

        val room = Room.databaseBuilder(context, FinalRoundDatabase::class.java, DB).build()
        try {
            val session = room.sessionDao().getWithChildren(1)!!.session
            session.gameName shouldBe "Wingspan"
            session.createdAtEpochMs shouldBe 42L
            session.sessionName shouldBe null
            room.openHelper.readableDatabase.version shouldBe 2
        } finally {
            room.close()
        }
    }

    /** Recreates the exported schema [version] (tables, indices, Room identity) in [db]. */
    private fun createFromSchema(db: SQLiteDatabase, version: Int) {
        val json = File(SCHEMA_DIR, "$version.json").readText()
        val schema = Json.parseToJsonElement(json).jsonObject.getValue("database").jsonObject
        for (entity in schema.getValue("entities").jsonArray) {
            val e = entity.jsonObject
            val table = e.string("tableName")
            db.execSQL(e.string("createSql").withTable(table))
            e["indices"]?.jsonArray?.forEach { db.execSQL(it.jsonObject.string("createSql").withTable(table)) }
        }
        schema.getValue("setupQueries").jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
        db.version = version
    }

    private fun JsonObject.string(key: String) = getValue(key).jsonPrimitive.content
    private fun String.withTable(table: String) = replace("\${TABLE_NAME}", table)

    private companion object {
        const val DB = "migration-test.db"

        /** Gradle runs unit tests with the module directory as the working directory. */
        val SCHEMA_DIR = File("schemas/com.finalround.data.db.FinalRoundDatabase")
    }
}
