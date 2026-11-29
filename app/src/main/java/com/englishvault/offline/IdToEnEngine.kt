package com.englishvault.offline

import java.util.Locale
import kotlin.math.exp

/*
 * IdToEnEngine.kt  --  Mesin penerjemah Indonesia -> Inggris (100% offline, tanpa Android API).
 *
 * Alur:  tokenisasi -> pencarian frasa terpanjang (leksikon) -> morfologi (meN-, di-, ber-, ter-, peN-,
 *        -kan/-i, -nya/-ku/-mu, reduplikasi) -> parser frasa (NP / PP / AdjP) -> parser klausa ->
 *        realisasi tata bahasa Inggris (kala, aspek, modal, negasi, do-support, inversi tanya, artikel,
 *        plural, kata ganti subjek/objek, kata ganti milik).
 *
 * Semua nama tipe berawalan "IdEn" supaya tidak bentrok dengan berkas Akun Claude B (paket sama).
 */

// ============================================================================
// 1. LEKSIKON
// ============================================================================

object IdToEnEngine {
    internal class IdEnLexicon(
        val entries: Map<String, List<Entry>>,
        val irregular: Map<String, Irr>,
        val maxPhrase: Int
    ) {
        class Entry(val key: String, val pos: String, val en: String, val attrs: Map<String, String>)

        class Irr(val past: String, val pp: String, val s: String?, val ing: String?)

        companion object {
            val EMPTY = IdEnLexicon(emptyMap(), emptyMap(), 1)

            /** Format baris (dipisah TAB): kunci, POS, inggris, atribut(opsional "k=v;flag;k2=v2"). Baris '#' = komentar. */
            fun parse(lines: Sequence<String>): IdEnLexicon {
                val map = LinkedHashMap<String, MutableList<Entry>>()
                val irr = HashMap<String, Irr>()
                var maxP = 1
                for (raw in lines) {
                    val line = raw.trim()
                    if (line.isEmpty() || line.startsWith("#")) continue
                    val c = line.split('\t')
                    if (c.size < 3) continue
                    val key = c[0].trim().lowercase()
                    val pos = c[1].trim().uppercase()
                    val en = c[2].trim()
                    val attrs = parseAttrs(if (c.size > 3) c[3] else "")
                    if (pos == "IRR") {
                        irr[key] = Irr(en, attrs["pp"] ?: en, attrs["s"], attrs["ing"])
                        continue
                    }
                    map.getOrPut(key) { ArrayList() }.add(Entry(key, pos, en, attrs))
                    val words = key.count { it == ' ' } + 1
                    if (words > maxP) maxP = words
                }
                return IdEnLexicon(map, irr, maxP)
            }

            private fun parseAttrs(s: String): Map<String, String> {
                if (s.isBlank()) return emptyMap()
                val m = HashMap<String, String>()
                for (part in s.split(';')) {
                    val t = part.trim()
                    if (t.isEmpty()) continue
                    val i = t.indexOf('=')
                    if (i < 0) m[t] = "" else m[t.substring(0, i).trim()] = t.substring(i + 1).trim()
                }
                return m
            }
        }
    }

    // ============================================================================
    // 2. SKOR KEMUNGKINAN BAHASA INDONESIA (matematis: log-odds ringan -> sigmoid)
    // ============================================================================

    internal object IdEnScorer {
        private val ID_WORDS: Set<String> = (
            "yang dan di ke dari ini itu aku kamu saya dia kami kita mereka tidak bukan ada adalah untuk dengan " +
            "pada akan sudah belum sedang bisa dapat mau ingin harus boleh apa siapa mana kapan mengapa kenapa " +
            "bagaimana berapa sangat juga atau karena jika kalau tetapi tapi namun sebelum setelah ketika saat " +
            "hari besok kemarin sekarang nanti pergi makan minum tidur bangun rumah sekolah pasar kantor teman " +
            "ibu ayah bapak anak orang buku nasi gajah kucing anjing besar kecil baik buruk lapar haus senang " +
            "sedih sakit sehat banyak sedikit semua beberapa satu dua tiga empat lima enam tujuh delapan " +
            "sembilan sepuluh terima kasih selamat pagi siang malam sampai jumpa maaf tolong silakan permisi " +
            "halo lagi masih hanya cuma sama baru cepat pelan jauh dekat atas bawah depan belakang dalam luar " +
            "sini sana situ punya buat membeli melihat menemukan membaca menulis belajar bekerja bermain " +
            "berjalan mengerti tahu suka cinta benci beli jual lihat dengar baca tulis kerja jalan datang " +
            "pulang masuk keluar buka tutup ambil beri kasih bawa tinggal tunggu cari temukan bantu pakai " +
            "coba pikir bicara bilang tanya jawab gimana nggak gak udah lho dong sih deh kok banget"
            ).split(" ").toSet()

        private val EN_WORDS: Set<String> = (
            "the a an is are was were am be been being i you he she it we they me him her us them my your his " +
            "its our their this that these those of to in on at by for with from and or but not no yes do does " +
            "did done have has had can could will would shall should may might must what where when why how who " +
            "which there here very too also just only please thank thanks hello hi good morning night day today " +
            "tomorrow yesterday want need like love go going went come eat drink sleep home school market friend " +
            "mother father child man woman people book water food house time year work make get see know think " +
            "say find take give use look play read write buy sell open close big small new old happy sad hungry " +
            "tired if then because so as about into over after before while than more most some any every all " +
            "elephant cat dog"
            ).split(" ").toSet()

        private val ID_PREFIX = listOf("meng", "mem", "men", "ber", "ter", "per", "pem", "pen")
        private val ID_SUFFIX = listOf("kan", "nya", "lah", "kah")
        private val EN_SUFFIX = listOf("ing", "tion", "ness", "ment", "ally", "ould", "ight")
        private val EN_GRAMS = listOf("th", "ck", "wh", "ph", "sh", "oo", "ee", "ea", "ou", "ght", "tch")
        private val ID_GRAMS = listOf("ngk", "ngg", "nj", "sy")
        private val WORD = Regex("[\\p{L}]+(?:-[\\p{L}]+)*")

        /**
         * Mengembalikan peluang (0.0..1.0) bahwa [text] berbahasa Indonesia.
         *   e_i  = bukti per token (+ Indonesia, - Inggris), dibatasi [-1, 1]
         *   a    = rata-rata e_i,  c = n/(n+1) (kepercayaan naik seiring panjang teks)
         *   p    = sigmoid(4 * a * c)
         * Teks kosong / tanpa bukti -> 0.5.
         */
        fun score(text: String): Double {
            val toks = WORD.findAll(text.lowercase()).map { it.value }.toList()
            if (toks.isEmpty()) return 0.5
            var sum = 0.0
            for (w in toks) sum += evidence(w)
            val n = toks.size.toDouble()
            val a = sum / n
            val c = n / (n + 1.0)
            val z = 4.0 * a * c
            return 1.0 / (1.0 + exp(-z))
        }

