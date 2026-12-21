package com.renwixx.trueadblocker.data

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

const val MODE_EXACT = 0
const val MODE_WILDCARD = 1
const val MODE_REGEX = 2

fun escapeSqlLike(raw: String): String {
	if (raw.isEmpty())
		return ""
	val sb = StringBuilder(raw.length + 4)
	for (c in raw) {
		if (c == '\\' || c == '%' || c == '_')
			sb.append('\\')
		sb.append(c)
	}

	return sb.toString()
}

@Immutable
@Entity(
	tableName = "traffic_agg",
	indices = [
		Index(value = ["lastSeen"]),
		Index(value = ["hitCount"]),
		Index(value = ["isBlocked", "lastSeen"]),
		Index(value = ["isRoute", "lastSeen"]),
		Index(value = ["host"]),
		Index(value = ["lastApp"]),
	],
)
data class AggregatedLog(
	@PrimaryKey val target: String,
	val isBlocked: Boolean,
	val isRoute: Boolean,
	val hitCount: Long,
	val firstSeen: Long,
	val lastSeen: Long,
	val lastApp: String,
	val lastRule: String,
	val blockedHits: Long = 0L,
	val allowedHits: Long = 0L,
	val cnameHits: Long = 0L,
	val host: String = "",
	val contentType: String = "",
	val fileExt: String = "",
	val isModified: Boolean = false,
)

@Immutable
@Entity(
	tableName = "traffic_raw",
	indices = [
		Index(value = ["isBlocked", "id"]),
		Index(value = ["ts"]),
		Index(value = ["appPkg"]),
	],
)
data class RawLog(
	@PrimaryKey(autoGenerate = true) val id: Long = 0,
	val target: String,
	val host: String,
	val proto: String,
	val isBlocked: Boolean,
	val appPkg: String,
	val matchedRule: String,
	val ts: Long,
	val contentType: String = "",
	val fileExt: String = "",
	val isModified: Boolean = false,
)

@Immutable
@Entity(
	tableName = "custom_rules",
	indices = [
		Index(value = ["pattern", "matchMode", "isAllow", "appPackages"], unique = true),
		Index(value = ["isAllow", "isRoute"]),
	],
)
data class CustomRule(
	@PrimaryKey(autoGenerate = true) val id: Long = 0,
	val pattern: String,
	val matchMode: Int,
	val isAllow: Boolean,
	val isRoute: Boolean,
	val isEnabled: Boolean = true,
	val note: String = "",
	val createdAt: Long = System.currentTimeMillis(),
	val appPackages: String = "",
) {
	fun targetAppSet(): Set<String> {
		if (appPackages.isBlank())
			return emptySet()
		return appPackages.split(',')
			.map { it.trim() }
			.filter { it.isNotEmpty() }
			.toSet()
	}

	companion object {
		fun encodeAppPackages(pkgs: Collection<String>): String {
			return pkgs.asSequence()
				.map { it.trim() }
				.filter { it.isNotEmpty() && it != "System DNS" }
				.distinct()
				.sorted()
				.joinToString(",")
		}
	}
}

@Entity(tableName = "blocklist_sources")
data class BlocklistSource(
	@PrimaryKey val id: String,
	val title: String,
	val url: String,
	val category: String,
	val desc: String,
	val isHighlight: Boolean,
	val isEnabled: Boolean,
	val ruleCount: Int = 0,
	val routeRuleCount: Int = 0,
	val lastUpdated: Long = 0L,
	val lastError: String = "",
	val remoteEtag: String = "",
	val remoteLastModified: String = "",
	val hasUpdateAvailable: Boolean = false,
)

@Immutable
@Entity(
	tableName = "tracker_param_stats",
	indices = [
		Index(value = ["removedCount"]),
	],
)
data class TrackerParamStat(
	@PrimaryKey val paramName: String,
	val removedCount: Long,
	val lastHost: String,
	val lastSeen: Long,
)

@Immutable
@Entity(tableName = "traffic_totals")
data class TrafficTotalsEntity(
	@PrimaryKey val id: Int = 1,
	val totalRequests: Long = 0L,
	val totalBlocked: Long = 0L,
	val totalAllowed: Long = 0L,
	val totalCname: Long = 0L,
)

