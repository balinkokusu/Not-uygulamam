package com.notuygulamam.app

import java.util.zip.Inflater

/**
 * İçe aktarılan PDF'lerdeki sayfa içi bağlantıları (dijital ajandalardaki ay/gün sekmeleri gibi) okuyan küçük ayrıştırıcı.
 * Android'in PdfRenderer'ı bağlantıları vermediği için dosya burada doğrudan okunur. Yalnızca "aynı belgede şu sayfaya git"
 * bağlantıları alınır; web adresleri ve dış dosyalar atlanır.
 * Koordinatlar sayfanın sol üst köşesine göre 0..1 kesirleridir.
 */
object PdfLinkParser {
    class Link(val page: Int, val x0: Float, val y0: Float, val x1: Float, val y1: Float, val target: Int)

    private class Ref(val n: Int)
    private class Name(val s: String)
    private class Str(val s: String)
    private class Stream(val dict: Map<String, Any?>, val start: Int, val len: Int)

    private class Lexer(val b: ByteArray, var p: Int = 0) {
        fun ws(c: Int) = c == 0 || c == 9 || c == 10 || c == 12 || c == 13 || c == 32
        fun delim(c: Int) = c == '('.code || c == ')'.code || c == '<'.code || c == '>'.code || c == '['.code || c == ']'.code ||
            c == '{'.code || c == '}'.code || c == '/'.code || c == '%'.code

        fun at(i: Int) = if (i < b.size) (b[i].toInt() and 0xff) else -1

        fun skip() {
            while (p < b.size) {
                val c = at(p)
                if (ws(c)) p++
                else if (c == '%'.code) { while (p < b.size && at(p) != 10 && at(p) != 13) p++ }
                else break
            }
        }

        fun regular(): String {
            val s = p
            while (p < b.size && !ws(at(p)) && !delim(at(p))) p++
            return String(b, s, p - s, Charsets.ISO_8859_1)
        }

        fun obj(depth: Int = 0): Any? {
            if (depth > 40) return null
            skip()
            if (p >= b.size) return null
            val c = at(p)
            when {
                c == '<'.code && at(p + 1) == '<'.code -> {
                    p += 2
                    val m = HashMap<String, Any?>()
                    while (true) {
                        skip()
                        if (p >= b.size) break
                        if (at(p) == '>'.code && at(p + 1) == '>'.code) { p += 2; break }
                        if (at(p) != '/'.code) { p++; continue }
                        val k = (obj(depth + 1) as? Name)?.s ?: continue
                        m[k] = obj(depth + 1)
                    }
                    return m
                }
                c == '<'.code -> {
                    p++
                    val sb = StringBuilder()
                    var hi = -1
                    while (p < b.size && at(p) != '>'.code) {
                        val d = Character.digit(at(p), 16)
                        p++
                        if (d < 0) continue
                        if (hi < 0) hi = d else { sb.append((hi * 16 + d).toChar()); hi = -1 }
                    }
                    if (hi >= 0) sb.append((hi * 16).toChar())
                    p++
                    return Str(sb.toString())
                }
                c == '['.code -> {
                    p++
                    val l = ArrayList<Any?>()
                    while (true) {
                        skip()
                        if (p >= b.size) break
                        if (at(p) == ']'.code) { p++; break }
                        val before = p
                        l.add(obj(depth + 1))
                        if (p == before) p++
                    }
                    return l
                }
                c == '/'.code -> {
                    p++
                    val raw = regular()
                    if (!raw.contains('#')) return Name(raw)
                    val sb = StringBuilder()
                    var i = 0
                    while (i < raw.length) {
                        if (raw[i] == '#' && i + 2 < raw.length + 0 && i + 2 <= raw.length - 1) {
                            val v = raw.substring(i + 1, i + 3).toIntOrNull(16)
                            if (v != null) { sb.append(v.toChar()); i += 3; continue }
                        }
                        sb.append(raw[i]); i++
                    }
                    return Name(sb.toString())
                }
                c == '('.code -> {
                    p++
                    val sb = StringBuilder()
                    var depthP = 1
                    while (p < b.size) {
                        val ch = at(p)
                        if (ch == '\\'.code) {
                            val n = at(p + 1)
                            p += 2
                            when (n) {
                                'n'.code -> sb.append('\n'); 'r'.code -> sb.append('\r'); 't'.code -> sb.append('\t')
                                'b'.code -> sb.append('\b'); 'f'.code -> sb.append('\u000c')
                                10 -> {}
                                13 -> { if (at(p) == 10) p++ }
                                in '0'.code..'7'.code -> {
                                    var v = n - '0'.code
                                    var k = 0
                                    while (k < 2 && at(p) in '0'.code..'7'.code) { v = v * 8 + (at(p) - '0'.code); p++; k++ }
                                    sb.append((v and 0xff).toChar())
                                }
                                else -> if (n >= 0) sb.append(n.toChar())
                            }
                            continue
                        }
                        if (ch == '('.code) depthP++
                        if (ch == ')'.code) { depthP--; if (depthP == 0) { p++; break } }
                        sb.append(ch.toChar())
                        p++
                    }
                    return Str(sb.toString())
                }
                c == '+'.code || c == '-'.code || c == '.'.code || c in '0'.code..'9'.code -> {
                    val t = regular()
                    val num = t.toDoubleOrNull() ?: return null
                    // "12 0 R" biçimindeki dolaylı başvuru
                    if (!t.contains('.') && !t.startsWith("-") && !t.startsWith("+")) {
                        val save = p
                        skip()
                        if (at(p) in '0'.code..'9'.code) {
                            val g = regular()
                            skip()
                            if (g.all { it.isDigit() } && at(p) == 'R'.code && (p + 1 >= b.size || ws(at(p + 1)) || delim(at(p + 1)))) {
                                p++
                                return Ref(t.toInt())
                            }
                        }
                        p = save
                    }
                    return num
                }
                else -> {
                    val t = regular()
                    if (t.isEmpty()) { p++; return null }
                    return when (t) { "true" -> true; "false" -> false; else -> null }
                }
            }
        }
    }

