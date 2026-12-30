package com.video.storage

import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.PopupMenu
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.io.File

class PlayerActivity : AppCompatActivity() {

    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var btnCloseOverlay: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)

        val id = intent.getStringExtra("id")
        val file = if (id != null) File(filesDir, "video_$id.mp4") else null
        if (file == null || !file.exists()) {
            Toast.makeText(this, "Видео не найдено", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        playerView = findViewById(R.id.playerView)
        btnCloseOverlay = findViewById(R.id.btnCloseOverlay)

        player = ExoPlayer.Builder(this)
            .setSeekBackIncrementMs(5_000L)
            .setSeekForwardIncrementMs(15_000L)
            .build()
        playerView.player = player
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        player.prepare()
        player.playWhenReady = true

        playerView.setControllerVisibilityListener(
            PlayerView.ControllerVisibilityListener { visibility ->
                btnCloseOverlay.visibility =
                    if (visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }
        )

        playerView.findViewById<Button>(R.id.btnCloseBar)?.setOnClickListener { finish() }

        playerView.findViewById<ImageButton>(R.id.btnPrev)?.setOnClickListener {
            player.seekTo(0)
            player.play()
        }
        playerView.findViewById<ImageButton>(R.id.btnNext)?.setOnClickListener {
            player.seekTo(player.duration.coerceAtLeast(0))
            player.pause()
        }

        playerView.findViewById<ImageButton>(R.id.btnGear)?.setOnClickListener { anchor ->
            val menu = PopupMenu(this, anchor)
            val speeds = floatArrayOf(0.5f, 1f, 1.5f, 2f)
            for (i in speeds.indices) menu.menu.add(0, i, i, "${speeds[i]}x")
            menu.setOnMenuItemClickListener { item ->
                player.setPlaybackSpeed(speeds[item.itemId])
                true
            }
            menu.show()
        }

        playerView.setFullscreenButtonClickListener { fullScreen ->
            requestedOrientation =
                if (fullScreen) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        }

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    player.seekTo(0)
                    player.playWhenReady = true
                }
            }
        })
    }

    override fun onStop() {
        super.onStop()
        if (::player.isInitialized) player.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::playerView.isInitialized) playerView.player = null
        if (::player.isInitialized) player.release()
    }
}
