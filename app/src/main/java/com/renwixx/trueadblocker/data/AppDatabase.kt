package com.renwixx.trueadblocker.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

private val MIGRATION_1_2 = object : Migration(1, 2) {
	override fun migrate(db: SupportSQLiteDatabase) {
		db.execSQL(
			"""
			CREATE TABLE IF NOT EXISTS `tracker_param_stats` (
				`paramName` TEXT NOT NULL,
				`removedCount` INTEGER NOT NULL,
				`lastHost` TEXT NOT NULL,
				`lastSeen` INTEGER NOT NULL,
				PRIMARY KEY(`paramName`)
			)
			""".trimIndent()
		)
		db.execSQL("CREATE INDEX IF NOT EXISTS `index_tracker_param_stats_removedCount` ON `tracker_param_stats` (`removedCount`)")
	}
}

private val MIGRATION_2_3 = object : Migration(2, 3) {
	override fun migrate(db: SupportSQLiteDatabase) {
		db.execSQL("ALTER TABLE `traffic_agg` ADD COLUMN `blockedHits` INTEGER NOT NULL DEFAULT 0")
		db.execSQL("ALTER TABLE `traffic_agg` ADD COLUMN `allowedHits` INTEGER NOT NULL DEFAULT 0")
		db.execSQL("ALTER TABLE `traffic_agg` ADD COLUMN `cnameHits` INTEGER NOT NULL DEFAULT 0")
		db.execSQL(
			"""
			UPDATE `traffic_agg` SET
				`blockedHits` = CASE WHEN `isBlocked` = 1 THEN `hitCount` ELSE 0 END,
				`allowedHits` = CASE WHEN `isBlocked` = 0 THEN `hitCount` ELSE 0 END,
				`cnameHits` = CASE WHEN `lastRule` LIKE 'CNAME (%' THEN `hitCount` ELSE 0 END
			""".trimIndent()
		)
		db.execSQL("CREATE INDEX IF NOT EXISTS `index_traffic_raw_ts` ON `traffic_raw` (`ts`)")
		db.execSQL(
			"""
			CREATE TABLE IF NOT EXISTS `traffic_totals` (
				`id` INTEGER NOT NULL,
				`totalRequests` INTEGER NOT NULL,
				`totalBlocked` INTEGER NOT NULL,
				`totalAllowed` INTEGER NOT NULL,
				`totalCname` INTEGER NOT NULL,
				PRIMARY KEY(`id`)
			)
			""".trimIndent()
		)
		db.execSQL(
			"""
			INSERT OR REPLACE INTO `traffic_totals` (`id`, `totalRequests`, `totalBlocked`, `totalAllowed`, `totalCname`)
			SELECT
				1,
				COALESCE(SUM(`hitCount`), 0),
				COALESCE(SUM(`blockedHits`), 0),
				COALESCE(SUM(`allowedHits`), 0),
				COALESCE(SUM(`cnameHits`), 0)
			FROM `traffic_agg`
			""".trimIndent()
		)
		db.execSQL(
			"""
			CREATE TABLE IF NOT EXISTS `hourly_traffic_stats` (
				`hourEpoch` INTEGER NOT NULL,
				`blockedCount` INTEGER NOT NULL,
				`allowedCount` INTEGER NOT NULL,
				PRIMARY KEY(`hourEpoch`)
			)
			""".trimIndent()
		)
		db.execSQL(
			"""
			INSERT OR REPLACE INTO `hourly_traffic_stats` (`hourEpoch`, `blockedCount`, `allowedCount`)
			SELECT
				(`ts` / 3600000) AS `h`,
				SUM(CASE WHEN `isBlocked` = 1 THEN 1 ELSE 0 END),
				SUM(CASE WHEN `isBlocked` = 0 THEN 1 ELSE 0 END)
			FROM `traffic_raw`
			GROUP BY `h`
			""".trimIndent()
		)
		db.execSQL(
			"""
			CREATE TABLE IF NOT EXISTS `app_traffic_stats` (
				`appPkg` TEXT NOT NULL,
				`totalHits` INTEGER NOT NULL,
				`blockedHits` INTEGER NOT NULL,
				`lastSeen` INTEGER NOT NULL,
				PRIMARY KEY(`appPkg`)
			)
			""".trimIndent()
		)
		db.execSQL("CREATE INDEX IF NOT EXISTS `index_app_traffic_stats_totalHits` ON `app_traffic_stats` (`totalHits`)")
		db.execSQL(
			"""
			INSERT OR REPLACE INTO `app_traffic_stats` (`appPkg`, `totalHits`, `blockedHits`, `lastSeen`)
			SELECT
				`lastApp`,
				SUM(`hitCount`),
				SUM(`blockedHits`),
				MAX(`lastSeen`)
			FROM `traffic_agg`
			WHERE `lastApp` != '' AND `lastApp` != 'System DNS'
			GROUP BY `lastApp`
			""".trimIndent()
		)
	}
}

