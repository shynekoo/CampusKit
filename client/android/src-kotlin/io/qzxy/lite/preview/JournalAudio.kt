// SPDX-License-Identifier: MPL-2.0
package io.qzxy.lite.preview

import android.app.Activity
import android.media.*
import androidx.lifecycle.*

internal class JournalAudio(private val page:Activity):LifecycleEventObserver {
    private val manager=page.getSystemService(AudioManager::class.java)
    private var player:MediaPlayer?=null
    private var enabled=false
    private var fx=false
    private var focused=false
    private val attrs=AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val focus=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs)
        .setOnAudioFocusChangeListener {
            focused=it==AudioManager.AUDIOFOCUS_GAIN
            if(focused && audible()) player?.start() else player?.pause()
        }.build()
    private val owner=page.window.decorView.findViewTreeLifecycleOwner()
    private fun audible()=manager.ringerMode==AudioManager.RINGER_MODE_NORMAL && manager.getStreamVolume(AudioManager.STREAM_MUSIC)>0
    fun attach(music:Boolean,sound:Boolean) {
        enabled=music
        fx=sound
        owner?.lifecycle?.addObserver(this)
    }
    override fun onStateChanged(source:LifecycleOwner,event:Lifecycle.Event) {
        if(event==Lifecycle.Event.ON_RESUME && enabled && audible()) {
            focused=manager.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            if(focused) {
                if(player==null) player=MediaPlayer.create(page,R.raw.journal_loop)?.apply { isLooping=true;setVolume(.24f,.24f) }
                player?.start()
            }
        } else if(event==Lifecycle.Event.ON_PAUSE) {
            player?.pause()
            if(focused) manager.abandonAudioFocusRequest(focus)
            focused=false
        }
    }
    fun chime() {
        if(fx && audible()) manager.playSoundEffect(AudioManager.FX_KEY_CLICK,.25f)
    }
    fun close() {
        owner?.lifecycle?.removeObserver(this)
        player?.release()
        player=null
        manager.abandonAudioFocusRequest(focus)
        focused=false
    }
}