        private fun evidence(w: String): Double {
            if (w in ID_WORDS) return 1.0
            if (w in EN_WORDS) return -1.0
            var e = 0.0
            val dash = w.indexOf('-')
            if (dash > 0 && dash < w.length - 1 && w.substring(0, dash) == w.substring(dash + 1)) e += 0.9
            val len = w.length
            if (len >= 7) {
                for (p in ID_PREFIX) if (w.startsWith(p)) { e += 0.35; break }
            }
            if (len >= 6) {
                for (s in ID_SUFFIX) if (w.endsWith(s)) { e += 0.45; break }
            }
            if (len >= 5) {
                for (s in EN_SUFFIX) if (w.endsWith(s)) { e -= 0.5; break }
            }
            for (g in EN_GRAMS) if (w.contains(g)) { e -= 0.4; break }
            for (g in ID_GRAMS) if (w.contains(g)) { e += 0.3; break }
            return e.coerceIn(-1.0, 1.0)
        }
    }

    // ============================================================================
    // 3. MESIN
    // ============================================================================

    internal class IdEnEngine(private val lex: IdEnLexicon) {

        internal class Result(val text: String, val unresolved: List<String>)

        private companion object {
            val TOKEN = Regex("[\\p{L}\\p{N}]+(?:[-'’][\\p{L}\\p{N}]+)*|,")
            val MODALS = setOf("can", "will", "must", "should", "may", "could", "would", "might", "shall")
            val NOUN_CTX = setOf("DET", "NUM", "CLF", "PREP", "ADJ", "DEM")
            val VERB_CTX = setOf("PRON", "MODAL", "ASP", "NEG", "NAME")
            val NP_START = setOf("N", "NAME", "UNK", "PRON", "DEM", "DET", "NUM", "CLF")
            val HEAD_POS = setOf("N", "NAME", "UNK", "PRON", "DEM")
            val CLAUSE_CUE = setOf("V", "MODAL", "NEG", "ASP", "ADJ", "COP", "PREP")
            val CLAUSE_CUE2 = setOf("V", "MODAL", "NEG", "ASP")
            const val R_SUBJ = 0
            const val R_OBJ = 1
            const val R_PREP = 2
            const val R_PRED = 3
            const val R_ZERO = 4
            const val F_FINITE = 0
            const val F_BASE = 1
            const val F_PP = 2
            const val F_ING = 3
            const val F_NONE = 4
        }

        // ------------------------------------------------------------------ tipe data

        private class T(val src: String, var pos: String, var en: String, var attrs: Map<String, String>) {
            var plural = false
            var possWord: String? = null
            var definite = false
            var passive = false
            var alts: List<IdEnLexicon.Entry> = emptyList()
            fun has(k: String): Boolean = attrs.containsKey(k)
            fun a(k: String): String? = attrs[k]
        }

        private class NPP {
            var head: T? = null
            var num: T? = null
            var quant: T? = null
            var art = false
            var dem: T? = null
            var poss: String? = null
            var possName: String? = null
            val adjs = ArrayList<String>()
            val comp = ArrayList<String>()
            var relClause: Clause? = null
            var whDet: String? = null
            var plural = false
            var definite = false
            var no = false
            var coord: NPP? = null
            var coordWord = "and"
        }

        private class NP(val text: String, val person: Int, val plural: Boolean)

        private class AdjP(val text: String, val adv: String, val cmp: Boolean, val sup: Boolean, val end: Int)

        private class Item(val kind: Int, val np: NPP?, val prep: T?, val text: String?, val seg: Int)

        private class Clause {
            var subj: NPP? = null
            var wh: T? = null
            var whNP: NPP? = null
            var neg: T? = null
            val asps = ArrayList<T>()
            var modal: T? = null
            var verb: T? = null
            val infs = ArrayList<T>()
            var predAdj: String? = null
            var predCmp = false
            var predSup = false
            var predNP: NPP? = null
            var copula = false
            val items = ArrayList<Item>()
            val advs = ArrayList<T>()
            val timesFront = ArrayList<T>()
            val timesEnd = ArrayList<T>()
            var yn = false
            var phr: T? = null
            var seenCore = false
            var strand: String? = null
            var compClause: Clause? = null
        }

        private class Seg(val conj: T?, val comma: Boolean, val c: Clause)
        private class Ctx(val defTense: String?, val askQ: Boolean, val elide: Boolean, val carried: NP?)
        private class Realized(val text: String, val subj: NP?, val full: Boolean, val cap: Boolean)
        private class Slot(val lemma: String, val gives: Int)
        private class Group(val op: String, val not: String?, val rest: List<String>, val opIsMain: Boolean)
        private class Cand(val stem: String, val kind: String)

        // ------------------------------------------------------------------ API

        fun translate(raw: String, gloss: (String) -> String? = { null }): String = translateDetailed(raw, gloss).text

        fun translateDetailed(raw: String, gloss: (String) -> String? = { null }): Result {
            val unresolved = ArrayList<String>()
            val text = raw.trim()
            if (text.isEmpty()) return Result("", unresolved)
            val out = StringBuilder()
            for (s in splitSentences(text)) {
                val piece = try {
                    translateSentence(s.first, s.second, gloss, unresolved)
                } catch (e: RuntimeException) {
                    glossFallback(s.first, gloss)
                }
                if (piece.isEmpty()) continue
                if (out.isNotEmpty()) out.append(' ')
                out.append(piece)
            }
            return Result(out.toString(), unresolved)
        }

        // ------------------------------------------------------------------ kalimat

        private fun splitSentences(text: String): List<Pair<String, Char?>> {
            val res = ArrayList<Pair<String, Char?>>()
            val sb = StringBuilder()
            var i = 0
            while (i < text.length) {
                val ch = text[i]
                val digitDot = ch == '.' && i > 0 && text[i - 1].isDigit() && i + 1 < text.length && text[i + 1].isDigit()
                val isEnd = ch == '?' || ch == '!' || ch == ';' || ch == '\n' || (ch == '.' && !digitDot)
                if (isEnd) {
                    val body = sb.toString().trim()
                    if (body.isNotEmpty()) {
                        val term: Char? = if (ch == '?' || ch == '!' || ch == '.') ch else null
                        res.add(Pair(body, term))
                    }
                    sb.setLength(0)
                } else {
                    sb.append(ch)
                }
                i++
            }
            val tail = sb.toString().trim()
            if (tail.isNotEmpty()) res.add(Pair(tail, null))
            return res
        }

        private fun translateSentence(
            body: String,
            term: Char?,
            gloss: (String) -> String?,
            unresolved: MutableList<String>
        ): String {
            val toks = TOKEN.findAll(body).map { it.value }.toList()
            if (toks.isEmpty()) return ""
            val ts = resolve(toks, gloss, unresolved)
            val segs = parseSentence(ts)
            if (segs.isEmpty()) return ""
            return realizeSentence(segs, term, body)
        }

        private fun glossFallback(body: String, gloss: (String) -> String?): String {
            val out = ArrayList<String>()
            for (m in TOKEN.findAll(body)) {
                val tok = m.value
                if (tok == ",") continue
                val e = lex.entries[tok.lowercase()]?.firstOrNull()
                out.add(e?.en ?: gloss(tok.lowercase()) ?: tok)
            }
            return out.joinToString(" ")
        }

        // ------------------------------------------------------------------ leksikal: token -> T