@Immutable
@Entity(tableName = "hourly_traffic_stats")
data class HourlyBucket(
	@PrimaryKey val hourEpoch: Long,
	val blockedCount: Long,
	val allowedCount: Long,
)

@Immutable
@Entity(
	tableName = "app_hourly_traffic_stats",
	primaryKeys = ["appPkg", "hourEpoch"],
	indices = [
		Index(value = ["hourEpoch"]),
	],
)
data class AppHourlyBucket(
	val appPkg: String,
	val hourEpoch: Long,
	val blockedCount: Long,
	val allowedCount: Long,
)

@Immutable
@Entity(
	tableName = "daily_traffic_stats",
	primaryKeys = ["dayEpoch", "appPkg"],
	indices = [
		Index(value = ["dayEpoch"]),
	],
)
data class DailyAppBucket(
	val dayEpoch: Long,
	val appPkg: String,
	val blockedCount: Long,
	val allowedCount: Long,
)

@Immutable
data class DailyBucket(
	val dayEpoch: Long,
	val blockedCount: Long,
	val allowedCount: Long,
)

@Immutable
@Entity(
	tableName = "app_traffic_stats",
	indices = [
		Index(value = ["totalHits"]),
	],
)
data class AppTrafficStatEntity(
	@PrimaryKey val appPkg: String,
	val totalHits: Long,
	val blockedHits: Long,
	val lastSeen: Long,
)

@Immutable
data class AppTrafficRow(
	val appPkg: String,
	val totalHits: Long,
	val blockedHits: Long,
	val uniqueDomains: Int,
)

@Immutable
data class DomainStatRow(
	val host: String,
	val totalHits: Long,
	val blockedHits: Long,
	val allowedHits: Long,
	val lastApp: String,
	val lastRule: String,
)

@Immutable
data class RuleSourceStatRow(
	val ruleSource: String,
	val blockedHits: Long,
	val uniqueTargets: Int,
)

data class PeriodTotals(
	val blockedCount: Long,
	val allowedCount: Long,
)

@Immutable
data class HttpsDomainGroup(
	val host: String,
	val routeCount: Int,
	val totalHits: Long,
	val blockedHits: Long,
	val lastSeen: Long,
	val lastApp: String,
)

data class TrafficSample(
	val target: String,
	val host: String,
	val proto: String,
	val isBlocked: Boolean,
	val isRoute: Boolean,
	val appPkg: String,
	val matchedRule: String,
	val ts: Long = System.currentTimeMillis(),
	val isCname: Boolean = proto == "CNAME",
	val contentType: String = "",
	val fileExt: String = "",
	val isModified: Boolean = false,
)

data class TrackerParamSample(
	val paramName: String,
	val host: String,
	val ts: Long = System.currentTimeMillis(),
)

data class AggBatchItem(
	val target: String,
	var isBlocked: Boolean,
	var isRoute: Boolean,
	var delta: Long,
	var blockedDelta: Long,
	var allowedDelta: Long,
	var cnameDelta: Long,
	var firstSeen: Long,
	var lastSeen: Long,
	var lastApp: String,
	var lastRule: String,
	var host: String = "",
	var contentType: String = "",
	var fileExt: String = "",
	var isModified: Boolean = false,
)

data class HourlyBatchItem(
	val hourEpoch: Long,
	var blockedDelta: Long,
	var allowedDelta: Long,
)

data class AppHourlyBatchItem(
	val appPkg: String,
	val hourEpoch: Long,
	var blockedDelta: Long,
	var allowedDelta: Long,
)

data class DailyBatchItem(
	val dayEpoch: Long,
	val appPkg: String,
	var blockedDelta: Long,
	var allowedDelta: Long,
)

data class AppBatchItem(
	val appPkg: String,
	var totalDelta: Long,
	var blockedDelta: Long,
	var lastSeen: Long,
)

data class ParamBatchItem(
	val paramName: String,
	var delta: Long,
	var lastHost: String,
	var lastSeen: Long,
)
