// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import android.content.res.Resources
import io.qzxy.lite.preview.R
import kotlin.math.roundToInt

internal fun JumpSkin.atlas() = when (this) {
    JumpSkin.PAWN -> R.drawable.jump_pawn
    JumpSkin.ROBOT -> R.drawable.jump_robot
    JumpSkin.IVORY -> R.drawable.jump_ivory
}

internal fun JumpPlatform.model(time: Float): Int {
    if (kind == PlatformKind.TURNING) {
        val step = (angle(time)*8.276057f).roundToInt()%13
        return if (step==0) 25 else 40-step
    }
    if (kind != PlatformKind.PLAIN) return 19+kind.ordinal
    // Stable across frames, replays and movement. Never draw a square on a circular hit area.
    val index = (center.x.toBits()*31+center.z.toBits()).let { (it xor (it ushr 16)) and Int.MAX_VALUE }
    return if (round) 12+index%8 else index%12
}

internal class Models(res: Resources, quality: Int) {
    private val ids = intArrayOf(
        R.drawable.jump_pad_00,
        R.drawable.jump_pad_01,
        R.drawable.jump_pad_02,
        R.drawable.jump_pad_03,
        R.drawable.jump_pad_04,
        R.drawable.jump_pad_05,
        R.drawable.jump_pad_06,
        R.drawable.jump_pad_07,
        R.drawable.jump_pad_08,
        R.drawable.jump_pad_09,
        R.drawable.jump_pad_10,
        R.drawable.jump_pad_11,
        R.drawable.jump_pad_12,
        R.drawable.jump_pad_13,
        R.drawable.jump_pad_14,
        R.drawable.jump_pad_15,
        R.drawable.jump_pad_16,
        R.drawable.jump_pad_17,
        R.drawable.jump_pad_18,
        R.drawable.jump_pad_19,
        R.drawable.jump_pad_20,
        R.drawable.jump_pad_21,
        R.drawable.jump_pad_22,
        R.drawable.jump_pad_23,
        R.drawable.jump_pad_24,
        R.drawable.jump_pad_25,
        R.drawable.jump_pad_26,
        R.drawable.jump_pad_27,
        R.drawable.jump_pad_28,
        R.drawable.jump_pad_29,
        R.drawable.jump_pad_30,
        R.drawable.jump_pad_31,
        R.drawable.jump_pad_32,
        R.drawable.jump_pad_33,
        R.drawable.jump_pad_34,
        R.drawable.jump_pad_35,
        R.drawable.jump_pad_36,
        R.drawable.jump_pad_37,
        R.drawable.jump_pad_38,
        R.drawable.jump_pad_39,
    )
    val pads = Array(ids.size) { i ->
        res.decode(ids[i], when {
            quality==0 -> 4
            quality==1 || (i>27 && quality<3) -> 2
            else -> 1
        })
    }
    val flips = JumpSkin.catalog.associateWith {
        res.decode(when (it) {
            JumpSkin.PAWN -> R.drawable.jump_flip_pawn
            JumpSkin.IVORY -> R.drawable.jump_flip_ivory
            JumpSkin.ROBOT -> R.drawable.jump_flip_robot
        },
            if (quality == 0) 2 else 1)
    }
    val heroes = JumpSkin.catalog.associateWith { res.decode(it.atlas(), if (quality<2) 2 else 1) }
}