        private fun resolve(tokens: List<String>, gloss: (String) -> String?, unresolved: MutableList<String>): MutableList<T> {
            val out = ArrayList<T>()
            var i = 0
            while (i < tokens.size) {
                val tok = tokens[i]
                if (tok == ",") {
                    out.add(T(",", "COMMA", ",", emptyMap()))
                    i++
                    continue
                }
                var matched = false
                var len = minOf(lex.maxPhrase, tokens.size - i)
                while (len >= 1 && !matched) {
                    var hasComma = false
                    for (k in 0 until len) if (tokens[i + k] == ",") hasComma = true
                    if (!hasComma) {
                        val src = tokens.subList(i, i + len).joinToString(" ")
                        val es = lex.entries[src.lowercase()]
                        if (es != null) {
                            val e0 = es[0]
                            val t = T(src, e0.pos, e0.en, e0.attrs)
                            t.alts = es
                            out.add(t)
                            i += len
                            matched = true
                        }
                    }
                    len--
                }
                if (!matched) {
                    val t = analyzeWord(tok, gloss)
                    if (t.pos == "UNK") unresolved.add(tok)
                    out.add(t)
                    i++
                }
            }
            disambiguate(out)
            return out
        }

        private fun disambiguate(ts: MutableList<T>) {
            for (k in ts.indices) {
                val t = ts[k]
                val prev: T? = if (k > 0) ts[k - 1] else null
                if (t.pos == "GLOSS") {
                    t.pos = if (prev != null && prev.pos in VERB_CTX) "V" else "N"
                    continue
                }
                if (t.alts.size < 2) continue
                val wantNoun = prev != null && prev.pos in NOUN_CTX
                val wantVerb = prev != null && prev.pos in VERB_CTX
                val pick: IdEnLexicon.Entry = when {
                    wantNoun -> t.alts.firstOrNull { it.pos == "N" }
                    wantVerb -> t.alts.firstOrNull { it.pos == "V" }
                    else -> null
                } ?: t.alts[0]
                t.pos = pick.pos
                t.en = pick.en
                t.attrs = pick.attrs
            }
        }

        private fun analyzeWord(tok: String, gloss: (String) -> String?): T {
            val lower = tok.lowercase()
            if (tok[0].isDigit()) {
                val t = T(tok, "NUM", tok, emptyMap())
                t.plural = tok != "1"
                return t
            }
            // reduplikasi X-X
            val dash = lower.indexOf('-')
            if (dash > 0 && dash < lower.length - 1 && lower.substring(0, dash) == lower.substring(dash + 1)) {
                val es = lex.entries[lower.substring(0, dash)]
                if (es != null) {
                    val n = es.firstOrNull { it.pos == "N" }
                    if (n != null) {
                        val t = T(tok, "N", n.en, n.attrs)
                        t.plural = true
                        return t
                    }
                    val e = es[0]
                    return T(tok, e.pos, e.en, e.attrs)
                }
            }
            // klitik -nya / -ku / -mu
            for (suf in listOf("nya", "ku", "mu")) {
                if (lower.length > suf.length + 2 && lower.endsWith(suf)) {
                    val n = lex.entries[lower.dropLast(suf.length)]?.firstOrNull { it.pos == "N" }
                    if (n != null) {
                        val t = T(tok, "N", n.en, n.attrs)
                        when (suf) {
                            "nya" -> {
                                if (n.attrs.containsKey("kin")) t.possWord = "his/her" else t.definite = true
                            }
                            "ku" -> {
                                t.possWord = "my"
                            }
                            else -> {
                                t.possWord = "your"
                            }
                        }
                        return t
                    }
                }
            }
            // partikel -lah / -kah / -pun
            for (suf in listOf("lah", "kah", "pun")) {
                if (lower.length > suf.length + 2 && lower.endsWith(suf)) {
                    val es = lex.entries[lower.dropLast(suf.length)]
                    if (es != null) {
                        val t = T(tok, es[0].pos, es[0].en, es[0].attrs)
                        t.alts = es
                        return t
                    }
                }
            }
            // morfologi verba / agen
            val m = morph(lower)
            if (m != null) return m
            // kamus eksternal (DB)
            val g = gloss(lower)
            if (g != null && g.isNotBlank()) return T(tok, "GLOSS", g.trim(), emptyMap())
            return if (tok[0].isUpperCase()) T(tok, "NAME", tok, emptyMap()) else T(tok, "UNK", tok, emptyMap())
        }

        // ------------------------------------------------------------------ morfologi

        private fun candidates(w: String): List<Cand> {
            val out = ArrayList<Cand>()
            val bases = ArrayList<String>()
            bases.add(w)
            if (w.endsWith("kan") && w.length > 5) bases.add(w.dropLast(3))
            if (w.endsWith("i") && w.length > 4) bases.add(w.dropLast(1))
            for ((idx, b) in bases.withIndex()) {
                addNasal(b, "me", "ACT", out)
                if (b.startsWith("di") && b.length > 4) out.add(Cand(b.substring(2), "PAS"))
                if (b.startsWith("ber") && b.length > 5) out.add(Cand(b.substring(3), "BER"))
                if (b.startsWith("be") && b.length > 4) out.add(Cand(b.substring(2), "BER"))
                if (b.startsWith("ter") && b.length > 5) out.add(Cand(b.substring(3), "TER"))
                if (idx == 0) addNasal(b, "pe", "AGT", out)
            }
            return out
        }

        private fun addNasal(b: String, p: String, kind: String, out: MutableList<Cand>) {
            if (!b.startsWith(p) || b.length <= p.length + 2) return
            val r = b.substring(p.length)
            when {
                r.startsWith("ng") -> {
                    val s = r.substring(2)
                    out.add(Cand(s, kind))
                    out.add(Cand("k$s", kind))
                }
                r.startsWith("ny") -> {
                    val s = r.substring(2)
                    out.add(Cand("s$s", kind))
                }
                r.startsWith("n") -> {
                    val s = r.substring(1)
                    out.add(Cand(s, kind))
                    out.add(Cand("t$s", kind))
                }
                r.startsWith("m") -> {
                    val s = r.substring(1)
                    out.add(Cand(s, kind))
                    out.add(Cand("p$s", kind))
                }
            }
            out.add(Cand(r, kind))
        }

        private fun morph(w: String): T? {
            if (w.length < 5) return null
            for (cand in candidates(w)) {
                if (cand.stem.length < 3) continue
                val es = lex.entries[cand.stem] ?: continue
                val v = es.firstOrNull { it.pos == "V" }
                val verbEn: String = v?.en ?: es.firstOrNull { it.attrs.containsKey("v") }?.attrs?.get("v") ?: continue
                val attrs: Map<String, String> = v?.attrs ?: emptyMap()
                when (cand.kind) {
                    "ACT", "BER" -> return T(w, "V", verbEn, attrs)
                    "PAS" -> {
                        val t = T(w, "V", verbEn, attrs)
                        t.passive = true
                        return t
                    }
                    "TER" -> return T(w, "ADJ", ppOf(verbEn), emptyMap())
                    "AGT" -> return T(w, "N", agentOf(verbEn), mapOf("hum" to ""))
                }
            }
            return null
        }

        // ------------------------------------------------------------------ morfologi bahasa Inggris

        private fun isV(c: Char): Boolean = c == 'a' || c == 'e' || c == 'i' || c == 'o' || c == 'u'

        private fun vowelGroups(w: String): Int {
            var n = 0
            var inV = false
            for (ch in w) {
                if (isV(ch)) {
                    if (!inV) n++
                    inV = true
                } else {
                    inV = false
                }
            }
            return n
        }

        private fun doubles(w: String): Boolean {
            if (w.length < 3) return false
            val l = w[w.length - 1]
            val m = w[w.length - 2]
            val f = w[w.length - 3]
            return !isV(l) && l != 'w' && l != 'x' && l != 'y' && isV(m) && !isV(f) && vowelGroups(w) == 1
        }

