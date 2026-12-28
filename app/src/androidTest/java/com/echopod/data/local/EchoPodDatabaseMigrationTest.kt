package com.echopod.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 数据库版本迁移。用 `app/schemas/` 里导出的各版本 schema 建库（Room Gradle 插件把它加进了 androidTest 的 assets），
 * 写入旧版本的数据，再迁移到新版本并校验表结构和数据。
 */
@RunWith(AndroidJUnit4::class)
class EchoPodDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), EchoPodDatabase::class.java)

    @Test
    fun migrate1To2_keepsRows_andFillsNewColumnsWithDefaults() {
        helper.createDatabase(DB_NAME, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO podcasts (id, feedUrl, title, author, description, artworkUrl, category,
                                      lastUpdatedAt, isSubscribed, hasNewEpisodes)
                VALUES ('p1', 'https://example.com/feed.xml', '城市漫游者', '阿岚', '', NULL, '文化', 1000, 1, 1)
                """,
            )
        }

        // validateDroppedTables = true：迁移后的表结构必须和版本 2 的 schema 完全一致
        helper.runMigrationsAndValidate(DB_NAME, 2, true).use { db ->
            db.query("SELECT title, hasNewEpisodes, lastViewedAt, lastRefreshFailed FROM podcasts WHERE id = 'p1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("城市漫游者", c.getString(0))
                assertEquals(1, c.getInt(1))
                assertEquals(0L, c.getLong(2))
                assertEquals(0, c.getInt(3))
            }
        }
    }

    @Test
    fun migrate2To3_keepsEpisodes_andAddsEmptyNotesTable() {
        helper.createDatabase(DB_NAME, 2).use { db ->
            db.execSQL(
                """
                INSERT INTO podcasts (id, feedUrl, title, author, description, artworkUrl, category,
                                      lastUpdatedAt, isSubscribed, hasNewEpisodes, lastViewedAt, lastRefreshFailed)
                VALUES ('p1', 'https://example.com/feed.xml', '城市漫游者', '阿岚', '', NULL, '文化', 1000, 1, 1, 0, 0)
                """,
            )
            db.execSQL(
                """
                INSERT INTO episodes (id, podcastId, title, summary, publishedAt, durationMs, audioUrl, number, sizeBytes)
                VALUES ('e1', 'p1', '谷中银座', '', 1000, 60000, 'https://example.com/1.mp3', 1, NULL)
                """,
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 3, true).use { db ->
            db.query("SELECT title FROM episodes WHERE id = 'e1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("谷中银座", c.getString(0))
            }
            db.query("SELECT COUNT(*) FROM episode_notes").use { c ->
                c.moveToFirst()
                assertEquals(0, c.getInt(0))
            }
        }
    }

    private companion object {
        const val DB_NAME = "migration-test"
    }
}