    /** Dosyanın tamamı belleğe alınarak bağlantılar çıkarılır; sonuç sayfa sırasına göredir. */
    fun parse(b: ByteArray): List<Link> {
        // 1) Nesnelerin yerleri: xref tablosuna güvenmek yerine dosya taranır (bozuk tablolarda da çalışır)
        val direct = HashMap<Int, Int>() // nesne no -> "obj" sonrası konum
        val directPos = HashMap<Int, Int>()
        val text = String(b, Charsets.ISO_8859_1)
        val rx = Regex("(?<![0-9])(\\d{1,8})\\s+(\\d{1,5})\\s+obj\\b")
        val streamsObjStm = ArrayList<Int>()
        for (m in rx.findAll(text)) {
            val n = m.groupValues[1].toInt()
            direct[n] = m.range.last + 1
            directPos[n] = m.range.first
        }
        val cache = HashMap<Int, Any?>()

        fun readStreamAt(lexPos: Int, dict: Map<String, Any?>, resolveLen: (Any?) -> Int?): Stream? {
            val lx = Lexer(b, lexPos)
            lx.skip()
            if (!text.startsWith("stream", lx.p)) return null
            var s = lx.p + 6
            if (lx.at(s) == 13) s++
            if (lx.at(s) == 10) s++
            var len = resolveLen(dict["Length"]) ?: -1
            if (len < 0 || s + len > b.size || !text.regionMatches(s + len, "\nendstream", 0, 10, false) && !text.regionMatches(s + len, "\r\nendstream", 0, 11, false) &&
                !text.regionMatches(s + len, "endstream", 0, 9, false) && !text.regionMatches(s + len, "\rendstream", 0, 10, false)
            ) {
                val e = text.indexOf("endstream", s)
                if (e < 0) return null
                var end = e
                if (end > s && b[end - 1].toInt() == 10) end--
                if (end > s && b[end - 1].toInt() == 13) end--
                len = end - s
            }
            return Stream(dict, s, len)
        }

        fun inflate(st: Stream, limit: Int = Int.MAX_VALUE): ByteArray? {
            val f = st.dict["Filter"]
            val flate = (f is Name && f.s == "FlateDecode") || (f is List<*> && f.size == 1 && (f[0] as? Name)?.s == "FlateDecode")
            if (f != null && !flate) return null
            if (f == null) return b.copyOfRange(st.start, st.start + st.len)
            val inf = Inflater()
            inf.setInput(b, st.start, st.len)
            val out = java.io.ByteArrayOutputStream(maxOf(1024, minOf(st.len * 4, 1 shl 22)))
            val buf = ByteArray(65536)
            try {
                while (!inf.finished() && out.size() < limit) {
                    val k = inf.inflate(buf)
                    if (k == 0) { if (inf.needsInput() || inf.needsDictionary()) break }
                    out.write(buf, 0, k)
                }
            } catch (e: Exception) {
            } finally { inf.end() }
            return out.toByteArray()
        }

        // 2) Nesne akışları (ObjStm): içlerindeki nesneler -> (akış no, sıra)
        class ObjStmInfo(val num: Int, val first: Int, val offsets: IntArray, val nums: IntArray)
        val inStm = HashMap<Int, Pair<ObjStmInfo, Int>>()
        val stmInfos = HashMap<Int, ObjStmInfo>()
        val stmData = object : LinkedHashMap<Int, ByteArray>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ByteArray>?) = size > 6
        }

        fun rawDirect(n: Int): Pair<Any?, Int>? {
            val off = direct[n] ?: return null
            val lx = Lexer(b, off)
            val o = lx.obj()
            return Pair(o, lx.p)
        }

        fun intOf(x: Any?): Int? = when (x) { is Double -> x.toInt(); is Ref -> (rawDirect(x.n)?.first as? Double)?.toInt(); else -> null }

        for ((n, off) in direct) {
            // hızlı ön eleme: sözlükte /ObjStm geçiyor mu
            val probeEnd = minOf(b.size, off + 400)
            if (!text.substring(off, probeEnd).contains("/ObjStm")) continue
            val (o, endPos) = rawDirect(n) ?: continue
            val d = o as? Map<*, *> ?: continue
            if ((d["Type"] as? Name)?.s != "ObjStm") continue
            @Suppress("UNCHECKED_CAST")
            val st = readStreamAt(endPos, d as Map<String, Any?>) { intOf(it) } ?: continue
            val cnt = intOf(d["N"]) ?: continue
            val first = intOf(d["First"]) ?: continue
            val head = inflate(st, first + 16) ?: continue
            val hl = Lexer(head)
            val nums = IntArray(cnt)
            val offs = IntArray(cnt)
            var ok = true
            for (i in 0 until cnt) {
                val a = hl.obj() as? Double; val c = hl.obj() as? Double
                if (a == null || c == null) { ok = false; break }
                nums[i] = a.toInt(); offs[i] = c.toInt()
            }
            if (!ok) continue
            val info = ObjStmInfo(n, first, offs, nums)
            stmInfos[n] = info
            streamsObjStm.add(n)
            for (i in 0 until cnt) {
                val on = nums[i]
                // dosyada daha sonra gelen tanım geçerlidir (artımlı güncellemeler)
                val dp = directPos[on]
                if (dp == null || dp < (directPos[n] ?: 0)) inStm[on] = Pair(info, i)
            }
        }

        fun get(n: Int): Any? {
            if (cache.containsKey(n)) return cache[n]
            var v: Any? = null
            val s = inStm[n]
            if (s != null) {
                val info = s.first
                val data = stmData[info.num] ?: run {
                    val (o, endPos) = rawDirect(info.num)!!
                    @Suppress("UNCHECKED_CAST")
                    val st = readStreamAt(endPos, o as Map<String, Any?>) { intOf(it) }
                    val d = if (st != null) inflate(st) else null
                    if (d != null) stmData[info.num] = d
                    d
                }
                if (data != null) v = Lexer(data, info.first + info.offsets[s.second]).obj()
            } else {
                v = rawDirect(n)?.first
            }
            cache[n] = v
            return v
        }

        fun res(x: Any?): Any? { var y = x; var k = 0; while (y is Ref && k < 20) { y = get(y.n); k++ }; return y }
        fun dict(x: Any?): Map<*, *>? = res(x) as? Map<*, *>
        fun list(x: Any?): List<*>? = res(x) as? List<*>
        fun num(x: Any?): Double? = res(x) as? Double

        // 3) Katalog: son "trailer" ya da son /XRef akışının /Root'u; bulunamazsa /Type /Catalog
        var root: Map<*, *>? = null
        val ti = text.lastIndexOf("trailer")
        if (ti >= 0) root = dict((Lexer(b, ti + 7).obj() as? Map<*, *>)?.get("Root"))
        if (root == null) {
            var best = -1
            for ((n, pos) in directPos) {
                if (pos <= best) continue
                val off = direct[n]!!
                if (!text.substring(off, minOf(b.size, off + 600)).contains("/XRef")) continue
                val d = rawDirect(n)?.first as? Map<*, *> ?: continue
                if ((d["Type"] as? Name)?.s != "XRef") continue
                val r = dict(d["Root"]) ?: continue
                root = r; best = pos
            }
        }
        if (root == null) return emptyList()

        // 4) Sayfa ağacı
        class PageInfo(val ref: Int, val d: Map<*, *>, val box: DoubleArray, val rot: Int)
        val pages = ArrayList<PageInfo>()
        fun walk(nodeRef: Any?, inhBox: DoubleArray?, inhRot: Int, depth: Int) {
            if (depth > 30) return
            val d = dict(nodeRef) ?: return
            fun boxOf(k: String): DoubleArray? = list(d[k])?.mapNotNull { num(it) }?.takeIf { it.size == 4 }?.toDoubleArray()
            val box = boxOf("CropBox") ?: boxOf("MediaBox") ?: inhBox
            val rot = num(d["Rotate"])?.toInt() ?: inhRot
            val kids = list(d["Kids"])
            if (kids != null && (d["Type"] as? Name)?.s != "Page") {
                for (k in kids) walk(k, box, rot, depth + 1)
            } else {
                pages.add(PageInfo((nodeRef as? Ref)?.n ?: -1, d, box ?: doubleArrayOf(0.0, 0.0, 612.0, 792.0), ((rot % 360) + 360) % 360))
            }
        }
        walk(root["Pages"], null, 0, 0)
        val pageIndex = HashMap<Int, Int>()
        for ((i, pg) in pages.withIndex()) if (pg.ref >= 0) pageIndex[pg.ref] = i

        // 5) Adlandırılmış hedefler
        val named = HashMap<String, Any?>()
        fun nameTree(node: Any?, depth: Int) {
            if (depth > 30) return
            val d = dict(node) ?: return
            val ns = list(d["Names"])
            if (ns != null) {
                var i = 0
                while (i + 1 < ns.size) {
                    val k = when (val kk = res(ns[i])) { is Str -> kk.s; is Name -> kk.s; else -> null }
                    if (k != null) named[k] = ns[i + 1]
                    i += 2
                }
            }
            list(d["Kids"])?.forEach { nameTree(it, depth + 1) }
        }
        nameTree(dict(root["Names"])?.get("Dests"), 0)
        dict(root["Dests"])?.forEach { (k, v) -> if (k is String) named[k] = v }

        fun destPage(dest: Any?, depth: Int = 0): Int? {
            if (depth > 5) return null
            when (val d = res(dest)) {
                is List<*> -> {
                    val f = d.firstOrNull() ?: return null
                    if (f is Ref) return pageIndex[f.n]
                    return null
                }
                is Name -> return destPage(named[d.s], depth + 1)
                is Str -> return destPage(named[d.s], depth + 1)
                is Map<*, *> -> return destPage(d["D"], depth + 1)
            }
            return null
        }

        // 6) Her sayfanın bağlantıları
        val out = ArrayList<Link>()
        for ((pi, pg) in pages.withIndex()) {
            val annots = list(pg.d["Annots"]) ?: continue
            val bx0 = minOf(pg.box[0], pg.box[2]); val bx1 = maxOf(pg.box[0], pg.box[2])
            val by0 = minOf(pg.box[1], pg.box[3]); val by1 = maxOf(pg.box[1], pg.box[3])
            val bw = bx1 - bx0; val bh = by1 - by0
            if (bw <= 0 || bh <= 0) continue
            for (a in annots) {
                val ad = dict(a) ?: continue
                if ((ad["Subtype"] as? Name)?.s != "Link") continue
                var target: Int? = null
                if (ad["Dest"] != null) target = destPage(ad["Dest"])
                else {
                    val act = dict(ad["A"])
                    if (act != null && (act["S"] as? Name)?.s == "GoTo") target = destPage(act["D"])
                }
                if (target == null) continue
                val r = list(ad["Rect"])?.mapNotNull { num(it) } ?: continue
                if (r.size != 4) continue
                // döndürülmemiş sayfada sol üst köşeye göre kesirler
                var u0 = ((minOf(r[0], r[2]) - bx0) / bw).toFloat(); var u1 = ((maxOf(r[0], r[2]) - bx0) / bw).toFloat()
                var v0 = ((by1 - maxOf(r[1], r[3])) / bh).toFloat(); var v1 = ((by1 - minOf(r[1], r[3])) / bh).toFloat()
                when (pg.rot) {
                    90 -> { val a0 = 1f - v1; val a1 = 1f - v0; v0 = u0; v1 = u1; u0 = a0; u1 = a1 }
                    180 -> { val a0 = 1f - u1; val a1 = 1f - u0; u0 = a0; u1 = a1; val b0 = 1f - v1; val b1 = 1f - v0; v0 = b0; v1 = b1 }
                    270 -> { val a0 = v0; val a1 = v1; v0 = 1f - u1; v1 = 1f - u0; u0 = a0; u1 = a1 }
                }
                out.add(Link(pi, u0.coerceIn(0f, 1f), v0.coerceIn(0f, 1f), u1.coerceIn(0f, 1f), v1.coerceIn(0f, 1f), target))
            }
        }
        return out
    }
}
