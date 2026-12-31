@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.video.storage

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.Effects
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private class Vid(val name: String, val path: String, val category: String,
                      val sizeMb: Double, val compressedMb: Double)

    private val cats = listOf("Все", "Видео", "Фильм", "Сериал", "Аниме", "Стрим", "Нарезка", "Клип")
    private val teal = Color.parseColor("#26A69A")
    private val dark = Color.parseColor("#212121")
    private val gray = Color.parseColor("#616161")

    private val items = mutableListOf<Vid>()
    private var activeCat = "Все"

    private var pendingUri: Uri? = null
    private var pendingName = ""
    private var pendingSizeMb = 0.0
    private var categoryDialog: AlertDialog? = null

    private lateinit var listBox: LinearLayout
    private lateinit var counterView: TextView
    private lateinit var statusView: TextView
    private lateinit var addBtn: Button
    private val catViews = mutableListOf<TextView>()

    private val pickVideo = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingUri = uri
            pendingName = queryName(uri)
            pendingSizeMb = querySizeMb(uri)
            showCategoryDialog()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadSaved()
        buildUi()
    }

    private fun pad(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
        }
        setContentView(root, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        root.addView(TextView(this).apply {
            text = "Видео-Хранилище"
            textSize = 22f
            setTextColor(dark)
            setPadding(pad(16), pad(20), pad(16), pad(4))
        })

        counterView = TextView(this).apply {
            textSize = 14f
            setTextColor(gray)
            setPadding(pad(16), 0, pad(16), pad(6))
        }
        root.addView(counterView)

        val chipsScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val chips = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(pad(12), pad(2), pad(12), pad(6))
        }
        cats.forEach { c ->
            val chip = TextView(this).apply {
                text = c
                textSize = 14f
                setPadding(pad(14), pad(8), pad(14), pad(8))
                setOnClickListener {
                    activeCat = c
                    refreshChips()
                    refreshList()
                }
            }
            catViews.add(chip)
            chips.addView(chip)
        }
        chipsScroll.addView(chips)
        root.addView(chipsScroll)

        statusView = TextView(this).apply {
            textSize = 13f
            setTextColor(teal)
            setPadding(pad(16), 0, pad(16), pad(6))
        }
        root.addView(statusView)

        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this)
        scroll.addView(listBox, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        addBtn = Button(this).apply {
            text = "ДОБАВИТЬ ВИДЕО"
            setBackgroundColor(Color.parseColor("#E0E0E0"))
            setTextColor(dark)
            setOnClickListener { pickVideo.launch(arrayOf("video/*")) }
        }
        val addLp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        addLp.setMargins(pad(12), pad(8), pad(12), pad(12))
        root.addView(addBtn, addLp)

        refreshChips()
        refreshList()
    }

    private fun refreshChips() {
        catViews.forEach { chip ->
            val active = chip.text == activeCat
            val bg = GradientDrawable()
            bg.setColor(if (active) teal else Color.parseColor("#F0F0F0"))
            bg.cornerRadius = pad(16).toFloat()
            chip.background = bg
            chip.setTextColor(if (active) Color.WHITE else dark)
        }
    }

    private fun refreshList() {
        listBox.removeAllViews()
        items.filter { activeCat == "Все" || it.category == activeCat }.forEach { v ->
            val row = TextView(this).apply {
                text = v.name + "\n" + v.category + " · " + fmt(v.sizeMb) + " МБ · сжато " + fmt(v.compressedMb) + " МБ"
                textSize = 15f
                setTextColor(dark)
                setPadding(pad(16), pad(12), pad(16), pad(12))
                setOnClickListener {
                    val intent = Intent(this@MainActivity, PlayerActivity::class.java)
                    intent.putExtra("path", v.path)
                    intent.putExtra("name", v.name)
                    startActivity(intent)
                }
                setOnLongClickListener { confirmDelete(v); true }
            }
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            listBox.addView(row, lp)
        }
        updateCounter()
    }

    private fun updateCounter() {
        val total = items.sumOf { it.sizeMb }
        val comp = items.sumOf { it.compressedMb }
        counterView.text = "Всего: " + items.size + " · занято " + fmt(total) + " МБ · сжато " + fmt(comp) + " МБ"
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%.1f", v)

    private fun showCategoryDialog() {
        var chosen: String? = null
        val rows = mutableListOf<TextView>()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
        }
        box.addView(TextView(this).apply {
            text = "Куда добавить «" + pendingName + "»?"
            textSize = 16f
            setTextColor(dark)
            setPadding(pad(20), pad(16), pad(20), pad(6))
        })
        cats.drop(1).forEach { c ->
            val row = TextView(this).apply {
                text = c
                textSize = 16f
                setPadding(pad(20), pad(12), pad(20), pad(12))
                setOnClickListener {
                    chosen = c
                    rows.forEach { r ->
                        val sel = r.text == chosen
                        val bg = GradientDrawable()
                        bg.setColor(if (sel) teal else Color.parseColor("#F0F0F0"))
                        bg.cornerRadius = pad(8).toFloat()
                        r.background = bg
                        r.setTextColor(if (sel) Color.WHITE else dark)
                    }
                }
            }
            rows.add(row)
            box.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also {
                it.setMargins(pad(12), pad(2), pad(12), pad(2))
            })
        }
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(pad(12), pad(10), pad(12), pad(6))
        }
        val okBtn = Button(this).apply {
            text = "СЖАТЬ И СОХРАНИТЬ"
            setBackgroundColor(teal)
            setTextColor(Color.WHITE)
            textSize = 12f
            setOnClickListener {
                val cat = chosen
                if (cat == null) {
                    Toast.makeText(this@MainActivity, "Сначала выберите категорию", Toast.LENGTH_SHORT).show()
                } else {
                    categoryDialog?.dismiss()
                    startCompression(cat)
                }
            }
        }
        val noBtn = Button(this).apply {
            text = "ОТМЕНА"
            setBackgroundColor(teal)
            setTextColor(Color.WHITE)
            textSize = 12f
            setOnClickListener { categoryDialog?.dismiss() }
        }
        btnRow.addView(noBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also {
            it.setMargins(pad(4), 0, pad(4), 0)
        })
        btnRow.addView(okBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f).also {
            it.setMargins(pad(4), 0, pad(4), 0)
        })
        box.addView(btnRow, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        categoryDialog = AlertDialog.Builder(this).setView(box).create()
        categoryDialog?.show()
    }

    private fun startCompression(category: String) {
        val uri = pendingUri ?: return
        statusView.text = "Сжимаю «" + pendingName + "»…"
        addBtn.isEnabled = false
        val outDir = File(filesDir, "videos").apply { mkdirs() }
        val outFile = File(outDir, "vid_" + System.currentTimeMillis() + ".mp4")
        val effects = Effects(emptyList(), listOf(Presentation.createForHeight(360)))
        val edited = EditedMediaItem.Builder(MediaItem.fromUri(uri))
            .setEffects(effects)
            .build()
        val transformer = Transformer.Builder(this)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    runOnUiThread { finishCompression(outFile, category, true, null) }
                }
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    runOnUiThread { finishCompression(outFile, category, false, exportException) }
                }
            })
            .build()
        transformer.start(edited, outFile.absolutePath)
    }

    private fun finishCompression(outFile: File, category: String, ok: Boolean, err: Exception?) {
        addBtn.isEnabled = true
        if (ok) {
            val compressedMb = outFile.length() / 1048576.0
            items.add(Vid(pendingName, outFile.absolutePath, category, pendingSizeMb, compressedMb))
            saveAll()
            refreshList()
            statusView.text = "Готово: " + pendingName + " сжато до " + fmt(compressedMb) + " МБ"
        } else {
            outFile.delete()
            statusView.text = "Не удалось сжать видео"
            Toast.makeText(this, "Ошибка сжатия: " + (err?.message ?: "неизвестная"), Toast.LENGTH_LONG).show()
        }
    }

    private fun confirmDelete(v: Vid) {
        val dlg = AlertDialog.Builder(this)
        dlg.setMessage("Удалить «" + v.name + "»?")
            .setPositiveButton("УДАЛИТЬ") { _, _ ->
                File(v.path).delete()
                items.remove(v)
                saveAll()
                refreshList()
            }
            .setNegativeButton("ОТМЕНА", null)
            .show()
    }

    private fun queryName(uri: Uri): String {
        var name = "видео"
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) name = c.getString(0)
        }
        return name
    }

    private fun querySizeMb(uri: Uri): Double {
        var size = 0L
        contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) size = c.getLong(0)
        }
        return size / 1048576.0
    }

    private fun saveAll() {
        val arr = JSONArray()
        items.forEach { v ->
            val o = JSONObject()
            o.put("name", v.name)
            o.put("path", v.path)
            o.put("category", v.category)
            o.put("sizeMb", v.sizeMb)
            o.put("compressedMb", v.compressedMb)
            arr.put(o)
        }
        getSharedPreferences("videos", Context.MODE_PRIVATE)
            .edit().putString("data", arr.toString()).apply()
    }

    private fun loadSaved() {
        items.clear()
        val raw = getSharedPreferences("videos", Context.MODE_PRIVATE).getString("data", null) ?: return
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                items.add(Vid(o.getString("name"), o.getString("path"), o.getString("category"),
                    o.getDouble("sizeMb"), o.getDouble("compressedMb")))
            }
        } catch (e: Exception) {
            items.clear()
        }
    }
}