private val MIGRATION_3_4 = object : Migration(3, 4) {
	override fun migrate(db: SupportSQLiteDatabase) {
		db.execSQL("ALTER TABLE `traffic_agg` ADD COLUMN `host` TEXT NOT NULL DEFAULT ''")
		db.execSQL("ALTER TABLE `traffic_agg` ADD COLUMN `contentType` TEXT NOT NULL DEFAULT ''")
		db.execSQL("ALTER TABLE `traffic_agg` ADD COLUMN `fileExt` TEXT NOT NULL DEFAULT ''")
		db.execSQL(
			"""
			UPDATE `traffic_agg`
			SET `host` = CASE
				WHEN instr(`target`, '/') > 0 THEN substr(`target`, 1, instr(`target`, '/') - 1)
				ELSE `target`
			END
			WHERE `host` = ''
			""".trimIndent()
		)
		db.execSQL("CREATE INDEX IF NOT EXISTS `index_traffic_agg_host` ON `traffic_agg` (`host`)")
		db.execSQL("CREATE INDEX IF NOT EXISTS `index_traffic_agg_lastApp` ON `traffic_agg` (`lastApp`)")
		db.execSQL("ALTER TABLE `traffic_raw` ADD COLUMN `contentType` TEXT NOT NULL DEFAULT ''")
		db.execSQL("ALTER TABLE `traffic_raw` ADD COLUMN `fileExt` TEXT NOT NULL DEFAULT ''")
		db.execSQL("CREATE INDEX IF NOT EXISTS `index_traffic_raw_appPkg` ON `traffic_raw` (`appPkg`)")
	}
}

private val MIGRATION_4_5 = object : Migration(4, 5) {
	override fun migrate(db: SupportSQLiteDatabase) {
		db.execSQL(
			"""
			CREATE TABLE IF NOT EXISTS `app_hourly_traffic_stats` (
				`appPkg` TEXT NOT NULL,
				`hourEpoch` INTEGER NOT NULL,
				`blockedCount` INTEGER NOT NULL,
				`allowedCount` INTEGER NOT NULL,
				PRIMARY KEY(`appPkg`, `hourEpoch`)
			)
			""".trimIndent()
		)
		db.execSQL("CREATE INDEX IF NOT EXISTS `index_app_hourly_traffic_stats_hourEpoch` ON `app_hourly_traffic_stats` (`hourEpoch`)")
		db.execSQL(
			"""
			INSERT OR REPLACE INTO `app_hourly_traffic_stats` (`appPkg`, `hourEpoch`, `blockedCount`, `allowedCount`)
			SELECT
				`appPkg`,
				(`ts` / 3600000) AS `h`,
				SUM(CASE WHEN `isBlocked` = 1 THEN 1 ELSE 0 END),
				SUM(CASE WHEN `isBlocked` = 0 THEN 1 ELSE 0 END)
			FROM `traffic_raw`
			WHERE `appPkg` != '' AND `appPkg` != 'System DNS'
			GROUP BY `appPkg`, `h`
			""".trimIndent()
		)
	}
}

private val MIGRATION_5_6 = object : Migration(5, 6) {
	override fun migrate(db: SupportSQLiteDatabase) {
		db.execSQL("ALTER TABLE `traffic_agg` ADD COLUMN `isModified` INTEGER NOT NULL DEFAULT 0")
		db.execSQL("ALTER TABLE `traffic_raw` ADD COLUMN `isModified` INTEGER NOT NULL DEFAULT 0")
	}
}