        private fun headOf(s: String): String {
            val sp = s.indexOf(' ')
            return if (sp < 0) s else s.substring(0, sp)
        }

        private fun tailOf(s: String): String {
            val sp = s.indexOf(' ')
            return if (sp < 0) "" else s.substring(sp)
        }

        private fun regularPast(h: String): String = when {
            h.endsWith("e") -> h + "d"
            h.length > 1 && h.endsWith("y") && !isV(h[h.length - 2]) -> h.dropLast(1) + "ied"
            doubles(h) -> h + h.last() + "ed"
            else -> h + "ed"
        }

        private fun pastOf(h: String): String = lex.irregular[h]?.past ?: regularPast(h)

        private fun thirdOf(h: String): String {
            val irr = lex.irregular[h]?.s
            if (irr != null) return irr
            return when {
                h.endsWith("s") || h.endsWith("x") || h.endsWith("z") || h.endsWith("ch") || h.endsWith("sh") -> h + "es"
                h.length > 1 && h.endsWith("y") && !isV(h[h.length - 2]) -> h.dropLast(1) + "ies"
                else -> h + "s"
            }
        }

        /** Participle lampau dari frasa verba (hanya kata pertama yang diinfleksi). */
        private fun ppOf(lemma: String): String {
            val h = headOf(lemma)
            val pp = lex.irregular[h]?.pp ?: regularPast(h)
            return pp + tailOf(lemma)
        }

        private fun ingOf(lemma: String): String {
            val h = headOf(lemma)
            val irr = lex.irregular[h]?.ing
            val ing = when {
                irr != null -> irr
                h.endsWith("ie") -> h.dropLast(2) + "ying"
                h.endsWith("e") && !h.endsWith("ee") && !h.endsWith("oe") && !h.endsWith("ye") -> h.dropLast(1) + "ing"
                doubles(h) -> h + h.last() + "ing"
                else -> h + "ing"
            }
            return ing + tailOf(lemma)
        }

        private fun finite(lemma: String, past: Boolean, person: Int, plural: Boolean): String {
            val h = headOf(lemma)
            val f = when {
                h == "be" -> {
                    if (past) {
                        if (!plural && (person == 1 || person == 3)) "was" else "were"
                    } else {
                        if (!plural && person == 1) "am" else if (!plural && person == 3) "is" else "are"
                    }
                }
                h in MODALS -> {
                    if (past) {
                        when (h) {
                            "can" -> "could"
                            "will" -> "would"
                            "may" -> "might"
                            "shall" -> "should"
                            else -> h
                        }
                    } else h
                }
                past -> pastOf(h)
                !plural && person == 3 -> thirdOf(h)
                else -> h
            }
            return f + tailOf(lemma)
        }

        private fun agentOf(verb: String): String {
            val h = headOf(verb)
            return when {
                h.endsWith("e") -> h + "r"
                h.length > 1 && h.endsWith("y") && !isV(h[h.length - 2]) -> h.dropLast(1) + "ier"
                doubles(h) -> h + h.last() + "er"
                else -> h + "er"
            }
        }

        private fun pluralize(en: String, irr: String?): String {
            val idx = en.lastIndexOf(' ')
            val head = if (idx < 0) "" else en.substring(0, idx + 1)
            val w = if (idx < 0) en else en.substring(idx + 1)
            if (irr != null) return head + irr
            val pw = when {
                w.endsWith("s") || w.endsWith("x") || w.endsWith("z") || w.endsWith("ch") || w.endsWith("sh") -> w + "es"
                w.length > 1 && w.endsWith("y") && !isV(w[w.length - 2]) -> w.dropLast(1) + "ies"
                else -> w + "s"
            }
            return head + pw
        }

        private fun indef(phrase: String): String {
            val f = phrase.lowercase()
            if (f.isEmpty()) return "a"
            val vowel = isV(f[0]) &&
                !(f.startsWith("uni") || f.startsWith("use") || f.startsWith("usu") || f.startsWith("eu") || f.startsWith("one"))
            val silentH = f.startsWith("hour") || f.startsWith("honest") || f.startsWith("heir")
            return if (vowel || silentH) "an" else "a"
        }

        private fun compForm(base: String, suffix: String, more: String): String {
            if (base.contains(' ')) return "$more $base"
            val syl = vowelGroups(base)
            if (syl == 1 || (base.endsWith("y") && syl == 2)) {
                return when {
                    base.endsWith("e") -> base + suffix.substring(1)
                    base.length > 1 && base.endsWith("y") && !isV(base[base.length - 2]) -> base.dropLast(1) + "i" + suffix
                    doubles(base) -> base + base.last() + suffix
                    else -> base + suffix
                }
            }
            return "$more $base"
        }

        private fun lyForm(base: String): String = when {
            base.contains(' ') -> base
            base.length > 1 && base.endsWith("y") && !isV(base[base.length - 2]) -> base.dropLast(1) + "ily"
            base.endsWith("le") -> base.dropLast(1) + "y"
            base.endsWith("ic") -> base + "ally"
            else -> base + "ly"
        }

        // ------------------------------------------------------------------ parser: kalimat & klausa

        private fun parseSentence(ts: List<T>): List<Seg> {
            val segs = ArrayList<Seg>()
            var i = 0
            var comma = false
            var conj: T? = null
            while (i < ts.size) {
                val t = ts[i]
                if (t.pos == "COMMA") {
                    comma = true
                    i++
                    continue
                }
                if (t.pos == "CONJ") {
                    if (conj == null) conj = t
                    i++
                    continue
                }
                val r = parseClause(ts, i, ts.size)
                if (r.second <= i) {
                    i++
                    continue
                }
                segs.add(Seg(conj, comma, r.first))
                conj = null
                comma = false
                i = r.second
            }
            return segs
        }

        private fun parseClause(ts: List<T>, from: Int, to: Int): Pair<Clause, Int> {
            val c = Clause()
            var i = from
            loop@ while (i < to) {
                val t = ts[i]
                when (t.pos) {
                    "COMMA", "CONJ" -> break@loop
                    "PHR" -> {
                        c.phr = t
                        if (t.has("q")) c.yn = true
                        c.seenCore = true
                        i++
                    }
                    "TIME" -> {
                        if (c.seenCore) c.timesEnd.add(t) else c.timesFront.add(t)
                        i++
                    }
                    "NEG" -> {
                        c.neg = t
                        i++
                    }
                    "ASP" -> {
                        c.asps.add(t)
                        i++
                    }
                    "MODAL" -> {
                        if (c.modal == null) c.modal = t
                        i++
                    }
                    "PART" -> {
                        c.yn = true
                        i++
                    }
                    "COP" -> {
                        c.copula = true
                        i++
                    }
                    "REL" -> {
                        i++
                    }
                    "WH" -> {
                        i = parseWh(c, ts, i, to)
                    }
                    "V" -> {
                        if (c.verb == null) c.verb = t else c.infs.add(t)
                        c.seenCore = true
                        i++
                    }
                    "ADJ" -> {
                        val ap = parseAdjP(ts, i, to)
                        i = if (ap != null) applyAdj(c, ap) else i + 1
                    }
                    "ADV" -> {
                        i = parseAdv(c, ts, i, to)
                    }
                    "PREP" -> {
                        i = parsePP(c, ts, i, to)
                    }
                    else -> {
                        i = placeNP(c, ts, i, to)
                    }
                }
            }
            return Pair(c, i)
        }

