package com.video.storage

import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.Effects
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.TransformationRequest
import androidx.media3.transformer.Transformer
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class MainActivity : AppCompatActivity() {

    private val categories = listOf(
        "Видео", "Фильм", "Сериал", "Аниме", "Стрим", "Нарезка", "Клип"
    )
    private val items = mutableListOf<VideoItem>()
    private lateinit var adapter: VideoAdapter
    private lateinit var statsView: TextView
    private lateinit var prefs: SharedPreferences
    private var pendingUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("video_storage", MODE_PRIVATE)
        loadItems()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }

        val title = TextView(this).apply {
            text = "Видео-Хранилище"
            textSize = 22f
            setTextColor(0xFF212121.toInt())
            setTypeface(typeface, Typeface.BOLD)
        }

        statsView = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFF616161.toInt())
            setPadding(0, dp(4), 0, dp(8))
        }

        val recycler = RecyclerView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        adapter = VideoAdapter()
        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = adapter

        val addBtn = Button(this).apply {
            text = "ДОБАВИТЬ ВИДЕО"
            isAllCaps = false
            setBackgroundColor(0xFFE0E0E0.toInt())
            setTextColor(0xFF212121.toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
            setOnClickListener { pickVideo.launch(arrayOf("video/*")) }
        }

        root.addView(title)
        root.addView(statsView)
        root.addView(recycler)
        root.addView(addBtn)
        setContentView(root)

        refreshStats()
    }

    private val pickVideo = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: SecurityException) {
            }
            pendingUri = uri
            showCategoryDialog(null)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun showCategoryDialog(item: VideoItem?) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
        var dialog: AlertDialog? = null

        fun tealButton(label: String, action: () -> Unit): Button {
            return Button(this).apply {
                text = label
                isAllCaps = false
                setBackgroundColor(0xFF26A69A.toInt())
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                setOnClickListener {
                    dialog?.dismiss()
                    action()
                }
            }
        }

        categories.forEach { cat ->
            layout.addView(tealButton(cat) {
                if (item == null) {
                    val uri = pendingUri
                    if (uri != null) {
                        pendingUri = null
                        addItem(uri, cat)
                    }
                } else {
                    item.category = cat
                    saveItems()
                    adapter.notifyDataSetChanged()
                    refreshStats()
                }
            })
        }

        val cancel = Button(this).apply {
            text = "ОТМЕНА"
            isAllCaps = false
            setBackgroundColor(0xFFE0E0E0.toInt())
            setTextColor(0xFF212121.toInt())
            setOnClickListener { dialog?.dismiss() }
        }
        layout.addView(cancel)

        dialog = AlertDialog.Builder(this)
            .setTitle(if (item == null) "Категория для нового видео" else "Изменить категорию")
            .setView(layout)
            .create()
        dialog.show()
    }

    private fun showItemDialog(item: VideoItem) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
        var dialog: AlertDialog? = null

        fun tealButton(label: String, action: () -> Unit): Button {
            return Button(this).apply {
                text = label
                isAllCaps = false
                setBackgroundColor(0xFF26A69A.toInt())
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                setOnClickListener {
                    dialog?.dismiss()
                    action()
                }
            }
        }

        layout.addView(tealButton("Смотреть") {
            val path = item.compressedPath ?: item.uri
            val i = Intent(this, PlayerActivity::class.java)
            i.putExtra("uri", path)
            startActivity(i)
        })

        layout.addView(tealButton("Изменить категорию") {
            showCategoryDialog(item)
        })

        if (item.compressedPath == null) {
            layout.addView(tealButton("Сжать и сохранить (360p)") { compress(item) })
        } else {
            layout.addView(tealButton("Показать путь сжатой копии") {
                Toast.makeText(this, item.compressedPath, Toast.LENGTH_LONG).show()
            })
        }

        layout.addView(tealButton("Удалить из списка") {
            if (item.compressedPath != null) {
                File(item.compressedPath!!).delete()
            }
            items.remove(item)
            saveItems()
            adapter.notifyDataSetChanged()
            refreshStats()
        })

        val cancel = Button(this).apply {
            text = "ОТМЕНА"
            isAllCaps = false
            setBackgroundColor(0xFFE0E0E0.toInt())
            setTextColor(0xFF212121.toInt())
            setOnClickListener { dialog?.dismiss() }
        }
        layout.addView(cancel)

        dialog = AlertDialog.Builder(this)
            .setTitle(item.name)
            .setView(layout)
            .create()
        dialog.show()
    }

    private fun addItem(uri: Uri, category: String) {
        val name = queryName(uri)
        val size = querySize(uri)
        items.add(VideoItem(uri.toString(), name, category, size, null, 0L))
        saveItems()
        adapter.notifyDataSetChanged()
        refreshStats()
    }

    private fun queryName(uri: Uri): String {
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) {
                return c.getString(idx) ?: "video.mp4"
            }
        }
        return "video.mp4"
    }

    private fun querySize(uri: Uri): Long {
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.SIZE)
            if (idx >= 0 && c.moveToFirst() && !c.isNull(idx)) {
                return c.getLong(idx)
            }
        }
        return 0L
    }

    private fun compress(item: VideoItem) {
        val dir = File(getExternalFilesDir(null), "compressed")
        dir.mkdirs()
        val base = item.name.substringBeforeLast('.', "video")
        val out = File(dir, base + "_360.mp4")
        if (out.exists()) out.delete()

        Toast.makeText(this, "Начинаю сжатие: " + item.name, Toast.LENGTH_SHORT).show()

        val audioEffects: List<AudioProcessor> = emptyList()
        val videoEffects = listOf<androidx.media3.common.Effect>(
            Presentation.createForHeight(360)
        )

        val transformer = Transformer.Builder(this)
            .setTransformationRequest(
                TransformationRequest.Builder()
                    .setEffects(Effects(audioEffects, videoEffects))
                    .build()
            )
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    item.compressedPath = out.absolutePath
                    item.compressedBytes = out.length()
                    saveItems()
                    refreshStats()
                    runOnUiThread {
                        Toast.makeText(
                            this@MainActivity,
                            "Готово: " + out.absolutePath,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    error: ExportException
                ) {
                    runOnUiThread {
                        Toast.makeText(
                            this@MainActivity,
                            "Ошибка сжатия: " + error.errorCodeName,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            })
            .build()
        transformer.startTransformation(MediaItem.fromUri(item.uri), out.absolutePath)
    }

    private fun refreshStats() {
        val totalMb = items.sumOf { it.sizeBytes } / (1024.0 * 1024.0)
        val compressedMb = items.sumOf { it.compressedBytes } / (1024.0 * 1024.0)
        statsView.text = "Всего: " + items.size +
                " · занято " + String.format(java.util.Locale.US, "%.1f", totalMb) + " МБ" +
                " · сжато " + String.format(java.util.Locale.US, "%.1f", compressedMb) + " МБ"
    }

    private fun saveItems() {
        val arr = JSONArray()
        items.forEach { item ->
            val o = JSONObject()
            o.put("uri", item.uri)
            o.put("name", item.name)
            o.put("category", item.category)
            o.put("size", item.sizeBytes)
            o.put("compressed", item.compressedPath ?: "")
            o.put("compressedSize", item.compressedBytes)
            arr.put(o)
        }
        prefs.edit().putString("items", arr.toString()).apply()
    }

    private fun loadItems() {
        items.clear()
        val raw = prefs.getString("items", null) ?: return
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val path = o.optString("compressed", "")
                var real = 0L
                if (path.isNotEmpty() && File(path).exists()) {
                    real = File(path).length()
                }
                items.add(
                    VideoItem(
                        o.getString("uri"),
                        o.getString("name"),
                        o.optString("category", "Видео"),
                        o.optLong("size", 0L),
                        if (real > 0) path else null,
                        real
                    )
                )
            }
        } catch (e: Exception) {
        }
    }

    data class VideoItem(
        val uri: String,
        val name: String,
        var category: String,
        var sizeBytes: Long,
        var compressedPath: String?,
        var compressedBytes: Long
    )

    inner class VideoAdapter : RecyclerView.Adapter<VideoAdapter.Holder>() {

        class Holder(
            val row: LinearLayout,
            val name: TextView,
            val sub: TextView
        ) : RecyclerView.ViewHolder(row)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val row = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(8), dp(8), dp(8), dp(8))
            }
            val name = TextView(this@MainActivity).apply {
                textSize = 16f
                setTextColor(0xFF212121.toInt())
                setTypeface(typeface, Typeface.BOLD)
            }
            val sub = TextView(this@MainActivity).apply {
                textSize = 13f
                setTextColor(0xFF616161.toInt())
            }
            row.addView(name)
            row.addView(sub)
            return Holder(row, name, sub)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            holder.name.text = item.name
            val size = String.format(
                java.util.Locale.US, "%.1f", item.sizeBytes / (1024.0 * 1024.0)
            )
            var sub = "Категория: " + item.category + " · " + size + " МБ"
            if (item.compressedBytes > 0) {
                sub += " · сжато: " + String.format(
                    java.util.Locale.US, "%.1f", item.compressedBytes / (1024.0 * 1024.0)
                ) + " МБ"
            }
            holder.sub.text = sub
            holder.row.setOnClickListener { showItemDialog(item) }
        }

        override fun getItemCount(): Int = items.size
    }
}
