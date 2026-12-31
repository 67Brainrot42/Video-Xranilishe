@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.video.storage

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.io.FileInputStream
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val categories = listOf("Все", "Видео", "Фильм", "Сериал", "Аниме", "Стрим", "Нарезка", "Клип")
    private val videos = ArrayList<Video>()
    private var filter = "Все"
    private lateinit var counter: TextView
    private lateinit var listHolder: LinearLayout

    private class Video(val uri: Uri, val name: String, val size: Long) {
        var category: String = "Видео"
        var compressed: Long = 0L
    }

    private val pickVideo = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            showCategoryDialog(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadState()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFFFFFFF.toInt())
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }

        root.addView(TextView(this).apply {
            text = "Видео-хранилище"
            textSize = 24f
            setTextColor(0xFF212121.toInt())
        })

        counter = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFF616161.toInt())
            setPadding(0, dp(6), 0, dp(6))
        }
        root.addView(counter)

        val chipsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (c in categories) {
            chipsRow.addView(Button(this).apply {
                text = c
                textSize = 12f
                isAllCaps = false
                setOnClickListener { filter = c; refresh() }
            })
        }
        root.addView(android.widget.HorizontalScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP)
            addView(chipsRow)
        })

        root.addView(Button(this).apply {
            text = "ДОБАВИТЬ ВИДЕО"
            textSize = 16f
            setBackgroundColor(0xFFE0E0E0.toInt())
            setTextColor(0xFF212121.toInt())
            setOnClickListener { pickVideo.launch(arrayOf("video/*")) }
        }, LinearLayout.LayoutParams(MATCH, WRAP))

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH, 0, 1f)
        }
        listHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(listHolder)
        root.addView(scroll)

        setContentView(root)
        refresh()
    }

    private fun refresh() {
        listHolder.removeAllViews()
        for (v in videos) {
            if (filter != "Все" && v.category != filter) continue
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(12), dp(12), dp(12))
                setBackgroundColor(0xFFF5F5F5.toInt())
                layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) }
            }
            row.addView(TextView(this).apply {
                text = v.name; textSize = 16f; setTextColor(0xFF212121.toInt())
            })
            row.addView(TextView(this).apply {
                textSize = 13f
                setTextColor(0xFF757575.toInt())
                text = v.category + " · " + mb(v.size) + " МБ" +
                    if (v.compressed > 0) " · сжато " + mb(v.compressed) + " МБ" else ""
            })
            row.setOnClickListener { showActionDialog(v) }
            row.setOnLongClickListener { confirmDelete(v); true }
            listHolder.addView(row)
        }
        val total = videos.sumOf { it.size }
        val comp = videos.sumOf { it.compressed }
        counter.text = "Всего: " + videos.size + " · занято " + mb(total) + " МБ" +
            (if (comp > 0) " · сжато " + mb(comp) + " МБ" else "")
    }

    private fun showCategoryDialog(uri: Uri) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        val dialog = AlertDialog.Builder(this).setView(box).create()
        for (c in categories.drop(1)) {
            box.addView(Button(this).apply {
                text = c
                setBackgroundColor(0xFF26A69A.toInt())
                setTextColor(0xFFFFFFFF.toInt())
                setOnClickListener { dialog.dismiss(); addVideo(uri, c) }
            }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
        }
        box.addView(Button(this).apply {
            text = "ОТМЕНА"
            setBackgroundColor(0xFF26A69A.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setOnClickListener { dialog.dismiss() }
        }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
        dialog.show()
    }

    private fun showActionDialog(v: Video) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        val dialog = AlertDialog.Builder(this).setView(box).create()
        box.addView(Button(this).apply {
            text = "СМОТРЕТЬ"
            setBackgroundColor(0xFF26A69A.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setOnClickListener { dialog.dismiss(); openPlayer(v) }
        }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
        box.addView(Button(this).apply {
            text = "СЖАТЬ И СОХРАНИТЬ"
            setBackgroundColor(0xFF26A69A.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setOnClickListener { dialog.dismiss(); compress(v) }
        }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
        box.addView(Button(this).apply {
            text = "ОТМЕНА"
            setBackgroundColor(0xFF26A69A.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setOnClickListener { dialog.dismiss() }
        }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
        dialog.show()
    }

    private fun addVideo(uri: Uri, category: String) {
        var name = "видео.mp4"
        var size = 0L
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                name = c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) ?: name
                size = c.getLong(c.getColumnIndexOrThrow(OpenableColumns.SIZE))
            }
        }
        val v = Video(uri, name, size)
        v.category = category
        videos.add(v)
        saveState()
        refresh()
    }

    private fun compress(v: Video) {
        Toast.makeText(this, "Сжимаю: " + v.name, Toast.LENGTH_SHORT).show()
        val tmp = File(cacheDir, "cmp_" + System.currentTimeMillis() + ".mp4")
        val edited = EditedMediaItem.Builder(MediaItem.fromUri(v.uri))
            .setEffects(Effects(emptyList(), listOf(Presentation.createForHeight(360))))
            .build()
        val transformer = Transformer.Builder(this)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    saveToDownloads(tmp, v)
                }
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    tmp.delete()
                    runOnUiThread {
                        Toast.makeText(this@MainActivity, "Ошибка сжатия", Toast.LENGTH_SHORT).show()
                    }
                }
            })
            .build()
        transformer.start(edited, tmp.absolutePath)
    }

    private fun saveToDownloads(tmp: File, v: Video) {
        try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "360_" + v.name)
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/Video-Khranilishche")
            }
            contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)?.let { outUri ->
                contentResolver.openOutputStream(outUri)?.use { os ->
                    FileInputStream(tmp).use { it.copyTo(os) }
                }
                v.compressed = tmp.length()
            }
        } catch (_: Exception) {
        } finally {
            tmp.delete()
            saveState()
            refresh()
            Toast.makeText(this, "Сжатие готово", Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirmDelete(v: Video) {
        AlertDialog.Builder(this)
            .setMessage("Удалить " + v.name + "?")
            .setPositiveButton("УДАЛИТЬ") { _, _ ->
                videos.remove(v)
                saveState()
                refresh()
            }
            .setNegativeButton("ОТМЕНА", null)
            .show()
    }

    private fun openPlayer(v: Video) {
        val i = Intent(this, PlayerActivity::class.java)
        i.putExtra("uri", v.uri.toString())
        i.putExtra("name", v.name)
        startActivity(i)
    }

    private fun saveState() {
        val sb = StringBuilder()
        for (v in videos) {
            sb.append(v.uri.toString()).append('\u0001').append(v.name).append('\u0001')
                .append(v.size).append('\u0001').append(v.category).append('\u0001')
                .append(v.compressed).append('\n')
        }
        getPreferences(Context.MODE_PRIVATE).edit().putString("videos", sb.toString()).apply()
    }

    private fun loadState() {
        val data = getPreferences(Context.MODE_PRIVATE).getString("videos", "") ?: ""
        for (line in data.split("\n")) {
            if (line.isEmpty()) continue
            val p = line.split("\u0001")
            if (p.size < 5) continue
            try {
                val v = Video(Uri.parse(p[0]), p[1], p[2].toLong())
                v.category = p[3]
                v.compressed = p[4].toLong()
                videos.add(v)
            } catch (_: Exception) {
            }
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun mb(b: Long): String = String.format(Locale.US, "%.1f", b / 1048576.0)

    companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