        private fun parseAdv(c: Clause, ts: List<T>, i: Int, to: Int): Int {
            val t = ts[i]
            if (t.has("deg")) {
                val ap = parseAdjP(ts, i, to)
                if (ap != null) return applyAdj(c, ap)
                if (t.a("deg") == "very") c.advs.add(T(t.src, "ADV", "really", mapOf("mid" to "")))
                return i + 1
            }
            if (t.has("mid") || t.has("front") || t.has("please") || t.has("lets")) {
                c.advs.add(t)
            } else {
                c.items.add(Item(2, null, null, t.en, c.infs.size))
            }
            return i + 1
        }

        private fun applyAdj(c: Clause, ap: AdjP): Int {
            val cv = c.verb
            if (cv != null && cv.has("cop")) {
                c.items.add(Item(2, null, null, ap.text, c.infs.size))
            } else if (cv != null || c.infs.isNotEmpty()) {
                c.items.add(Item(2, null, null, ap.adv, c.infs.size))
            } else if (c.predAdj == null && c.predNP == null) {
                c.predAdj = ap.text
                c.predCmp = ap.cmp
                c.predSup = ap.sup
            } else {
                c.items.add(Item(2, null, null, ap.adv, c.infs.size))
            }
            c.seenCore = true
            return ap.end
        }

        private fun parseWh(c: Clause, ts: List<T>, i: Int, to: Int): Int {
            val t = ts[i]
            if (t.a("kind") == "qty") {
                val r = parseNP(ts, i, to, false, 0)
                if (r != null) {
                    c.wh = t
                    c.whNP = r.first
                    return r.second
                }
            }
            c.wh = t
            var j = i + 1
            if (j < to && ts[j].pos == "REL") j++
            return j
        }

        private fun parsePP(c: Clause, ts: List<T>, i: Int, to: Int): Int {
            val prep = ts[i]
            if (i + 1 >= to) return i + 1
            val nx = ts[i + 1]
            if (nx.pos == "WH") {
                c.wh = nx
                c.strand = prep.en
                return i + 2
            }
            if (nx.pos == "TIME") {
                c.items.add(Item(2, null, null, prep.en + " " + nx.en, c.infs.size))
                return i + 2
            }
            val r = parseNP(ts, i + 1, to, false, 0) ?: return i + 1
            c.items.add(Item(1, r.first, prep, null, c.infs.size))
            c.seenCore = true
            return r.second
        }

        private fun startsClause(ts: List<T>, i: Int, to: Int): Boolean {
            val r = parseNP(ts, i, to, true, 1) ?: return false
            val nx = r.second
            return nx < to && ts[nx].pos in CLAUSE_CUE
        }

        private fun placeNP(c: Clause, ts: List<T>, i: Int, to: Int): Int {
            val cv = c.verb
            if (cv != null && cv.has("comp") && c.compClause == null && c.items.isEmpty() && startsClause(ts, i, to)) {
                val sub = parseClause(ts, i, to)
                if (sub.second > i) {
                    c.compClause = sub.first
                    return sub.second
                }
            }
            val inSubj = c.verb == null && c.predAdj == null && c.predNP == null && c.subj == null
            val r = parseNP(ts, i, to, inSubj, 0) ?: return i + 1
            val np0 = r.first
            c.seenCore = true
            val semiOnly = c.modal?.a("type") == "semi" && c.verb == null
            if (c.subj == null && c.verb == null && c.predNP == null && c.predAdj == null && !semiOnly) {
                c.subj = np0
            } else if (c.verb == null && !semiOnly && c.predNP == null && c.predAdj == null) {
                c.predNP = np0
            } else {
                c.items.add(Item(0, np0, null, null, c.infs.size))
            }
            return r.second
        }

        // ------------------------------------------------------------------ parser: frasa

        private fun parseAdjP(ts: List<T>, start: Int, end: Int): AdjP? {
            var i = start
            var deg: String? = null
            if (i < end && ts[i].pos == "ADV" && ts[i].has("deg") && !ts[i].has("post")) {
                deg = ts[i].a("deg")
                i++
            }
            if (i >= end || ts[i].pos != "ADJ") return null
            val a = ts[i]
            i++
            if (i < end && ts[i].pos == "ADV" && ts[i].has("post")) {
                deg = ts[i].a("deg")
                i++
            }
            val base = a.en
            var cmp = false
            var sup = false
            var text = base
            var adv = a.a("adv") ?: lyForm(base)
            val d = deg
            when (d) {
                "more" -> {
                    cmp = true
                    text = a.a("cmp") ?: compForm(base, "er", "more")
                    adv = "more $adv"
                }
                "most" -> {
                    sup = true
                    text = a.a("sup") ?: compForm(base, "est", "most")
                    adv = "most $adv"
                }
                "very", "too", "rather", "quite" -> {
                    text = "$d $base"
                    adv = "$d $adv"
                }
                else -> {
                }
            }
            if (i + 1 < end && ts[i].pos == "CONJ" && ts[i].has("coord") && ts[i + 1].pos == "ADJ") {
                val nx = parseAdjP(ts, i + 1, end)
                if (nx != null) {
                    text = text + " " + ts[i].en + " " + nx.text
                    adv = adv + " " + ts[i].en + " " + nx.adv
                    cmp = cmp || nx.cmp
                    i = nx.end
                }
            }
            return AdjP(text, adv, cmp, sup, i)
        }

