package dev.aura.launcher.data.model

import org.json.JSONArray
import org.json.JSONObject

/** One cell of the Home grid: a single app, or a folder of up to [FOLDER_MAX] apps. */
data class HomeCell(val packages: List<String>) {
    val isFolder: Boolean get() = packages.size > 1

    companion object {
        const val COLUMNS = 4
        const val ROWS = 5
        const val CELLS = COLUMNS * ROWS
        const val FOLDER_MAX = 4
    }
}

/**
 * Stores the Home grid as one JSON array, with null for empty cells. Stored in
 * DataStore, so the layout needs no database schema change.
 */
object HomeGridCodec {

    fun encode(cells: List<HomeCell?>): String {
        val array = JSONArray()
        cells.forEach { cell ->
            if (cell == null) array.put(JSONObject.NULL) else array.put(JSONArray(cell.packages))
        }
        return array.toString()
    }

    /** Corrupt or missing data yields an empty grid rather than a crash. */
    fun decode(raw: String): List<HomeCell?> {
        val out = MutableList<HomeCell?>(HomeCell.CELLS) { null }
        if (raw.isBlank()) return out
        return try {
            val array = JSONArray(raw)
            for (i in 0 until minOf(array.length(), HomeCell.CELLS)) {
                if (array.isNull(i)) continue
                val inner = array.getJSONArray(i)
                val packages = (0 until inner.length()).map { inner.getString(it) }
                if (packages.isNotEmpty()) out[i] = HomeCell(packages.take(HomeCell.FOLDER_MAX))
            }
            out
        } catch (e: Exception) {
            out
        }
    }
}
