package com.onthecrow.wallper.wallpapers.data.database

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/** v2: `built_in` marks the rows of built-in wallpapers. The rows themselves are added on open. */
internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE wallpapers ADD COLUMN built_in TEXT")
    }
}

/**
 * v3: `built_in` is unique, so a built-in has one row whatever happens. Any duplicates (there should be
 * none) keep their first row.
 */
internal val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            DELETE FROM wallpapers WHERE built_in IS NOT NULL AND id NOT IN
                (SELECT MIN(id) FROM wallpapers WHERE built_in IS NOT NULL GROUP BY built_in)
            """.trimIndent()
        )
        connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_wallpapers_built_in` ON `wallpapers` (`built_in`)")
    }
}

/**
 * v4: `original_path` may be NULL: a processed video keeps no original. SQLite can't change a column, so
 * the table is rebuilt with the same rows.
 */
internal val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE `wallpapers_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL,
                `original_path` TEXT, `processed_path` TEXT, `thumbnail_path` TEXT NOT NULL,
                `crop_left` INTEGER NOT NULL, `crop_top` INTEGER NOT NULL, `crop_right` INTEGER NOT NULL,
                `crop_bottom` INTEGER NOT NULL, `clip_start_ms` INTEGER NOT NULL, `clip_end_ms` INTEGER NOT NULL,
                `media_width` INTEGER NOT NULL, `media_height` INTEGER NOT NULL, `media_rotation` INTEGER NOT NULL,
                `media_duration_ms` INTEGER NOT NULL, `is_active` INTEGER NOT NULL, `built_in` TEXT)
            """.trimIndent()
        )
        val columns = """
            `id`, `type`, `original_path`, `processed_path`, `thumbnail_path`, `crop_left`, `crop_top`, `crop_right`,
            `crop_bottom`, `clip_start_ms`, `clip_end_ms`, `media_width`, `media_height`, `media_rotation`,
            `media_duration_ms`, `is_active`, `built_in`
        """.trimIndent()
        connection.execSQL("INSERT INTO `wallpapers_new` ($columns) SELECT $columns FROM `wallpapers`")
        connection.execSQL("DROP TABLE `wallpapers`")
        connection.execSQL("ALTER TABLE `wallpapers_new` RENAME TO `wallpapers`")
        connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_wallpapers_built_in` ON `wallpapers` (`built_in`)")
    }
}

/** v5: `crop_rotation` turns the crop; the rows so far aren't turned. */
internal val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `crop_rotation` REAL NOT NULL DEFAULT 0")
    }
}

/**
 * v6: groups (series). A group is a row of `wallpapers` with `slide_duration_ms`; its members are in
 * `wallpaper_group_items`, which goes with either of its rows.
 */
internal val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `slide_duration_ms` INTEGER")
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `wallpaper_group_items` (`group_id` INTEGER NOT NULL,
                `position` INTEGER NOT NULL, `wallpaper_id` INTEGER NOT NULL, PRIMARY KEY(`group_id`, `position`),
                FOREIGN KEY(`group_id`) REFERENCES `wallpapers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE ,
                FOREIGN KEY(`wallpaper_id`) REFERENCES `wallpapers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )
            """.trimIndent()
        )
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_wallpaper_group_items_wallpaper_id` ON `wallpaper_group_items` (`wallpaper_id`)"
        )
    }
}

/** v7: `tint` is the colour the user's media is seen through; the rows so far have none. */
internal val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `tint` INTEGER")
    }
}

/** v8: a group's `transition` between its slides and how long it takes (`transition_ms`); the groups so far have none. */
internal val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `transition` TEXT")
        connection.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `transition_ms` INTEGER")
    }
}

/**
 * v9: `turned_crop_*`, the crop for the screen turned the other way; the rows so far derive it (NULLs). An
 * optimised video's media size and crops are its export's and its windows in it from now on; the rows so far
 * keep their zeros, all of the export.
 */
internal val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `remote_id` TEXT")
        connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_wallpapers_remote_id` ON `wallpapers` (`remote_id`)")
    }
}

/**
 * v11: a group's `shuffle` (its members in a random order; the groups so far keep theirs), and
 * `tint_in_frames` for a processed video: exports put the tint into the frames until now, and from now on
 * leave them alone, the tint drawn each time it is shown. Every processed video with a tint so far has it in
 * its frames.
 */
internal val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `shuffle` INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `tint_in_frames` INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("UPDATE `wallpapers` SET `tint_in_frames` = 1 WHERE `processed_path` IS NOT NULL AND `tint` IS NOT NULL")
    }
}

internal val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `turned_crop_left` INTEGER")
        connection.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `turned_crop_top` INTEGER")
        connection.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `turned_crop_right` INTEGER")
        connection.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `turned_crop_bottom` INTEGER")
        connection.execSQL("ALTER TABLE `wallpapers` ADD COLUMN `turned_crop_rotation` REAL")
    }
}
