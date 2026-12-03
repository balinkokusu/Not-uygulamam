package com.notuygulamam.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.text.InputFilter
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val penPalette = intArrayOf(
        Color.BLACK, Color.rgb(90, 90, 90), Color.rgb(25, 90, 200), Color.rgb(200, 40, 40),
        Color.rgb(30, 140, 60), Color.rgb(230, 130, 0), Color.rgb(130, 50, 170),
        Color.rgb(120, 72, 40), Color.rgb(0, 140, 150), Color.rgb(230, 80, 150)
    )
    private val hlPalette = intArrayOf(
        Color.rgb(255, 235, 0), Color.rgb(120, 230, 80), Color.rgb(255, 120, 190),
        Color.rgb(255, 170, 60), Color.rgb(90, 200, 255), Color.rgb(190, 130, 255)
    )
    private val recentColors = ArrayList<Int>()
    private val tabPalette = intArrayOf(
        Color.rgb(236, 196, 244), Color.rgb(246, 196, 226), Color.rgb(250, 186, 196),
        Color.rgb(252, 208, 184), Color.rgb(252, 232, 170), Color.rgb(232, 244, 180),
        Color.rgb(200, 236, 190), Color.rgb(186, 238, 222), Color.rgb(190, 226, 246),
        Color.rgb(196, 208, 246), Color.rgb(212, 198, 244), Color.rgb(226, 196, 240)
    )

    private lateinit var nb: Notebook
    private lateinit var draw: DrawView
    private lateinit var preview: PreviewView
    private lateinit var info: TextView
    private lateinit var sliderLabel: TextView
    private lateinit var pageLabel: TextView
    private lateinit var seek: SeekBar
    private lateinit var swatchRow: LinearLayout
    private lateinit var fingerBtn: IconButton
    private val toolButtons = HashMap<Tool, IconButton>()
    private var sliderMin = 1
    private var toolsVisible = true
    private var settingsPopup: PopupWindow? = null
    private var versionText = ""
    private var spread = false
    private lateinit var spreadBtn: IconButton
    private lateinit var rulerBtn: IconButton
    private lateinit var presetRow: LinearLayout
    private lateinit var kindRow: LinearLayout
    private var kindScrollHost: View? = null
    private lateinit var itemBar: LinearLayout
    private lateinit var layerBtn: TextView
    private lateinit var splitBtn: TextView
    private lateinit var cutBtn: TextView
    private var autoTabs = true

    class PageTemplate(val name: String, val paper: Paper, val header: String, val withDate: Boolean, val builtin: Boolean)
    private var d = 1f

    private val handler = Handler(Looper.getMainLooper())
    /**
     * Yazarken yapılan otomatik kayıt arka planda yürür; bütün defteri ana iş parçacığında yazmak,
     * hızlı yazarken kısa donmalara yol açıyordu. Kayıt sırasında defter değişirse kayıt biraz sonra yinelenir.
     */
    private val saveExec = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val saveRunnable = Runnable { saveInBackground() }
    private fun saveInBackground() {
        val book = nb
        val f = notebookFile()
        saveExec.execute {
            try {
                Storage.save(book, f)
            } catch (e: Exception) {
                handler.post { scheduleSave() }
            }
        }
    }
    private var infoPending: String? = null
    private val infoApply = Runnable {
        val t = infoPending
        infoPending = null
        if (t != null && info.text.toString() != t) info.text = t
    }

    private var itemId: String = ""
    private fun libraryDir(): File = File(filesDir, "library")
    private fun notebookFile(): File =
        if (itemId.isEmpty()) File(filesDir, "defter.bin") else File(libraryDir(), "nb_$itemId.bin")
    private fun pdfDir(): File = File(filesDir, "pdfs")

    private fun dp(v: Float): Int = (v * d).toInt()

    /** Fildişi, ince çerçeveli yuvarlak çubuk zemini. */
    private fun bar(radius: Float): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(Look.bar)
        g.cornerRadius = radius
        g.setStroke(dp(1f), Look.hairline)
        return g
    }

    private fun scheduleSave() {
        handler.removeCallbacks(saveRunnable)
        handler.postDelayed(saveRunnable, 2500L)
    }

    private fun saveNow() {
        try {
            Storage.save(nb, notebookFile())
        } catch (e: Exception) {
            // Kaydedilemezse uygulama çalışmaya devam eder.
        }
    }

    private lateinit var audioChip: TextView
    private val chipTick = object : Runnable {
        override fun run() {
            updateAudioChip()
            if (recorder != null || player != null) tick.postDelayed(this, 500)
        }
    }

    private fun mmss(ms: Long): String {
        val s = ms / 1000
        return String.format("%02d:%02d", s / 60, s % 60)
    }

    private fun updateAudioChip() {
        if (!::audioChip.isInitialized) return
        val g = android.graphics.drawable.GradientDrawable()
        g.cornerRadius = dp(16f).toFloat()
        val r = recorder
        val p = player
        if (r != null) {
            g.setColor(Color.rgb(200, 50, 50))
            audioChip.text = "● Kayıt  " + mmss(System.currentTimeMillis() - recStart) + "  · bitirmek için dokunun"
        } else if (p != null) {
            g.setColor(Look.accent)
            audioChip.text = "▶ Oynatılıyor  " + mmss(p.currentPosition.toLong()) + "  · durdurmak için dokunun"
        } else {
            audioChip.visibility = View.GONE
            return
        }
        audioChip.background = g
        audioChip.visibility = View.VISIBLE
    }

    private var recorder: android.media.MediaRecorder? = null
    private var recStart = 0L
    private var recFile: File? = null
    private var player: android.media.MediaPlayer? = null
    private val tick = android.os.Handler(android.os.Looper.getMainLooper())

    private fun audioDir(): File = File(filesDir, "audio").also { it.mkdirs() }
    private fun noteKey(): String = if (itemId.isEmpty()) "defter" else itemId

    private fun recordings(): List<File> =
        audioDir().listFiles { f -> f.name.startsWith(noteKey() + "_") && f.name.endsWith(".m4a") }
            ?.sortedBy { it.name } ?: emptyList()

    private fun recStartOf(f: File): Long = f.name.removeSuffix(".m4a").substringAfterLast('_').toLongOrNull() ?: 0L

    private fun showAudioDialog() {
        val rec = recorder != null
        val items = ArrayList<String>()
        val acts = ArrayList<() -> Unit>()
        if (player != null) { items.add("Oynatmayı durdur"); acts.add { stopPlayback() } }
        else if (rec) { items.add("Kaydı bitir"); acts.add { stopRecording() } }
        else { items.add("Yeni ses kaydı başlat"); acts.add { startRecording() } }
        val files = recordings()
        val fmt = java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale("tr"))
        if (!rec && player == null) {
            for (f in files) { items.add("Oynat: " + fmt.format(java.util.Date(recStartOf(f)))); acts.add { startPlayback(f) } }
            for (f in files) {
                val has = Transcribe.textFileOf(f).exists()
                items.add((if (has) "Metni göster: " else "Yazıya çevir: ") + fmt.format(java.util.Date(recStartOf(f))))
                acts.add { if (has) showTranscript(f, Transcribe.textFileOf(f).readText()) else transcribeFlow(f) }
            }
            if (files.isNotEmpty()) {
                items.add("Kayıtları sil")
                acts.add {
                    for (f in files) { f.delete(); Transcribe.textFileOf(f).delete() }
                    Toast.makeText(this, "Bu defterin ses kayıtları silindi", Toast.LENGTH_SHORT).show()
                }
            }
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Ses kaydı")
            .setItems(items.toTypedArray()) { _, w -> acts[w]() }
            .setNegativeButton("Kapat", null)
            .show()
    }

    private fun progressDialog(title: String): android.app.AlertDialog {
        val d = android.app.AlertDialog.Builder(this).setTitle(title).setMessage("Başlıyor…").setCancelable(false).create()
        d.show()
        return d
    }

    private fun transcribeFlow(f: File) {
        if (!Transcribe.hasModel(this)) {
            android.app.AlertDialog.Builder(this)
                .setTitle("Konuşma modeli indirilsin mi?")
                .setMessage("Ses kaydını yazıya çevirmek için Türkçe konuşma modeli (yaklaşık 35 MB) bir kez indirilecek. İnternet bağlantısı gerekir, Wi-Fi önerilir. Sonrasında çeviri internetsiz, cihazın kendisinde yapılır.\n\nKüçük bir model olduğu için sonuç bir taslaktır; noktalama ve özel terimlerde hata olabilir.")
                .setPositiveButton("İndir") { _, _ ->
                    val d = progressDialog("Model indiriliyor")
                    Thread {
                        val err = Transcribe.download(this) { p -> runOnUiThread { d.setMessage("%" + p) } }
                        runOnUiThread {
                            d.dismiss()
                            if (err == null) transcribeFlow(f)
                            else android.app.AlertDialog.Builder(this).setTitle("İndirilemedi").setMessage(err).setPositiveButton("Tamam", null).show()
                        }
                    }.start()
                }
                .setNegativeButton("Vazgeç", null)
                .show()
            return
        }
        val d = progressDialog("Yazıya çevriliyor")
        Thread {
            val res = Transcribe.transcribe(this, f) { p -> runOnUiThread { d.setMessage("%" + p + " (uzun kayıtlar birkaç dakika sürebilir)") } }
            runOnUiThread {
                d.dismiss()
                val t = res.getOrNull()
                if (t != null) showTranscript(f, t)
                else android.app.AlertDialog.Builder(this).setTitle("Yazıya çevrilemedi").setMessage(res.exceptionOrNull()?.message ?: "").setPositiveButton("Tamam", null).show()
            }
        }.start()
    }

    private fun showTranscript(f: File, text: String) {
        android.app.AlertDialog.Builder(this)
            .setTitle("Kaydın metni")
            .setMessage(text)
            .setPositiveButton("Sayfaya ekle") { _, _ -> addTextBlock(text) }
            .setNeutralButton("Kopyala") { _, _ ->
                val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("transkript", text))
                Toast.makeText(this, "Kopyalandı", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    private fun addTextBlock(text: String) {
        val it = PageItem(PageItem.TEXT, 60f, 120f)
        it.text = text
        it.size = 26f
        it.color = Look.ink
        PageRenderer().fitText(it, minOf(640f, draw.page.width - 90f).coerceAtLeast(300f))
        draw.addItem(it, true)
        scheduleSave()
    }

    private fun startRecording() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 77)
            return
        }
        try {
            val start = System.currentTimeMillis()
            val f = File(audioDir(), noteKey() + "_" + start + ".m4a")
            val r = android.media.MediaRecorder()
            r.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(96000)
            r.setAudioSamplingRate(44100)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            recStart = start
            recFile = f
            chipTick.run()
            Toast.makeText(this, "Kayıt başladı. Sağ üstteki kırmızı çubuğa ya da mikrofon düğmesine dokunarak bitirebilirsiniz", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            recorder = null
            Toast.makeText(this, "Kayıt başlatılamadı", Toast.LENGTH_LONG).show()
        }
    }

    private fun stopRecording() {
        val r = recorder ?: return
        try { r.stop() } catch (e: Exception) { recFile?.delete() }
        r.release()
        recorder = null
        updateAudioChip()
        Toast.makeText(this, "Kayıt kaydedildi. Dinlemek için mikrofon düğmesine dokunup listeden seçin; kayıttan sonra yazdıklarınız sesle birlikte belirir", Toast.LENGTH_LONG).show()
    }

    private fun startPlayback(f: File) {
        stopPlayback()
        val start = recStartOf(f)
        try {
            val mp = android.media.MediaPlayer()
            mp.setDataSource(f.absolutePath)
            mp.prepare()
            mp.setOnCompletionListener { stopPlayback() }
            mp.start()
            player = mp
            val step = object : Runnable {
                override fun run() {
                    val p = player ?: return
                    draw.setPlayClock(start + p.currentPosition + 1)
                    tick.postDelayed(this, 250)
                }
            }
            tick.post(step)
            chipTick.run()
            Toast.makeText(this, "Oynatılıyor: kayıttan sonra yazılan çizgiler sesle birlikte belirir", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Kayıt oynatılamadı", Toast.LENGTH_LONG).show()
        }
    }

    private fun stopPlayback() {
        tick.removeCallbacksAndMessages(null)
        player?.let { try { it.stop() } catch (e: Exception) {}; it.release() }
        player = null
        draw.setPlayClock(0L)
        updateAudioChip()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 77 && grantResults.isNotEmpty() && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) startRecording()
        else if (requestCode == 77) Toast.makeText(this, "Mikrofon izni verilmedi", Toast.LENGTH_LONG).show()
    }

    override fun onPause() {
        if (recorder != null) stopRecording()
        if (player != null) stopPlayback()
        super.onPause()
        handler.removeCallbacks(saveRunnable)
        saveNow()
        handler.postDelayed({ AutoBackup.maybeRun(applicationContext) }, 1500L)
        if (itemId.isNotEmpty()) {
            val st = LibraryStore(libraryDir())
            st.load()
            st.touch(itemId)
        }
    }

    /**
     * Kalem kısa bir süre kıpırdamadan basılı tutulunca, kalemin olduğu yerde yay biçiminde açılan hızlı araç menüsü.
     * Düğmeler kalem değdiği anda (parmak/kalem kalkmasını beklemeden) çalışır; menünün dışında boş bir yere
     * dokunmak menüyü kapatır.
     */
    private fun showToolArc(x: Float, y: Float) {
        val root = FrameLayout(this)
        val pop = PopupWindow(root, draw.width, draw.height, false)
        pop.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        pop.isOutsideTouchable = true
        pop.isTouchable = true
        // Menü penceresi tüm sayfayı kaplar; düğmeler dışındaki boşluğa her dokunuş menüyü kapatır.
        root.setOnTouchListener { _, ev ->
            if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) pop.dismiss()
            true
        }
        val items = listOf(
            Triple(Icon.PEN, "Kalem", Tool.PEN), Triple(Icon.HIGHLIGHTER, "Fosforlu", Tool.HIGHLIGHTER),
            Triple(Icon.ERASER, "Silgi", Tool.ERASER), Triple(Icon.LASSO, "Lasso", Tool.LASSO),
            Triple(Icon.SELECT, "Nesne seç", Tool.OBJECT), Triple(Icon.LASER, "Lazer", Tool.LASER),
            Triple(Icon.UNDO, "Geri al", null as Tool?)
        )
        val size = dp(46f)
        val r = dp(96f).toFloat()
        val dir = if (x > draw.width / 2f) -1f else 1f
        val n = items.size
        for ((i, it) in items.withIndex()) {
            val ang = Math.toRadians((-78.0 + 156.0 * i / (n - 1)))
            val cx = x + dir * (r * Math.cos(ang)).toFloat()
            val cy = y + (r * Math.sin(ang)).toFloat()
            val b = IconButton(this, it.first, it.second, true)
            val bgd = android.graphics.drawable.GradientDrawable()
            bgd.shape = android.graphics.drawable.GradientDrawable.OVAL
            bgd.setColor(Color.argb(240, 250, 247, 245))
            bgd.setStroke(dp(1f), Look.hairline)
            b.background = bgd
            b.elevation = dp(4f).toFloat()
            val lp = FrameLayout.LayoutParams(size, size)
            lp.leftMargin = (cx - size / 2f).toInt().coerceIn(0, (draw.width - size).coerceAtLeast(0))
            lp.topMargin = (cy - size / 2f).toInt().coerceIn(0, (draw.height - size).coerceAtLeast(0))
            b.layoutParams = lp
            val act = {
                pop.dismiss()
                val t = it2Tool(items, b)
                if (t == null) { draw.undo(); refresh() }
                else if (draw.tool != t) toolButtons[t]?.performClick()
            }
            // Seçim kalemin düğmeye değdiği anda yapılır; tıklamanın kalkışta algılanmasını beklemez.
            b.setOnTouchListener { _, ev ->
                if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) act()
                true
            }
            b.setOnClickListener { act() }
            root.addView(b)
        }
        val loc = IntArray(2)
        draw.getLocationOnScreen(loc)
        pop.showAtLocation(draw, Gravity.NO_GRAVITY, loc[0], loc[1])
    }

    private fun it2Tool(items: List<Triple<Icon, String, Tool?>>, b: IconButton): Tool? {
        val lp = b.layoutParams
        val idx = (b.parent as? ViewGroup)?.indexOfChild(b) ?: -1
        return if (idx in items.indices) items[idx].third else null
    }

    private fun iconBtn(icon: Icon, label: String, onClick: () -> Unit): IconButton {
        val b = IconButton(this, icon, label, true)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(dp(2f), dp(2f), dp(2f), dp(2f))
        b.layoutParams = lp
        b.setOnClickListener { onClick() }
        b.setOnLongClickListener {
            Toast.makeText(this, label, Toast.LENGTH_SHORT).show()
            true
        }
        return b
    }

    private fun separator(): View {
        val v = View(this)
        v.setBackgroundColor(Look.hairline)
        val lp = LinearLayout.LayoutParams(dp(1f), dp(28f))
        lp.setMargins(dp(6f), dp(6f), dp(6f), dp(6f))
        v.layoutParams = lp
        return v
    }

    /** Kaydırıcının hangi aracın değerini ayarladığı; damlalık seçiliyken kalem değerleri gösterilir. */
    private fun sliderTool(): Tool = if (draw.tool == Tool.PICKER) Tool.PEN else draw.tool

    private fun applyColor(c: Int) {
        if (draw.tool == Tool.TEXT || draw.tool == Tool.OBJECT) {
            val sel = draw.selectedItem
            if (sel != null && sel.type == PageItem.TEXT) {
                sel.color = c
                draw.itemEdited()
            }
            draw.penColor = c
            refresh()
            return
        }
        if (draw.tool == Tool.HIGHLIGHTER) {
            draw.hlColor = c
        } else {
            draw.penColor = c
            if (draw.tool == Tool.ERASER || draw.tool == Tool.PICKER) draw.tool = Tool.PEN
        }
        refresh()
    }

    private fun rememberColor(c: Int) {
        recentColors.remove(c)
        recentColors.add(0, c)
        while (recentColors.size > 8) recentColors.removeAt(recentColors.size - 1)
    }

    private fun swatch(c: Int, selected: Boolean): View {
        val v = View(this)
        val g = GradientDrawable()
        g.shape = GradientDrawable.OVAL
        g.setColor(c)
        if (selected) g.setStroke(dp(3f), Look.accent)
        else g.setStroke(dp(1f), Look.hairline)
        v.background = g
        val lp = LinearLayout.LayoutParams(dp(28f), dp(28f))
        lp.setMargins(dp(4f), dp(3f), dp(4f), dp(3f))
        v.layoutParams = lp
        v.setOnClickListener { applyColor(c) }
        return v
    }

    /** Silgi seçiliyken renk satırının yerinde, neyin silineceği seçilir; satır hiç gizlenmediği için sayfa yerinden oynamaz. */
    private fun eraserChips() {
        val lbl = TextView(this)
        lbl.text = "Silinecek katmanlar:"
        lbl.textSize = 13f
        lbl.setTextColor(Look.inkSoft)
        lbl.setPadding(dp(14f), 0, dp(8f), 0)
        lbl.gravity = Gravity.CENTER_VERTICAL
        swatchRow.addView(lbl)

            fun chip(name: String, on: Boolean, flip: () -> Unit) {
                val t = TextView(this)
                t.text = name
                t.textSize = 13f
                t.setPadding(dp(12f), dp(7f), dp(12f), dp(7f))
                t.setTextColor(if (on) Look.accent else Look.inkSoft)
                val g = GradientDrawable()
                g.cornerRadius = dp(12f).toFloat()
                g.setColor(if (on) Look.accentSoft else Color.TRANSPARENT)
                g.setStroke(dp(1f), if (on) Look.accent else Look.hairline)
                t.background = g
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.setMargins(dp(3f), dp(4f), dp(3f), dp(6f))
                t.layoutParams = lp
                t.setOnClickListener {
                    flip()
                    refresh()
                }
                swatchRow.addView(t)
            }
            chip("Çizim", draw.eraseInk) { draw.eraseInk = !draw.eraseInk }
            chip("Yazı", draw.eraseText) { draw.eraseText = !draw.eraseText }
            chip("Çıkartma", draw.eraseSticker) { draw.eraseSticker = !draw.eraseSticker }
            chip("Resim", draw.eraseImage) { draw.eraseImage = !draw.eraseImage }
            chip("Çizgiyi bütün sil", draw.eraseWhole) { draw.eraseWhole = !draw.eraseWhole }
        fun action(name: String, act: () -> Unit) {
            val t = TextView(this)
            t.text = name
            t.textSize = 13f
            t.setPadding(dp(12f), dp(7f), dp(12f), dp(7f))
            t.setTextColor(Look.accent)
            val g = GradientDrawable()
            g.cornerRadius = dp(12f).toFloat()
            g.setStroke(dp(1f), Look.accent)
            t.background = g
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(8f), dp(4f), dp(3f), dp(6f))
            t.layoutParams = lp
            t.setOnClickListener { act() }
            swatchRow.addView(t)
        }
        action("Sayfadaki çizimleri temizle") {
            AlertDialog.Builder(this)
                .setTitle("Bu sayfadaki çizimler temizlensin mi?")
                .setPositiveButton("Temizle") { _, _ -> draw.clearAll() }
                .setNegativeButton("Vazgeç", null).show()
        }
        action("Bu sayfayı sil") { confirmDeletePage() }
        // Silgi boyutu: kaydırma çubuğu yatay kaydırılan satırın içinde sürüklenemediği için
        // dokunarak seçilen boyut noktaları kullanılır; seçilen boyut sayfada kısa süre daire olarak gösterilir.
        val sizeLbl = TextView(this)
        sizeLbl.text = "Boyut"
        sizeLbl.textSize = 13f
        sizeLbl.setTextColor(Look.inkSoft)
        sizeLbl.setPadding(dp(18f), 0, dp(4f), 0)
        sizeLbl.gravity = Gravity.CENTER_VERTICAL
        swatchRow.addView(sizeLbl)
        val sizes = floatArrayOf(6f, 10f, 14f, 20f, 25f, 30f)
        val cur = draw.eraserRadiusDp
        val nearest = sizes.minByOrNull { kotlin.math.abs(it - cur) } ?: 14f
        for ((k, v) in sizes.withIndex()) {
            val frame = FrameLayout(this)
            val box = dp(34f)
            val flp = LinearLayout.LayoutParams(box, box)
            flp.setMargins(dp(2f), 0, dp(2f), 0)
            frame.layoutParams = flp
            val on = v == nearest
            if (on) {
                val ring = GradientDrawable()
                ring.shape = GradientDrawable.OVAL
                ring.setColor(Look.accentSoft)
                ring.setStroke(dp(1.5f), Look.accent)
                frame.background = ring
            }
            val dot = View(this)
            val d = dp(6f + 18f * k / (sizes.size - 1))
            val g = GradientDrawable()
            g.shape = GradientDrawable.OVAL
            g.setColor(if (on) Look.accent else Color.rgb(150, 154, 162))
            dot.background = g
            frame.addView(dot, FrameLayout.LayoutParams(d, d, Gravity.CENTER))
            frame.contentDescription = "Silgi boyutu " + v.toInt()
            frame.setOnClickListener {
                draw.eraserRadiusDp = v
                draw.showEraserPreview()
                refresh()
            }
            swatchRow.addView(frame)
        }
    }

    private var swatchHost: View? = null
    private var popPress: View? = null
    private var popSnap: View? = null
    private var popHold: View? = null
    private var popScribble: View? = null
    private var popStab: View? = null
    private var popDTap: View? = null
    private var popEraseBtns: View? = null
    private var popPalm: View? = null
    private var popSliderRow: View? = null

    private fun rebuildSwatches() {
        // silginin rengi olmaz; paleti gizleriz ki yanlışlıkla kalem rengi değişmesin
        swatchHost?.visibility = if (toolsVisible) View.VISIBLE else View.GONE
        swatchRow.removeAllViews()
        if (draw.tool == Tool.ERASER) {
            eraserChips()
            return
        }
        if (draw.tool == Tool.HAND) {
            val hint = TextView(this)
            hint.text = "El aracı: kalem de parmak gibi davranır. Cetvelin uçlarını sürükleyerek boyutlandırın ve döndürün, gövdesinden taşıyın; gizleme bandına dokunarak kaldırın."
            hint.textSize = 12f
            hint.setTextColor(Look.inkSoft)
            hint.setPadding(dp(16f), 0, dp(16f), 0)
            hint.gravity = Gravity.CENTER_VERTICAL
            swatchRow.addView(hint)
            return
        }
        if (draw.tool == Tool.TAPE) {
            val pick = TextView(this)
            pick.text = "Bant seç…"
            pick.textSize = 14f
            pick.setTextColor(Look.accent)
            pick.setPadding(dp(16f), dp(8f), dp(16f), dp(8f))
            pick.setOnClickListener { showTapeDialog() }
            swatchRow.addView(pick)
            draw.tapeBmp?.let { b ->
                val iv = ImageView(this)
                iv.setImageBitmap(b)
                iv.scaleType = ImageView.ScaleType.FIT_CENTER
                swatchRow.addView(iv, LinearLayout.LayoutParams(dp(150f), dp(26f)).apply { setMargins(dp(8f), dp(6f), dp(12f), dp(6f)) })
            }
            val hint = TextView(this)
            hint.text = "Kalemle bir çizgi çekin; bant çizgi boyunca yerleşir. Gizleme bandına dokununca kalkar."
            hint.textSize = 12f
            hint.setTextColor(Look.inkSoft)
            swatchRow.addView(hint)
            return
        }
        val highlighter = draw.tool == Tool.HIGHLIGHTER
        val selected = if (highlighter) draw.hlColor else draw.penColor
        swatchRow.addView(colorButton())
        for (c in recentColors) swatchRow.addView(swatch(c, c == selected))
        if (recentColors.isNotEmpty()) swatchRow.addView(separator())
        val palette = if (highlighter) hlPalette else penPalette
        for (c in palette) swatchRow.addView(swatch(c, c == selected))
    }

    private fun kindChip(label: String, hl: Boolean, kind: Int, on: Boolean): View {
        val color = if (hl) draw.hlColor else draw.penColor
        val chip = object : View(this) {
            private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            private val rend = PageRenderer()
            override fun onMeasure(w: Int, h: Int) {
                setMeasuredDimension(dp(92f), dp(60f))
            }

            override fun onDraw(c: android.graphics.Canvas) {
                if (on) {
                    paint.style = android.graphics.Paint.Style.FILL
                    paint.setColor(Look.accentSoft)
                    c.drawRoundRect(3f * d, 3f * d, width - 3f * d, height - 3f * d, 10f * d, 10f * d, paint)
                }
                val k = d / DrawView.UNIT
                val len = (width - 28f * d) / k
                val st = PreviewView.sampleStroke(hl, color, (if (hl) 9f else 3f) * DrawView.UNIT, kind, 0.85f, len)
                c.save()
                c.translate(14f * d, height * 0.4f)
                c.scale(k, k)
                rend.drawStroke(c, st)
                c.restore()
                paint.style = android.graphics.Paint.Style.FILL
                paint.setColor(if (on) Look.accent else Look.ink)
                paint.textSize = 11f * d
                paint.textAlign = android.graphics.Paint.Align.CENTER
                c.drawText(label, width / 2f, height - 9f * d, paint)
            }
        }
        val lp = LinearLayout.LayoutParams(dp(92f), dp(60f))
        lp.setMargins(dp(2f), 0, dp(2f), dp(4f))
        chip.layoutParams = lp
        chip.setOnClickListener {
            if (hl) draw.hlKind = kind else draw.penKind = kind
            refresh()
        }
        return chip
    }

    /** Kalem ve fosforlu için tür seçimi; her türün örnek çizgisi gösterilir. */
    private fun rebuildKinds() {
        kindRow.removeAllViews()
        val st = sliderTool()
        if (st == Tool.ERASER) {
            kindScrollHost?.visibility = View.GONE
            return
        }
        if (st != Tool.PEN && st != Tool.HIGHLIGHTER) {
            kindScrollHost?.visibility = View.GONE
            return
        }
        kindScrollHost?.visibility = View.VISIBLE
        if (st == Tool.PEN) {
            val order = listOf(
                Pair("Klasik dolma", 0), Pair("Düz çizgi", 1), Pair("Kaligrafi", 5), Pair("Kaligrafi (geniş uç)", 15), Pair("Keçeli", 4), Pair("Gradyan hattı", 3), Pair("Çizim kalemi", 2), Pair("Yumuşak kalem", 13), Pair("Ekstra ince uç", 14),
                Pair("Kesikli", 6), Pair("Noktalı", 7), Pair("Dış çizgili", 8), Pair("Gölgeli", 9),
                Pair("Gökkuşağı", 10), Pair("Boru", 11), Pair("Neon", 12)
            )
            for ((n, k) in order) kindRow.addView(kindChip(n, false, k, draw.penKind == k))
            // favori kalemler: tür, renk ve kalınlık birlikte saklanır; dokununca uygulanır, basılı tutunca silinir
            val sp = getSharedPreferences("ayar", MODE_PRIVATE)
            val favs = (sp.getString("kalem_fav", "") ?: "").split(';').filter { it.isNotBlank() }.toMutableList()
            fun chipTv(txt: String, tint: Int): TextView {
                val t = TextView(this)
                t.text = txt
                t.textSize = 13f
                t.setPadding(dp(12f), dp(7f), dp(12f), dp(7f))
                val g = GradientDrawable()
                g.cornerRadius = dp(14f).toFloat()
                g.setColor(tint)
                g.setStroke(dp(1f), Look.hairline)
                t.background = g
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(40f))
                lp.setMargins(dp(4f), dp(10f), dp(4f), dp(10f))
                t.layoutParams = lp
                t.gravity = Gravity.CENTER
                return t
            }
            val add = chipTv("☆ Favori ekle", Look.accentSoft)
            add.setTextColor(Look.accent)
            add.setOnClickListener {
                favs.add(draw.penKind.toString() + "," + draw.penColor + "," + draw.penWidthDp)
                sp.edit().putString("kalem_fav", favs.joinToString(";")).apply()
                Toast.makeText(this, "Kalem favorilere eklendi", Toast.LENGTH_SHORT).show()
                rebuildKinds()
            }
            kindRow.addView(add)
            for ((fi, f) in favs.withIndex()) {
                val parts = f.split(',')
                if (parts.size < 3) continue
                val kd = parts[0].toIntOrNull() ?: continue
                val col = parts[1].toIntOrNull() ?: continue
                val wd = parts[2].toFloatOrNull() ?: continue
                val name = order.firstOrNull { it.second == kd }?.first ?: "Kalem"
                val t = chipTv("★ " + name, Color.argb(60, Color.red(col), Color.green(col), Color.blue(col)))
                t.setTextColor(col)
                t.setOnClickListener {
                    draw.penKind = kd
                    draw.penColor = col
                    draw.penWidthDp = wd
                    refresh()
                }
                t.setOnLongClickListener {
                    favs.removeAt(fi)
                    sp.edit().putString("kalem_fav", favs.joinToString(";")).apply()
                    Toast.makeText(this, "Favori silindi", Toast.LENGTH_SHORT).show()
                    rebuildKinds()
                    true
                }
                kindRow.addView(t)
            }
        } else {
            val names = listOf("Düz", "Pırıltılı", "Yıldız", "Kalp")
            for ((i, n) in names.withIndex()) kindRow.addView(kindChip(n, true, i, draw.hlKind == i))
        }
    }

    private var captureBanner: View? = null

    private fun hideCaptureBanner() {
        captureBanner?.let { toolsHost.removeView(it) }
        captureBanner = null
    }

    private fun captureStep(prompt: String, done: (android.graphics.Bitmap) -> Unit) {
        hideCaptureBanner()
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(18f), dp(10f), dp(10f), dp(10f))
        val g = GradientDrawable()
        g.cornerRadius = dp(18f).toFloat()
        g.setColor(Color.WHITE)
        g.setStroke(dp(1f), Look.hairline)
        row.background = g
        row.elevation = dp(8f).toFloat()
        val t = TextView(this)
        t.text = prompt
        t.textSize = 15f
        t.setTextColor(Look.ink)
        row.addView(t)
        val cancel = TextView(this)
        cancel.text = "Vazgeç"
        cancel.textSize = 15f
        cancel.setTextColor(Look.accent)
        cancel.setPadding(dp(18f), dp(6f), dp(12f), dp(6f))
        cancel.setOnClickListener { draw.cancelCapture() }
        row.addView(cancel)
        val lp = android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        )
        lp.topMargin = dp(80f)
        toolsHost.addView(row, lp)
        captureBanner = row
        draw.startCapture { bmp ->
            hideCaptureBanner()
            if (bmp != null) done(bmp)
        }
    }

    /** Sayfadan iki alan seçilerek (soru, cevap) görsel bir flaş kart üretir. */
    private fun startCardCapture() {
        captureStep("Kartın ön yüzü (soru) için sayfada bir alan çizin") { front ->
            captureStep("Şimdi arka yüz (cevap) için alan çizin") { back ->
                val decks = FlashStore.load(this)
                val labels = decks.map { it.name } + "Yeni deste…"
                fun store(deck: Deck) {
                    val c = Card("", "")
                    c.fImg = FlashStore.saveImage(this, front, "a")
                    c.bImg = FlashStore.saveImage(this, back, "b")
                    deck.cards.add(c)
                    if (!decks.contains(deck)) decks.add(deck)
                    FlashStore.save(this, decks)
                    Toast.makeText(this, "Kart \"" + deck.name + "\" destesine eklendi", Toast.LENGTH_SHORT).show()
                }
                AlertDialog.Builder(this).setTitle("Kart hangi desteye eklensin?")
                    .setItems(labels.toTypedArray()) { _, w ->
                        if (w < decks.size) {
                            store(decks[w])
                        } else {
                            val e = EditText(this)
                            e.hint = "Deste adı"
                            AlertDialog.Builder(this).setTitle("Yeni deste").setView(e)
                                .setPositiveButton("Oluştur") { _, _ ->
                                    store(Deck(System.currentTimeMillis().toString(), e.text.toString().trim().ifEmpty { "Adsız deste" }))
                                }.setNegativeButton("Vazgeç", null).show()
                        }
                    }.setNegativeButton("Vazgeç", null).show()
            }
        }
    }

    private fun todayKey(): Int {
        val cal = java.util.Calendar.getInstance()
        return cal.get(java.util.Calendar.YEAR) * 10000 + (cal.get(java.util.Calendar.MONTH) + 1) * 100 +
            cal.get(java.util.Calendar.DAY_OF_MONTH)
    }

    /** Bir günün sayfaları için tek bir otomatik ayraç oluşturur; elle düzenlenmiş ayraçlara dokunmaz. */
    private fun ensureDateTab(pg: PageData) {
        if (!autoTabs || pg.dateKey == 0) return
        val first = nb.pages.firstOrNull { it.dateKey == pg.dateKey } ?: return
        val existing = nb.tabs.firstOrNull { it.target.dateKey == pg.dateKey }
        if (existing != null) {
            if (existing.auto && existing.target !== first) existing.target = first
            return
        }
        val mo = pg.dateKey / 100 % 100
        val day = pg.dateKey % 100
        if (mo !in 1..12) return
        nb.tabs.add(Tab("$day ${Planner.SHORT[mo - 1]}", tabPalette[(mo - 1) % tabPalette.size], first, true, 1))
    }

    /** Kuru bir sayfaya ilk kez yazılınca sayfaya o günün tarihini verir ve gün ayracını oluşturur. */
    private fun markWritten() {
        val pg = draw.page
        if (autoTabs && pg.dateKey == 0 && pg.pdfName == null && !pg.paper.isCalendar()) {
            pg.dateKey = todayKey()
            ensureDateTab(pg)
            rebuildTabs()
        }
    }

    // ---- Sayfa şablonlarım ----

    private fun builtinTemplates() = listOf(
        PageTemplate("Günlük not", Paper.RULED, "Günlük not", true, true),
        PageTemplate("Alışveriş listesi", Paper.TODO, "Alışveriş listesi", true, true),
        PageTemplate("Toplantı notu", Paper.MEETING, "", true, true),
        PageTemplate("Günlük ajanda", Paper.DAILY, "", true, true),
        PageTemplate("Boş sayfa", Paper.BLANK, "", false, true)
    )

    private fun customTemplates(): List<PageTemplate> {
        val raw = getSharedPreferences("sablon", MODE_PRIVATE).getString("liste", "") ?: ""
        val out = ArrayList<PageTemplate>()
        for (line in raw.split('\n')) {
            val f = line.split('\u001f')
            if (f.size < 4) continue
            val po = f[1].toIntOrNull() ?: continue
            if (po !in 0 until Paper.values().size) continue
            out.add(PageTemplate(f[0], Paper.values()[po], f[2], f[3] == "1", false))
        }
        return out
    }

    private fun saveCustomTemplates(list: List<PageTemplate>) {
        val raw = list.joinToString("\n") { "${it.name.replace('\n', ' ')}\u001f${it.paper.ordinal}\u001f${it.header.replace('\n', ' ')}\u001f${if (it.withDate) 1 else 0}" }
        getSharedPreferences("sablon", MODE_PRIVATE).edit().putString("liste", raw).apply()
    }

    private fun addTemplatePage(t: PageTemplate) {
        val cur = draw.page
        val pdf = cur.pdfName != null
        val pg = PageData(if (pdf) 1200f else cur.width, if (pdf) 1697f else cur.height, t.paper)
        if (!pdf) pg.paperColor = cur.paperColor
        if (t.withDate) pg.dateKey = todayKey()
        val title = StringBuilder(t.header)
        if (t.withDate) {
            val fmt = SimpleDateFormat("d MMMM yyyy, EEEE", Locale("tr"))
            if (title.isNotEmpty()) title.append("  ·  ")
            title.append(fmt.format(Date()))
        }
        if (title.isNotEmpty()) {
            val it = PageItem(PageItem.TEXT, 0f, 0f)
            it.text = title.toString()
            it.size = 30f
            it.color = Color.rgb(120, 108, 110)
            it.w = pg.width - 140f
            PageRenderer().measureItem(it)
            it.x = 70f + it.w / 2f
            it.y = 14f + it.h / 2f
            pg.items.add(it)
        }
        askPlacement { m ->
            insertNewPage(cur, pg, m)
            if (t.withDate) {
                ensureDateTab(pg)
                refresh()
            }
        }
    }

    /** Şablon başlığını (ve tarihi) sayfaya uygular; önceki şablon başlığı silinir. */
    private fun applyTemplateHeader(pg: PageData, t: PageTemplate) {
        pg.items.removeAll { x -> x.isTemplateHeader() }
        if (t.header.isNotEmpty() || t.withDate) {
            val title = StringBuilder(t.header)
            if (t.withDate) {
                val fmt = SimpleDateFormat("d MMMM yyyy, EEEE", Locale("tr"))
                if (title.isNotEmpty()) title.append("  ·  ")
                title.append(fmt.format(Date()))
            }
            val it = PageItem(PageItem.TEXT, 0f, 0f)
            it.text = title.toString()
            it.size = 30f
            it.color = Color.rgb(120, 108, 110)
            it.w = pg.width - 140f
            PageRenderer().measureItem(it)
            it.x = 70f + it.w / 2f
            it.y = 14f + it.h / 2f
            pg.items.add(it)
        }
        if (t.withDate) { pg.dateKey = todayKey(); ensureDateTab(pg) }
    }

    /** Tek ekranda şablon seçimi: önizlemeli kâğıtlar, sayfa rengi, hazır şablonlar; sol/sağ sayfaya ayrı uygulanır ya da yeni sayfa olarak eklenir. */
    private fun showTemplateScreen() {
        val r = draw.spreadRight()
        val l = draw.spreadLeft()
        val spreadOn = r != null
        var side = if (spreadOn && draw.page === r) 1 else 0
        fun targets(): List<PageData> = if (!spreadOn) listOf(draw.page) else when (side) {
            0 -> listOf(l); 1 -> listOf(r!!); else -> listOf(l, r!!)
        }
        var selPaper = targets()[0].paper
        var selColor = targets()[0].paperColor
        var selT: PageTemplate? = null
        val colors = listOf(
            Pair("Beyaz", Color.WHITE), Pair("Krem", Color.rgb(250, 244, 225)), Pair("Sarı", Color.rgb(255, 249, 196)),
            Pair("Gri", Color.rgb(236, 238, 242)), Pair("Mavi", Color.rgb(226, 238, 252)), Pair("Yeşil", Color.rgb(228, 244, 232)),
            Pair("Pembe", Color.rgb(252, 232, 238)), Pair("Koyu", Color.rgb(34, 35, 40))
        )
        val basics = listOf(Paper.BLANK, Paper.RULED, Paper.GRID, Paper.DOTTED)
        val others = Paper.values().filter { it !in basics }
        val all = builtinTemplates() + customTemplates()
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(18f), dp(8f), dp(18f), dp(8f))
        val sv = ScrollView(this)
        sv.addView(box)

        fun head(txt: String) {
            val t = TextView(this)
            t.text = txt
            t.textSize = 15f
            t.setTextColor(Look.ink)
            t.setTypeface(null, android.graphics.Typeface.BOLD)
            t.setPadding(0, dp(14f), 0, dp(6f))
            box.addView(t)
        }
        fun chip(txt: String, on: Boolean, click: () -> Unit): TextView {
            val c = TextView(this)
            c.text = txt
            c.textSize = 14f
            c.setPadding(dp(14f), dp(8f), dp(14f), dp(8f))
            val g = GradientDrawable()
            g.cornerRadius = dp(18f).toFloat()
            g.setColor(if (on) Look.accentSoft else Color.TRANSPARENT)
            g.setStroke(dp(1f), if (on) Look.accent else Look.hairline)
            c.background = g
            c.setTextColor(if (on) Look.accent else Look.ink)
            c.setOnClickListener { click() }
            return c
        }
        lateinit var build: () -> Unit
        build = {
            box.removeAllViews()
            if (spreadOn) {
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                val names = arrayOf("Sol sayfa", "Sağ sayfa", "İki sayfa")
                for (i in 0..2) {
                    val c = chip(names[i], side == i) {
                        side = i
                        if (i < 2) { selPaper = targets()[0].paper; selColor = targets()[0].paperColor }
                        selT = null
                        build()
                    }
                    val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    lp.rightMargin = dp(8f)
                    row.addView(c, lp)
                }
                box.addView(row)
            }
            val cur = targets()[0]
            val curColorName = colors.firstOrNull { it.second == cur.paperColor }?.first ?: "özel renk"
            val now = TextView(this)
            now.text = "Şu anki: " + cur.paper.label + " · " + curColorName.lowercase(Locale("tr"))
            now.textSize = 12f
            now.setTextColor(Look.inkSoft)
            now.setPadding(0, dp(8f), 0, 0)
            box.addView(now)

            head("Temel kâğıtlar")
            box.addView(PaperGrid(this, basics.map { Pair(it.label, it) }, if (selT == null) basics.indexOf(selPaper) else -1, selColor) { i ->
                selPaper = basics[i]; selT = null; build()
            })
            val colorRow = LinearLayout(this)
            colorRow.orientation = LinearLayout.HORIZONTAL
            colorRow.setPadding(0, dp(8f), 0, 0)
            for ((nm, col) in colors) {
                val v = View(this)
                val g = GradientDrawable()
                g.shape = GradientDrawable.OVAL
                g.setColor(col)
                g.setStroke(if (col == selColor) dp(4f) else dp(1f), if (col == selColor) Look.accent else Color.LTGRAY)
                v.background = g
                v.setOnClickListener { selColor = col; build() }
                val lp = LinearLayout.LayoutParams(dp(40f), dp(40f))
                lp.rightMargin = dp(10f)
                colorRow.addView(v, lp)
            }
            box.addView(colorRow)

            head("Planlayıcı ve liste kâğıtları")
            box.addView(PaperGrid(this, others.map { Pair(it.label, it) }, if (selT == null) others.indexOf(selPaper) else -1, selColor) { i ->
                selPaper = others[i]; selT = null; build()
            })

            head("Başlıklı hazır şablonlar")
            for (t in all) {
                val c = chip(t.name + "  ·  " + t.paper.label, selT === t) {
                    selT = t; selPaper = t.paper; build()
                }
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.bottomMargin = dp(8f)
                box.addView(c, lp)
            }
        }
        build()

        val dlg = AlertDialog.Builder(this)
            .setTitle("Şablonlar")
            .setView(sv)
            .setPositiveButton("Uygula") { _, _ ->
                for (pg in targets()) {
                    if (pg.pdfName != null) continue
                    pg.paper = selPaper
                    pg.paperColor = selColor
                    selT?.let { applyTemplateHeader(pg, it) }
                }
                showCurrent()
                refresh()
                scheduleSave()
            }
            .setNeutralButton("Yeni sayfa olarak ekle") { _, _ ->
                val cur = draw.page
                val pg = PageData(if (cur.pdfName == null) cur.width else 1200f, if (cur.pdfName == null) cur.height else 1697f, selPaper)
                pg.paperColor = selColor
                selT?.let { applyTemplateHeader(pg, it) }
                insertNewPage(cur, pg, if (spreadOn) side else -1)
                refresh()
            }
            .setNegativeButton("Kapat", null)
            .create()
        dlg.show()
    }

    /** Açık ikilideki sayfalardan birine (ya da ikisine) şablon uygular: kâğıt stili değişir, başlık/tarih eklenir; sayfadaki yazı ve çizimler korunur. */
    private fun showApplyTemplateDialog() {
        val r = draw.spreadRight()
        val l = draw.spreadLeft()
        val all = builtinTemplates() + customTemplates()
        fun pickTemplate(targets: List<PageData>) {
            AlertDialog.Builder(this)
                .setTitle("Hangi şablon uygulansın?")
                .setItems(all.map { it.name + "  ·  " + it.paper.label }.toTypedArray()) { _, i ->
                    val t = all[i]
                    for (pg in targets) {
                        if (pg.pdfName != null) continue
                        // önceki şablon başlıkları (aynı renk, boyut ve konum) silinir; böylece üst üste yazılmaz
                        pg.items.removeAll { x ->
                            x.type == PageItem.TEXT && x.size == 30f && x.color == Color.rgb(120, 108, 110) &&
                                x.y < 80f && Math.abs((x.x - x.w / 2f) - 70f) < 2f
                        }
                        if (t.header.isNotEmpty() || t.withDate) {
                            val title = StringBuilder(t.header)
                            if (t.withDate) {
                                val fmt = SimpleDateFormat("d MMMM yyyy, EEEE", Locale("tr"))
                                if (title.isNotEmpty()) title.append("  ·  ")
                                title.append(fmt.format(Date()))
                            }
                            val it = PageItem(PageItem.TEXT, 0f, 0f)
                            it.text = title.toString()
                            it.size = 30f
                            it.color = Color.rgb(120, 108, 110)
                            it.w = pg.width - 140f
                            PageRenderer().measureItem(it)
                            it.x = 70f + it.w / 2f
                            it.y = 14f + it.h / 2f
                            pg.items.add(it)
                        }
                        if (t.withDate) { pg.dateKey = todayKey(); ensureDateTab(pg) }
                    }
                    draw.setPaperFor(targets.filter { it.pdfName == null }, t.paper)
                    refresh()
                    scheduleSave()
                }
                .setNegativeButton("Vazgeç", null)
                .show()
        }
        if (r == null) { pickTemplate(listOf(draw.page)); return }
        AlertDialog.Builder(this)
            .setTitle("Hangi sayfaya şablon uygulansın?")
            .setItems(arrayOf("Sol sayfa", "Sağ sayfa", "İki sayfa birden")) { _, w ->
                pickTemplate(when (w) { 0 -> listOf(l); 1 -> listOf(r); else -> listOf(l, r) })
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    /** Yeni sayfa: hazır şablonlar ve tüm kâğıt türleri önizlemeli (görsel ve yazı) gösterilir. */
    private fun showNewPageMenu(anchor: View) {
        var dlg: AlertDialog? = null
        val all = builtinTemplates() + customTemplates()
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(16f), dp(6f), dp(16f), dp(6f))
        fun head(txt: String) {
            val t = TextView(this)
            t.text = txt
            t.textSize = 15f
            t.setTextColor(Look.ink)
            t.setTypeface(null, android.graphics.Typeface.BOLD)
            t.setPadding(0, dp(12f), 0, dp(6f))
            box.addView(t)
        }
        fun link(txt: String, act: () -> Unit) {
            val t = TextView(this)
            t.text = txt + "  ›"
            t.textSize = 14f
            t.setTextColor(Look.accent)
            t.setPadding(dp(2f), dp(9f), dp(2f), dp(9f))
            t.setOnClickListener { dlg?.dismiss(); act() }
            box.addView(t)
        }
        link("Aynı sayfa gibi yeni sayfa") { addPage() }
        head("Hazır şablonlar")
        box.addView(PaperGrid(this, all.map { Pair(it.name, it.paper) }, -1, draw.page.paperColor) { i ->
            dlg?.dismiss()
            addTemplatePage(all[i])
        })
        head("Tüm kâğıt türleri")
        val papers = Paper.values().toList()
        box.addView(PaperGrid(this, papers.map { Pair(it.label, it) }, -1, draw.page.paperColor) { i ->
            dlg?.dismiss()
            val cur = draw.page
            val pg = if (cur.pdfName == null) PageData(cur.width, cur.height, papers[i]) else PageData(1200f, 1697f, papers[i])
            if (cur.pdfName == null) pg.paperColor = cur.paperColor
            if (pg.paper == Paper.YEAR || pg.paper.isMonthly() || pg.paper == Paper.COVER) askCalendar(listOf(pg)) { askPlacement { m -> insertNewPage(cur, pg, m) } }
            else askPlacement { m -> insertNewPage(cur, pg, m) }
        })
        head("Diğer")
        link("Şablonlar ekranı (renk, sol/sağ ayrı uygulama)") { showTemplateScreen() }
        link("Açık sayfayı şablonla değiştir") { showApplyTemplateDialog() }
        link("Şablonlarım: yeni oluştur / sil") { showTemplateManager() }
        link("Planlayıcıyı bu deftere ekle") { showAddPlannerDialog() }
        link("Açık sayfanın takvim yılını/ayını seç (yıllık, aylık, kapak)") {
            val p = draw.page
            if (p.paper == Paper.YEAR || p.paper.isMonthly() || p.paper == Paper.COVER) askCalendar(listOf(p)) {}
            else Toast.makeText(this, "Bu sayfa yıllık, aylık takvim ya da kapak değil", Toast.LENGTH_LONG).show()
        }
        val sv = ScrollView(this)
        sv.addView(box)
        dlg = AlertDialog.Builder(this)
            .setTitle("Yeni sayfa")
            .setView(sv)
            .setNegativeButton("Kapat", null)
            .show()
    }

    /** Sayfa görünümü, cilt ve sayfa boyutu/rengi tek pencerede, önizlemeli seçenekler olarak. */
    private fun showViewDialog() {
        var dlg: AlertDialog? = null
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(16f), dp(6f), dp(16f), dp(6f))
        fun head(txt: String) {
            val t = TextView(this)
            t.text = txt
            t.textSize = 15f
            t.setTextColor(Look.ink)
            t.setTypeface(null, android.graphics.Typeface.BOLD)
            t.setPadding(0, dp(12f), 0, dp(4f))
            box.addView(t)
        }
        fun row(kind: Int, title: String, sub: String, on: Boolean, click: () -> Unit) {
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(dp(8f), dp(6f), dp(8f), dp(6f))
            val g = GradientDrawable()
            g.cornerRadius = dp(14f).toFloat()
            g.setColor(if (on) Look.accentSoft else Color.TRANSPARENT)
            g.setStroke(dp(1f), if (on) Look.accent else Look.hairline)
            r.background = g
            r.addView(MiniView(this, kind, on))
            val tx = LinearLayout(this)
            tx.orientation = LinearLayout.VERTICAL
            tx.setPadding(dp(14f), 0, 0, 0)
            val t1 = TextView(this)
            t1.text = title
            t1.textSize = 15f
            t1.setTextColor(if (on) Look.accent else Look.ink)
            val t2 = TextView(this)
            t2.text = sub
            t2.textSize = 12f
            t2.setTextColor(Look.inkSoft)
            tx.addView(t1)
            tx.addView(t2)
            r.addView(tx)
            r.setOnClickListener { dlg?.dismiss(); click() }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp(8f)
            box.addView(r, lp)
        }
        val sp = getSharedPreferences("ayar", MODE_PRIVATE)
        head("Sayfa görünümü")
        row(0, "Tek sayfa", "Her seferinde bir sayfa", !spread) {
            spread = false
            sp.edit().putBoolean("cift_$itemId", false).apply()
            showCurrent(); refresh()
        }
        row(1, "Çift sayfa", "Açık defter gibi iki sayfa yan yana", spread) {
            spread = true
            sp.edit().putBoolean("cift_$itemId", true).apply()
            showCurrent(); refresh()
        }
        head("Cilt")
        val bn = arrayOf(
            Triple(2, "Yalnız gölge", "Ortada yumuşak bir katlanma gölgesi"),
            Triple(3, "Düz dikiş", "Ortada kesikli dikiş çizgisi"),
            Triple(4, "Tel spiral", "Ortada spiral tel halkalar")
        )
        for ((i, e) in bn.withIndex()) {
            row(e.first, e.second, e.third, draw.binding == i) {
                draw.binding = i
                sp.edit().putInt("cilt_$itemId", i).apply()
                draw.invalidate()
            }
        }
        head("Sayfa")
        row(5, "Sayfa boyutu ve kâğıt rengi", "A4, A5 gibi boyutlar ve kâğıt rengi", false) { showPageStyleDialog() }
        val sv = ScrollView(this)
        sv.addView(box)
        dlg = AlertDialog.Builder(this)
            .setTitle("Sayfa görünümü")
            .setView(sv)
            .setNegativeButton("Kapat", null)
            .show()
    }

    /** Ayraç işlemleri: yeni ayraç, otomatik tarih ayracı, toplu düzenleme, gün ayraçlarını süzme. */
    private fun showTabMenu(anchor: View) {
        val pm = android.widget.PopupMenu(this, anchor)
        val sp = getSharedPreferences("ayar", MODE_PRIVATE)
        val filt = sp.getBoolean("ayraç_süz_$itemId", true)
        pm.menu.add(0, 1, 1, "Yeni ayraç")
        pm.menu.add(0, 2, 2, "Ayraçları toplu düzenle…")
        pm.menu.add(0, 3, 3, (if (autoTabs) "✓ " else "") + "Otomatik tarih ayracı")
        pm.menu.add(0, 4, 4, (if (filt) "✓ " else "") + "Gün ayraçlarını aya göre süz")
        pm.setOnMenuItemClickListener { mi ->
            when (mi.itemId) {
                1 -> showTabDialog(null)
                2 -> showTabManager()
                3 -> {
                    autoTabs = !autoTabs
                    sp.edit().putBoolean("otoayrac_$itemId", autoTabs).apply()
                    Toast.makeText(this, if (autoTabs) "Gün ayraçları otomatik atanacak" else "Otomatik ayraç kapatıldı", Toast.LENGTH_SHORT).show()
                }
                4 -> {
                    sp.edit().putBoolean("ayraç_süz_$itemId", !filt).apply()
                    rebuildTabs()
                }
            }
            true
        }
        pm.show()
    }

    private fun showAddPlannerDialog() {
        val now = java.util.Calendar.getInstance()
        val y = now.get(java.util.Calendar.YEAR) + if (now.get(java.util.Calendar.MONTH) >= 8) 1 else 0
        val years = intArrayOf(y, y + 1, y - 1)
        AlertDialog.Builder(this)
            .setTitle("Hangi yılın planlayıcısı eklensin?")
            .setItems(years.map { "Planlayıcı $it" }.toTypedArray()) { _, which ->
                AlertDialog.Builder(this)
                    .setTitle("Planlayıcı nereye eklensin?")
                    .setItems(arrayOf("Defterin sonuna", "Açık ikilinin arkasına", "Defterin başına")) { _, where ->
                        val cur = draw.page
                        val built = Planner.build(years[which])
                        for (pg in built.pages) {
                            if (cur.pdfName == null) {
                                pg.width = cur.width
                                pg.height = cur.height
                                pg.paperColor = cur.paperColor
                            }
                        }
                        val ci = nb.pages.indexOf(cur).let { if (it < 0) nb.current else it }
                        val start = when (where) {
                            0 -> nb.pages.size
                            1 -> if (spread) ci - ci % 2 + 2 else ci + 1
                            else -> 0
                        }.coerceIn(0, nb.pages.size)
                        nb.pages.addAll(start, built.pages)
                        nb.tabs.addAll(built.tabs)
                        gotoPage(start)
                        Toast.makeText(this, "Planlayıcı eklendi (sayfa ${start + 1})", Toast.LENGTH_LONG).show()
                    }
                    .setNegativeButton("Vazgeç", null)
                    .show()
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun showTemplateManager() {
        val custom = customTemplates()
        val labels = custom.map { it.name + "  ·  " + it.paper.label + "  (silmek için dokunun)" } + "＋ Yeni şablon oluştur"
        AlertDialog.Builder(this)
            .setTitle("Şablonlarım")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which == custom.size) {
                    showNewTemplateDialog()
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("\"${custom[which].name}\" silinsin mi?")
                        .setPositiveButton("Sil") { _, _ ->
                            saveCustomTemplates(custom.filterIndexed { i, _ -> i != which })
                        }
                        .setNegativeButton("Vazgeç", null)
                        .show()
                }
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    private fun showNewTemplateDialog() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(18f), dp(8f), dp(18f), dp(8f))
        val nameEdit = EditText(this)
        nameEdit.hint = "Şablon adı (örneğin Proje toplantısı)"
        nameEdit.setSingleLine(true)
        val headEdit = EditText(this)
        headEdit.hint = "Sayfa başlığı (boş bırakılabilir)"
        headEdit.setSingleLine(true)
        val dateBox = CheckBox(this)
        dateBox.text = "Başlığa bugünün tarihini yaz, gün ayracına bağla"
        dateBox.isChecked = true
        box.addView(nameEdit)
        box.addView(headEdit)
        box.addView(dateBox)
        var paperIdx = Paper.RULED.ordinal
        val grid = PaperGrid(this, Paper.values().map { Pair(it.label, it) }, paperIdx, draw.page.paperColor) { paperIdx = it }
        box.addView(grid)
        val sv = ScrollView(this)
        sv.addView(box)
        AlertDialog.Builder(this)
            .setTitle("Yeni sayfa şablonu")
            .setView(sv)
            .setPositiveButton("Kaydet") { _, _ ->
                val name = nameEdit.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(this, "Şablona bir ad vermelisiniz", Toast.LENGTH_SHORT).show()
                } else {
                    saveCustomTemplates(
                        customTemplates() + PageTemplate(name, Paper.values()[paperIdx], headEdit.text.toString().trim(), dateBox.isChecked, false)
                    )
                    Toast.makeText(this, "Şablon kaydedildi; artık + düğmesindeki listede", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    // ---- Metin ve çıkartma ----

    private fun showTextDialog(item: PageItem?, x: Float, y: Float) {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(18f), dp(8f), dp(18f), dp(4f))
        val et = EditText(this)
        et.setText(item?.text ?: "")
        et.hint = "Yazınızı yazın (klavye ya da klavyenizin el yazısı girişi)"
        et.minLines = 3
        et.gravity = Gravity.TOP
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            try {
                et.setAutoHandwritingEnabled(true)
            } catch (e: Throwable) {
                // Bu cihazda desteklenmiyorsa klavye girişi yine çalışır.
            }
        }
        box.addView(et)
        var fontIdx = (item?.kind ?: 0) and 255
        val boldBox = CheckBox(this)
        boldBox.text = "Kalın"
        boldBox.isChecked = item != null && (item.kind and 256) != 0
        val italicBox = CheckBox(this)
        italicBox.text = "İtalik"
        italicBox.isChecked = item != null && (item.kind and 512) != 0
        val fontRow = LinearLayout(this)
        fontRow.orientation = LinearLayout.HORIZONTAL
        val fontChips = ArrayList<TextView>()
        val fontIds = ArrayList<Int>()
        fun paintFonts() {
            for ((ci, t) in fontChips.withIndex()) {
                val i = fontIds[ci]
                val g = GradientDrawable()
                g.cornerRadius = dp(10f).toFloat()
                g.setColor(if (i == fontIdx) Look.accentSoft else Color.TRANSPARENT)
                g.setStroke(dp(if (i == fontIdx) 2f else 1f), if (i == fontIdx) Look.accent else Look.hairline)
                t.background = g
            }
        }
        fun fillFonts() {
            fontRow.removeAllViews()
            fontChips.clear()
            fontIds.clear()
            for ((i, nm) in Fonts.choices()) {
                fontIds.add(i)
                val t = TextView(this)
                t.text = "Aa Ğş\n" + nm
                t.gravity = Gravity.CENTER
                t.textSize = 15f
                t.typeface = Fonts.get(i, android.graphics.Typeface.NORMAL)
                t.setTextColor(Look.ink)
                t.setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.setMargins(dp(3f), dp(8f), dp(3f), dp(4f))
                t.layoutParams = lp
                t.setOnClickListener {
                    fontIdx = i
                    paintFonts()
                }
                fontChips.add(t)
                fontRow.addView(t)
            }
            val add = TextView(this)
            add.text = "+\nYazı tipi ekle"
            add.gravity = Gravity.CENTER
            add.textSize = 14f
            add.setTextColor(Look.accent)
            add.setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
            val alp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            alp.setMargins(dp(3f), dp(8f), dp(3f), dp(4f))
            add.layoutParams = alp
            val ag = GradientDrawable()
            ag.cornerRadius = dp(10f).toFloat()
            ag.setStroke(dp(1f), Look.accent, dp(6f).toFloat(), dp(4f).toFloat())
            add.background = ag
            add.setOnClickListener {
                onFontAdded = { fillFonts(); paintFonts() }
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
                intent.addCategory(Intent.CATEGORY_OPENABLE)
                intent.type = "*/*"
                startActivityForResult(intent, REQ_FONT)
            }
            fontRow.addView(add)
            paintFonts()
        }
        fillFonts()
        val fhs = HorizontalScrollView(this)
        fhs.addView(fontRow)
        box.addView(fhs)
        val styleRow = LinearLayout(this)
        styleRow.orientation = LinearLayout.HORIZONTAL
        styleRow.addView(boldBox)
        styleRow.addView(italicBox)
        box.addView(styleRow)
        val sizes = intArrayOf(32, 44, 60, 90)
        val sizeNames = arrayOf("Küçük", "Orta", "Büyük", "Çok büyük")
        val spin = Spinner(this)
        spin.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, sizeNames)
        var si = 1
        if (item != null) {
            var best = 1e9f
            for ((i, s) in sizes.withIndex()) if (Math.abs(item.size - s) < best) { best = Math.abs(item.size - s); si = i }
        }
        spin.setSelection(si)
        box.addView(spin)
        var chosen = item?.color ?: draw.penColor
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        val dots = ArrayList<Pair<View, Int>>()
        fun paintDots() {
            for ((v, c) in dots) {
                val g = GradientDrawable()
                g.shape = GradientDrawable.OVAL
                g.setColor(c)
                if (c == chosen) g.setStroke(dp(3f), Look.accent) else g.setStroke(dp(1f), Look.hairline)
                v.background = g
            }
        }
        for (c in penPalette) {
            val v = View(this)
            val lp = LinearLayout.LayoutParams(dp(30f), dp(30f))
            lp.setMargins(dp(3f), dp(8f), dp(3f), dp(4f))
            v.layoutParams = lp
            v.setOnClickListener {
                chosen = c
                paintDots()
            }
            dots.add(Pair(v, c))
            row.addView(v)
        }
        paintDots()
        val hs = HorizontalScrollView(this)
        hs.addView(row)
        box.addView(hs)
        val b = AlertDialog.Builder(this)
            .setTitle(if (item == null) "Metin kutusu" else "Metni düzenle")
            .setView(box)
            .setPositiveButton("Tamam") { _, _ ->
                val txt = et.text.toString()
                if (txt.isNotBlank()) {
                    if (item == null) {
                        val it = PageItem(PageItem.TEXT, x, y)
                        it.text = txt
                        it.size = sizes[spin.selectedItemPosition].toFloat()
                        it.color = chosen
                        it.kind = fontIdx or (if (boldBox.isChecked) 256 else 0) or (if (italicBox.isChecked) 512 else 0)
                        PageRenderer().fitText(it, minOf(640f, draw.page.width - x - 30f).coerceAtLeast(300f))
                        draw.addItem(it, true)
                    } else {
                        item.text = txt
                        item.size = sizes[spin.selectedItemPosition].toFloat()
                        item.color = chosen
                        item.kind = fontIdx or (if (boldBox.isChecked) 256 else 0) or (if (italicBox.isChecked) 512 else 0)
                        PageRenderer().fitText(item, maxOf(item.w, 400f).coerceAtMost(draw.page.width * 0.9f))
                        draw.itemEdited()
                    }
                }
            }
            .setNegativeButton("Vazgeç", null)
        if (item != null) b.setNeutralButton("Sil") { _, _ -> draw.deleteSelected() }
        val dlg = b.create()
        dlg.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dlg.show()
    }

    /** Bant koleksiyonu: kategoriler, altı renk, isteğe bağlı gizleme bandı (dokununca kalkar, tekrar dokununca kapanır). */
    private fun showTapeDialog() {
        var cat = 0
        var hide = true
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(14f), dp(8f), dp(14f), dp(8f))
        val chipsScroll = HorizontalScrollView(this)
        val chips = LinearLayout(this)
        chips.orientation = LinearLayout.HORIZONTAL
        chipsScroll.addView(chips)
        box.addView(chipsScroll)
        val hideBox = CheckBox(this)
        hideBox.text = "Gizleme bandı: dokununca kalkar, tekrar dokununca kapanır"
        hideBox.isChecked = true
        hideBox.setOnCheckedChangeListener { _, v -> hide = v }
        hideBox.setPadding(0, dp(10f), 0, dp(6f))
        box.addView(hideBox)
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        box.addView(list)
        val sv = ScrollView(this)
        sv.addView(box)
        var dlg: AlertDialog? = null
        lateinit var rebuild: () -> Unit
        rebuild = {
            chips.removeAllViews()
            for ((i, name) in Tapes.categories.withIndex()) {
                val c = TextView(this)
                c.text = name
                c.textSize = 14f
                c.setPadding(dp(14f), dp(8f), dp(14f), dp(8f))
                val g = GradientDrawable()
                g.cornerRadius = dp(18f).toFloat()
                g.setColor(if (i == cat) Look.accentSoft else Color.TRANSPARENT)
                g.setStroke(dp(1f), if (i == cat) Look.accent else Look.hairline)
                c.background = g
                c.setTextColor(if (i == cat) Look.accent else Look.ink)
                c.setOnClickListener { cat = i; rebuild() }
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.rightMargin = dp(8f)
                chips.addView(c, lp)
            }
            list.removeAllViews()
            for (v in 0 until 6) {
                val bmp = Tapes.make(cat, v, false)
                val iv = ImageView(this)
                iv.setImageBitmap(bmp)
                iv.scaleType = ImageView.ScaleType.FIT_CENTER
                iv.adjustViewBounds = true
                iv.setOnClickListener {
                    val b = Tapes.make(cat, v, hide)
                    draw.setTape(b, pngOf(b), hide)
                    draw.tool = Tool.TAPE
                    refresh()
                    Toast.makeText(this, "Bandı koymak için sayfada bir çizgi çekin", Toast.LENGTH_SHORT).show()
                    dlg?.dismiss()
                }
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.bottomMargin = dp(10f)
                list.addView(iv, lp)
            }
        }
        rebuild()
        dlg = AlertDialog.Builder(this)
            .setTitle("Bantlar")
            .setView(sv)
            .setNegativeButton("Kapat", null)
            .show()
    }

    private lateinit var toolsHost: android.widget.FrameLayout
    private var calcPanel: FloatingPanel? = null

    private fun toggleCalculator() {
        val c = calcPanel
        if (c != null && c.parent != null) { c.close(); calcPanel = null; return }
        calcPanel = CalculatorPanel(this, toolsHost)
    }

    private var pomoStrip: PomodoroStrip? = null

    private fun togglePomodoro() {
        val st = pomoStrip ?: return
        st.visibility = if (st.visibility == View.VISIBLE) View.GONE else View.VISIBLE
    }

    private fun showStickerDialog() {
        var dlg: AlertDialog? = null
        val grid = LinearLayout(this)
        grid.orientation = LinearLayout.VERTICAL
        grid.setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
        val sv = ScrollView(this)
        sv.addView(grid)
        val prefs = getSharedPreferences("ayar", MODE_PRIVATE)

        fun fillGroup(ids: IntArray) {
            grid.removeAllViews()
            var row: LinearLayout? = null
            for ((gi, k) in ids.withIndex()) {
                if (gi % 4 == 0) {
                    row = LinearLayout(this)
                    row.orientation = LinearLayout.HORIZONTAL
                    grid.addView(row)
                }
                val v = object : View(this) {
                    override fun onMeasure(w: Int, h: Int) {
                        setMeasuredDimension(dp(86f), dp(86f))
                    }

                    override fun onDraw(c: android.graphics.Canvas) {
                        val asp = Stickers.aspect(k)
                        val box = 62f * d
                        val sw = if (asp >= 1f) box else box * asp
                        val sh = if (asp >= 1f) box / asp else box
                        c.save()
                        c.translate(width / 2f, height / 2f - 6f * d)
                        Stickers.draw(c, k, sw, sh)
                        c.restore()
                        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                        p.setColor(Look.inkSoft)
                        p.textSize = 10f * d
                        p.textAlign = android.graphics.Paint.Align.CENTER
                        c.drawText(Stickers.names[k], width / 2f, height - 4f * d, p)
                    }
                }
                v.setOnClickListener {
                    val asp = Stickers.aspect(k)
                    var w = 240f * asp
                    var h = 240f
                    if (w > 560f) {
                        w = 560f
                        h = w / asp
                    }
                    val c = draw.viewCenterOnPage()
                    val it = PageItem(PageItem.STICKER, c[0], c[1])
                    it.kind = k
                    it.w = w
                    it.h = h
                    draw.tool = Tool.OBJECT
                    draw.addItem(it)
                    refresh()
                    dlg?.dismiss()
                }
                row?.addView(v)
            }
        }

        fun fillMine() {
            grid.removeAllViews()
            val mine = StickerCatalog.list(this)
            val hd = TextView(this)
            hd.text = "Çıkartmalarım (ayırdıklarınız)"
            hd.textSize = 13f
            hd.setTextColor(Look.ink)
            hd.setPadding(dp(4f), dp(16f), dp(4f), dp(6f))
            grid.addView(hd)
            if (mine.isEmpty()) {
                val t = TextView(this)
                t.text = "Henüz yok. Toplu çıkartma görselini seçip \"Çıkartmalara ayır\" derseniz parçalar burada birikir."
                t.textSize = 12f
                t.setTextColor(Look.inkSoft)
                t.setPadding(dp(4f), 0, dp(4f), dp(8f))
                grid.addView(t)
            } else {
                val hint = TextView(this)
                hint.text = "Dokunarak ekleyin; silmek için basılı tutun."
                hint.textSize = 11f
                hint.setTextColor(Look.inkSoft)
                hint.setPadding(dp(4f), 0, dp(4f), dp(6f))
                grid.addView(hint)
                var crow: LinearLayout? = null
                for ((ci, f) in mine.withIndex()) {
                    if (ci % 4 == 0) {
                        crow = LinearLayout(this)
                        crow.orientation = LinearLayout.HORIZONTAL
                        grid.addView(crow)
                    }
                    val opts = android.graphics.BitmapFactory.Options()
                    opts.inSampleSize = 1
                    val tb = android.graphics.BitmapFactory.decodeFile(f.absolutePath, opts) ?: continue
                    val iv = ImageView(this)
                    iv.setImageBitmap(tb)
                    iv.scaleType = ImageView.ScaleType.FIT_CENTER
                    iv.setPadding(dp(5f), dp(5f), dp(5f), dp(5f))
                    iv.setOnClickListener {
                        addCatalogSticker(f, null)
                        dlg?.dismiss()
                    }
                    iv.setOnLongClickListener {
                        AlertDialog.Builder(this).setTitle("Bu çıkartma katalogdan silinsin mi?")
                            .setPositiveButton("Sil") { _, _ -> f.delete(); dlg?.dismiss(); showStickerDialog() }
                            .setNegativeButton("Vazgeç", null).show()
                        true
                    }
                    crow?.addView(iv, LinearLayout.LayoutParams(dp(86f), dp(86f)))
                }
            }
        }

        // sol menü: kategoriler (gündelik olanlar başta), altında diğer eklentiler
        val side = LinearLayout(this)
        side.orientation = LinearLayout.VERTICAL
        side.setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
        val catViews = ArrayList<TextView>()
        fun paintCats(sel: Int) {
            for ((i, t) in catViews.withIndex()) {
                val g = android.graphics.drawable.GradientDrawable()
                g.cornerRadius = dp(12f).toFloat()
                g.setColor(if (i == sel) Look.accentSoft else Color.TRANSPARENT)
                t.background = g
                t.setTypeface(null, if (i == sel) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            }
        }
        val cats = ArrayList<Pair<String, () -> Unit>>()
        for ((gName, gIds) in Stickers.groups) cats.add(Pair("$gName (${gIds.size})") { fillGroup(gIds) })
        cats.add(Pair("Çıkartmalarım") { fillMine() })
        val head = TextView(this)
        head.text = "Kategoriler"
        head.textSize = 13f
        head.setTextColor(Look.inkSoft)
        head.setPadding(dp(8f), 0, 0, dp(6f))
        side.addView(head)
        for ((i, c) in cats.withIndex()) {
            val t = TextView(this)
            t.text = c.first
            t.textSize = 14f
            t.setTextColor(Look.ink)
            t.setPadding(dp(12f), dp(10f), dp(10f), dp(10f))
            t.setOnClickListener {
                prefs.edit().putInt("cikartma_kategori", i).apply()
                paintCats(i)
                c.second()
                sv.scrollTo(0, 0)
            }
            catViews.add(t)
            side.addView(t, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        val sideHead = TextView(this)
        sideHead.text = "Diğer eklentiler"
        sideHead.textSize = 13f
        sideHead.setTextColor(Look.inkSoft)
        sideHead.setPadding(dp(8f), dp(16f), 0, dp(8f))
        side.addView(sideHead)
        fun sideBtn(label: String, act: () -> Unit) {
            val b = TextView(this)
            b.text = label
            b.textSize = 15f
            b.setTextColor(Look.ink)
            b.gravity = Gravity.CENTER_VERTICAL
            b.setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            val g = android.graphics.drawable.GradientDrawable()
            g.cornerRadius = dp(14f).toFloat()
            g.setColor(Look.accentSoft)
            b.background = g
            b.setOnClickListener { dlg?.dismiss(); act() }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp(8f)
            side.addView(b, lp)
        }
        sideBtn("Tablo ekle") { showTableDialog() }
        sideBtn("Yapışkan not ekle") { showStickyDialog() }
        sideBtn("Washi bantlar") { showTapeDialog() }
        sideBtn("Galeriden resim") { pickImage() }
        sideBtn("Hatırlatıcılarım") {
            val bd = ReminderBoard(this)
            AlertDialog.Builder(this).setTitle("Hatırlatıcılarım").setView(bd)
                .setPositiveButton("Kapat", null).show()
        }
        val start = prefs.getInt("cikartma_kategori", 0).coerceIn(0, cats.size - 1)
        paintCats(start)
        cats[start].second()
        val sideScroll = ScrollView(this)
        sideScroll.addView(side)
        val wrap = LinearLayout(this)
        wrap.orientation = LinearLayout.HORIZONTAL
        wrap.addView(sideScroll, LinearLayout.LayoutParams(dp(250f), dp(560f)))
        wrap.addView(sv, LinearLayout.LayoutParams(0, dp(560f), 1f))
        dlg = AlertDialog.Builder(this)
            .setTitle("Çıkartmalar ve eklentiler")
            .setView(wrap)
            .setPositiveButton("Seç ve taşı") { _, _ ->
                draw.tool = Tool.OBJECT
                refresh()
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    private fun pickImage() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.type = "image/*"
        startActivityForResult(intent, REQ_IMAGE)
    }

    private fun addImageFrom(uri: Uri) {
        Thread {
            try {
                val mime = contentResolver.getType(uri) ?: ""
                val bounds = android.graphics.BitmapFactory.Options()
                bounds.inJustDecodeBounds = true
                contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 3600) sample *= 2
                val opts = android.graphics.BitmapFactory.Options()
                opts.inSampleSize = sample
                var bmp = contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }
                    ?: throw java.io.IOException("Resim açılamadı")
                val maxSide = 2400f
                val sc = maxSide / maxOf(bmp.width, bmp.height)
                if (sc < 1f) {
                    bmp = android.graphics.Bitmap.createScaledBitmap(bmp, (bmp.width * sc).toInt(), (bmp.height * sc).toInt(), true)
                }
                val png = mime.contains("png") || mime.contains("webp") || mime.contains("gif")
                val bos = java.io.ByteArrayOutputStream()
                if (png) bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bos)
                else bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, bos)
                val bytes = bos.toByteArray()
                val b = bmp
                runOnUiThread {
                    val c = draw.viewCenterOnPage()
                    val it = PageItem(PageItem.IMAGE, c[0], c[1])
                    val asp = b.width.toFloat() / b.height
                    it.w = if (asp >= 1f) 520f else 520f * asp
                    it.h = it.w / asp
                    it.data = bytes
                    it.bmp = b
                    draw.tool = Tool.OBJECT
                    draw.addItem(it)
                    refresh()
                }
            } catch (e: Throwable) {
                runOnUiThread { Toast.makeText(this, "Resim eklenemedi", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    override fun dispatchKeyEvent(e: android.view.KeyEvent): Boolean {
        if (e.action == android.view.KeyEvent.ACTION_DOWN && e.repeatCount == 0) {
            val k = e.keyCode
            if (k !in intArrayOf(android.view.KeyEvent.KEYCODE_BACK, 24, 25)) {
                info.text = "v$versionText · son tuş kodu: $k (kalem=" + (if (draw.tool == Tool.ERASER) "silgi" else "kalem") + ")"
            }
            // 308-311: kalem düğmesi/dokunuşu tuş olayları (STYLUS_BUTTON_PRIMARY... TAP)
            // 718: bu cihazda kalemin çift dokunuşu/düğmesi olarak görülen tuş kodu
            if ((k in 308..311 || k == 718) && draw.penDoubleTap) {
                draw.togglePenEraser()
                return true
            }
        }
        return super.dispatchKeyEvent(e)
    }

    private fun toggleSettings(anchor: View) {
        val p = settingsPopup ?: return
        if (p.isShowing) p.dismiss() else p.showAsDropDown(anchor, 0, dp(2f))
    }

    private fun setToolWidth(v: Float) {
        when (sliderTool()) {
            Tool.HIGHLIGHTER -> draw.hlWidthDp = v
            Tool.ERASER -> draw.eraserRadiusDp = v
            else -> draw.penWidthDp = v
        }
        refresh()
    }

    /** Kalınlık seviyelerini, seçili aracın altında açılan listede hızlı seçim olarak gösterir. */
    private fun rebuildPresets() {
        presetRow.removeAllViews()
        val st = sliderTool()
        val values = when (st) {
            Tool.HIGHLIGHTER -> floatArrayOf(8f, 14f, 22f, 32f)
            Tool.ERASER -> floatArrayOf(8f, 14f, 22f, 30f)
            else -> floatArrayOf(1f, 2f, 4f, 7f, 12f, 20f)
        }
        val cur = when (st) {
            Tool.HIGHLIGHTER -> draw.hlWidthDp
            Tool.ERASER -> draw.eraserRadiusDp
            else -> draw.penWidthDp
        }
        val color = when (st) {
            Tool.HIGHLIGHTER -> draw.hlColor
            Tool.ERASER -> Color.rgb(120, 124, 132)
            else -> draw.penColor
        }
        for (v in values) {
            val on = Math.abs(cur - v) < 0.5f
            val chip = object : View(this) {
                private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                override fun onDraw(c: android.graphics.Canvas) {
                    val dia = (4f + v * 1.1f).coerceAtMost(28f) * d
                    val cx = width / 2f
                    val cy = height / 2f
                    if (on) {
                        paint.style = android.graphics.Paint.Style.FILL
                        paint.setColor(Look.accentSoft)
                        c.drawRoundRect(3f * d, 3f * d, width - 3f * d, height - 3f * d, 10f * d, 10f * d, paint)
                    }
                    paint.style = android.graphics.Paint.Style.FILL
                    paint.setColor(color)
                    c.drawCircle(cx, cy, dia / 2f, paint)
                }
            }
            val lp = LinearLayout.LayoutParams(dp(48f), dp(44f))
            lp.setMargins(dp(2f), 0, dp(2f), dp(4f))
            chip.layoutParams = lp
            chip.setOnClickListener { setToolWidth(v) }
            presetRow.addView(chip)
        }
    }

    private fun colorButton(): View {
        val t = TextView(this)
        t.text = "Renk seç"
        t.textSize = 13f
        t.setPadding(dp(12f), dp(4f), dp(12f), dp(4f))
        t.setTextColor(Look.accent)
        val g = GradientDrawable()
        g.setColor(Look.accentSoft)
        g.cornerRadius = dp(10f).toFloat()
        t.background = g
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(dp(6f), dp(4f), dp(6f), dp(4f))
        t.layoutParams = lp
        t.setOnClickListener { showColorDialog() }
        return t
    }

    private fun showColorDialog() {
        val initial = if (draw.tool == Tool.HIGHLIGHTER) draw.hlColor else draw.penColor
        val picker = ColorPickerView(this, initial)
        AlertDialog.Builder(this)
            .setTitle("Renk seç")
            .setView(picker)
            .setPositiveButton("Seç") { _, _ ->
                rememberColor(picker.color)
                applyColor(picker.color)
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun refresh() {
        for ((t, b) in toolButtons) b.active = draw.tool == t
        fingerBtn.active = draw.fingerDraw
        pageLabel.text = if (spread && nb.current + 1 < nb.pages.size)
            " ${nb.current + 1}–${nb.current + 2} / ${nb.pages.size} "
        else " ${nb.current + 1} / ${nb.pages.size} "
        spreadBtn.active = spread
        rulerBtn.active = draw.rulerOn
        rebuildPresets()
        rebuildKinds()
        refreshItemBar()
        rebuildTabs()

        val st = sliderTool()
        // silgi için basınç, fosforlu düzleştirme ve bekletme ayarları anlamsızdır; yalnızca ilgili araçta görünür
        popPress?.visibility = if (st == Tool.PEN || st == Tool.HIGHLIGHTER) View.VISIBLE else View.GONE
        popSnap?.visibility = if (st == Tool.HIGHLIGHTER) View.VISIBLE else View.GONE
        popHold?.visibility = if (st == Tool.PEN || st == Tool.HIGHLIGHTER) View.VISIBLE else View.GONE
        popScribble?.visibility = if (st == Tool.PEN || st == Tool.ERASER) View.VISIBLE else View.GONE
        popStab?.visibility = if (st == Tool.PEN) View.VISIBLE else View.GONE
        popEraseBtns?.visibility = if (st == Tool.ERASER) View.VISIBLE else View.GONE
        popDTap?.visibility = if (st == Tool.PEN || st == Tool.ERASER) View.VISIBLE else View.GONE
        popPalm?.visibility = if (st == Tool.PEN || st == Tool.ERASER) View.VISIBLE else View.GONE
        // silginin boyutu ve ön izlemesi araç çubuğunda zaten var; pencerede yalnız karalama seçeneği kalır
        val eraserOnly = st == Tool.ERASER
        popSliderRow?.visibility = if (eraserOnly) View.GONE else View.VISIBLE
        preview.visibility = if (eraserOnly) View.GONE else View.VISIBLE
        presetRow.visibility = if (eraserOnly) View.GONE else View.VISIBLE
        val range = when (st) {
            Tool.HIGHLIGHTER -> Pair(6, 40)
            Tool.ERASER -> Pair(6, 30)
            else -> Pair(1, 24)
        }
        val cur = when (st) {
            Tool.HIGHLIGHTER -> draw.hlWidthDp
            Tool.ERASER -> draw.eraserRadiusDp
            else -> draw.penWidthDp
        }
        sliderMin = range.first
        seek.max = range.second - range.first
        seek.progress = (cur - range.first).toInt()
        sliderLabel.text = sliderText(cur)

        rebuildSwatches()
        preview.invalidate()
    }

    private fun sliderText(v: Float): String {
        val name = if (sliderTool() == Tool.ERASER) "Silgi boyutu: " else "Kalınlık: "
        return name + v.toInt()
    }

    private fun step(): Int = if (spread) 2 else 1

    /** Açık sayfa(lar)ı çizim alanına yükler; çift sayfa görünümünde çift numaralı sayfadan başlayan ikiliyi gösterir. */
    private fun showCurrent() {
        // PDF sayfasıysa bağlantıları önceden hazırla (ilk dokunuşta beklememek için)
        nb.pages.getOrNull(nb.current)?.pdfName?.let { PdfLinks.get(pdfDir(), it) }
        if (spread) {
            nb.current -= nb.current % 2
            if (nb.current + 1 >= nb.pages.size) {
                // Çift sayfa görünümünde her zaman bir ikili olsun diye boş eş sayfa eklenir.
                val l = nb.pages[nb.current]
                val np = if (l.pdfName == null) PageData(l.width, l.height, l.paper) else PageData(1200f, 1697f, Paper.BLANK)
                if (l.pdfName == null) np.paperColor = l.paperColor
                nb.pages.add(np)
                scheduleSave()
            }
        }
        val left = nb.pages[nb.current]
        val right = if (spread && nb.current + 1 < nb.pages.size) nb.pages[nb.current + 1] else null
        draw.showPage(left, right)
    }

    private fun gotoPage(i: Int) {
        if (i < 0 || i >= nb.pages.size) return
        nb.current = i
        showCurrent()
        refresh()
        scheduleSave()
    }

    private fun addPage() {
        val cur = draw.page
        val np = PageData(cur.width, cur.height, cur.paper)
        np.paperColor = cur.paperColor
        askPlacement { m -> insertNewPage(cur, np, m) }
    }

    /** Çift sayfa görünümünde yeni ikili (sayfa çevirmiş gibi) açık ikilinin arkasına eklenir; hangi tarafın şablonlu olacağı sorulur. 0: yalnız sol, 1: yalnız sağ, 2: ikisi de. Tek sayfa görünümünde -1. */
    private fun askPlacement(onPick: (Int) -> Unit) {
        // Çift sayfa görünümünde taraf sorulmaz: seçilen şablonla iki sayfa birlikte eklenir.
        // Tek tek değiştirmek için "+" menüsündeki "Açık sayfayı şablonla değiştir" kullanılır.
        onPick(if (spread) 2 else -1)
    }

    /** Yeni ikiliyi açık ikilinin hemen arkasına koyar. Seçilmeyen taraf, mevcut sayfanın kâğıt stiliyle gelir ve sonradan "+" menüsündeki "Açık sayfayı şablonla değiştir" ile ayrı ayrı düzenlenebilir. */
    private fun insertNewPage(cur: PageData, pg: PageData, mode: Int) {
        val idx = nb.pages.indexOf(cur).let { if (it < 0) nb.current else it }
        if (mode < 0) {
            nb.pages.add(idx + 1, pg)
            gotoPage(idx + 1)
            return
        }
        // Seçilen taraf açık ikilide zaten boş bir sayfaysa, yeni ikili eklemek yerine o sayfa doldurulur
        if ((mode == 0 || mode == 1) && pg.dateKey == 0 && pg.pdfName == null) {
            val base = idx - idx % 2
            val tgtIdx = base + mode
            val tgt = nb.pages.getOrNull(tgtIdx)
            if (tgt != null && tgt.pdfName == null && tgt.strokes.isEmpty() && tgt.items.isEmpty() && tgt.dateKey == 0) {
                tgt.paper = pg.paper
                tgt.paperColor = pg.paperColor
                tgt.calYear = pg.calYear
                tgt.calMonth = pg.calMonth
                for (x in pg.items) tgt.items.add(x)
                gotoPage(base)
                return
            }
        }
        val at = idx - idx % 2 + 2
        val plain = if (cur.pdfName == null) cur.paper else Paper.BLANK
        val mate = PageData(pg.width, pg.height, if (mode == 2) pg.paper else plain)
        mate.paperColor = pg.paperColor
        if (mode == 2) {
            for (x in pg.items) {
                if (x.type != PageItem.TEXT) continue
                val c = PageItem(PageItem.TEXT, x.x, x.y)
                c.text = x.text; c.size = x.size; c.color = x.color; c.w = x.w; c.h = x.h; c.kind = x.kind
                mate.items.add(c)
            }
        }
        if (mode == 1) {
            nb.pages.add(at, mate)
            nb.pages.add(at + 1, pg)
        } else {
            nb.pages.add(at, pg)
            nb.pages.add(at + 1, mate)
        }
        gotoPage(at)
    }

    private fun deleteCurrentPage() {
        val idx = nb.pages.indexOf(draw.page).let { if (it < 0) nb.current else it }
        if (!removePageAt(idx)) return
        showCurrent()
        refresh()
        scheduleSave()
    }

    private fun pickPdf() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.type = "application/pdf"
        startActivityForResult(intent, REQ_PDF)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        if (requestCode == REQ_SPEECH) {
            val said = data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!said.isNullOrBlank()) addTextBlock(said)
            return
        }
        val uri = data?.data ?: return
        when (requestCode) {
            REQ_PDF -> importPdfFrom(uri)
            REQ_EXPORT -> exportPdfTo(uri)
            REQ_BACKUP -> backupTo(uri)
            REQ_RESTORE -> restoreFrom(uri)
            REQ_IMAGE -> addImageFrom(uri)
            REQ_FONT -> addFontFrom(uri)
        }
    }

    private fun startSpeech() {
        val intent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        intent.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        intent.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, java.util.Locale.getDefault().toLanguageTag())
        intent.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Konuşun")
        try {
            startActivityForResult(intent, REQ_SPEECH)
        } catch (e: Exception) {
            Toast.makeText(this, "Bu cihazda konuşmayı yazıya çeviren bir hizmet bulunamadı (Google ses tanıma gerekir)", Toast.LENGTH_LONG).show()
        }
    }

    private var onFontAdded: (() -> Unit)? = null

    private fun addFontFrom(uri: Uri) {
        Thread {
            var ok = false
            try {
                var name = "yazi_tipi"
                contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val ix = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (ix >= 0 && c.moveToFirst()) name = c.getString(ix) ?: name
                }
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null && bytes.size < 30_000_000) ok = Fonts.addFont(File(filesDir, "fonts"), name, bytes)
            } catch (e: Exception) {
                ok = false
            }
            runOnUiThread {
                if (ok) {
                    Toast.makeText(this, "Yazı tipi eklendi", Toast.LENGTH_SHORT).show()
                    onFontAdded?.invoke()
                } else {
                    Toast.makeText(this, "Bu dosya yazı tipi olarak açılamadı (.ttf ya da .otf olmalı)", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun importPdfFrom(uri: Uri) {
        Toast.makeText(this, "PDF ekleniyor...", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val name = PdfStore.importPdf(this, uri, pdfDir())
                val src = PdfStore.source(pdfDir(), name)
                val sizes = ArrayList<Pair<Int, Int>>()
                for (i in 0 until src.pageCount()) sizes.add(src.pageSize(i))
                runOnUiThread { insertPdfPages(name, sizes) }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "PDF açılamadı (şifreli ya da bozuk olabilir)", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun saveWithMessage() {
        handler.removeCallbacks(saveRunnable)
        try {
            Storage.save(nb, notebookFile())
            val t = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            Toast.makeText(
                this,
                "Defter uygulamanın içine kaydedildi ($t). Dosya olarak almak için \"PDF kaydet\" ya da \"Yedek\" düğmesini kullanın.",
                Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Kaydedilemedi", Toast.LENGTH_LONG).show()
        }
    }

    private fun showBackupDialog() {
        AlertDialog.Builder(this)
            .setTitle("Yedek")
            .setItems(arrayOf("Yedek dosyası oluştur (yeri siz seçersiniz)", "Yedek dosyasından geri yükle")) { _, which ->
                if (which == 0) {
                    saveNow()
                    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
                    intent.addCategory(Intent.CATEGORY_OPENABLE)
                    intent.type = "application/zip"
                    intent.putExtra(Intent.EXTRA_TITLE, "NotUygulamam-yedek.zip")
                    startActivityForResult(intent, REQ_BACKUP)
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("Geri yükle")
                        .setMessage("Seçtiğiniz yedek şu anki defterin yerine geçecek. Şu anki defter uygulama içinde bir önceki sürüm olarak saklanır. Devam edilsin mi?")
                        .setPositiveButton("Dosya seç") { _, _ ->
                            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
                            intent.addCategory(Intent.CATEGORY_OPENABLE)
                            intent.type = "application/zip"
                            startActivityForResult(intent, REQ_RESTORE)
                        }
                        .setNegativeButton("Vazgeç", null)
                        .show()
                }
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    private fun backupTo(uri: Uri) {
        Toast.makeText(this, "Yedek hazırlanıyor...", Toast.LENGTH_SHORT).show()
        val nbFile = notebookFile()
        val dir = pdfDir()
        Thread {
            try {
                val out = contentResolver.openOutputStream(uri) ?: throw java.io.IOException("Dosya açılamadı")
                out.use { Backup.write(nbFile, dir, it) }
                runOnUiThread { Toast.makeText(this, "Yedek kaydedildi", Toast.LENGTH_LONG).show() }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Yedek kaydedilemedi", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun restoreFrom(uri: Uri) {
        Toast.makeText(this, "Yedek yükleniyor...", Toast.LENGTH_SHORT).show()
        val nbFile = notebookFile()
        val dir = pdfDir()
        Thread {
            var ok = false
            try {
                val input = contentResolver.openInputStream(uri) ?: throw java.io.IOException("Dosya açılamadı")
                ok = input.use { Backup.restore(it, nbFile, dir) }
            } catch (e: Exception) {
                ok = false
            }
            runOnUiThread {
                val loaded = if (ok) Storage.load(nbFile) else null
                if (loaded != null) {
                    nb = loaded
                    showCurrent()
                    refresh()
                    Toast.makeText(this, "Yedek yüklendi", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this, "Yedek yüklenemedi", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun startExport() {
        saveNow()
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.type = "application/pdf"
        intent.putExtra(Intent.EXTRA_TITLE, "defter.pdf")
        startActivityForResult(intent, REQ_EXPORT)
    }

    private fun exportPdfTo(uri: Uri) {
        Toast.makeText(this, "PDF hazırlanıyor, sayfa sayısına göre biraz sürebilir...", Toast.LENGTH_LONG).show()
        val snapshot = nb.pages.map { it.snapshot() }
        val dir = pdfDir()
        Thread {
            try {
                val out = contentResolver.openOutputStream(uri) ?: throw java.io.IOException("Dosya açılamadı")
                out.use { PdfExporter.export(snapshot, dir, it) }
                runOnUiThread { Toast.makeText(this, "PDF kaydedildi", Toast.LENGTH_LONG).show() }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "PDF kaydedilemedi", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private var linkWaitShown = false

    /** İçe aktarılan PDF'teki sayfa içi bağlantıyı izler (ör. ajandadaki ay ve gün sekmeleri). */
    private fun followPdfLink(pg: PageData, fx: Float, fy: Float): Boolean {
        // kendi ajandamız: aylık bakışta güne dokununca o günün sayfasına git
        if (pg.paper == Paper.MONTH_L || pg.paper == Paper.MONTH_R) {
            val k = minOf(pg.width / 1200f, pg.height / 1700f)
            val tx = (fx * pg.width - (pg.width - 1200f * k) / 2f) / k
            val ty = (fy * pg.height - (pg.height - 1700f * k) / 2f) / k
            val key = PageRenderer().monthHalfDayAt(pg, tx, ty)
            if (key == 0) return false
            val idx = nb.pages.indexOfFirst { it.dateKey == key && it.paper == Paper.DAY_L }
            if (idx < 0) return false
            gotoPage(idx)
            return true
        }
        val name = pg.pdfName ?: return false
        val m = PdfLinks.get(pdfDir(), name)
        if (m == null) {
            if (!linkWaitShown) {
                linkWaitShown = true
                Toast.makeText(this, "PDF bağlantıları hazırlanıyor, birkaç saniye sonra tekrar dokunun", Toast.LENGTH_SHORT).show()
            }
            return false
        }
        val pad = 0.004f
        val l = m[pg.pdfIndex]?.lastOrNull { fx >= it.x0 - pad && fx <= it.x1 + pad && fy >= it.y0 - pad && fy <= it.y1 + pad } ?: return false
        val idx = nb.pages.indexOfFirst { it.pdfName == name && it.pdfIndex == l.target }
        if (idx < 0) {
            Toast.makeText(this, "Bağlantının gittiği sayfa defterde yok (silinmiş olabilir)", Toast.LENGTH_SHORT).show()
            return true
        }
        gotoPage(idx)
        return true
    }

    private fun insertPdfPages(name: String, sizes: List<Pair<Int, Int>>) {
        if (sizes.isEmpty()) return
        val at = nb.current + 1
        for (i in sizes.indices) {
            val (w, h) = sizes[i]
            val pg = PageData(1200f, 1200f * h / w, Paper.BLANK)
            pg.pdfName = name
            pg.pdfIndex = i
            nb.pages.add(at + i, pg)
        }
        gotoPage(at)
        Toast.makeText(this, "${sizes.size} sayfa eklendi", Toast.LENGTH_SHORT).show()
        // sayfa içi bağlantılar arka planda okunur; parmakla dokununca çalışır
        PdfLinks.get(pdfDir(), name) { runOnUiThread {
            val n = PdfLinks.get(pdfDir(), name)?.values?.sumOf { it.size } ?: 0
            if (n > 0) Toast.makeText(this, "PDF'teki $n bağlantı etkin: parmakla dokunarak gidebilirsiniz", Toast.LENGTH_LONG).show()
        } }
    }

    /** Açık sayfanın ayı (yyyymm): sayfanın tarihinden, yoksa takvim sayfasından, yoksa geriye doğru en yakın tarihli sayfadan bulunur. */
    private fun contextMonth(): Int {
        fun keyOf(p: PageData): Int =
            if (p.dateKey > 0) p.dateKey / 100 else if (p.calMonth in 1..12 && p.calYear > 0) p.calYear * 100 + p.calMonth else 0
        fun calOf(p: PageData): Int = if (p.calMonth in 1..12 && p.calYear > 0) p.calYear * 100 + p.calMonth else 0
        // Görünen sayfalar arasında takvim (ay) sayfası varsa onun ayı esas alınır
        val seen = ArrayList<PageData>()
        seen.add(nb.pages[nb.current])
        if (spread && nb.current + 1 < nb.pages.size) seen.add(nb.pages[nb.current + 1])
        for (p in seen) { val k = calOf(p); if (k != 0) return k }
        for (p in seen) { val k = keyOf(p); if (k != 0) return k }
        var i = nb.current
        while (i >= 0) { val k = keyOf(nb.pages[i]); if (k != 0) return k; i-- }
        i = nb.current + 1
        while (i < nb.pages.size) { val k = keyOf(nb.pages[i]); if (k != 0) return k; i++ }
        return todayKey() / 100
    }

    private fun rebuildTabs() {
        val filter = getSharedPreferences("ayar", MODE_PRIVATE).getBoolean("ayraç_süz_$itemId", true)
        val ctx = contextMonth()
        val sorted = nb.tabs.filter { !(filter && it.auto && it.target.dateKey / 100 != ctx) }
            .sortedBy { nb.pages.indexOf(it.target) }
        var active: Tab? = null
        for (t in sorted) if (nb.pages.indexOf(t.target) <= nb.current) active = t
        draw.setTabs(sorted, active)
    }

    private fun showTabDialog(existing: Tab?) {
        val pad = dp(16f)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(pad, dp(8f), pad, 0)

        val nameEdit = EditText(this)
        nameEdit.setSingleLine(true)
        nameEdit.hint = "Ayraç adı (kısa olursa iyi görünür)"
        nameEdit.filters = arrayOf(InputFilter.LengthFilter(24))
        nameEdit.setText(existing?.label ?: (nb.tabs.size + 1).toString())
        nameEdit.setSelectAllOnFocus(true)
        box.addView(nameEdit)

        var chosen = existing?.color ?: tabPalette[nb.tabs.size % tabPalette.size]
        val swatches = ArrayList<Pair<View, Int>>()
        fun paint() {
            for ((v, c) in swatches) {
                val g = GradientDrawable()
                g.shape = GradientDrawable.OVAL
                g.setColor(c)
                if (c == chosen) g.setStroke(dp(4f), Look.accent) else g.setStroke(dp(1f), Color.LTGRAY)
                v.background = g
            }
        }
        val colorLabel = TextView(this)
        colorLabel.text = "Renk"
        colorLabel.setPadding(0, dp(12f), 0, dp(2f))
        box.addView(colorLabel)
        for (rowStart in 0 until tabPalette.size step 6) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for (k in rowStart until minOf(rowStart + 6, tabPalette.size)) {
                val c = tabPalette[k]
                val v = View(this)
                val lp = LinearLayout.LayoutParams(dp(38f), dp(38f))
                lp.setMargins(dp(4f), dp(4f), dp(4f), dp(4f))
                v.layoutParams = lp
                v.setOnClickListener {
                    chosen = c
                    paint()
                }
                swatches.add(Pair(v, c))
                row.addView(v)
            }
            box.addView(row)
        }
        paint()

        val pageLabelText = TextView(this)
        pageLabelText.text = "Gideceği sayfa"
        pageLabelText.setPadding(0, dp(12f), 0, dp(2f))
        box.addView(pageLabelText)
        val spin = Spinner(this)
        val names = nb.pages.mapIndexed { i, _ -> "Sayfa ${i + 1}" }
        spin.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
        val startIdx = if (existing != null) nb.pages.indexOf(existing.target) else nb.current
        spin.setSelection(startIdx.coerceIn(0, nb.pages.size - 1))
        box.addView(spin)

        val sideLabel = TextView(this)
        sideLabel.text = "Hangi kenarda dursun? (Sol: kendi ayraçlarınız, Sağ: tarihler, Üst: ayrı notlar)"
        sideLabel.setPadding(0, dp(12f), 0, dp(2f))
        box.addView(sideLabel)
        val sideGroup = android.widget.RadioGroup(this)
        sideGroup.orientation = LinearLayout.HORIZONTAL
        for (s in 0 until Tab.SIDES) {
            val rb = android.widget.RadioButton(this)
            rb.id = 300 + s
            rb.text = Tab.SIDE_NAMES[s] + " " + nb.sideCount(s) + "/" + Tab.CAP[s]
            sideGroup.addView(rb)
        }
        val startSide = existing?.side ?: nb.freeSide(0).let { if (it < 0) 0 else it }
        sideGroup.check(300 + startSide)
        box.addView(sideGroup)

        val scroll = ScrollView(this)
        scroll.addView(box)
        val b = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Yeni ayraç" else "Ayracı düzenle")
            .setView(scroll)
            .setPositiveButton(if (existing == null) "Ekle" else "Kaydet") { _, _ ->
                val label = nameEdit.text.toString().trim().ifEmpty { (nb.tabs.size + 1).toString() }
                val target = nb.pages[spin.selectedItemPosition.coerceIn(0, nb.pages.size - 1)]
                val side = (sideGroup.checkedRadioButtonId - 300).coerceIn(0, 2)
                val taken = nb.sideCount(side) - (if (existing != null && existing.side == side) 1 else 0)
                if (taken >= Tab.CAP[side]) {
                    Toast.makeText(this, Tab.SIDE_NAMES[side] + " kenar dolu (en çok " + Tab.CAP[side] + " ayraç). Başka bir kenar seçin ya da eski ayraçlardan birini silin.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                if (existing == null) {
                    nb.tabs.add(Tab(label, chosen, target, false, side))
                } else {
                    existing.label = label
                    existing.color = chosen
                    existing.target = target
                    existing.side = side
                }
                refresh()
                scheduleSave()
            }
            .setNegativeButton("Vazgeç", null)
        if (existing != null) {
            b.setNeutralButton("Ayracı sil") { _, _ ->
                nb.tabs.remove(existing)
                refresh()
                scheduleSave()
            }
        }
        b.show()
    }

    private fun showMoreMenu(anchor: View) {
        val m = android.widget.PopupMenu(this, anchor)
        val names = arrayOf(
            "PDF ekle", "Şablonla yeni sayfa", "Kaydet", "PDF olarak dışa aktar",
            "Bu defterin yedeği", "Bu sayfadaki çizimleri temizle", "Bu sayfayı sil",
            "Sayfa boyutu ve kâğıt rengi",
            "Otomatik tarih ayracı: " + (if (autoTabs) "açık (kapatmak için dokunun)" else "kapalı (açmak için dokunun)"),
            "Kalemle çift dokunuş (kalem ↔ silgi): " + (if (draw.penDoubleTap) "açık" else "kapalı"),
            "Şablonlarım",
            "Planlayıcıyı bu deftere ekle (yıllık takvim, 12 ay, ayraçlar)",
            "Cetvel: " + (if (draw.rulerOn) "açık (kapatmak için dokunun)" else "kapalı (açmak için dokunun)"),
            "Tablo ekle (satır ve sütun sayısı seçerek)",
            "Yapışkan not ekle",
            "Hatırlatıcılarım (defter dışı notlar)",
            "Ayraçları toplu düzenle…",
            "Ekran kenarına yapışkan not koy (sürüklenir, her sayfada sabit)",
            "Cilt görünümü: " + arrayOf("yalnız gölge", "düz dikiş", "tel spiral")[draw.binding.coerceIn(0, 2)] + " (değiştirmek için dokunun)",
            "Gün ayraçlarını aya göre süz: " + (if (getSharedPreferences("ayar", MODE_PRIVATE).getBoolean("ayraç_süz_$itemId", true)) "açık" else "kapalı")
        )
        val groups = listOf(
            "Defter ve dosya" to listOf(0, 3, 4, 26),
            "Yardım" to listOf(30, 31)
        )
        for ((gi, g) in groups.withIndex()) {
            val sub = m.menu.addSubMenu(0, 100 + gi, gi, g.first)
            for (id in g.second) {
                val label = when (id) {
                    20 -> "Şablonlar (önizleme, renk, sol/sağ ayrı uygulama)"
                    24 -> "Sayfa görünümü: " + (if (spread) "çift sayfa" else "tek sayfa") + " (değiştirmek için dokunun)"
                    25 -> "Avuç içi reddi: " + (if (draw.palmReject) "açık" else "kapalı") + " (kalem yakındayken parmak dokunuşunu yok sayar)"
                    26 -> "Sayfadan flaş kart yap (ön ve arka yüzü sayfadan seçin)"
                    32 -> "Lazer işaretçi (iz bırakmadan göstermek için)"
                    30 -> "Simgeler ve ne işe yaradıkları (i)"
                    31 -> "Konuşmayı yazıya çevir (metin kutusu olarak ekler)"
                    22 -> "Hesap makinesi (sürüklenir, aç / kapat)"
                    23 -> "Pomodoro zamanlayıcı (durum satırında, aç / kapat)"
                    21 -> "Çizgi dengeleme: " + (if (draw.stabilize == 0) "kapalı" else "%" + draw.stabilize) + " (ayarlamak için dokunun)"
                    else -> names[id]
                }
                sub.add(0, id, id, label)
            }
        }
        m.setOnMenuItemClickListener { mi ->
            when (mi.itemId) {
                0 -> pickPdf()
                20 -> showTemplateScreen()
                24 -> {
                    spread = !spread
                    getSharedPreferences("ayar", MODE_PRIVATE).edit().putBoolean("cift_$itemId", spread).apply()
                    showCurrent()
                    refresh()
                }
                25 -> {
                    draw.palmReject = !draw.palmReject
                    getSharedPreferences("ayar", MODE_PRIVATE).edit().putBoolean("avuc", draw.palmReject).apply()
                    Toast.makeText(this, "Avuç içi reddi " + (if (draw.palmReject) "açık" else "kapalı"), Toast.LENGTH_SHORT).show()
                }
                26 -> startCardCapture()
                32 -> { draw.tool = Tool.LASER; settingsPopup?.dismiss(); refresh(); Toast.makeText(this, "Lazer işaretçi: sayfada parmağınızla ya da kalemle gösterin, iz kalmaz. Başka araç seçince kapanır.", Toast.LENGTH_LONG).show() }
                30 -> Help.show(this, { dp(it) }, getSharedPreferences("ayar", MODE_PRIVATE))
                31 -> startSpeech()
                22 -> toggleCalculator()
                23 -> togglePomodoro()
                21 -> {
                    val box = LinearLayout(this)
                    box.orientation = LinearLayout.VERTICAL
                    box.setPadding(dp(24f), dp(12f), dp(24f), dp(4f))
                    val label = TextView(this)
                    label.textSize = 15f
                    val bar = SeekBar(this)
                    bar.max = 100
                    bar.progress = draw.stabilize
                    fun upd(v: Int) { label.text = if (v == 0) "Kapalı" else "%$v" }
                    upd(draw.stabilize)
                    bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(sb: SeekBar?, v: Int, fromUser: Boolean) {
                            draw.stabilize = v
                            getSharedPreferences("ayar", MODE_PRIVATE).edit().putInt("denge100", v).apply()
                            upd(v)
                        }
                        override fun onStartTrackingTouch(sb: SeekBar?) {}
                        override fun onStopTrackingTouch(sb: SeekBar?) {}
                    })
                    val hint = TextView(this)
                    hint.text = "Yükseldikçe çizgi daha düzgün olur, ama kalemin ucunun biraz gerisinde kalır."
                    hint.textSize = 12f
                    hint.setTextColor(Look.inkSoft)
                    hint.setPadding(0, dp(8f), 0, 0)
                    box.addView(label)
                    box.addView(bar)
                    box.addView(hint)
                    AlertDialog.Builder(this).setTitle("Çizgi dengeleme").setView(box).setPositiveButton("Tamam", null).show()
                }
                1 -> showNewPageMenu(anchor)
                2 -> saveWithMessage()
                3 -> startExport()
                4 -> showBackupDialog()
                5 -> draw.clearAll()
                6 -> confirmDeletePage()
                7 -> showPageStyleDialog()
                8 -> {
                    autoTabs = !autoTabs
                    getSharedPreferences("ayar", MODE_PRIVATE).edit().putBoolean("otoayrac_$itemId", autoTabs).apply()
                    Toast.makeText(this, if (autoTabs) "Gün ayraçları otomatik atanacak" else "Otomatik ayraç kapatıldı", Toast.LENGTH_SHORT).show()
                }
                9 -> {
                    draw.penDoubleTap = !draw.penDoubleTap
                    getSharedPreferences("ayar", MODE_PRIVATE).edit().putBoolean("kalem_cift3", draw.penDoubleTap).apply()
                }
                10 -> showTemplateManager()
                11 -> showAddPlannerDialog()
                12 -> {
                    val on = draw.toggleRuler()
                    if (on) Toast.makeText(this, "Cetvel: parmakla taşıyın, uçlarından döndürün. Kalemle yakınından çizerseniz çizgi cetvele oturur.", Toast.LENGTH_LONG).show()
                }
                13 -> showTableDialog()
                14 -> showStickyDialog()
                16 -> showTabManager()
                18 -> {
                    draw.binding = (draw.binding + 1) % 3
                    getSharedPreferences("ayar", MODE_PRIVATE).edit().putInt("cilt_$itemId", draw.binding).apply()
                }
                17 -> MarginNotes.edit(this, itemId.ifEmpty { "ana" }, null, 1) { refreshMargins() }
                19 -> {
                    val sp = getSharedPreferences("ayar", MODE_PRIVATE)
                    sp.edit().putBoolean("ayraç_süz_$itemId", !sp.getBoolean("ayraç_süz_$itemId", true)).apply()
                    rebuildTabs()
                }
                15 -> {
                    val bd = ReminderBoard(this)
                    AlertDialog.Builder(this).setTitle("Hatırlatıcılarım").setView(bd)
                        .setPositiveButton("Kapat", null).show()
                }
            }
            true
        }
        m.show()
    }

    private fun moveSelectionTo(target: PageData, label: String) {
        if (draw.lassoMoveTo(target)) {
            Toast.makeText(this, "Seçim $label taşındı (bu sayfanın geri alma geçmişi sıfırlandı)", Toast.LENGTH_SHORT).show()
            scheduleSave()
        }
    }

    private fun showLassoModeMenu(anchor: View) {
        val pm = android.widget.PopupMenu(this, anchor)
        pm.menu.add(0, 1, 1, (if (!draw.lassoCut) "● " else "○ ") + "Bütün nesneler: bölgeye değen çizgi ve nesne tümüyle seçilir")
        pm.menu.add(0, 2, 2, (if (draw.lassoCut) "● " else "○ ") + "Kesip al: çizgiler bölge sınırından kesilir, yalnız içerideki parça seçilir")
        pm.setOnMenuItemClickListener { mi ->
            draw.lassoCut = mi.itemId == 2
            getSharedPreferences("ayar", MODE_PRIVATE).edit().putBoolean("lasso_kes", draw.lassoCut).apply()
            Toast.makeText(this, if (draw.lassoCut) "Kesip al kipi" else "Bütün nesneler kipi", Toast.LENGTH_SHORT).show()
            true
        }
        pm.show()
    }

    private fun showLaserColorMenu(anchor: View) {
        val names = arrayOf("Kırmızı", "Mavi", "Yeşil", "Sarı", "Mor", "Turuncu")
        val cols = intArrayOf(
            Color.rgb(230, 30, 40), Color.rgb(40, 100, 240), Color.rgb(40, 170, 70),
            Color.rgb(250, 200, 20), Color.rgb(150, 60, 200), Color.rgb(255, 130, 20)
        )
        val pm = android.widget.PopupMenu(this, anchor)
        for (i in names.indices) pm.menu.add(0, i, i, (if (draw.laserColor == cols[i]) "● " else "○ ") + names[i])
        pm.setOnMenuItemClickListener { mi ->
            draw.laserColor = cols[mi.itemId]
            getSharedPreferences("ayar", MODE_PRIVATE).edit().putInt("lazer_renk", cols[mi.itemId]).apply()
            true
        }
        pm.show()
    }

    private fun cellsOf(it: PageItem): MutableList<String> {
        val rows = it.kind and 255
        val cols = (it.kind shr 8) and 255
        val parts = it.text.split('\u001f')
        return MutableList(rows * cols) { i -> parts.getOrElse(i) { "" } }
    }

    private fun showCellDialog(item: PageItem, r: Int, c: Int) {
        val cols = (item.kind shr 8) and 255
        val cells = cellsOf(item)
        val et = EditText(this)
        et.setText(cells[r * cols + c])
        et.setSelection(et.text.length)
        et.minLines = 2
        val box = LinearLayout(this)
        box.setPadding(dp(20f), dp(8f), dp(20f), 0)
        box.addView(et, LinearLayout.LayoutParams(-1, -2))
        AlertDialog.Builder(this).setTitle("Hücre (" + (r + 1) + ". satır, " + (c + 1) + ". sütun)").setView(box)
            .setPositiveButton("Tamam") { _, _ ->
                cells[r * cols + c] = et.text.toString().replace('\u001f', ' ')
                item.text = cells.joinToString("\u001f")
                draw.itemEdited()
            }
            .setNeutralButton("Tablo ayarları") { _, _ -> showTableSettings(item) }
            .setNegativeButton("Vazgeç", null).show()
    }

    private fun showTableSettings(item: PageItem) {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20f), dp(8f), dp(20f), dp(8f))
        fun picker(label: String, max: Int, v: Int): android.widget.NumberPicker {
            val t = TextView(this); t.text = label; box.addView(t)
            val np = android.widget.NumberPicker(this)
            np.minValue = 1; np.maxValue = max; np.value = v
            box.addView(np)
            return np
        }
        val oldRows = item.kind and 255
        val oldCols = (item.kind shr 8) and 255
        val rows = picker("Satır sayısı", 40, oldRows)
        val cols = picker("Sütun sayısı", 12, oldCols)
        val head = CheckBox(this)
        head.text = "İlk satır başlık (renkli)"
        head.isChecked = (item.kind shr 16) and 1 != 0
        box.addView(head)
        AlertDialog.Builder(this).setTitle("Tablo ayarları").setView(box)
            .setPositiveButton("Uygula") { _, _ ->
                val old = cellsOf(item)
                val nr = rows.value
                val nc = cols.value
                val out = MutableList(nr * nc) { i ->
                    val rr = i / nc
                    val cc = i % nc
                    if (rr < oldRows && cc < oldCols) old[rr * oldCols + cc] else ""
                }
                item.text = out.joinToString("\u001f")
                item.kind = nr or (nc shl 8) or ((if (head.isChecked) 1 else 0) shl 16)
                draw.itemEdited()
            }
            .setNegativeButton("Vazgeç", null).show()
    }

    private fun showTabManager() {
        if (nb.tabs.isEmpty()) {
            Toast.makeText(this, "Henüz ayraç yok", Toast.LENGTH_SHORT).show()
            return
        }
        val list = nb.tabs.sortedBy { nb.pages.indexOf(it.target) }
        val labels = list.map { it.label + "   ·   " + Tab.SIDE_NAMES[it.side.coerceIn(0, 2)] + (if (it.auto) " (gün)" else "") + "   ·   sayfa " + (nb.pages.indexOf(it.target) + 1) }.toTypedArray()
        val checked = BooleanArray(list.size)
        val dlg = AlertDialog.Builder(this).setTitle("Ayraçları toplu düzenle")
            .setMultiChoiceItems(labels, checked) { _, i, c -> checked[i] = c }
            .setPositiveButton("Seçilenlere işlem…") { _, _ ->
                val sel = list.filterIndexed { i, _ -> checked[i] }
                if (sel.isEmpty()) {
                    Toast.makeText(this, "Önce ayraç seçin", Toast.LENGTH_SHORT).show()
                } else {
                    val acts = arrayOf("Sola al", "Sağa al", "Üste al", "Rengini değiştir", "Sil")
                    AlertDialog.Builder(this).setTitle(sel.size.toString() + " ayraç").setItems(acts) { _, w ->
                        when (w) {
                            0, 1, 2 -> {
                                var skipped = 0
                                for (t in sel) {
                                    if (t.auto && w != 1) { skipped++; continue }
                                    if (!t.auto && nb.sideCount(w) >= Tab.CAP[w] && t.side != w) { skipped++; continue }
                                    t.side = w
                                }
                                if (skipped > 0) Toast.makeText(this, skipped.toString() + " ayraç taşınamadı (kenar dolu ya da gün ayracı)", Toast.LENGTH_LONG).show()
                            }
                            3 -> {
                                val cs = tabPalette
                                AlertDialog.Builder(this).setTitle("Renk").setItems(cs.indices.map { "Renk " + (it + 1) }.toTypedArray()) { _, k ->
                                    for (t in sel) t.color = cs[k]
                                    refresh(); scheduleSave()
                                }.show()
                                return@setItems
                            }
                            else -> nb.tabs.removeAll(sel.toSet())
                        }
                        refresh(); scheduleSave()
                    }.show()
                }
            }
            .setNeutralButton("Otomatik düzen") { _, _ ->
                nb.relayoutTabs()
                refresh(); scheduleSave()
                Toast.makeText(this, "Gün, ay ve yıl ayraçları sağa, kendi ayraçlarınız sola dizildi", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Kapat", null)
        dlg.show()
    }

    private fun showTableDialog() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20f), dp(8f), dp(20f), dp(8f))
        fun spin(label: String, max: Int, def: Int): android.widget.NumberPicker {
            val t = TextView(this); t.text = label; box.addView(t)
            val np = android.widget.NumberPicker(this)
            np.minValue = 1; np.maxValue = max; np.value = def
            box.addView(np)
            return np
        }
        val rows = spin("Satır sayısı", 20, 4)
        val cols = spin("Sütun sayısı", 10, 3)
        AlertDialog.Builder(this).setTitle("Tablo ekle").setView(box)
            .setPositiveButton("Ekle") { _, _ ->
                draw.addTable(rows.value, cols.value)
                draw.tool = Tool.OBJECT
                refresh()
                Toast.makeText(this, "Hücreyi düzenlemek için tabloya bir kez dokunup seçin, sonra hücreye dokunun. Sağ alt köşeden büyütülür.", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Vazgeç", null).show()
    }

    private fun showStickyDialog() {
        val colors = intArrayOf(
            Color.rgb(255, 238, 140), Color.rgb(255, 205, 210), Color.rgb(200, 230, 201), Color.rgb(187, 222, 251)
        )
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20f), dp(8f), dp(20f), dp(8f))
        val et = EditText(this)
        et.hint = "Not metni (boş bırakıp kalemle de yazabilirsiniz)"
        et.minLines = 3
        box.addView(et)
        val grp = android.widget.RadioGroup(this)
        grp.orientation = LinearLayout.HORIZONTAL
        val names = arrayOf("Sarı", "Pembe", "Yeşil", "Mavi")
        for (i in names.indices) {
            val rb = android.widget.RadioButton(this); rb.text = names[i]; rb.id = 100 + i
            grp.addView(rb)
        }
        grp.check(100)
        box.addView(grp)
        val outside = CheckBox(this)
        outside.text = "Sayfaya değil, ekranın kenarına koy (tüm sayfalarda sabit; sürükleyip istediğiniz yere taşıyın)"
        box.addView(outside)
        AlertDialog.Builder(this).setTitle("Yapışkan not").setView(box)
            .setPositiveButton("Ekle") { _, _ ->
                val col = colors[(grp.checkedRadioButtonId - 100).coerceIn(0, 3)]
                if (outside.isChecked) {
                    val nbId = itemId.ifEmpty { "ana" }
                    val l = MarginNotes.load(this, nbId)
                    l.add(MarginNotes.Note(System.currentTimeMillis(), et.text.toString().trim(), col, 1))
                    MarginNotes.save(this, nbId, l)
                    refreshMargins()
                    return@setPositiveButton
                }
                val bmp = makeStickyBitmap(et.text.toString(), col, emptyList())
                val bos = java.io.ByteArrayOutputStream()
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bos)
                val c = draw.viewCenterOnPage()
                val it = PageItem(PageItem.IMAGE, c[0], c[1])
                it.w = 460f; it.h = 460f
                it.kind = DrawView.STICKY_KIND
                it.text = et.text.toString().trim()
                it.color = col
                it.data = bos.toByteArray(); it.bmp = bmp; it.above = false
                draw.tool = Tool.OBJECT
                draw.addItem(it)
                refresh()
            }
            .setNegativeButton("Vazgeç", null).show()
    }

    private fun makeStickyBitmap(text: String, color: Int, ink: List<MarginNotes.Ink>): android.graphics.Bitmap {
        val s = 460
        val bmp = android.graphics.Bitmap.createBitmap(s, s, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        p.color = Color.argb(60, 0, 0, 0)
        c.drawRect(22f, 26f, s - 6f, s - 4f, p)
        p.color = color
        c.drawRect(14f, 14f, s - 14f, s - 14f, p)
        p.color = Color.argb(40, 0, 0, 0)
        val fold = android.graphics.Path()
        fold.moveTo(s - 14f, s - 90f); fold.lineTo(s - 90f, s - 14f); fold.lineTo(s - 14f, s - 14f); fold.close()
        c.drawPath(fold, p)
        if (text.isNotBlank()) {
            val tp = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            tp.color = Color.rgb(60, 50, 40); tp.textSize = 36f
            tp.typeface = Fonts.get(2, 0)
            val lay = android.text.StaticLayout.Builder.obtain(text, 0, text.length, tp, s - 80).build()
            c.save(); c.translate(40f, 40f); lay.draw(c); c.restore()
        }
        val ip = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        ip.style = android.graphics.Paint.Style.STROKE
        ip.strokeCap = android.graphics.Paint.Cap.ROUND
        ip.strokeJoin = android.graphics.Paint.Join.ROUND
        ip.strokeWidth = 6f
        for (st in ink) {
            if (st.pts.size < 4) continue
            ip.color = st.color
            val path = android.graphics.Path()
            path.moveTo(st.pts[0] * s, st.pts[1] * s)
            var i = 2
            while (i + 1 < st.pts.size) { path.lineTo(st.pts[i] * s, st.pts[i + 1] * s); i += 2 }
            c.drawPath(path, ip)
        }
        return bmp
    }

    private fun showPageStyleDialog() {
        val cur = draw.page
        val chooser = PageStyleChooser(this, cur.width, cur.height, cur.paperColor)
        val all = CheckBox(this)
        all.text = "Defterdeki tüm sayfalara uygula (PDF sayfaları hariç)"
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20f), dp(8f), dp(20f), dp(8f))
        box.addView(chooser)
        box.addView(all)
        val sv = ScrollView(this)
        sv.addView(box)
        AlertDialog.Builder(this)
            .setTitle("Sayfa boyutu ve kâğıt rengi")
            .setView(sv)
            .setPositiveButton("Uygula") { _, _ ->
                val targets = if (all.isChecked) nb.pages else arrayListOf(cur)
                for (pg in targets) {
                    if (pg.pdfName != null) continue
                    pg.width = chooser.pageW
                    pg.height = chooser.pageH
                    pg.paperColor = chooser.pageColor
                }
                showCurrent()
                refresh()
                scheduleSave()
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun confirmDeletePage() {
        if (nb.pages.size <= 1) {
            Toast.makeText(this, "Defterde tek sayfa kaldı, silinemez", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Bu sayfa silinsin mi?")
            .setMessage("Sayfa ${nb.current + 1} ve üstündeki yazılar silinecek. Bu işlem geri alınamaz.")
            .setPositiveButton("Sil") { _, _ -> deleteCurrentPage() }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun showTemplatePageDialog() {
        var dlg: AlertDialog? = null
        val entries = Paper.values().map { Pair(it.label, it) }
        val grid = PaperGrid(this, entries, -1, draw.page.paperColor) { which ->
            dlg?.dismiss()
            run {
                val cur = draw.page
                val pg = if (cur.pdfName == null) PageData(cur.width, cur.height, Paper.values()[which])
                else PageData(1200f, 1697f, Paper.values()[which])
                if (cur.pdfName == null) pg.paperColor = cur.paperColor
                askPlacement { m -> insertNewPage(cur, pg, m) }
            }
        }
        val sv = android.widget.ScrollView(this)
        sv.addView(grid)
        dlg = AlertDialog.Builder(this)
            .setTitle("Yeni sayfa için şablon")
            .setView(sv)
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private lateinit var desk: DeskLayer

    /** Kenar notlarını yeniler. */
    private fun refreshMargins() {
        desk.refresh()
        desk.requestLayout()
    }

    /** Yapışkan not sayfa dışına bırakılınca küçülüp masaya (ekrana) yerleşir. */
    private fun stickyToDesk(item: PageItem, sx: Float, sy: Float) {
        val nbId = itemId.ifEmpty { "ana" }
        val l = MarginNotes.load(this, nbId)
        val n = MarginNotes.Note(System.currentTimeMillis(), item.text, item.color, 1)
        val fw = desk.width.coerceAtLeast(1)
        val fh = desk.height.coerceAtLeast(1)
        n.fx = ((sx - desk.cardPx / 2f) / fw).coerceIn(0f, 1f - desk.cardPx.toFloat() / fw)
        n.fy = ((sy - desk.cardPx / 2f) / fh).coerceIn(0f, 1f - desk.cardPx.toFloat() / fh)
        l.add(n)
        MarginNotes.save(this, nbId, l)
        refreshMargins()
        refresh()
        scheduleSave()
        Toast.makeText(this, "Not ekranın kenarına alındı; tüm sayfalarda sabit kalır. Sayfaya geri sürükleyebilirsiniz.", Toast.LENGTH_LONG).show()
    }

    /** Masadaki not sayfanın üzerine bırakılınca sayfaya yapışır. */
    private fun dropNoteOnPage(note: MarginNotes.Note, cx: Float, cy: Float) {
        val nbId = itemId.ifEmpty { "ana" }
        val bmp = makeStickyBitmap(note.text, note.color, note.ink)
        val bos = java.io.ByteArrayOutputStream()
        bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bos)
        val it = PageItem(PageItem.IMAGE, 0f, 0f)
        it.w = 460f; it.h = 460f
        it.kind = DrawView.STICKY_KIND
        it.text = note.text
        it.color = note.color
        it.data = bos.toByteArray(); it.bmp = bmp
        val l = MarginNotes.load(this, nbId)
        l.removeAll { x -> x.id == note.id }
        MarginNotes.save(this, nbId, l)
        draw.tool = Tool.OBJECT
        draw.addItemAtScreen(it, cx, cy)
        desk.post { refreshMargins() }
        refresh()
        scheduleSave()
    }

    private fun refreshItemBar() {
        if (!::itemBar.isInitialized) return
        val sel = draw.selectedItem
        val show = sel != null && (draw.tool == Tool.TEXT || draw.tool == Tool.OBJECT)
        itemBar.visibility = if (show) View.VISIBLE else View.GONE
        if (sel != null) layerBtn.text = if (sel.above) "Çizginin üstünde" else "Çizginin altında"
        val img = sel != null && sel.type == PageItem.IMAGE && sel.kind != DrawView.STICKY_KIND && sel.kind != DrawView.TAPE_KIND
        splitBtn.visibility = if (img) View.VISIBLE else View.GONE
        cutBtn.visibility = if (img) View.VISIBLE else View.GONE
    }

    private fun pngOf(b: android.graphics.Bitmap): ByteArray {
        val bos = java.io.ByteArrayOutputStream()
        b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bos)
        return bos.toByteArray()
    }

    private fun bitmapOf(it: PageItem): android.graphics.Bitmap? {
        it.bmp?.let { return it }
        val d = it.data ?: return null
        return android.graphics.BitmapFactory.decodeByteArray(d, 0, d.size)
    }

    /** Toplu çıkartma görselini arka plandan ayrıştırır; parçalar kataloğa ya da sayfaya konur. */
    private fun splitSelectedImage() {
        val item = draw.selectedItem ?: return
        val src = bitmapOf(item) ?: return
        val wait = AlertDialog.Builder(this).setTitle("Çıkartmalar ayrılıyor…").setMessage("Görsel taranıyor, birkaç saniye sürebilir.").setCancelable(false).show()
        Thread {
            val pieces = try { ImageTools.split(src) } catch (e: Throwable) { emptyList() }
            runOnUiThread {
                wait.dismiss()
                if (pieces.isEmpty()) {
                    Toast.makeText(this, "Ayrılacak çıkartma bulunamadı", Toast.LENGTH_LONG).show()
                    return@runOnUiThread
                }
                AlertDialog.Builder(this)
                    .setTitle(pieces.size.toString() + " çıkartma bulundu")
                    .setMessage("Parçalar Çıkartmalar penceresinin altındaki \"Çıkartmalarım\" bölümünde birikir; istediğinizi oradan seçersiniz, gereksizleri basılı tutup silebilirsiniz.")
                    .setPositiveButton("Kataloğa ekle") { _, _ ->
                        Thread {
                            for ((i, pc) in pieces.withIndex()) StickerCatalog.add(this, pc.bmp, i)
                            runOnUiThread {
                                Toast.makeText(this, "Çıkartmalar kataloğa eklendi", Toast.LENGTH_SHORT).show()
                                showStickerDialog()
                            }
                        }.start()
                    }
                    .setNeutralButton("Sayfada ayır") { _, _ ->
                        val made = ArrayList<PageItem>()
                        val rad = Math.toRadians(item.rot.toDouble())
                        val cs = Math.cos(rad).toFloat()
                        val sn = Math.sin(rad).toFloat()
                        for (pc in pieces) {
                            val ox = (pc.cx - 0.5f) * item.w
                            val oy = (pc.cy - 0.5f) * item.h
                            val n = PageItem(PageItem.IMAGE, item.x + ox * cs - oy * sn, item.y + ox * sn + oy * cs)
                            n.w = pc.w * item.w
                            n.h = pc.h * item.h
                            n.rot = item.rot
                            n.bmp = pc.bmp
                            n.data = pngOf(pc.bmp)
                            made.add(n)
                        }
                        draw.replaceItem(item, made)
                        refresh()
                    }
                    .setNegativeButton("Vazgeç", null)
                    .show()
            }
        }.start()
    }

    /** Katalogdaki çıkartmayı sayfaya koyar: pos verilmişse o ekran noktasına, yoksa görünen alanın ortasına. */
    private fun addCatalogSticker(f: java.io.File, pos: FloatArray?) {
        val bmp = android.graphics.BitmapFactory.decodeFile(f.absolutePath) ?: return
        val it = PageItem(PageItem.IMAGE, 0f, 0f)
        val k = 320f / maxOf(bmp.width, bmp.height)
        it.w = bmp.width * k
        it.h = bmp.height * k
        it.bmp = bmp
        it.data = f.readBytes()
        draw.tool = Tool.OBJECT
        if (pos == null) {
            val c = draw.viewCenterOnPage()
            it.x = c[0]; it.y = c[1]
            draw.addItem(it)
        } else if (draw.screenInsideSpread(pos[0], pos[1])) {
            draw.addItemAtScreen(it, pos[0], pos[1])
        } else {
            Toast.makeText(this, "Çıkartmayı sayfanın üzerine bırakın", Toast.LENGTH_SHORT).show()
            return
        }
        refresh()
    }

    /** Kement ile görselin bir bölümünü kesip ayrı çıkartma yapar. */
    private fun cutSelectedImage() {
        val item = draw.selectedItem ?: return
        val src = bitmapOf(item) ?: return
        draw.onImageCut = { target, pts ->
            val poly = FloatArray(pts.size)
            var i = 0
            while (i + 1 < pts.size) {
                val q = draw.itemToBitmapPoint(target, pts[i], pts[i + 1], src.width, src.height)
                poly[i] = q[0]; poly[i + 1] = q[1]
                i += 2
            }
            val res = ImageTools.cut(src, poly)
            if (res == null) {
                Toast.makeText(this, "Kesilecek bölge görselin üzerinde değil ya da çok küçük", Toast.LENGTH_SHORT).show()
            } else {
                val rest = PageItem(PageItem.IMAGE, target.x, target.y)
                rest.w = target.w; rest.h = target.h; rest.rot = target.rot
                rest.bmp = res.remaining; rest.data = pngOf(res.remaining)
                val rad = Math.toRadians(target.rot.toDouble())
                val cs = Math.cos(rad).toFloat()
                val sn = Math.sin(rad).toFloat()
                val kx = target.w / src.width
                val ky = target.h / src.height
                val ox = ((res.box.centerX()) * kx) - target.w / 2f
                val oy = ((res.box.centerY()) * ky) - target.h / 2f
                val cut = PageItem(PageItem.IMAGE, target.x + ox * cs - oy * sn, target.y + ox * sn + oy * cs)
                cut.w = res.box.width() * kx
                cut.h = res.box.height() * ky
                cut.rot = target.rot
                cut.bmp = res.piece; cut.data = pngOf(res.piece)
                rest.above = target.above
                draw.replaceItem(target, listOf(rest, cut))
                refresh()
                Toast.makeText(this, "Kesilen bölge ayrı çıkartma oldu; sürükleyip taşıyabilirsiniz.", Toast.LENGTH_LONG).show()
            }
        }
        draw.startImageCut(item)
    }

    private fun buildItemBar(): LinearLayout {
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.background = bar(dp(22f).toFloat())
        bar.elevation = dp(8f).toFloat()
        bar.setPadding(dp(8f), dp(4f), dp(8f), dp(4f))
        fun chip(label: String, action: () -> Unit): TextView {
            val t = TextView(this)
            t.text = label
            t.textSize = 13f
            t.setTextColor(Look.ink)
            t.setPadding(dp(12f), dp(9f), dp(12f), dp(9f))
            t.setOnClickListener {
                action()
                refreshItemBar()
            }
            bar.addView(t)
            return t
        }
        chip("En arkaya") { draw.itemToBack() }
        chip("Arkaya") { draw.itemBackward() }
        chip("Öne") { draw.itemForward() }
        chip("En öne") { draw.itemToFront() }
        splitBtn = chip("Çıkartmalara ayır") { splitSelectedImage() }
        cutBtn = chip("Kement ile kes") { cutSelectedImage() }
        layerBtn = chip("Çizginin altında") { draw.toggleAbove() }
        layerBtn.setTextColor(Look.accent)
        chip("Çoğalt") { draw.duplicateSelected() }
        chip("Sil") { draw.deleteSelected() }.setTextColor(Color.rgb(176, 60, 60))
        bar.visibility = View.GONE
        return bar
    }

    private fun removePageAt(idx: Int): Boolean {
        if (nb.pages.size <= 1 || idx !in nb.pages.indices) return false
        val gone = nb.pages[idx]
        nb.pages.removeAt(idx)
        if (nb.current >= nb.pages.size) nb.current = nb.pages.size - 1
        val heir = nb.pages[minOf(idx, nb.pages.size - 1)]
        val dead = ArrayList<Tab>()
        for (t in nb.tabs) {
            if (t.target !== gone) continue
            if (t.auto) {
                val same = if (gone.dateKey != 0) nb.pages.firstOrNull { it.dateKey == gone.dateKey } else null
                if (same != null) t.target = same else dead.add(t)
            } else {
                t.target = heir
            }
        }
        nb.tabs.removeAll(dead)
        return true
    }

    /** Sayfaları küçük resimleriyle listeler; yukarı/aşağı okla sıralanır, çoğaltılır ve silinir. */
    private fun showPagesDialog() {
        val keep = draw.page
        val list = android.widget.ListView(this)
        list.divider = null
        list.setPadding(dp(8f), dp(4f), dp(8f), dp(4f))
        list.clipToPadding = false
        var dlg: AlertDialog? = null
        lateinit var rebuild: () -> Unit
        fun glyph(label: String, on: Boolean, action: () -> Unit): TextView {
            val t = TextView(this)
            t.text = label
            t.textSize = 18f
            t.gravity = Gravity.CENTER
            t.setTextColor(if (on) Look.accent else Look.hairline)
            val lp = LinearLayout.LayoutParams(dp(44f), dp(44f))
            t.layoutParams = lp
            if (on) t.setOnClickListener {
                action()
                scheduleSave()
                rebuild()
            }
            return t
        }
        fun rowFor(i: Int): View {
            val pg = nb.pages[i]
            run {
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_VERTICAL
                row.setPadding(0, dp(4f), 0, dp(4f))
                val th = PageThumb(this, pg)
                th.setOnClickListener {
                    dlg?.dismiss()
                    gotoPage(i)
                }
                row.addView(th)
                val tn = nb.tabs.filter { it.target === pg }.joinToString(", ") { it.label }
                val kind = if (pg.pdfName != null) "PDF sayfa ${pg.pdfIndex + 1}" else pg.paper.label
                val tv = TextView(this)
                val extra = ArrayList<String>()
                if (pg.dateKey != 0) extra.add("${pg.dateKey % 100} ${Planner.SHORT[(pg.dateKey / 100 % 100 - 1).coerceIn(0, 11)]}")
                if (tn.isNotEmpty()) extra.add("ayraç: $tn")
                tv.text = "Sayfa ${i + 1}\n$kind" + (if (extra.isEmpty()) "" else "\n" + extra.joinToString(" · "))
                tv.textSize = 13f
                tv.setTextColor(if (pg === keep) Look.accent else Look.ink)
                tv.setPadding(dp(12f), 0, dp(6f), 0)
                tv.setOnClickListener {
                    dlg?.dismiss()
                    gotoPage(i)
                }
                row.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(glyph("▲", i > 0) { java.util.Collections.swap(nb.pages, i, i - 1) })
                row.addView(glyph("▼", i < nb.pages.size - 1) { java.util.Collections.swap(nb.pages, i, i + 1) })
                row.addView(glyph("⧉", true) {
                    val cp = pg.snapshot()
                    cp.items.clear()
                    for (it in pg.items) cp.items.add(it.copy())
                    nb.pages.add(i + 1, cp)
                })
                row.addView(glyph("✕", nb.pages.size > 1) { removePageAt(i) })
                return row
            }
        }
        // yüzlerce sayfada hepsini birden çizmek programı donduruyordu; liste yalnızca ekrandaki satırları oluşturur
        val adapter = object : android.widget.BaseAdapter() {
            override fun getCount() = nb.pages.size
            override fun getItem(position: Int): Any = nb.pages[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View = rowFor(position)
        }
        list.adapter = adapter
        rebuild = { adapter.notifyDataSetChanged() }
        val sv = list
        dlg = AlertDialog.Builder(this)
            .setTitle("Sayfalar (▲▼ sıralar, ⧉ çoğaltır, ✕ siler)")
            .setView(sv)
            .setNegativeButton("Kapat", null)
            .create()
        dlg.setOnDismissListener {
            val at = nb.pages.indexOf(keep)
            nb.current = if (at >= 0) at else minOf(nb.current, nb.pages.size - 1)
            showCurrent()
            refresh()
            scheduleSave()
        }
        dlg.show()
    }

    private fun showPaperDialog() {
        val r = draw.spreadRight()
        if (r == null) { showPaperGrid(listOf(draw.page), "Kağıt stili (bu sayfa)"); return }
        val l = draw.spreadLeft()
        AlertDialog.Builder(this)
            .setTitle("Hangi sayfanın kâğıt stili değişsin?")
            .setItems(arrayOf("Sol sayfa", "Sağ sayfa", "İki sayfa birden")) { _, which ->
                when (which) {
                    0 -> showPaperGrid(listOf(l), "Kağıt stili (sol sayfa)")
                    1 -> showPaperGrid(listOf(r), "Kağıt stili (sağ sayfa)")
                    else -> showPaperGrid(listOf(l, r), "Kağıt stili (iki sayfa)")
                }
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    /** Yıllık, aylık takvim ve kapak sayfaları için yıl (ve ay) seçtirir. */
    private fun askCalendar(targets: List<PageData>, done: () -> Unit) {
        val first = targets[0]
        val nowY = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        val years = (nowY - 2..nowY + 5).toList()
        AlertDialog.Builder(this)
            .setTitle("Hangi yıl?")
            .setItems(years.map { it.toString() }.toTypedArray()) { _, w ->
                val y = years[w]
                fun apply(m: Int) {
                    for (t in targets) { t.calYear = y; if (m > 0) t.calMonth = m }
                    if (nb.pages.contains(first)) draw.setPaperFor(targets, first.paper)
                    refresh()
                    done()
                }
                if (first.paper.isMonthly()) {
                    AlertDialog.Builder(this)
                        .setTitle("Hangi ay?")
                        .setItems(Planner.MONTHS) { _, m -> apply(m + 1) }
                        .show()
                } else apply(0)
            }
            .setNegativeButton("Bugünkü tarih") { _, _ ->
                val now = java.util.Calendar.getInstance()
                for (t in targets) { t.calYear = now.get(java.util.Calendar.YEAR); if (first.paper.isMonthly()) t.calMonth = now.get(java.util.Calendar.MONTH) + 1 }
                if (nb.pages.contains(first)) draw.setPaperFor(targets, first.paper)
                refresh()
                done()
            }
            .show()
    }

    private fun showPaperGrid(targets: List<PageData>, title: String) {
        var dlg: AlertDialog? = null
        val entries = Paper.values().map { Pair(it.label, it) }
        val grid = PaperGrid(this, entries, targets[0].paper.ordinal, targets[0].paperColor) { which ->
            val chosen = Paper.values()[which]
            draw.setPaperFor(targets, chosen)
            refresh()
            dlg?.dismiss()
            if (chosen == Paper.YEAR || chosen.isMonthly() || chosen == Paper.COVER) askCalendar(targets) {}
        }
        val sv = android.widget.ScrollView(this)
        sv.addView(grid)
        dlg = AlertDialog.Builder(this)
            .setTitle(title)
            .setView(sv)
            .setNegativeButton("Kapat", null)
            .show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Crash.install(this)
        Stickers.init(assets)
        itemId = intent.getStringExtra("id") ?: ""
        spread = getSharedPreferences("ayar", MODE_PRIVATE).getBoolean("cift_$itemId", false)
        d = resources.displayMetrics.density
        Fonts.init(assets, File(filesDir, "fonts"))
        versionText = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }

        val loaded = Storage.load(notebookFile())
        if (loaded != null) {
            nb = loaded
        } else {
            nb = Notebook()
            nb.pages.add(PageData())
        }

        run {
            val sp = getSharedPreferences("ayar", MODE_PRIVATE)
            if (!sp.getBoolean("ayrac_sag_$itemId", false)) {
                nb.relayoutTabs()
                sp.edit().putBoolean("ayrac_sag_$itemId", true).apply()
            }
        }

        draw = DrawView(this)
        draw.pdfDir = pdfDir()
        preview = PreviewView(this, draw)
        info = TextView(this)
        sliderLabel = TextView(this)
        pageLabel = TextView(this)
        seek = SeekBar(this)
        swatchRow = LinearLayout(this)
        swatchRow.orientation = LinearLayout.HORIZONTAL
        swatchRow.gravity = Gravity.CENTER_VERTICAL

        for (t in listOf(info, sliderLabel, pageLabel)) {
            t.textSize = 13f
            t.setSingleLine(true)
        }
        info.setPadding(dp(8f), dp(2f), dp(8f), dp(2f))
        sliderLabel.setPadding(dp(8f), dp(2f), dp(8f), dp(2f))
        pageLabel.textSize = 16f
        pageLabel.gravity = Gravity.CENTER_VERTICAL
        // Bilgi satırı en çok yarım saniyede bir yenilenir: her yenileme araç çubuğunu yeniden ölçtürür ve yazarken takılma yapar.
        draw.onInfo = { msg ->
            val first = infoPending == null
            infoPending = "v$versionText · $msg"
            if (first) handler.postDelayed(infoApply, 500L)
        }
        val prefs = getSharedPreferences("ayar", MODE_PRIVATE)
        autoTabs = prefs.getBoolean("otoayrac_$itemId", true)
        draw.penDoubleTap = prefs.getBoolean("kalem_cift3", true)
        draw.stabilize = prefs.getInt("denge100", 0)
        draw.palmReject = prefs.getBoolean("avuc", true)
        draw.binding = prefs.getInt("cilt_$itemId", 0)
        draw.scribbleErase = prefs.getBoolean("karala3", true)
        draw.onChanged = {
            markWritten()
            scheduleSave()
        }
        draw.onLinkTap = { pg, fx, fy -> followPdfLink(pg, fx, fy) }
        draw.onToolMenu = { x, y -> runOnUiThread { showToolArc(x, y) } }
        draw.onToolToggled = {
            settingsPopup?.dismiss()
            refresh()
        }
        draw.onTextTap = { item, x, y -> showTextDialog(item, x, y) }
        draw.onSelection = { refreshItemBar() }
        draw.onLassoCrossed = {
            Toast.makeText(this, "Seçim öbür sayfaya taşındı", Toast.LENGTH_SHORT).show()
            scheduleSave()
        }
        draw.onTableTap = { item, r, c -> showCellDialog(item, r, c) }
        draw.lassoCut = getSharedPreferences("ayar", MODE_PRIVATE).getBoolean("lasso_kes", false)
        draw.laserColor = getSharedPreferences("ayar", MODE_PRIVATE).getInt("lazer_renk", draw.laserColor)
        draw.onLassoMenu = { _, _ ->
            val pm = android.widget.PopupMenu(this, draw)
            if (draw.hasLasso()) {
                pm.menu.add(0, 1, 1, "Sil")
                pm.menu.add(0, 2, 2, "Çoğalt (aynı sayfada)")
                pm.menu.add(0, 3, 3, "Kes (panoya al)")
                pm.menu.add(0, 4, 4, "Kopyala (panoya al)")
                val other = draw.otherSpreadPage()
                if (other != null) pm.menu.add(0, 5, 5, "Yan sayfaya taşı")
                if (nb.current > 0) pm.menu.add(0, 6, 6, "Önceki sayfaya taşı")
                if (nb.current + 1 < nb.pages.size) pm.menu.add(0, 7, 7, "Sonraki sayfaya taşı")
                pm.menu.add(0, 8, 8, "Çizgi rengini kalem rengi yap")
                pm.menu.add(0, 9, 9, "Seçimi bırak")
            }
            if (draw.hasClip()) pm.menu.add(0, 10, 10, "Yapıştır (bu sayfaya)")
            if (pm.menu.size() == 0) pm.menu.add(0, 11, 11, "Seçim kipini değiştir")
            pm.setOnMenuItemClickListener { mi ->
                when (mi.itemId) {
                    1 -> draw.lassoDelete()
                    2 -> draw.lassoDuplicate()
                    3 -> { draw.lassoCopy(true); Toast.makeText(this, "Panoya alındı; başka sayfada boş bir yere dokunup Yapıştır deyin", Toast.LENGTH_LONG).show() }
                    4 -> { draw.lassoCopy(false); Toast.makeText(this, "Kopyalandı; başka sayfada boş bir yere dokunup Yapıştır deyin", Toast.LENGTH_LONG).show() }
                    5 -> draw.otherSpreadPage()?.let { moveSelectionTo(it, "yan sayfaya") }
                    6 -> moveSelectionTo(nb.pages[nb.current - 1], "önceki sayfaya")
                    7 -> moveSelectionTo(nb.pages[nb.current + 1], "sonraki sayfaya")
                    8 -> if (!draw.lassoRecolor(draw.penColor)) Toast.makeText(this, "Seçimde çizgi yok", Toast.LENGTH_SHORT).show()
                    9 -> draw.clearLasso()
                    10 -> draw.pasteClip()
                    11 -> showLassoModeMenu(toolButtons[Tool.LASSO]!!)
                }
                true
            }
            pm.show()
        }
        draw.onTabClick = { t ->
            var idx = nb.pages.indexOf(t.target)
            val key = t.target.dateKey
            if (key != 0 && nb.pages.getOrNull(nb.current)?.dateKey == key) {
                // O günün ayracı zaten açıksa, dokundukça o günün sonraki sayfasına geçer.
                val same = nb.pages.indices.filter { nb.pages[it].dateKey == key }
                val after = same.firstOrNull { it > nb.current + (if (spread) 1 else 0) }
                idx = after ?: same.first()
                Toast.makeText(this, "${t.label}: ${same.indexOf(idx) + 1}/${same.size}. sayfa", Toast.LENGTH_SHORT).show()
            }
            if (idx >= 0) gotoPage(idx)
        }
        draw.onTabLongPress = { t -> showTabDialog(t) }
        draw.onPageSwipe = { dir -> gotoPage(nb.current + dir * step()) }
        draw.onColorPicked = { c ->
            rememberColor(c)
            refresh()
            Toast.makeText(this, "Renk alındı, araç kaleme döndü", Toast.LENGTH_SHORT).show()
        }

        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val v = (progress + sliderMin).toFloat()
                when (sliderTool()) {
                    Tool.HIGHLIGHTER -> draw.hlWidthDp = v
                    Tool.ERASER -> draw.eraserRadiusDp = v
                    else -> draw.penWidthDp = v
                }
                sliderLabel.text = sliderText(v)
                preview.invalidate()
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        val toolRow = LinearLayout(this)
        toolRow.orientation = LinearLayout.HORIZONTAL
        toolRow.gravity = Gravity.CENTER_VERTICAL
        toolRow.setPadding(dp(8f), dp(2f), dp(8f), dp(2f))
        fun spacer(): View {
            val v = View(this)
            v.layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
            return v
        }
        toolRow.addView(iconBtn(Icon.HOME, "Kütüphane") { finish() })
        toolRow.addView(iconBtn(Icon.SAVE, "Kaydet") { saveWithMessage() })
        toolRow.addView(iconBtn(Icon.PAGES, "Sayfalar") { showPagesDialog() })
        lateinit var addBtn: IconButton
        addBtn = iconBtn(Icon.ADD, "Yeni sayfa (şablon seçerek)") { showNewPageMenu(addBtn) }
        addBtn.setOnLongClickListener {
            addPage()
            true
        }
        toolRow.addView(addBtn)
        toolRow.addView(spacer())
        val toolIcons = listOf(
            Triple(Tool.PEN, Icon.PEN, "Kalem"), Triple(Tool.HIGHLIGHTER, Icon.HIGHLIGHTER, "Fosforlu"),
            Triple(Tool.ERASER, Icon.ERASER, "Silgi"), Triple(Tool.PICKER, Icon.PICKER, "Damlalık"),
            Triple(Tool.TEXT, Icon.TEXT, "Metin kutusu (klavyeyle yazı)"),
            Triple(Tool.LASSO, Icon.LASSO, "Lasso: çevreleyerek seç, taşı, sil, çoğalt"),
            Triple(Tool.LASER, Icon.LASER, "Lazer işaretçi (iz bırakmaz)"),
            Triple(Tool.OBJECT, Icon.SELECT, "Nesne seç ve taşı: resim, yazı, çıkartma ve tabloları taşır, boyutlandırır, siler")
        )
        for ((t, ic, lb) in toolIcons) {
            val b = iconBtn(ic, lb) {
                if (draw.tool == t && t == Tool.LASSO) {
                    showLassoModeMenu(toolButtons[t]!!)
                } else if (draw.tool == t && t == Tool.LASER) {
                    showLaserColorMenu(toolButtons[t]!!)
                } else if (draw.tool == t && (t == Tool.PEN || t == Tool.HIGHLIGHTER || t == Tool.ERASER)) {
                    val ab = toolButtons[t]
                    if (ab != null) toggleSettings(ab)
                } else {
                    draw.tool = t
                    settingsPopup?.dismiss()
                    refresh()
                    draw.clearLasso()
                    if (t == Tool.LASSO) {
                        Toast.makeText(this, "Seçilecek yerin çevresini çizin; sürükleyerek taşıyın, sağ alt köşeden boyutlandırın, dokunarak menüyü açın. Kipi değiştirmek için düğmeye bir kez daha dokunun.", Toast.LENGTH_LONG).show()
                    }
                    if (t == Tool.LASER) {
                        Toast.makeText(this, "Lazer rengini değiştirmek için düğmeye bir kez daha dokunun", Toast.LENGTH_SHORT).show()
                    }
                    if (t == Tool.HAND) {
                        Toast.makeText(this, "El aracı: yakınlaştırılmışken sayfayı kaydırır; cetvelin uçlarını ve gövdesini kalemle tutabilirsiniz, gizleme bandına dokununca kalkar", Toast.LENGTH_LONG).show()
                    }
                    if (t == Tool.OBJECT) {
                        Toast.makeText(this, "Nesne seçme: resim, yazı ya da çıkartmaya dokunun; sürükleyerek taşıyın, sağ alt köşeden boyutlandırın. Başka araca geçince nesneler yerinde kilitli kalır.", Toast.LENGTH_LONG).show()
                    }
                    if (t == Tool.TEXT) {
                        Toast.makeText(this, "Yazı yazmak için sayfada bir yere dokunun (kalemle ya da parmakla)", Toast.LENGTH_LONG).show()
                    }
                }
            }
            toolButtons[t] = b
            toolRow.addView(b)
        }
        toolRow.addView(iconBtn(Icon.IMAGE, "Galeriden resim ekle") { pickImage() })
        toolRow.addView(iconBtn(Icon.MIC, "Ses kaydı") { showAudioDialog() })
        val stickerBtn = iconBtn(Icon.STICKER, "Çıkartma") { showStickerDialog() }
        toolRow.addView(stickerBtn)
        val tapeBtn = iconBtn(Icon.TAPE, "Bant kalemi: çizgi çekerek washi bant koy") {
            if (draw.tapeBmp == null) showTapeDialog() else { draw.tool = Tool.TAPE; refresh() }
        }
        toolButtons[Tool.TAPE] = tapeBtn
        toolRow.addView(tapeBtn)
        rulerBtn = iconBtn(Icon.RULER, "Cetvel (aç / kapat)") {
            val on = draw.toggleRuler()
            if (on) Toast.makeText(this, "Cetvel: parmakla taşıyın, uçlarından döndürün. Kalemle yakınından çizerseniz çizgi cetvele oturur.", Toast.LENGTH_LONG).show()
            refresh()
        }
        toolRow.addView(rulerBtn)
        toolRow.addView(iconBtn(Icon.CALC, "Hesap makinesi") { toggleCalculator() })
        toolRow.addView(iconBtn(Icon.TIMER, "Pomodoro zamanlayıcı") { togglePomodoro() })
        toolRow.addView(separator())
        toolRow.addView(iconBtn(Icon.PAPER, "Sayfa şablonu") { showPaperDialog() })
        lateinit var tabBtn: IconButton
        tabBtn = iconBtn(Icon.TAB, "Ayraçlar") { showTabMenu(tabBtn) }
        toolRow.addView(tabBtn)
        fingerBtn = iconBtn(Icon.FINGER, "Parmakla çizim") {
            draw.fingerDraw = !draw.fingerDraw
            refresh()
        }
        toolRow.addView(fingerBtn)
        draw.viewLocked = getSharedPreferences("ayar", MODE_PRIVATE).getBoolean("sayfaKilidi", false)
        fun lockBtn(): IconButton {
            lateinit var b: IconButton
            b = iconBtn(if (draw.viewLocked) Icon.LOCK else Icon.UNLOCK, "Sayfa kilidi: açıkken sayfa parmakla kaymaz, yakınlaşmaz, çevrilmez") {
                draw.viewLocked = !draw.viewLocked
                getSharedPreferences("ayar", MODE_PRIVATE).edit().putBoolean("sayfaKilidi", draw.viewLocked).apply()
                val at = toolRow.indexOfChild(b)
                toolRow.removeViewAt(at)
                toolRow.addView(lockBtn(), at)
                Toast.makeText(this, if (draw.viewLocked) "Sayfa kilitlendi: parmakla kaymaz ve yakınlaşmaz. Sayfa değiştirmek için okları kullanın." else "Sayfa kilidi açıldı", Toast.LENGTH_SHORT).show()
            }
            b.active = draw.viewLocked
            return b
        }
        toolRow.addView(lockBtn())
        spreadBtn = iconBtn(Icon.SPREAD, "Sayfa görünümü, cilt, sayfa boyutu") { showViewDialog() }
        toolRow.addView(spreadBtn)
        toolRow.addView(spacer())
        toolRow.addView(iconBtn(Icon.PREV, "Önceki sayfa") { gotoPage(nb.current - step()) })
        pageLabel.setTextColor(Look.ink)
        pageLabel.typeface = android.graphics.Typeface.SERIF
        pageLabel.textSize = 15f
        pageLabel.setPadding(dp(6f), 0, dp(6f), 0)
        toolRow.addView(pageLabel)
        toolRow.addView(iconBtn(Icon.NEXT, "Sonraki sayfa") { gotoPage(nb.current + step()) })
        // geri al, ileri al ve diğer işlemler kaydırılan alanın dışında, sağda sabit durur (dikey kullanımda da hep görünür)
        val fixedRow = LinearLayout(this)
        fixedRow.orientation = LinearLayout.HORIZONTAL
        fixedRow.gravity = Gravity.CENTER_VERTICAL
        fixedRow.setPadding(dp(4f), dp(2f), dp(8f), dp(2f))
        fixedRow.addView(separator())
        fixedRow.addView(iconBtn(Icon.UNDO, "Geri al") { draw.undo() })
        fixedRow.addView(iconBtn(Icon.REDO, "İleri al") { draw.redo() })
        val moreBtn = iconBtn(Icon.MORE, "Diğer işlemler") { }
        moreBtn.setOnClickListener { showMoreMenu(moreBtn) }
        fixedRow.addView(moreBtn)
        val toolInner = HorizontalScrollView(this)
        toolInner.isFillViewport = true
        toolInner.isHorizontalScrollBarEnabled = false
        toolInner.addView(toolRow)
        val toolScroll = LinearLayout(this)
        toolScroll.orientation = LinearLayout.HORIZONTAL
        toolScroll.background = bar(dp(24f).toFloat())
        toolScroll.elevation = dp(5f).toFloat()
        toolScroll.clipToOutline = true
        toolScroll.addView(toolInner, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        toolScroll.addView(fixedRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val swatchScroll = HorizontalScrollView(this)
        swatchScroll.background = bar(dp(20f).toFloat())
        swatchScroll.elevation = dp(3f).toFloat()
        swatchScroll.clipToOutline = true
        swatchScroll.addView(swatchRow, android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT))
        swatchHost = swatchScroll

        val panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
        panel.setBackgroundColor(Color.TRANSPARENT)

        kindRow = LinearLayout(this)
        kindRow.orientation = LinearLayout.HORIZONTAL
        val kindScroll = HorizontalScrollView(this)
        kindScroll.isHorizontalScrollBarEnabled = false
        kindScroll.addView(kindRow)
        kindScrollHost = kindScroll
        panel.addView(kindScroll)
        presetRow = LinearLayout(this)
        presetRow.orientation = LinearLayout.HORIZONTAL
        presetRow.gravity = Gravity.CENTER_VERTICAL
        panel.addView(presetRow)
        val sliderRow = LinearLayout(this)
        sliderRow.orientation = LinearLayout.HORIZONTAL
        sliderRow.gravity = Gravity.CENTER_VERTICAL
        sliderRow.addView(sliderLabel, LinearLayout.LayoutParams(dp(150f), LinearLayout.LayoutParams.WRAP_CONTENT))
        sliderRow.addView(seek, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        panel.addView(sliderRow)
        popSliderRow = sliderRow
        panel.addView(preview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(64f)))

        val pressLabel = TextView(this)
        pressLabel.textSize = 13f
        pressLabel.setSingleLine(true)
        pressLabel.setPadding(dp(8f), 0, dp(8f), 0)
        pressLabel.text = "Basınç hassasiyeti: " + draw.pressureSensitivity
        val pressSeek = SeekBar(this)
        pressSeek.max = 100
        pressSeek.progress = draw.pressureSensitivity
        pressSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                draw.pressureSensitivity = progress
                pressLabel.text = "Basınç hassasiyeti: $progress"
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        val pressRow = LinearLayout(this)
        pressRow.orientation = LinearLayout.HORIZONTAL
        pressRow.gravity = Gravity.CENTER_VERTICAL
        pressRow.addView(pressLabel, LinearLayout.LayoutParams(dp(200f), LinearLayout.LayoutParams.WRAP_CONTENT))
        pressRow.addView(pressSeek, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        panel.addView(pressRow)
        popPress = pressRow

        val snapBox = CheckBox(this)
        snapBox.text = "Fosforlu, düze yakın çizgileri tam düz çizsin"
        snapBox.isChecked = draw.highlighterSnap
        snapBox.setOnCheckedChangeListener { _, checked -> draw.highlighterSnap = checked }
        panel.addView(snapBox)
        popSnap = snapBox
        val holdBox = CheckBox(this)
        holdBox.text = "Çizerken kalemi bekletince çizgi düzelsin"
        holdBox.isChecked = draw.holdToStraighten
        holdBox.setOnCheckedChangeListener { _, checked -> draw.holdToStraighten = checked }
        panel.addView(holdBox)
        popHold = holdBox
        val scribbleBox = CheckBox(this)
        scribbleBox.text = "Yazının üstünü karalayınca silinsin"
        scribbleBox.isChecked = draw.scribbleErase
        scribbleBox.setOnCheckedChangeListener { _, checked ->
            draw.scribbleErase = checked
            getSharedPreferences("ayar", MODE_PRIVATE).edit().putBoolean("karala3", checked).apply()
        }
        panel.addView(scribbleBox)
        popScribble = scribbleBox
        val dtapBox = CheckBox(this)
        dtapBox.text = "Kalemle çift dokunuş kalem ile silgi arasında geçiş yapsın"
        dtapBox.isChecked = draw.penDoubleTap
        dtapBox.setOnCheckedChangeListener { _, checked ->
            draw.penDoubleTap = checked
            getSharedPreferences("ayar", MODE_PRIVATE).edit().putBoolean("kalem_cift3", checked).apply()
        }
        panel.addView(dtapBox)
        popDTap = dtapBox
        val palmBox = CheckBox(this)
        palmBox.text = "Avuç içi reddi (kalem yakındayken parmak dokunuşu yok sayılır)"
        palmBox.isChecked = draw.palmReject
        palmBox.setOnCheckedChangeListener { _, checked ->
            draw.palmReject = checked
            getSharedPreferences("ayar", MODE_PRIVATE).edit().putBoolean("avuc", checked).apply()
        }
        panel.addView(palmBox)
        popPalm = palmBox

        val stabLabel = TextView(this)
        stabLabel.textSize = 13f
        stabLabel.setSingleLine(true)
        stabLabel.setPadding(dp(8f), 0, dp(8f), 0)
        fun stabText(v: Int) = "Çizgi dengeleme: " + (if (v == 0) "kapalı" else "%$v")
        stabLabel.text = stabText(draw.stabilize)
        val stabSeek = SeekBar(this)
        stabSeek.max = 100
        stabSeek.progress = draw.stabilize
        stabSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, v: Int, fromUser: Boolean) {
                if (!fromUser) return
                draw.stabilize = v
                getSharedPreferences("ayar", MODE_PRIVATE).edit().putInt("denge100", v).apply()
                stabLabel.text = stabText(v)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        val stabRow = LinearLayout(this)
        stabRow.orientation = LinearLayout.HORIZONTAL
        stabRow.gravity = Gravity.CENTER_VERTICAL
        stabRow.addView(stabLabel, LinearLayout.LayoutParams(dp(200f), LinearLayout.LayoutParams.WRAP_CONTENT))
        stabRow.addView(stabSeek, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        panel.addView(stabRow)
        popStab = stabRow

        fun popBtn(txt: String, act: () -> Unit): TextView {
            val t = TextView(this)
            t.text = txt
            t.textSize = 14f
            t.setTextColor(Look.accent)
            t.setPadding(dp(14f), dp(9f), dp(14f), dp(9f))
            val g = GradientDrawable()
            g.cornerRadius = dp(16f).toFloat()
            g.setStroke(dp(1f), Look.accent)
            t.background = g
            t.setOnClickListener { settingsPopup?.dismiss(); act() }
            return t
        }
        val eraseBtns = LinearLayout(this)
        eraseBtns.orientation = LinearLayout.HORIZONTAL
        eraseBtns.setPadding(dp(4f), dp(10f), dp(4f), dp(4f))
        eraseBtns.addView(popBtn("Sayfadaki çizimleri temizle") {
            AlertDialog.Builder(this)
                .setTitle("Bu sayfadaki çizimler temizlensin mi?")
                .setPositiveButton("Temizle") { _, _ -> draw.clearAll() }
                .setNegativeButton("Vazgeç", null).show()
        })
        val sp2 = View(this)
        eraseBtns.addView(sp2, LinearLayout.LayoutParams(dp(10f), 1))
        eraseBtns.addView(popBtn("Bu sayfayı sil") { confirmDeletePage() })

        val popup = PopupWindow(panel, dp(480f), LinearLayout.LayoutParams.WRAP_CONTENT, true)
        popup.setBackgroundDrawable(bar(dp(20f).toFloat()))
        popup.isOutsideTouchable = true
        popup.elevation = dp(10f).toFloat()
        settingsPopup = popup

        val toggle = TextView(this)
        toggle.text = "Araçları gizle"
        toggle.textSize = 14f
        toggle.setPadding(dp(14f), dp(8f), dp(14f), dp(8f))
        toggle.setTextColor(Look.accent)
        toggle.textSize = 12f
        toggle.setOnClickListener {
            toolsVisible = !toolsVisible
            val vis = if (toolsVisible) View.VISIBLE else View.GONE
            toolScroll.visibility = vis
            swatchScroll.visibility = vis
            toggle.text = if (toolsVisible) "Araçları gizle" else "Araçları göster"
            settingsPopup?.dismiss()
        }
        val statusRow = LinearLayout(this)
        statusRow.orientation = LinearLayout.HORIZONTAL
        statusRow.gravity = Gravity.CENTER_VERTICAL
        info.setTextColor(Look.inkSoft)
        info.textSize = 11f
        statusRow.addView(info, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        audioChip = TextView(this)
        audioChip.textSize = 13f
        audioChip.setTextColor(Color.WHITE)
        audioChip.setPadding(dp(12f), dp(5f), dp(12f), dp(5f))
        audioChip.visibility = View.GONE
        audioChip.setOnClickListener { showAudioDialog() }
        statusRow.addView(audioChip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(10f) })
        pomoStrip = PomodoroStrip(this)
        pomoStrip!!.visibility = View.GONE
        statusRow.addView(pomoStrip!!, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(8f), 0, dp(8f), 0) })
        statusRow.addView(toggle)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Look.canvas)
        val barLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        barLp.setMargins(dp(14f), dp(10f), dp(14f), dp(4f))
        root.addView(toolScroll, barLp)
        // yükseklik sabit: silgi, bant ve kalem satırları farklı boyda olsa da çizim alanı değişmez, sayfa yerinde kalır
        val swLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52f))
        swLp.setMargins(dp(14f), dp(4f), dp(14f), dp(2f))
        root.addView(swatchScroll, swLp)
        root.addView(statusRow)
        itemBar = buildItemBar()
        val frame = android.widget.FrameLayout(this)
        toolsHost = frame
        frame.addView(draw, android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT))
        val ibLp = android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, android.widget.FrameLayout.LayoutParams.WRAP_CONTENT)
        ibLp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        ibLp.topMargin = dp(8f)
        frame.addView(itemBar, ibLp)
        desk = DeskLayer(this, itemId.ifEmpty { "ana" }, { draw.penColor }, { refreshMargins() }, { draw.tool == Tool.ERASER }, { draw.eraserRadiusDp }) { note, cx, cy ->
            if (draw.screenInsideSpread(cx, cy)) {
                dropNoteOnPage(note, cx, cy)
                true
            } else false
        }
        frame.addView(desk, android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT))
        draw.onStickyToDesk = { item, sx, sy -> stickyToDesk(item, sx, sy) }
        root.addView(frame, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        refreshMargins()

        showCurrent()
        refresh()
        info.text = "v$versionText · yazmaya başlayabilirsiniz"
    }

    companion object {
        private const val MARGIN_DP = 88f
        private const val REQ_PDF = 101
        private const val REQ_EXPORT = 102
        private const val REQ_BACKUP = 103
        private const val REQ_RESTORE = 104
        private const val REQ_IMAGE = 105
        private const val REQ_FONT = 106
        private const val REQ_SPEECH = 107
    }
}