        private fun parseNP(ts: List<T>, start: Int, end: Int, inSubj: Boolean, depth: Int): Pair<NPP, Int>? {
            var i = start
            val p = NPP()
            var sawPre = false
            pre@ while (i < end) {
                val t = ts[i]
                if (t.pos == "WH" && t.a("kind") == "qty") {
                    p.whDet = t.en
                    p.plural = true
                    i++
                    sawPre = true
                } else if (t.pos == "NUM") {
                    p.num = t
                    i++
                    sawPre = true
                } else if (t.pos == "CLF") {
                    i++
                    sawPre = true
                } else if (t.pos == "DET") {
                    if (t.has("art")) p.art = true else p.quant = t
                    i++
                    sawPre = true
                } else {
                    break@pre
                }
            }
            if (i >= end || ts[i].pos !in HEAD_POS) {
                if (!sawPre) return null
                val n0 = p.num
                val q0 = p.quant
                val w0 = p.whDet
                val h0: T = when {
                    n0 != null -> T(n0.src, "UNK", n0.en, emptyMap())
                    q0 != null -> T(q0.src, "UNK", q0.en, emptyMap())
                    w0 != null -> T(w0, "UNK", w0, emptyMap())
                    else -> return null
                }
                p.num = null
                p.quant = null
                p.whDet = null
                p.head = h0
                return Pair(p, i)
            }
            val h = ts[i]
            p.head = h
            i++
            if (h.plural) p.plural = true
            if (h.possWord != null) p.poss = h.possWord
            if (h.definite) p.definite = true

            if (h.pos == "N") {
                post@ while (i < end) {
                    val t = ts[i]
                    val closed = p.poss != null || p.dem != null || p.possName != null
                    if ((t.pos == "ADJ" || (t.pos == "ADV" && t.has("deg") && !t.has("post"))) && !closed && !h.has("kin")) {
                        val ap = parseAdjP(ts, i, end) ?: break@post
                        p.adjs.add(ap.text)
                        if (ap.sup) p.definite = true
                        i = ap.end
                    } else if (t.pos == "N" && p.adjs.isEmpty() && !closed && !h.has("kin") && !t.has("kin") && p.comp.size < 2) {
                        p.comp.add(t.en)
                        i++
                    } else if (t.pos == "NAME" && !closed) {
                        p.possName = t.en
                        i++
                        break@post
                    } else if (t.pos == "PRON" && t.has("p") && p.poss == null && p.dem == null) {
                        p.poss = t.a("poss")
                        i++
                    } else if (t.pos == "DEM") {
                        p.dem = t
                        i++
                        break@post
                    } else if (t.pos == "WH" && t.has("det") && (t.en == "what" || t.en == "which")) {
                        p.whDet = t.en
                        i++
                        break@post
                    } else if (t.pos == "REL") {
                        if (i + 1 < end && ts[i + 1].pos == "ADJ") {
                            val ap = parseAdjP(ts, i + 1, end)
                            if (ap != null) {
                                p.adjs.add(ap.text)
                                if (ap.sup) p.definite = true
                                i = ap.end
                                continue@post
                            }
                        }
                        if (i + 1 < end) {
                            val sub = parseClause(ts, i + 1, end)
                            if (sub.second > i + 1) {
                                p.relClause = sub.first
                                i = sub.second
                                break@post
                            }
                        }
                        i++
                        break@post
                    } else {
                        break@post
                    }
                }
            }

            // koordinasi frasa nominal: "ibu dan ayah", "nasi atau mie"
            if (depth == 0 && i + 1 < end && ts[i].pos == "CONJ" && ts[i].has("coord") && ts[i + 1].pos in NP_START) {
                val r2 = parseNP(ts, i + 1, end, inSubj, 1)
                if (r2 != null) {
                    val after: T? = if (r2.second < end) ts[r2.second] else null
                    val clauseLevel = !inSubj && after != null && after.pos in CLAUSE_CUE2
                    if (!clauseLevel) {
                        p.coord = r2.first
                        p.coordWord = ts[i].en
                        i = r2.second
                    }
                }
            }
            return Pair(p, i)
        }

        // ------------------------------------------------------------------ realisasi: frasa nominal

        private fun np(p: NPP, role: Int, gen: Boolean): NP {
            val self = npCore(p, role, gen)
            val c2 = p.coord ?: return self
            val other = np(c2, role, gen)
            val firstIsOther = self.person == 1 && other.person != 1
            val first = if (firstIsOther) other else self
            val second = if (firstIsOther) self else other
            return NP(first.text + " " + p.coordWord + " " + second.text, minOf(self.person, other.person), true)
        }

        private fun relText(p: NPP, h: T, plural: Boolean): String {
            val rc = p.relClause ?: return ""
            val ctx = Ctx(null, false, false, null)
            return if (rc.subj == null) {
                val who = if (h.has("hum")) "who" else "that"
                realizeClause(rc, ctx, NP(who, 3, plural)).text
            } else {
                "that " + realizeClause(rc, ctx, null).text
            }
        }

        private fun npCore(p: NPP, role: Int, gen: Boolean): NP {
            val h = p.head ?: return NP("", 3, false)
            when (h.pos) {
                "PRON" -> {
                    val plural = h.a("n") == "p"
                    val person = h.a("p")?.toIntOrNull() ?: 3
                    val txt = if (role == R_SUBJ) h.en else (h.a("obj") ?: h.en)
                    return NP(txt, person, plural)
                }
                "DEM" -> {
                    val plural = p.plural
                    return NP(if (plural) (h.a("pl") ?: h.en) else h.en, 3, plural)
                }
                "NAME", "UNK" -> {
                    val rel = relText(p, h, false)
                    return NP(if (rel.isEmpty()) h.en else h.en + " " + rel, 3, false)
                }
            }
            val countable = !h.has("mass")
            val num = p.num
            val quant = p.quant
            val dem = p.dem
            val possName = p.possName
            val poss = p.poss
            val whDet = p.whDet
            val numWord: String? = num?.en
            val numPlural = numWord != null && numWord != "one" && numWord != "1"
            val quantPl = quant?.has("pl") == true
            val explicit = whDet != null || possName != null || poss != null || dem != null ||
                p.definite || quant != null || num != null || p.art
            var plural = countable && (p.plural || numPlural || quantPl || p.no)
            if (!explicit && gen && role == R_OBJ && countable) plural = true

            val words = ArrayList<String>()
            for (a in p.adjs.asReversed()) words.add(a)
            for (m in p.comp.asReversed()) words.add(m)
            words.add(if (plural) pluralize(h.en, h.a("pl")) else h.en)
            val nounPhrase = words.joinToString(" ")

            val pre = ArrayList<String>()
            if (p.no) {
                pre.add("no")
            } else if (whDet != null) {
                pre.add(whDet)
            } else {
                val allQ = quant != null && quant.en == "all"
                if (allQ) pre.add("all")
                var det = false
                if (possName != null) {
                    pre.add(if (possName.endsWith("s")) "$possName'" else "$possName's")
                    det = true
                } else if (poss != null) {
                    pre.add(poss)
                    det = true
                } else if (dem != null) {
                    pre.add(if (dem.en == "this") (if (plural) "these" else "this") else "the")
                    det = true
                } else if (p.definite) {
                    pre.add("the")
                    det = true
                }
                if (quant != null && !allQ) {
                    val ma = quant.a("massen")
                    pre.add(if (!countable && ma != null) ma else quant.en)
                }
                if (numWord != null) pre.add(numWord)
                if (!explicit) {
                    val art = defaultArticle(h, role, plural, countable)
                    if (art == "a") pre.add(indef(nounPhrase)) else if (art != null) pre.add(art)
                } else if (p.art && !plural && !det && numWord == null && quant == null) {
                    pre.add(indef(nounPhrase))
                }
            }
            val core = (pre + nounPhrase).joinToString(" ")
            val rel = relText(p, h, plural)
            return NP(if (rel.isEmpty()) core else "$core $rel", 3, plural)
        }

        private fun defaultArticle(h: T, role: Int, plural: Boolean, countable: Boolean): String? {
            if (!countable || h.has("kin")) return null
            if (plural) return if (role == R_SUBJ) "the" else null
            return when (role) {
                R_ZERO -> null
                R_SUBJ -> "the"
                R_PREP -> if (h.has("def")) "the" else "a"
                else -> "a"
            }
        }

        private fun ppText(c: Clause, prep: T, p: NPP): String {
            val key = prep.src.lowercase()
            val h = p.head
            var word = prep.en
            var role = R_PREP
            if (prep.has("than") && c.predCmp) {
                word = "than"
                role = R_OBJ
            } else if (h != null) {
                val explicit = p.poss != null || p.possName != null || p.dem != null || p.num != null ||
                    p.quant != null || p.art || p.definite
                if (h.has("day") && (key == "pada" || key == "di")) {
                    word = "on"
                    role = R_ZERO
                } else {
                    val loc = h.a("loc")
                    if (key == "di" && loc != null) word = loc
                    val z = h.a("z")
                    if (z != null && !explicit && z.split(',').contains(key)) role = R_ZERO
                }
            }
            return word + " " + np(p, role, false).text
        }

        // ------------------------------------------------------------------ realisasi: verba

