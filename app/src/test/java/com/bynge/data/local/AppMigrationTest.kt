package com.bynge.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppMigrationTest {

    private lateinit var context: Context
    private val createdDbNames = mutableListOf<String>()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        resetSingleton()
        for (name in createdDbNames) {
            context.deleteDatabase(name)
        }
        createdDbNames.clear()
    }

    private fun resetSingleton() {
        val field = AppDatabase::class.java.getDeclaredField("instance").apply { isAccessible = true }
        (field.get(null) as? AppDatabase)?.close()
        field.set(null, null)
    }

    private fun schemaFile(version: Int): File {
        val relative = "schemas/com.bynge.data.local.AppDatabase/$version.json"
        val candidates = listOf(
            File(relative),
            File("app/$relative")
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate Room schema $version.json from ${File(".").absolutePath}")
    }

    private fun loadSchemaJson(version: Int): JSONObject {
        return JSONObject(schemaFile(version).readText(Charsets.UTF_8)).getJSONObject("database")
    }

    private fun createDatabaseAtVersion(dbName: String, version: Int, seed: (SQLiteDatabase) -> Unit = {}) {
        createdDbNames.add(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) {
            context.deleteDatabase(dbName)
        }
        val schema = loadSchemaJson(version)
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val tableName = entity.getString("tableName")
                val createSql = entity.getString("createSql").replace("\${TABLE_NAME}", tableName)
                sqlite.execSQL(createSql)
                val indices = entity.getJSONArray("indices")
                for (j in 0 until indices.length()) {
                    val idxSql = indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", tableName)
                    sqlite.execSQL(idxSql)
                }
            }
            val setupQueries = schema.getJSONArray("setupQueries")
            for (i in 0 until setupQueries.length()) {
                sqlite.execSQL(setupQueries.getString(i))
            }
            seed(sqlite)
            sqlite.version = version
        } finally {
            sqlite.close()
        }
    }

    private fun openSupportDb(dbName: String, version: Int): SupportSQLiteOpenHelper {
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                override fun onCreate(db: SupportSQLiteDatabase) = Unit
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        return FrameworkSQLiteOpenHelperFactory().create(config)
    }

    private data class ColumnSpec(
        val name: String,
        val type: String,
        val notNull: Boolean,
        val pkIndex: Int
    )

    private fun readTableColumns(db: SupportSQLiteDatabase, tableName: String): List<ColumnSpec> {
        val columns = mutableListOf<ColumnSpec>()
        db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
            val nameIdx = cursor.getColumnIndexOrThrow("name")
            val typeIdx = cursor.getColumnIndexOrThrow("type")
            val notNullIdx = cursor.getColumnIndexOrThrow("notnull")
            val pkIdx = cursor.getColumnIndexOrThrow("pk")
            while (cursor.moveToNext()) {
                columns.add(
                    ColumnSpec(
                        name = cursor.getString(nameIdx),
                        type = cursor.getString(typeIdx),
                        notNull = cursor.getInt(notNullIdx) == 1,
                        pkIndex = cursor.getInt(pkIdx)
                    )
                )
            }
        }
        return columns
    }

    private fun assertSchemaMatchesJson(db: SupportSQLiteDatabase, version: Int) {
        val schema = loadSchemaJson(version)
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val tableName = entity.getString("tableName")
            val actualCols = readTableColumns(db, tableName).associateBy { it.name }
            val fields = entity.getJSONArray("fields")
            val pkCols = entity.getJSONObject("primaryKey").getJSONArray("columnNames")
            val expectedPkPositions = (0 until pkCols.length()).associate { pkCols.getString(it) to (it + 1) }

            assertEquals("Column count mismatch for $tableName (v$version)", fields.length(), actualCols.size)
            for (j in 0 until fields.length()) {
                val field = fields.getJSONObject(j)
                val colName = field.getString("columnName")
                val expectedType = field.getString("affinity")
                val expectedNotNull = field.getBoolean("notNull")
                val expectedPk = expectedPkPositions[colName] ?: 0
                val actual = actualCols[colName]
                assertNotNull("Missing column $tableName.$colName in v$version", actual)
                assertEquals("Type mismatch for $tableName.$colName", expectedType, actual!!.type)
                assertEquals("Nullability mismatch for $tableName.$colName", expectedNotNull, actual.notNull)
                assertEquals("Primary key position mismatch for $tableName.$colName", expectedPk, actual.pkIndex)
            }
        }
    }

    @Test
    fun testMigration6To7CreatesExactDownloadAuthContextSchema() {
        val dbName = "migration_6_7_test.db"
        createDatabaseAtVersion(dbName, 6) { sqlite ->
            sqlite.execSQL(
                """
                INSERT INTO watchlist (mediaId, profileId, title, posterUrl, backdropUrl, mediaType, rating, year, status, addedTimestamp)
                VALUES ('tt0133093', 'p1', 'The Matrix', NULL, NULL, 'MOVIE', 8.7, 1999, 'TO_BE_WATCHED', 1000)
                """.trimIndent()
            )
        }

        val helper = openSupportDb(dbName, 6)
        try {
            val db = helper.writableDatabase
            AppMigrations.MIGRATION_6_7.migrate(db)
            assertSchemaMatchesJson(db, 7)

            db.query("SELECT mediaId, title FROM watchlist WHERE mediaId = 'tt0133093'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("The Matrix", c.getString(1))
            }
        } finally {
            helper.close()
        }
    }

    @Test
    fun testMigration6To8StepByStepMatchesVersion8SchemaAndPreservesRows() = runBlocking {
        val dbName = "migration_6_8_room_test.db"
        createDatabaseAtVersion(dbName, 6) { sqlite ->
            sqlite.execSQL(
                """
                INSERT INTO watchlist (mediaId, profileId, title, posterUrl, backdropUrl, mediaType, rating, year, status, addedTimestamp)
                VALUES ('m1', 'default_user', 'Inception', 'https://p/1.jpg', NULL, 'MOVIE', 8.8, 2010, 'TO_BE_WATCHED', 1700000000000)
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO playback_history (
                    id, mediaId, title, episodeTitle, seasonNumber, episodeNumber,
                    posterUrl, backdropUrl, currentPositionMs, durationMs,
                    lastWatchedTimestamp, isCompleted, provider, mediaType,
                    episodeData, isDismissedFromContinueWatching, profileId
                ) VALUES (
                    'default_user::alpha::m1', 'm1', 'Inception', NULL, NULL, NULL,
                    NULL, NULL, 42000, 120000,
                    1700000001000, 0, 'alpha', 'MOVIE',
                    NULL, 0, 'default_user'
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO top_ten_cache (cacheKey, itemsJson, fetchedAtEpochMs)
                VALUES ('movies_day', '[]', 1700000002000)
                """.trimIndent()
            )
        }

        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppMigrations.ALL_MIGRATIONS)
            .build()
        try {
            val watchlist = roomDb.watchlistDao().getAllWatchlist()
            assertEquals(1, watchlist.size)
            assertEquals("m1", watchlist[0].mediaId)
            assertEquals("Inception", watchlist[0].title)
            assertFalse(watchlist[0].isDirty)
            assertFalse(watchlist[0].isDeleted)
            assertEquals(0L, watchlist[0].clientUpdatedAtMs)

            val history = roomDb.playbackHistoryDao().getAllHistory()
            assertEquals(1, history.size)
            assertEquals("m1", history[0].mediaId)
            assertEquals(42000L, history[0].currentPositionMs)
            assertFalse(history[0].isDirty)
            assertFalse(history[0].isDeleted)
            assertEquals(0L, history[0].clientUpdatedAtMs)

            roomDb.downloadAuthContextDao().insert(
                DownloadAuthContextEntity(
                    downloadId = "dl_1",
                    headersJson = "{\"Authorization\":\"Bearer tok\"}",
                    scraperId = "alpha",
                    mediaType = "movie",
                    videoId = "m1",
                    season = null,
                    episode = null,
                    updatedAt = 1700000003000L
                )
            )
            val savedAuth = roomDb.downloadAuthContextDao().getByDownloadId("dl_1")
            assertNotNull(savedAuth)
            assertEquals("{\"Authorization\":\"Bearer tok\"}", savedAuth!!.headersJson)

            assertSchemaMatchesJson(roomDb.openHelper.readableDatabase, 8)
        } finally {
            roomDb.close()
        }
    }

    @Test
    fun testMigration7To8PreservesDownloadAuthContext() = runBlocking {
        val dbName = "migration_7_8_room_test.db"
        createDatabaseAtVersion(dbName, 7) { sqlite ->
            sqlite.execSQL(
                """
                INSERT INTO download_auth_context (downloadId, headersJson, scraperId, mediaType, videoId, season, episode, updatedAt)
                VALUES ('show_s1e2', '{"Referer":"https://example.com"}', 'beta', 'tv', 'show', 1, 2, 1700000005000)
                """.trimIndent()
            )
        }

        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppMigrations.ALL_MIGRATIONS)
            .build()
        try {
            val ctx = roomDb.downloadAuthContextDao().getByDownloadId("show_s1e2")
            assertNotNull(ctx)
            assertEquals("beta", ctx!!.scraperId)
            assertEquals(1, ctx.season)
            assertEquals(2, ctx.episode)
            assertSchemaMatchesJson(roomDb.openHelper.readableDatabase, 8)
        } finally {
            roomDb.close()
        }
    }

    @Test
    fun testGetInstanceMigratesV6DatabaseNonDestructively() = runBlocking {
        resetSingleton()
        createDatabaseAtVersion("euthopiar_database", 6) { sqlite ->
            sqlite.execSQL(
                """
                INSERT INTO watchlist (mediaId, profileId, title, posterUrl, backdropUrl, mediaType, rating, year, status, addedTimestamp)
                VALUES ('keep_me', 'default_user', 'Interstellar', NULL, NULL, 'MOVIE', 8.6, 2014, 'TO_BE_WATCHED', 1700000010000)
                """.trimIndent()
            )
        }

        val db = AppDatabase.getInstance(context)
        val rows = db.watchlistDao().getAllWatchlist()
        assertEquals(1, rows.size)
        assertEquals("keep_me", rows[0].mediaId)
        assertEquals("Interstellar", rows[0].title)
    }
}
