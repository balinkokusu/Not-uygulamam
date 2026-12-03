package com.notuygulamam.app

import java.io.File

/** PDF bağlantılarını bir kez okuyup "<pdf>.links" dosyasına yazar; sonraki açılışlarda oradan yükler. */
object PdfLinks {
    private val cache = HashMap<String, Map<Int, List<PdfLinkParser.Link>>>()
    private val loading = HashSet<String>()

    /** Hazırsa bağlantılar (pdf sayfa no -> liste), değilse null; null dönerse arka planda hazırlanmaya başlanır. */
    fun get(dir: File, name: String, onReady: (() -> Unit)? = null): Map<Int, List<PdfLinkParser.Link>>? {
        synchronized(this) {
            cache[name]?.let { return it }
            if (!loading.add(name)) return null
        }
        Thread {
            val m = try { load(dir, name) } catch (e: Throwable) { emptyMap() }
            synchronized(this) { cache[name] = m; loading.remove(name) }
            onReady?.invoke()
        }.start()
        return null
    }

    private fun load(dir: File, name: String): Map<Int, List<PdfLinkParser.Link>> {
        val side = File(dir, "$name.links")
        val list = ArrayList<PdfLinkParser.Link>()
        if (side.exists()) {
            side.forEachLine { ln ->
                val t = ln.split(' ')
                if (t.size == 6) list.add(PdfLinkParser.Link(t[0].toInt(), t[1].toFloat(), t[2].toFloat(), t[3].toFloat(), t[4].toFloat(), t[5].toInt()))
            }
        } else {
            val pdf = File(dir, name)
            if (!pdf.exists()) return emptyMap()
            list.addAll(PdfLinkParser.parse(pdf.readBytes()))
            val tmp = File(dir, "$name.links.tmp")
            tmp.bufferedWriter().use { w -> for (l in list) w.write("${l.page} ${l.x0} ${l.y0} ${l.x1} ${l.y1} ${l.target}\n") }
            tmp.renameTo(side)
        }
        return list.groupBy { it.page }
    }
}
