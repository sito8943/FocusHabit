package dev.sito8943.focushabit.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.sito8943.focushabit.core.model.CATEGORY_PREFABS

/**
 * Local source of truth. Schema changes need a `Migration` (never
 * `fallbackToDestructiveMigration`): unsynced habits only live here.
 */
@Database(
    entities = [HabitEntity::class, HabitLogEntity::class, CategoryEntity::class],
    version = 8,
    exportSchema = true,
)
abstract class FocusHabitDatabase : RoomDatabase() {

    abstract fun habits(): HabitDao

    abstract fun logs(): HabitLogDao

    abstract fun categories(): CategoryDao

    abstract fun sync(): SyncDao

    companion object {
        fun build(context: Context): FocusHabitDatabase =
            Room.databaseBuilder(context, FocusHabitDatabase::class.java, "focus-habit.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                .build()

        /** Icon, kind, frequency, goal and start day. Existing habits stay daily "build" habits. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE habits ADD COLUMN icon TEXT")
                db.execSQL("ALTER TABLE habits ADD COLUMN kind TEXT NOT NULL DEFAULT 'build'")
                db.execSQL("ALTER TABLE habits ADD COLUMN frequency TEXT NOT NULL DEFAULT 'daily'")
                db.execSQL("ALTER TABLE habits ADD COLUMN frequency_value INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE habits ADD COLUMN goal INTEGER")
                db.execSQL("ALTER TABLE habits ADD COLUMN start_date TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE habits SET start_date = substr(created_at, 1, 10)")
            }
        }

        /** Optional time of day. Existing habits have none. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE habits ADD COLUMN time TEXT")
            }
        }

        /** Categories table and an optional category per habit. Existing habits have none. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`code` TEXT NOT NULL, `name` TEXT NOT NULL, `color` TEXT NOT NULL, `icon` TEXT, " +
                        "`created_at` TEXT NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_categories_code` ON `categories` (`code`)")
                db.execSQL("ALTER TABLE habits ADD COLUMN category_id INTEGER")
            }
        }

        /** Suggestion key per category, so its name follows the language. Existing ones named like a suggestion get it. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE categories ADD COLUMN prefab_key TEXT")
                CATEGORY_PREFABS.forEach { prefab ->
                    db.execSQL(
                        "UPDATE categories SET prefab_key = ? WHERE prefab_key IS NULL AND " +
                            "(lower(trim(name)) = lower(?) OR lower(trim(name)) = lower(?))",
                        arrayOf(prefab.key, prefab.nameEn, prefab.nameEs),
                    )
                }
            }
        }
    
        /**
         * Accounts and the habits server replace the recovery code and Supabase
         * (docs/sync-api.md). Every row is kept and becomes a pending create,
         * so a guest's data uploads to the first account that signs in:
         *
         * - `code` is dropped (tables rebuilt: no `DROP COLUMN` before SQLite
         *   3.35). Every install has a single code, the one generated on first
         *   launch: sync was never on in a release, so no other code's rows exist.
         * - `client_id` gets a UUID v4 per row; `updated_at` = `created_at`
         *   (logs have none: their day); `dirty` = 1.
         * - `remote_id` is cleared: those were Supabase ids. Rows hidden by a
         *   soft delete only waited for Supabase and are dropped.
         * - Live duplicates of a day (possible before) keep the oldest: the
         *   server allows one live log per habit and day.
         * - Categories get the same sync columns (they were local only).
         *
         * Logs are parked in a plain table while `habits` is rebuilt, so the
         * rebuild cannot cascade into them whatever the foreign-key setting.
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE `logs_v5` AS SELECT l.`id`, l.`habit_id`, l.`log_date` FROM `habit_logs` l " +
                        "JOIN `habits` h ON h.`id` = l.`habit_id` " +
                        "WHERE l.`deleted_at` IS NULL AND h.`deleted_at` IS NULL AND l.`id` IN " +
                        "(SELECT MIN(`id`) FROM `habit_logs` WHERE `deleted_at` IS NULL GROUP BY `habit_id`, `log_date`)",
                )
                db.execSQL("DROP TABLE `habit_logs`")

                db.execSQL(
                    "CREATE TABLE `habits_v6` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `remote_id` INTEGER, " +
                        "`client_id` TEXT NOT NULL, `name` TEXT NOT NULL, `color` TEXT NOT NULL, " +
                        "`created_at` TEXT NOT NULL, `updated_at` TEXT NOT NULL, `deleted_at` TEXT, " +
                        "`remote_deleted` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 0, " +
                        "`local_version` INTEGER NOT NULL DEFAULT 0, `icon` TEXT, `kind` TEXT NOT NULL DEFAULT 'build', " +
                        "`frequency` TEXT NOT NULL DEFAULT 'daily', `frequency_value` INTEGER NOT NULL DEFAULT 1, " +
                        "`goal` INTEGER, `start_date` TEXT NOT NULL DEFAULT '', `time` TEXT, `category_id` INTEGER)",
                )
                db.execSQL(
                    "INSERT INTO `habits_v6` (`id`, `client_id`, `name`, `color`, `created_at`, `updated_at`, `dirty`, " +
                        "`icon`, `kind`, `frequency`, `frequency_value`, `goal`, `start_date`, `time`, `category_id`) " +
                        "SELECT `id`, $UUID_V4_SQL, `name`, `color`, `created_at`, `created_at`, 1, " +
                        "`icon`, `kind`, `frequency`, `frequency_value`, `goal`, `start_date`, `time`, `category_id` " +
                        "FROM `habits` WHERE `deleted_at` IS NULL",
                )
                db.execSQL("DROP TABLE `habits`")
                db.execSQL("ALTER TABLE `habits_v6` RENAME TO `habits`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_habits_remote_id` ON `habits` (`remote_id`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_habits_client_id` ON `habits` (`client_id`)")

                db.execSQL(
                    "CREATE TABLE `habit_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `remote_id` INTEGER, " +
                        "`client_id` TEXT NOT NULL, `habit_id` INTEGER NOT NULL, `log_date` TEXT NOT NULL, " +
                        "`updated_at` TEXT NOT NULL, `deleted_at` TEXT, `remote_deleted` INTEGER NOT NULL DEFAULT 0, " +
                        "`dirty` INTEGER NOT NULL DEFAULT 0, `local_version` INTEGER NOT NULL DEFAULT 0, " +
                        "FOREIGN KEY(`habit_id`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL(
                    "INSERT INTO `habit_logs` (`id`, `client_id`, `habit_id`, `log_date`, `updated_at`, `dirty`) " +
                        "SELECT `id`, $UUID_V4_SQL, `habit_id`, `log_date`, `log_date`, 1 FROM `logs_v5`",
                )
                db.execSQL("DROP TABLE `logs_v5`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_habit_logs_remote_id` ON `habit_logs` (`remote_id`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_habit_logs_client_id` ON `habit_logs` (`client_id`)")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_habit_logs_habit_id_log_date` ON `habit_logs` (`habit_id`, `log_date`)",
                )

                db.execSQL(
                    "CREATE TABLE `categories_v6` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `remote_id` INTEGER, " +
                        "`client_id` TEXT NOT NULL, `name` TEXT NOT NULL, `color` TEXT NOT NULL, `icon` TEXT, " +
                        "`prefab_key` TEXT, `created_at` TEXT NOT NULL, `updated_at` TEXT NOT NULL, `deleted_at` TEXT, " +
                        "`remote_deleted` INTEGER NOT NULL DEFAULT 0, `dirty` INTEGER NOT NULL DEFAULT 0, " +
                        "`local_version` INTEGER NOT NULL DEFAULT 0)",
                )
                db.execSQL(
                    "INSERT INTO `categories_v6` (`id`, `client_id`, `name`, `color`, `icon`, `prefab_key`, " +
                        "`created_at`, `updated_at`, `dirty`) " +
                        "SELECT `id`, $UUID_V4_SQL, `name`, `color`, `icon`, `prefab_key`, `created_at`, `created_at`, 1 " +
                        "FROM `categories`",
                )
                db.execSQL("DROP TABLE `categories`")
                db.execSQL("ALTER TABLE `categories_v6` RENAME TO `categories`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_remote_id` ON `categories` (`remote_id`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_client_id` ON `categories` (`client_id`)")
                // A habit pointing to a category that no longer exists (it never should) loses it.
                db.execSQL("UPDATE `habits` SET `category_id` = NULL WHERE `category_id` NOT IN (SELECT `id` FROM `categories`)")
            }
        }

        /** Optional end day. Existing habits never end. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE habits ADD COLUMN end_date TEXT")
            }
        }

        /**
         * `server_updated_at`: the base of the next PATCH. Rows already in sync (clean, not deleted, not restored)
         * have the server's value in `updated_at`; any other row starts unknown (no base is sent).
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (table in listOf("habits", "categories")) {
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `server_updated_at` TEXT")
                    db.execSQL(
                        "UPDATE `$table` SET `server_updated_at` = `updated_at` WHERE `remote_id` IS NOT NULL " +
                            "AND `dirty` = 0 AND `deleted_at` IS NULL AND `remote_deleted` = 0",
                    )
                }
            }
        }

        /** A random UUID v4 per row, in SQL (`randomblob` is evaluated per row). */
        private const val UUID_V4_SQL =
            "lower(hex(randomblob(4)) || '-' || hex(randomblob(2)) || '-4' || substr(hex(randomblob(2)), 2) || '-' || " +
                "substr('89ab', abs(random()) % 4 + 1, 1) || substr(hex(randomblob(2)), 2) || '-' || hex(randomblob(6)))"
    }
}
