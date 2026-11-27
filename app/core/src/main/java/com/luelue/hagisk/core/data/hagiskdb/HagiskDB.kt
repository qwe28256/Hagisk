package com.luelue.hagisk.core.data.hagiskdb

import com.luelue.hagisk.core.utils.RootSh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

open class HagiskDB {

    class Literal(
        val str: String
    )

    // One-shot root call per query. Bounded timeout keeps a missing daemon from
    // blocking the caller forever (the tab loaders run these on worker threads).
    private suspend fun raw(query: String): List<String> =
        withContext(Dispatchers.IO) {
            RootSh.exec("hagisk --sqlite '$query'", 5_000).out
        }

    suspend fun <R> exec(
        query: String,
        mapper: (Map<String, String>) -> R
    ): List<R> {
        return raw(query).map { line ->
            line.split("\\|".toRegex())
                .map { it.split("=", limit = 2) }
                .filter { it.size == 2 }
                .associate { it[0] to it[1] }
                .let(mapper)
        }
    }

    suspend fun exec(query: String) {
        raw(query)
    }

    fun Map<String, Any>.toQuery(): String {
        val keys = this.keys.joinToString(",")
        val values = this.values.joinToString(",") {
            when (it) {
                is Boolean -> if (it) "1" else "0"
                is Number -> it.toString()
                is Literal -> it.str
                else -> "\"$it\""
            }
        }
        return "($keys) VALUES($values)"
    }

    object Table {
        const val POLICY = "policies"
        const val SETTINGS = "settings"
        const val STRINGS = "strings"
    }
}
