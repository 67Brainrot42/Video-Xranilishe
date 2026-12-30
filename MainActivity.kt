package com.video.storage

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.Effects
import androidx.media3.common.MediaItem
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var tvStats: TextView
    private lateinit var container: LinearLayout

    private val handler = Handler(Looper.getMainLooper())
    private var progressDialog: AlertDialog? = null
    private var transformer: Transformer? = null
    private var done = false

    private val pickVideo =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) showAddDialog(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        tvStats = findViewById(R.id.tvStats)
        container = findViewById(R.id.container)
        findViewById<Button>(R.id.btnAdd).setOnClickListener {
            pickVideo.launch("video/*")
        }
    }

    override fun onResume() {
        super.onResume()
        refreshList()
    }

    private fun loadList(): MutableList<JSONObject> {
        val list = mutableListOf<JSONObject>()
        val f = File(filesDir, "meta.json")
        if (f.exists()) {
            try {
                val arr = JSONArray(f.readText())
                for (i in 0 until arr.length()) list.add(arr.getJSONObject(i))
            } catch (_: Exception) {
            }
        }
        return list
    }

    private fun saveList(list: List<JSONObject>) {
        val arr = JSONArray()
        for (v in list) arr.put(v)
        File(filesDir, "meta.json").writeText(arr.toString())
    }

    @SuppressLint("InflateParams")
    private fun refreshList() {
        val list = loadList()
        container.removeAllViews()

        if (list.isEmpty()) {
            tvStats.text = "Пока нет видео"
        } else {
            val total = list.sumOf { it.optLong("size", 0L) }
            tvStats.text = "Всего: ${list.size} · занято ${fmtSize(total)} — " +
                    "нажми, чтобы смотреть, удерживай — чтобы удалить"
        }

        for (v in list) {
            val item = layoutInflater.inflate(R.layout.item_video, container, false)
            val tvTitle = item.findViewById<TextView>(R.id.tvTitle)
            val tvSub = item.findViewById<TextView>(R.id.tvSub)
            val date = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
                .format(Date(v.optLong("date", 0L)))
            tvTitle.text = "${v.optString("category")} · Видео от $date · ${v.optString("name")}"
            tvSub.text = "${fmtSize(v.optLong("size", 0L))} · ${v.optString("res", "360p")}"
            item.setOnClickListener {
                val intent = Intent(this, PlayerActivity::class.java)
                intent.putExtra("id", v.optString("id"))
                startActivity(intent)
            }
            item.setOnLongClickListener {
                confirmDelete(v.optString("id"), v.optString("name"))
                true
            }
            container.addView(item)
        }
    }

    private fun fmtSize(bytes: Long): String {
        val mb = bytes / 1048576.0
        return String.format(Locale.US, "%.1f МБ", mb)
    }

    private fun confirmDelete(id: String, name: String) {
        AlertDialog.Builder(this)
            .setTitle("Удалить видео?")
            .setMessage(name)
            .setPositiveButton("УДАЛИТЬ") { _, _ ->
                File(filesDir, "video_$id.mp4").delete()
                val list = loadList()
                val iter = list.iterator()
                while (iter.hasNext()) {
                    if (iter.next().optString("id") == id) iter.remove()
                }
                saveList(list)
                refreshList()
            }
            .setNegativeButton("ОТМЕНА", null)
            .show()
    }

    private fun getDisplayName(uri: Uri): String {
        var name: String? = null
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) name = c.getString(idx)
                    }
                }
        } catch (_: Exception) {
        }
        if (name.isNullOrBlank()) name = "Видео"
        val dot = name!!.lastIndexOf('.')
        if (dot > 0) name = name!!.substring(0, dot)
        return name!!
    }

    @SuppressLint("InflateParams")
    private fun showAddDialog(uri: Uri) {
        val name = getDisplayName(uri)
        val view = layoutInflater.inflate(R.layout.dialog_add, null)
        val etAuthor = view.findViewById<EditText>(R.id.etAuthor)
        val spinner = view.findViewById<Spinner>(R.id.spCategory)
        spinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            resources.getStringArray(R.array.categories)
        ).also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }

        AlertDialog.Builder(this)
            .setTitle("О видео")
            .setView(view)
            .setPositiveButton("СЖАТЬ И СОХРАНИТЬ") { _, _ ->
                val author = etAuthor.text.toString().trim()
                val category = resources.getStringArray(R.array.categories)[spinner.selectedItemPosition]
                startCompress(uri, author, category, name)
            }
            .setNegativeButton("ОТМЕНА", null)
            .show()
    }

    private fun startCompress(uri: Uri, author: String, category: String, name: String) {
        val id = System.currentTimeMillis().toString()
        val outFile = File(filesDir, "video_$id.mp4")

        progressDialog = AlertDialog.Builder(this)
            .setTitle("Сжатие видео")
            .setMessage("0%")
            .setCancelable(false)
            .create()
        progressDialog!!.show()
        done = false

        val presentation = try {
            val mmr = android.media.MediaMetadataRetriever()
            mmr.setDataSource(this, uri)
            val w = mmr.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
            )?.toIntOrNull() ?: 1920
            val h = mmr.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
            )?.toIntOrNull() ?: 1080
            mmr.release()
            if (h >= w) Presentation.createForHeight(360) else Presentation.createForHeight(360)
        } catch (_: Exception) {
            Presentation.createForHeight(360)
        }

        val edited = EditedMediaItem.Builder(MediaItem.fromUri(uri))
            .setEffects(Effects(listOf(presentation), emptyList()))
            .build()

        val t = Transformer.Builder(this)
            .setListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    handler.post { finishCompress(id, outFile, name, author, category, "360p") }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    error: ExportException
                ) {
                    handler.post {
                        outFile.delete()
                        Thread {
                            copyFallback(uri, outFile)
                            handler.post {
                                finishCompress(id, outFile, name, author, category, resOf(outFile))
                            }
                        }.start()
                    }
                }
            })
            .build()
        transformer = t

        try {
            t.start(edited, outFile.absolutePath)
            pollProgress(t)
        } catch (_: Exception) {
            outFile.delete()
            Thread {
                copyFallback(uri, outFile)
                handler.post {
                    finishCompress(id, outFile, name, author, category, resOf(outFile))
                }
            }.start()
        }
    }

    private fun pollProgress(t: Transformer) {
        if (done) return
        val ph = ProgressHolder()
        val state = t.getProgress(ph)
        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
            progressDialog?.setMessage("${ph.progress}%")
        }
        handler.postDelayed({ pollProgress(t) }, 500)
    }

    private fun copyFallback(uri: Uri, outFile: File) {
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { input.copyTo(it) }
            }
        } catch (_: Exception) {
            outFile.delete()
        }
    }

    private fun resOf(file: File): String {
        return try {
            val mmr = android.media.MediaMetadataRetriever()
            mmr.setDataSource(file.absolutePath)
            val h = mmr.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
            )?.toIntOrNull()
            val w = mmr.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
            )?.toIntOrNull()
            mmr.release()
            if (h == null || w == null) "360p" else "${minOf(w, h)}p"
        } catch (_: Exception) {
            "360p"
        }
    }

    private fun finishCompress(
        id: String,
        outFile: File,
        name: String,
        author: String,
        category: String,
        res: String
    ) {
        if (done) return
        done = true
        progressDialog?.dismiss()
        progressDialog = null
        transformer = null

        if (!outFile.exists() || outFile.length() == 0L) {
            Toast.makeText(this, "Не удалось сохранить видео", Toast.LENGTH_LONG).show()
            refreshList()
            return
        }

        val obj = JSONObject()
        obj.put("id", id)
        obj.put("name", name)
        obj.put("author", author)
        obj.put("category", category)
        obj.put("date", System.currentTimeMillis())
        obj.put("size", outFile.length())
        obj.put("res", res)

        val list = loadList()
        list.add(0, obj)
        saveList(list)
        refreshList()
        Toast.makeText(this, "Готово", Toast.LENGTH_SHORT).show()
    }
}
