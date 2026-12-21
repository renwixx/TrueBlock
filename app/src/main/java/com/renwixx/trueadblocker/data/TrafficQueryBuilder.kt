package com.renwixx.trueadblocker.data

import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery

// Centralizes dynamic WHERE predicates so SQLite can leverage composite indices instead of (:param = '' OR col = :param) scans
internal object TrafficQueryBuilder {
	fun buildAggPageQuery(
		q: String,
		blockFilter: Int,
		routeMode: Int,
		appPkg: String,
		typeFilter: String,
		customExt: String,
		hostFilter: String,
		isTopSort: Boolean,
		limit: Int,
		offset: Int,
	): SupportSQLiteQuery {
		val clauses = ArrayList<String>(6)
		val args = ArrayList<Any>(8)

		appendBlockFilter(clauses, args, blockFilter)
		if (routeMode == 0 || routeMode == 1) {
			clauses.add("isRoute = ?")
			args.add(routeMode)
		}
		if (appPkg.isNotEmpty()) {
			clauses.add("lastApp = ?")
			args.add(appPkg)
		}
		if (hostFilter.isNotEmpty()) {
			clauses.add("host = ?")
			args.add(hostFilter)
		}
		appendTypeFilter(clauses, args, typeFilter, customExt)
		if (q.isNotEmpty()) {
			clauses.add("target LIKE ? ESCAPE '\\'")
			args.add("%$q%")
		}

		val sb = StringBuilder("SELECT * FROM traffic_agg")
		if (clauses.isNotEmpty())
			sb.append(" WHERE ").append(clauses.joinToString(" AND "))
		sb.append(if (isTopSort) " ORDER BY hitCount DESC, lastSeen DESC" else " ORDER BY lastSeen DESC")
		sb.append(" LIMIT ? OFFSET ?")
		args.add(limit)
		args.add(offset)

		return SimpleSQLiteQuery(sb.toString(), args.toTypedArray())
	}

	fun buildHttpsDomainsQuery(
		q: String,
		blockFilter: Int,
		appPkg: String,
		typeFilter: String,
		customExt: String,
		isTopSort: Boolean,
		limit: Int,
		offset: Int,
	): SupportSQLiteQuery {
		val clauses = ArrayList<String>(6)
		val args = ArrayList<Any>(8)

		clauses.add("isRoute = 1")
		clauses.add("host != ''")
		appendBlockFilter(clauses, args, blockFilter)
		if (appPkg.isNotEmpty()) {
			clauses.add("lastApp = ?")
			args.add(appPkg)
		}
		appendTypeFilter(clauses, args, typeFilter, customExt)
		if (q.isNotEmpty()) {
			clauses.add("target LIKE ? ESCAPE '\\'")
			args.add("%$q%")
		}

		val orderBy = if (isTopSort) "SUM(hitCount) DESC" else "MAX(lastSeen) DESC"
		val sql = """
			SELECT
				host AS host,
				COUNT(*) AS routeCount,
				SUM(hitCount) AS totalHits,
				SUM(blockedHits) AS blockedHits,
				MAX(lastSeen) AS lastSeen,
				MAX(lastApp) AS lastApp
			FROM traffic_agg
			WHERE ${clauses.joinToString(" AND ")}
			GROUP BY host
			ORDER BY $orderBy
			LIMIT ? OFFSET ?
		""".trimIndent()
		args.add(limit)
		args.add(offset)

		return SimpleSQLiteQuery(sql, args.toTypedArray())
	}

	fun buildRawPageQuery(
		q: String,
		blockFilter: Int,
		isRoutesOnly: Int,
		appPkg: String,
		typeFilter: String,
		customExt: String,
		maxId: Long,
		limit: Int,
		offset: Int,
	): SupportSQLiteQuery {
		val clauses = ArrayList<String>(6)
		val args = ArrayList<Any>(9)

		clauses.add("id <= ?")
		args.add(maxId)
		appendBlockFilter(clauses, args, blockFilter)
		if (isRoutesOnly != 0)
			clauses.add("target LIKE '%/%'")
		if (appPkg.isNotEmpty()) {
			clauses.add("appPkg = ?")
			args.add(appPkg)
		}
		appendTypeFilter(clauses, args, typeFilter, customExt)
		if (q.isNotEmpty()) {
			clauses.add("(target LIKE ? ESCAPE '\\' OR appPkg LIKE ? ESCAPE '\\')")
			val pattern = "%$q%"
			args.add(pattern)
			args.add(pattern)
		}

		val sql = "SELECT * FROM traffic_raw WHERE ${clauses.joinToString(" AND ")} ORDER BY id DESC LIMIT ? OFFSET ?"
		args.add(limit)
		args.add(offset)

		return SimpleSQLiteQuery(sql, args.toTypedArray())
	}

	private fun appendBlockFilter(clauses: MutableList<String>, args: MutableList<Any>, blockFilter: Int) {
		when (blockFilter) {
			0, 1 -> {
				clauses.add("isBlocked = ?")
				args.add(blockFilter)
			}
			2 -> clauses.add("isBlocked = 0 AND isModified = 1")
		}
	}

	private fun appendTypeFilter(
		clauses: MutableList<String>,
		args: MutableList<Any>,
		typeFilter: String,
		customExt: String,
	) {
		when (typeFilter) {
			"image", "video", "audio" -> {
				clauses.add("contentType = ?")
				args.add(typeFilter)
			}
			"default" -> clauses.add("(contentType = 'default' OR (contentType = '' AND fileExt = ''))")
			"file" -> {
				if (customExt.isEmpty()) {
					clauses.add("contentType = 'file'")
				} else {
					clauses.add("(fileExt = ? OR lower(target) LIKE ? ESCAPE '\\')")
					args.add(customExt)
					args.add("%.$customExt%")
				}
			}
		}
	}
}
