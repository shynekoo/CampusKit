// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview.jump

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import io.qzxy.lite.preview.R

internal class JumpAudio(context: Context) {
    private val ready = mutableSetOf<Int>()
    private val pool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build())
        .build().also { sound ->
            sound.setOnLoadCompleteListener { _, sample, status ->
                if (status == 0) ready.add(sample)
            }
        }
    private val charge = pool.load(context, R.raw.jump_sound_charge, 1)
    private val robotCharge = pool.load(context, R.raw.jump_sound_robot_charge, 1)
    private val land = pool.load(context, R.raw.jump_sound_land, 1)
    private val center = pool.load(context, R.raw.jump_sound_center, 1)
    private val bonus = pool.load(context, R.raw.jump_sound_bonus, 1)
    private val fall = pool.load(context, R.raw.jump_sound_fall, 1)
    private val end = pool.load(context, R.raw.jump_sound_end, 1)
    private val scale = floatArrayOf(1f, 9f/8f, 5f/4f, 4f/3f, 3f/2f, 5f/3f, 15f/8f, 2f)
    private val effects = IntArray(3)
    private var effectSlot = 0
    private var chargeStream = 0

    fun updateCharge(holding: Boolean, skin: JumpSkin) {
        val sample = if (skin == JumpSkin.ROBOT) robotCharge else charge
        if (!holding) {
            stopCharge()
        } else if (chargeStream == 0 && sample in ready) {
            // Keep the handle through the entire hold, including after the sweep ends.
            chargeStream = pool.play(sample, .50f, .50f, 1, 0, 1f)
        }
    }

    fun landed(contact: JumpContact, streak: Int) {
        if (contact.centered) play(center, .72f, scale[(streak-1).coerceIn(0, scale.lastIndex)])
        else play(land, .60f)
        if (contact.platform.bonus > 0 || contact.platform.kind == PlatformKind.PORTAL) play(bonus, .34f)
    }

    fun falling() = play(fall, .60f)
    fun finished() = play(end, .60f)

    fun stopCharge() {
        if (chargeStream != 0) pool.stop(chargeStream)
        chargeStream = 0
    }

    fun stopAll() {
        stopCharge()
        effects.forEach { if (it != 0) pool.stop(it) }
        effects.fill(0)
    }

    fun close() {
        stopAll()
        pool.release()
    }

    private fun play(sample: Int, volume: Float, rate: Float = 1f) {
        if (sample !in ready) return
        val previous = effects[effectSlot]
        if (previous != 0) pool.stop(previous)
        effects[effectSlot] = pool.play(sample, volume, volume, 1, 0, rate)
        effectSlot = (effectSlot + 1) % effects.size
    }
}
