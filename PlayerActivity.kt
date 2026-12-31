@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.video.storage

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import java.io.File

class PlayerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null
    private var speedIndex = 1
    private val speeds = floatArrayOf(0.5f, 1.0f, 1.5f, 2.0f)
    private var isFull = false
    private var speedBtn: Button? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val path = intent.getStringExtra("path") ?: ""
        val name = intent.getStringExtra("name") ?: "видео"
        if (path.isEmpty()) {
            finish()
            return
        }

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        setContentView(root, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val p = ExoPlayer.Builder(this).build()
        player = p

        val view = PlayerView(this).apply {
            this.player = p
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        root.addView(view, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        root.addView(TextView(this).apply {
            text = name
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(48, 32, 48, 8)
        }, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))

        fun mkBtn(text: String, onClick: () -> Unit): Button = Button(this).apply {
            this.text = text
            setBackgroundColor(Color.parseColor("#26A69A"))
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(8, 8, 8, 8)
            setOnClickListener { onClick() }
        }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#CC212121"))
        }
        bar.addView(mkBtn("ПЛЕЙ/ПАУЗА") { if (p.isPlaying) p.pause() else p.play() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f))
        bar.addView(mkBtn("-10 С") { p.seekTo(maxOf(0L, p.currentPosition - 10_000L)) },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(mkBtn("+10 С") { p.seekTo(p.currentPosition + 10_000L) },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val sb = mkBtn("x1.0") {
            speedIndex = (speedIndex + 1) % speeds.size
            p.setPlaybackSpeed(speeds[speedIndex])
            sb?.text = "x" + speeds[speedIndex].toString()
        }
        speedBtn = sb
        bar.addView(sb, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f))
        bar.addView(mkBtn("ЭКРАН") {
            isFull = !isFull
            requestedOrientation = if (isFull) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f))
        root.addView(bar, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))

        p.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
        p.prepare()
        p.playWhenReady = true
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Toast.makeText(this@PlayerActivity, "Не удалось открыть видео", Toast.LENGTH_SHORT).show()
            }
        })
    }

    override fun onDestroy() {
        super.onDestroy()
        player?.release()
        player = null
    }
}
