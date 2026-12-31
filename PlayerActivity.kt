package com.video.storage

import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import java.util.Locale

class PlayerActivity : AppCompatActivity() {

    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var seekBar: SeekBar
    private lateinit var playPause: Button
    private lateinit var speedButton: Button
    private val speeds = floatArrayOf(0.5f, 1.0f, 1.5f, 2.0f)
    private var speedIndex = 1
    private var isFullscreen = false
    private val handler = Handler(Looper.getMainLooper())

    private val tick = object : Runnable {
        override fun run() {
            if (::player.isInitialized) {
                val dur = player.duration.coerceAtLeast(0)
                if (dur > 0) {
                    val pos = player.currentPosition.coerceIn(0, dur).toInt()
                    if (!seekBar.isPressed) {
                        seekBar.max = dur.toInt()
                        seekBar.progress = pos
                    }
                }
            }
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF000000.toInt())
        }

        playerView = PlayerView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        }

        seekBar = SeekBar(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(12), dp(8), dp(12), 0) }
        }

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), dp(4), dp(8), dp(12))
            gravity = Gravity.CENTER
        }

        fun ctrlButton(label: String): Button {
            return Button(this).apply {
                text = label
                isAllCaps = false
                setBackgroundColor(0xFF26A69A.toInt())
                setTextColor(0xFFFFFFFF.toInt())
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                ).apply { setMargins(dp(3), 0, dp(3), 0) }
            }
        }

        val rew = ctrlButton("-10 с")
        playPause = ctrlButton("ПАУЗА")
        val fwd = ctrlButton("+10 с")
        speedButton = ctrlButton("1x")
        val full = ctrlButton("FULL")

        listOf(rew, playPause, fwd, speedButton, full).forEach { controls.addView(it) }

        root.addView(playerView)
        root.addView(seekBar)
        root.addView(controls)
        setContentView(root)

        val uri = intent.getStringExtra("uri")
        if (uri == null) {
            finish()
            return
        }

        player = ExoPlayer.Builder(this).build()
        playerView.player = player
        player.setMediaItem(MediaItem.fromUri(Uri.parse(uri)))
        player.prepare()
        player.playWhenReady = true

        playPause.setOnClickListener {
            if (player.isPlaying) {
                player.pause()
                playPause.text = "ПУСК"
            } else {
                player.play()
                playPause.text = "ПАУЗА"
            }
        }

        rew.setOnClickListener {
            player.seekTo((player.currentPosition - 10000).coerceAtLeast(0))
        }
        fwd.setOnClickListener {
            player.seekTo(player.currentPosition + 10000)
        }

        speedButton.setOnClickListener {
            speedIndex = (speedIndex + 1) % speeds.size
            player.playbackParameters = PlaybackParameters(speeds[speedIndex])
            speedButton.text = String.format(Locale.US, "%.1fx", speeds[speedIndex])
        }

        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser && ::player.isInitialized) {
                    player.seekTo(progress.toLong())
                }
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        full.setOnClickListener { toggleFullscreen() }

        handler.post(tick)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    @Suppress("DEPRECATION")
    private fun toggleFullscreen() {
        isFullscreen = !isFullscreen
        val decor = window.decorView
        if (isFullscreen) {
            decor.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        } else {
            decor.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(tick)
        if (::player.isInitialized) {
            player.release()
        }
    }
}