private val MIGRATION_6_7 = object : Migration(6, 7) {
	override fun migrate(db: SupportSQLiteDatabase) {
		db.execSQL(
			"""
			CREATE TABLE IF NOT EXISTS `daily_traffic_stats` (
				`dayEpoch` INTEGER NOT NULL,
				`appPkg` TEXT NOT NULL,
				`blockedCount` INTEGER NOT NULL,
				`allowedCount` INTEGER NOT NULL,
				PRIMARY KEY(`dayEpoch`, `appPkg`)
			)
			""".trimIndent()
		)
		db.execSQL("CREATE INDEX IF NOT EXISTS `index_daily_traffic_stats_dayEpoch` ON `daily_traffic_stats` (`dayEpoch`)")
		db.execSQL(
			"""
			INSERT OR REPLACE INTO `daily_traffic_stats` (`dayEpoch`, `appPkg`, `blockedCount`, `allowedCount`)
			SELECT
				(`hourEpoch` / 24) AS `d`,
				`appPkg`,
				SUM(`blockedCount`),
				SUM(`allowedCount`)
			FROM `app_hourly_traffic_stats`
			GROUP BY `d`, `appPkg`
			""".trimIndent()
		)
	}
}

private val MIGRATION_7_8 = object : Migration(7, 8) {
	override fun migrate(db: SupportSQLiteDatabase) {
		db.execSQL(
			"""
			CREATE TABLE IF NOT EXISTS `custom_rules_new` (
				`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
				`pattern` TEXT NOT NULL,
				`matchMode` INTEGER NOT NULL,
				`isAllow` INTEGER NOT NULL,
				`isRoute` INTEGER NOT NULL,
				`isEnabled` INTEGER NOT NULL,
				`note` TEXT NOT NULL,
				`createdAt` INTEGER NOT NULL,
				`appPackages` TEXT NOT NULL DEFAULT ''
			)
			""".trimIndent()
		)
		db.execSQL(
			"""
			INSERT INTO `custom_rules_new` (`id`, `pattern`, `matchMode`, `isAllow`, `isRoute`, `isEnabled`, `note`, `createdAt`, `appPackages`)
			SELECT `id`, `pattern`, `matchMode`, `isAllow`, `isRoute`, `isEnabled`, `note`, `createdAt`, ''
			FROM `custom_rules`
			""".trimIndent()
		)
		db.execSQL("DROP TABLE `custom_rules`")
		db.execSQL("ALTER TABLE `custom_rules_new` RENAME TO `custom_rules`")
		db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_custom_rules_pattern_matchMode_isAllow_appPackages` ON `custom_rules` (`pattern`, `matchMode`, `isAllow`, `appPackages`)")
		db.execSQL("CREATE INDEX IF NOT EXISTS `index_custom_rules_isAllow_isRoute` ON `custom_rules` (`isAllow`, `isRoute`)")
	}
}

private val MIGRATION_8_9 = object : Migration(8, 9) {
	override fun migrate(db: SupportSQLiteDatabase) {
		db.execSQL("ALTER TABLE `blocklist_sources` ADD COLUMN `remoteEtag` TEXT NOT NULL DEFAULT ''")
		db.execSQL("ALTER TABLE `blocklist_sources` ADD COLUMN `remoteLastModified` TEXT NOT NULL DEFAULT ''")
		db.execSQL("ALTER TABLE `blocklist_sources` ADD COLUMN `hasUpdateAvailable` INTEGER NOT NULL DEFAULT 0")
	}
}

@Database(
	entities = [
		AggregatedLog::class,
		RawLog::class,
		CustomRule::class,
		BlocklistSource::class,
		TrackerParamStat::class,
		TrafficTotalsEntity::class,
		HourlyBucket::class,
		AppHourlyBucket::class,
		DailyAppBucket::class,
		AppTrafficStatEntity::class,
	],
	version = 9,
	exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
	abstract fun trafficDao(): TrafficDao
	abstract fun ruleDao(): RuleDao
	abstract fun blocklistDao(): BlocklistDao
	abstract fun trackerParamDao(): TrackerParamDao

	companion object {
		@Volatile
		private var _instance: AppDatabase? = null

		fun get(ctx: Context): AppDatabase {
			_instance?.let { return it }

			return synchronized(this) {
				_instance ?: Room.databaseBuilder(
					ctx.applicationContext,
					AppDatabase::class.java,
					"true_adblocker.db",
				)
					.addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
					.setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
					.fallbackToDestructiveMigrationOnDowngrade()
					.build()
					.also { _instance = it }
			}
		}
	}
}