        private fun buildGroup(
            slots0: List<Slot>,
            past: Boolean,
            person: Int,
            plural: Boolean,
            neg: Boolean,
            invert: Boolean
        ): Group {
            val slots = ArrayList<Slot>(slots0)
            val firstHead = headOf(slots[0].lemma)
            var inserted = false
            if ((neg || invert) && slots.size == 1 && firstHead != "be") {
                slots.add(0, Slot("do", F_BASE))
                inserted = true
            }
            val words = ArrayList<String>()
            var req = F_FINITE
            for (s in slots) {
                val w = when (req) {
                    F_FINITE -> finite(s.lemma, past, person, plural)
                    F_BASE -> s.lemma
                    F_PP -> ppOf(s.lemma)
                    F_ING -> ingOf(s.lemma)
                    else -> s.lemma
                }
                words.add(w)
                req = s.gives
            }
            var op = words[0]
            var not: String? = null
            if (neg) {
                if (op == "can") op = "cannot" else not = "not"
            }
            val opIsMain = slots.size == 1 && firstHead != "be" && !inserted
            return Group(op, not, words.drop(1), opIsMain)
        }

        private fun itemText(c: Clause, item: Item, genVerb: Boolean, ovItem: Item?, ovNP: NP?): String {
            return when (item.kind) {
                0 -> if (item === ovItem && ovNP != null) ovNP.text else np(item.np!!, R_OBJ, genVerb).text
                1 -> ppText(c, item.prep!!, item.np!!)
                else -> item.text ?: ""
            }
        }

        private fun complements(c: Clause, ctx: Ctx, compInf: String?, genVerb: Boolean, ovItem: Item?, ovNP: NP?): List<String> {
            val out = ArrayList<String>()
            if (compInf != null) out.add(compInf)
            val pa = c.predAdj
            if (pa != null) out.add(if (c.predSup) "the $pa" else pa)
            val pn = c.predNP
            if (pn != null) out.add(np(pn, R_PRED, false).text)
            for (k in 0..c.infs.size) {
                for (item in c.items) {
                    if (item.seg == k) out.add(itemText(c, item, genVerb, ovItem, ovNP))
                }
                if (k < c.infs.size) out.add("to " + c.infs[k].en)
            }
            val cc = c.compClause
            if (cc != null) out.add(realizeClause(cc, Ctx(ctx.defTense, false, false, null), null).text)
            return out
        }

        // ------------------------------------------------------------------ realisasi: klausa

        private fun realizeClause(c: Clause, ctx: Ctx, subjOverride: NP?): Realized {
            // --- frasa tetap ("terima kasih", "nama saya Budi")
            val phr = c.phr
            if (phr != null) {
                val ws = ArrayList<String>()
                ws.add(phr.en)
                val cs = c.subj
                if (cs != null) ws.add(np(cs, R_ZERO, false).text)
                val pn = c.predNP
                if (pn != null) ws.add(np(pn, R_ZERO, false).text)
                for (item in c.items) {
                    val inp = item.np
                    if (item.kind == 0 && inp != null) ws.add(np(inp, R_ZERO, false).text)
                }
                return Realized(ws.joinToString(" "), null, ws.size > 1, true)
            }

            val whT = c.wh
            val whKind = whT?.a("kind")
            val isQ = c.yn || whT != null || ctx.askQ
            val negKind = c.neg?.a("kind")
            val jangan = negKind == "jangan"
            var neg = c.neg != null && !jangan

            // --- modal
            var realModal: T? = null
            var semiWord: String? = null
            val cm = c.modal
            if (cm != null) {
                if (cm.a("type") == "semi") semiWord = cm.en else realModal = cm
            }

            // --- kala & aspek
            var tenseName: String? = null
            for (tt in c.timesFront) {
                val x = tt.a("tense")
                if (x != null && tenseName == null) tenseName = x
            }
            for (tt in c.timesEnd) {
                val x = tt.a("tense")
                if (x != null && tenseName == null) tenseName = x
            }
            if (tenseName == null) tenseName = ctx.defTense
            val past = tenseName == "past"
            var fut = tenseName == "future" || c.asps.any { it.a("as") == "fut" }
            val sudah = c.asps.any { it.a("as") == "perf" }
            val just = c.asps.any { it.a("as") == "just" }
            var perf = sudah || just || negKind == "belum"
            var prog = c.asps.any { it.a("as") == "prog" }
            if (past && negKind != "belum") perf = false
            if (past) fut = false
            if (perf) prog = false
            if (realModal != null || semiWord != null) fut = false
            var modalWord: String? = realModal?.en
            if (realModal != null) {
                val ps = realModal.a("pastsemi")
                val ng = realModal.a("negen")
                if (ps != null && (past || neg)) {
                    semiWord = ps
                    modalWord = null
                    realModal = null
                } else if (neg && ng != null) {
                    modalWord = ng
                }
            }

            // --- subjek
            val vObj = c.verb
            val special = vObj?.a("special")
            val firstObjItem = c.items.firstOrNull { it.kind == 0 }
            val firstPP = c.items.firstOrNull { it.kind == 1 }
            val csubj = c.subj
            val carried = ctx.carried
            val subjNP0: NP? = when {
                subjOverride != null -> subjOverride
                csubj != null -> np(csubj, R_SUBJ, false)
                carried != null -> carried
                else -> null
            }

            // --- kata tanya
            var whText: String? = null
            var whSubject = false
            val cwn = c.whNP
            if (cwn != null) {
                whText = np(cwn, R_OBJ, false).text
                if (subjNP0 == null) whSubject = true
            } else if (whT != null) {
                whText = whT.en
                if (whKind == "np" && subjNP0 == null && (vObj != null || semiWord != null || realModal != null)) whSubject = true
            }

            // --- predikat
            val firstPrep = firstPP?.prep?.src?.lowercase()
            val impliedGo = vObj == null && (firstPrep == "ke" || whT?.has("impl") == true)
            var existential = false
            var lemma: String? = null
            var compInf: String? = null
            var passive = false
            when {
                semiWord != null -> {
                    lemma = semiWord
                    compInf = when {
                        vObj != null -> "to " + (if (special == "ada") "be" else vObj.en)
                        impliedGo -> "to go"
                        else -> null
                    }
                }
                vObj != null -> {
                    if (special == "ada") {
                        if (subjNP0 == null && firstObjItem != null) {
                            existential = true
                            lemma = "be"
                        } else if (subjNP0 != null && firstObjItem != null && firstPP == null) {
                            lemma = "have"
                        } else {
                            lemma = "be"
                        }
                    } else {
                        lemma = vObj.en
                        passive = vObj.passive
                    }
                }
                c.predAdj != null || c.predNP != null || c.copula -> lemma = "be"
                whT != null && subjNP0 != null -> lemma = "be"
                impliedGo && (subjNP0 != null || realModal != null) -> lemma = "go"
                subjNP0 != null && firstPrep == "di" -> lemma = "be"
            }

            val lm = lemma
            if (lm == null) {
                // --- fragmen (tanpa predikat): frasa nominal / frasa depan saja
                val ws = ArrayList<String>()
                for (tt in c.timesFront) ws.add(tt.en)
                if (whText != null) ws.add(whText)
                val fs = c.subj
                if (fs != null) ws.add(np(fs, R_ZERO, false).text)
                ws.addAll(complements(c, ctx, null, false, null, null))
                for (tt in c.timesEnd) ws.add(tt.en)
                if (ws.isEmpty() && c.neg != null) ws.add("no")
                return Realized(ws.joinToString(" "), subjNP0, false, false)
            }

            // --- imperatif
            val lets = c.advs.any { it.has("lets") }
            val imperative = !isQ && (
                jangan || lets ||
                    (subjNP0 == null && vObj != null && realModal == null && semiWord == null &&
                        c.asps.isEmpty() && special != "ada" && c.neg == null)
                )
            val genVerb = vObj?.has("gen") == true && semiWord == null
            if (imperative) {
                val ws = ArrayList<String>()
                for (tt in c.timesFront) ws.add(tt.en)
                for (a in c.advs) if (a.has("please")) ws.add(a.en)
                if (lets) ws.add("let's")
                if (jangan) {
                    ws.add("do")
                    ws.add("not")
                }
                ws.add(lm)
                ws.addAll(complements(c, ctx, compInf, genVerb, null, null))
                for (tt in c.timesEnd) ws.add(tt.en)
                return Realized(ws.joinToString(" "), null, true, true)
            }

            // --- kalimat eksistensial: "ada buku di meja" -> "there is a book on the table"
            var ovItem: Item? = null
            var ovNP: NP? = null
            if (existential) {
                ovItem = firstObjItem
                val fp = firstObjItem?.np
                if (fp != null) {
                    if (neg && negKind == "do") {
                        fp.no = true
                        neg = false
                    }
                    ovNP = np(fp, R_OBJ, false)
                }
            }

            val agr: NP = when {
                existential -> ovNP ?: NP("", 3, false)
                whSubject -> NP(whText ?: "", 3, cwn != null)
                subjNP0 != null -> subjNP0
                isQ -> NP("you", 2, false)
                else -> NP("I", 1, false)
            }
            val elide = ctx.elide && subjOverride == null && c.subj == null && carried != null
            val subjText: String = when {
                existential -> "there"
                whSubject -> whText ?: ""
                elide -> ""
                subjNP0 != null -> subjNP0.text
                isQ -> "you"
                else -> "I"
            }

            // --- rantai auksiliar
            val slots = ArrayList<Slot>()
            if (modalWord != null) {
                slots.add(Slot(modalWord, F_BASE))
            } else if (fut) {
                slots.add(Slot("will", F_BASE))
            }
            if (perf) slots.add(Slot("have", F_PP))
            if (prog) slots.add(Slot("be", F_ING))
            if (passive && semiWord == null) slots.add(Slot("be", F_PP))
            slots.add(Slot(lm, F_NONE))

            val invert = isQ && !whSubject
            val grp = buildGroup(slots, past, agr.person, agr.plural, neg, invert)

            // --- adverbia
            val mids = ArrayList<String>()
            for (a in c.advs) if (a.has("mid")) mids.add(a.en)
            if (c.asps.any { it.a("as") == "still" }) mids.add("still")
            if (just) mids.add("just")
            val endAdv = ArrayList<String>()
            if (sudah && perf && !neg) {
                if (isQ) endAdv.add("yet") else mids.add("already")
            }
            if (negKind == "belum") endAdv.add("yet")

            // --- rakit kalimat
            val parts = ArrayList<String>()
            if (!isQ) for (tt in c.timesFront) parts.add(tt.en)
            for (a in c.advs) if (a.has("please") || a.has("front")) parts.add(a.en)
            if (isQ && whText != null && !whSubject) parts.add(whText)
            val gn = grp.not
            if (invert) {
                parts.add(grp.op)
                if (subjText.isNotEmpty()) parts.add(subjText)
                if (gn != null) parts.add(gn)
                parts.addAll(mids)
                parts.addAll(grp.rest)
            } else {
                if (subjText.isNotEmpty()) parts.add(subjText)
                if (grp.opIsMain) {
                    parts.addAll(mids)
                    parts.add(grp.op)
                } else {
                    parts.add(grp.op)
                    if (gn != null) parts.add(gn)
                    parts.addAll(mids)
                    parts.addAll(grp.rest)
                }
            }
            parts.addAll(complements(c, ctx, compInf, genVerb, ovItem, ovNP))
            val strand = c.strand ?: whT?.a("strand")
            if (strand != null) parts.add(strand)
            parts.addAll(endAdv)
            if (isQ) for (tt in c.timesFront) parts.add(tt.en)
            for (tt in c.timesEnd) parts.add(tt.en)

            val subjOut: NP? = if (existential || whSubject) null else subjNP0
            return Realized(parts.joinToString(" "), subjOut, true, true)
        }

