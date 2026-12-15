// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

internal data class HomeSlot(
    val id: String, val w: Int = 1, val h: Int = 1,
    val x: Int = 0, val y: Int = 0,
) {
    fun touches(b: HomeSlot) =
        x < b.x + b.w && b.x < x + w && y < b.y + b.h && b.y < y + h
}

// The pointer owns its rectangle. Keep all unaffected anchors, then place displaced
// rectangles into the nearest available cells. Stable reading order breaks ties.
internal fun List<HomeSlot>.place(slot: HomeSlot): List<HomeSlot> {
    val (moving, fixed) = filterNot { it.id == slot.id }.partition { it.touches(slot) }
    val result = (fixed + slot).toMutableList()
    moving.forEach { item ->
        val bottom = result.maxOf { it.y + it.h }
        val best = (0..bottom).asSequence().flatMap { y ->
            (0..4 - item.w).asSequence().map { x -> item.copy(x = x, y = y) }
        }.filter { candidate -> result.none(candidate::touches) }
            .minByOrNull { kotlin.math.abs(it.x - item.x) + kotlin.math.abs(it.y - item.y) }
        result += requireNotNull(best)
    }
    return result.sortedBy { it.y * 4 + it.x }
}

internal fun List<HomeSlot>.appendHomeTile(tile: HomeSlot): List<HomeSlot> {
    val bottom = maxOfOrNull { it.y + it.h } ?: 0
    for (y in 0..bottom) for (x in 0..4 - tile.w) {
        val candidate = tile.copy(x = x, y = y)
        if (none(candidate::touches)) return place(candidate)
    }
    error("Invalid widget size")
}

internal fun encodeHome(items: List<HomeSlot>) =
    items.joinToString(";") { "${it.id},${it.w},${it.h},${it.x},${it.y}" }

internal fun decodeHome(raw: String?, defaults: List<HomeSlot>): List<HomeSlot> {
    if (raw == null) return defaults
    if (raw.isEmpty()) return emptyList()
    val result = mutableListOf<HomeSlot>()
    return runCatching {
        for (row in raw.split(';')) {
            val (id, w, h, x, y) = row.split(',')
            if (defaults.none { it.id == id }) continue
            val item = HomeSlot(id, w.toInt(), h.toInt(), x.toInt(), y.toInt())
            require(item.w in 1..4 && item.h in 1..4 && item.x in 0..4 - item.w && item.y in 0..80)
            require(result.none { it.id == id || it.touches(item) })
            result.add(item)
        }
        result.toList()
    }.getOrDefault(defaults)
}
