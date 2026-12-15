// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import kotlin.random.Random

fun main() {
    val defaults = (0 until 13).map { HomeSlot(it.toString(), x = it % 4, y = it / 4) }
    val random = Random(96)
    var grid = defaults
    repeat(1600) { i ->
        val w = i % 4 + 1
        val h = i / 4 % 4 + 1
        val tile = grid.random(random).copy(w = w, h = h, x = random.nextInt(5 - w), y = random.nextInt(13))
        grid = grid.place(tile)
        check(tile in grid && grid.map { it.id }.toSet().size == defaults.size)
        check(grid.all { a -> a.x >= 0 && a.x + a.w <= 4 && grid.none { b -> a != b && a.touches(b) } })
        check(decodeHome(encodeHome(grid), defaults) == grid)
    }
    check(decodeHome("1,4,4,1,0", defaults) == defaults)
    check(decodeHome("1,1,1,0,0;2,1,1,0,0", defaults) == defaults)
    check(decodeHome("", defaults).isEmpty())
    check(grid.dropLast(1).appendHomeTile(grid.last()).size == grid.size)
    println("PASS 1600 placements, 16 sizes, recovery and removal")
}