        // ------------------------------------------------------------------ realisasi: kalimat

        private fun realizeSentence(segs: List<Seg>, term: Char?, body: String): String {
            var defTense: String? = null
            for (s in segs) {
                for (tt in s.c.timesFront) {
                    val x = tt.a("tense")
                    if (x != null && defTense == null) defTense = x
                }
                for (tt in s.c.timesEnd) {
                    val x = tt.a("tense")
                    if (x != null && defTense == null) defTense = x
                }
            }
            val qIdx = segs.indexOfFirst { it.conj?.has("sub") != true }
            val sb = StringBuilder()
            var carried: NP? = null
            var anyFull = false
            var anyCap = false
            var anyQ = false
            for (k in segs.indices) {
                val s = segs[k]
                val isSub = s.conj?.has("sub") == true
                val elide = k > 0 && s.conj != null && !isSub && s.c.subj == null && carried != null
                val ctx = Ctx(defTense, term == '?' && k == qIdx, elide, if (s.c.subj == null) carried else null)
                val r = realizeClause(s.c, ctx, null)
                if (r.subj != null) carried = r.subj
                if (r.text.isEmpty()) continue
                if (sb.isNotEmpty()) {
                    if (s.comma) sb.append(',')
                    sb.append(' ')
                }
                val cj = s.conj
                if (cj != null) sb.append(cj.en).append(' ')
                sb.append(r.text)
                if (r.full) anyFull = true
                if (r.cap) anyCap = true
                if (ctx.askQ || s.c.yn || s.c.wh != null) anyQ = true
            }
            var text = sb.toString().trim()
            if (text.isEmpty()) return ""
            val q = anyQ || term == '?'
            val endCh = when {
                term == '!' -> "!"
                q -> "?"
                term == '.' -> "."
                anyFull -> "."
                else -> ""
            }
            if (anyCap || body.first().isUpperCase()) {
                text = text.replaceFirstChar { it.uppercaseChar() }
            }
            return text + endCh
        }
    }

    @Volatile
    private var cachedEngine: IdEnEngine? = null

    private fun engine(): IdEnEngine {
        cachedEngine?.let { return it }
        synchronized(this) {
            cachedEngine?.let { return it }
            val stream = IdToEnEngine::class.java.classLoader?.getResourceAsStream("assets/id_en_grammar_lexicon.tsv")
                ?: IdToEnEngine::class.java.getResourceAsStream("/assets/id_en_grammar_lexicon.tsv")
            val lex = if (stream != null) {
                stream.bufferedReader(Charsets.UTF_8).use { IdEnLexicon.parse(it.lineSequence()) }
            } else {
                IdEnLexicon.EMPTY
            }
            val inst = IdEnEngine(lex)
            cachedEngine = inst
            return inst
        }
    }

    fun score(text: String): Double = IdEnScorer.score(text)

    fun translate(raw: String, gloss: (String) -> String? = { null }): String =
        engine().translate(raw, gloss)

}
