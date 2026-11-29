package com.englishvault.offline

/**
 * EnToIdEngine - penerjemah Inggris -> Indonesia offline (berbasis aturan, tanpa file TSV).
 *
 *  - kata fungsi/frasa inti di dalam kode (LEX_TEXT), sisanya lewat lambda `gloss`
 *  - ekspansi kontraksi (don't / I'm / can't / she's / we've ...)
 *  - stemmer -ing / -ed / -s / -es / -ies / -er / -est / -ly + kata kerja tak beraturan
 *  - pembalikan M-D -> D-M: "big house" -> "rumah besar", "my big red house" -> "rumah merah besar saya"
 *
 * Kontrak gloss: gloss("house") -> "rumah" (atau null). Boleh diawali penanda kelas kata
 * "n|", "v|", "adj|", "adv|" (mis. "n|rumah") agar urutan frasa lebih tepat.
 */
object EnToIdEngine {

    private enum class C { DET, DEM, PRON, POSS, NUM, QUANT, ADJ, N, V, BE, DO, HAVE, MODAL, NEG, PREP, CONJ, ADV, WH, TO, PUNCT, OTHER, UNK }
    private enum class F { BASE, ING, PAST, PART, S, CMP, SUP, LY }

    private class T(val src: String, var id: String, var c: C, var f: F = F.BASE) {
        var cap = false
        var pre = ""
        var drop = false
        var soft = false
        var fixed = false
        var solo = false
        var name = false
    }

    // ------------------------------------------------------------------ leksikon inti: en|id|KELAS
    private val LEX_TEXT = """
the||DET
a||DET
an||DET
this|ini|DEM
that|itu|DEM
these|ini|DEM
those|itu|DEM
i|saya|PRON
you|kamu|PRON
he|dia|PRON
she|dia|PRON
it|itu|PRON
we|kita|PRON
they|mereka|PRON
me|saya|PRON
him|dia|PRON
us|kita|PRON
them|mereka|PRON
myself|diri saya sendiri|PRON
yourself|diri kamu sendiri|PRON
himself|dirinya sendiri|PRON
herself|dirinya sendiri|PRON
themselves|diri mereka sendiri|PRON
mine|milik saya|PRON
yours|milik kamu|PRON
my|saya|POSS
your|kamu|POSS
his|dia|POSS
her|dia|POSS
its|itu|POSS
our|kami|POSS
their|mereka|POSS
am||BE
is||BE
are||BE
was||BE
were||BE
be||BE
been||BE
being||BE
do||DO
does||DO
did||DO
have|punya|HAVE
has|punya|HAVE
had|punya|HAVE
can|bisa|MODAL
could|bisa|MODAL
will|akan|MODAL
would|akan|MODAL
shall|akan|MODAL
should|sebaiknya|MODAL
must|harus|MODAL
may|boleh|MODAL
might|mungkin|MODAL
not|tidak|NEG
what|apa|WH
who|siapa|WH
whom|siapa|WH
whose|milik siapa|WH
where|di mana|WH
when|kapan|WH
why|mengapa|WH
how|bagaimana|WH
which|yang mana|WH
to||TO
in|di|PREP
on|di|PREP
at|di|PREP
from|dari|PREP
with|dengan|PREP
without|tanpa|PREP
for|untuk|PREP
of|dari|PREP
by|oleh|PREP
about|tentang|PREP
into|ke dalam|PREP
over|di atas|PREP
under|di bawah|PREP
between|antara|PREP
through|melalui|PREP
during|selama|PREP
before|sebelum|PREP
after|setelah|PREP
until|sampai|PREP
since|sejak|PREP
near|dekat|PREP
behind|di belakang|PREP
above|di atas|PREP
below|di bawah|PREP
around|sekitar|PREP
like|seperti|PREP
up|ke atas|PREP
down|ke bawah|PREP
and|dan|CONJ
or|atau|CONJ
but|tetapi|CONJ
because|karena|CONJ
if|jika|CONJ
while|sementara|CONJ
so|jadi|CONJ
than|daripada|CONJ
as|sebagai|CONJ
then|lalu|CONJ
although|meskipun|CONJ
very|sangat|ADV
really|sangat|ADV
extremely|sangat|ADV
too|juga|ADV
also|juga|ADV
always|selalu|ADV
often|sering|ADV
sometimes|kadang-kadang|ADV
never|tidak pernah|ADV
usually|biasanya|ADV
now|sekarang|ADV
today|hari ini|ADV
tomorrow|besok|ADV
yesterday|kemarin|ADV
tonight|malam ini|ADV
here|di sini|ADV
there|di sana|ADV
again|lagi|ADV
already|sudah|ADV
still|masih|ADV
just|hanya|ADV
only|hanya|ADV
soon|segera|ADV
well|dengan baik|ADV
more|lebih|ADV
most|paling|ADV
less|kurang|ADV
quite|cukup|ADV
maybe|mungkin|ADV
please|tolong|ADV
no|tidak|ADV
yes|ya|OTHER
okay|oke|OTHER
hello|halo|OTHER
hi|hai|OTHER
hey|hei|OTHER
thanks|terima kasih|OTHER
sorry|maaf|OTHER
goodbye|selamat tinggal|OTHER
all|semua|QUANT
every|setiap|QUANT
each|setiap|QUANT
some|beberapa|QUANT
any|beberapa|QUANT
many|banyak|QUANT
much|banyak|QUANT
few|beberapa|QUANT
several|beberapa|QUANT
both|kedua|QUANT
little|sedikit|QUANT
zero|nol|NUM
one|satu|NUM
two|dua|NUM
three|tiga|NUM
four|empat|NUM
five|lima|NUM
six|enam|NUM
seven|tujuh|NUM
eight|delapan|NUM
nine|sembilan|NUM
ten|sepuluh|NUM
twenty|dua puluh|NUM
hundred|ratus|NUM
thousand|ribu|NUM
big|besar|ADJ
large|besar|ADJ
small|kecil|ADJ
new|baru|ADJ
old|tua|ADJ
good|bagus|ADJ
bad|buruk|ADJ
beautiful|cantik|ADJ
pretty|cantik|ADJ
happy|bahagia|ADJ
sad|sedih|ADJ
hungry|lapar|ADJ
tired|lelah|ADJ
hot|panas|ADJ
cold|dingin|ADJ
fast|cepat|ADJ
slow|lambat|ADJ
easy|mudah|ADJ
hard|sulit|ADJ
difficult|sulit|ADJ
important|penting|ADJ
expensive|mahal|ADJ
cheap|murah|ADJ
long|panjang|ADJ
short|pendek|ADJ
tall|tinggi|ADJ
high|tinggi|ADJ
nice|baik|ADJ
fine|baik|ADJ
red|merah|ADJ
blue|biru|ADJ
green|hijau|ADJ
white|putih|ADJ
black|hitam|ADJ
yellow|kuning|ADJ
first|pertama|ADJ
last|terakhir|ADJ
other|lain|ADJ
another|lain|ADJ
same|sama|ADJ
better|lebih baik|ADJ
best|terbaik|ADJ
right|benar|ADJ
wrong|salah|ADJ
young|muda|ADJ
clean|bersih|ADJ
go|pergi|V
come|datang|V
eat|makan|V
drink|minum|V
see|melihat|V
know|tahu|V
want|ingin|V
love|cinta|V
make|membuat|V
take|mengambil|V
give|memberi|V
get|mendapat|V
say|berkata|V
tell|memberi tahu|V
work|bekerja|V
live|tinggal|V
read|membaca|V
write|menulis|V
speak|berbicara|V
buy|membeli|V
help|membantu|V
think|berpikir|V
need|butuh|V
use|menggunakan|V
find|menemukan|V
ask|bertanya|V
play|bermain|V
study|belajar|V
learn|belajar|V
sleep|tidur|V
run|berlari|V
walk|berjalan|V
wait|menunggu|V
call|memanggil|V
understand|mengerti|V
try|mencoba|V
start|mulai|V
stop|berhenti|V
open|membuka|V
close|menutup|V
look|melihat|V
watch|menonton|V
hear|mendengar|V
bring|membawa|V
meet|bertemu|V
stay|tinggal|V
remember|ingat|V
forget|lupa|V
cook|memasak|V
sit|duduk|V
feel|merasa|V
sing|bernyanyi|V
swim|berenang|V
house|rumah|N
home|rumah|N
car|mobil|N
book|buku|N
water|air|N
food|makanan|N
name|nama|N
day|hari|N
time|waktu|N
school|sekolah|N
friend|teman|N
people|orang|N
man|pria|N
woman|wanita|N
child|anak|N
city|kota|N
money|uang|N
dog|anjing|N
cat|kucing|N
morning|pagi|N
night|malam|N
family|keluarga|N
room|kamar|N
table|meja|N
thank you|terima kasih|OTHER
thank you very much|terima kasih banyak|OTHER
good morning|selamat pagi|OTHER
good afternoon|selamat siang|OTHER
good evening|selamat malam|OTHER
good night|selamat malam|OTHER
see you later|sampai jumpa lagi|OTHER
good luck|semoga berhasil|OTHER
happy birthday|selamat ulang tahun|OTHER
excuse me|permisi|OTHER
of course|tentu saja|OTHER
you are welcome|sama-sama|OTHER
i am sorry|saya minta maaf|OTHER
how are you|apa kabar|OTHER
what is your name|siapa nama kamu|OTHER
how old are you|berapa umur kamu|OTHER
where are you from|kamu berasal dari mana|OTHER
where do you live|kamu tinggal di mana|OTHER
what time is it|jam berapa sekarang|OTHER
how much is this|berapa harga ini|OTHER
how much|berapa banyak|WH
how many|berapa banyak|WH
how about|bagaimana dengan|WH
a lot of|banyak|QUANT
lots of|banyak|QUANT
a little|sedikit|QUANT
a few|beberapa|QUANT
such as|seperti|PREP
because of|karena|PREP
in front of|di depan|PREP
next to|di sebelah|PREP
on top of|di atas|PREP
instead of|daripada|PREP
at home|di rumah|ADV
right now|sekarang|ADV
as well|juga|ADV
a bit|sedikit|ADV
each other|satu sama lain|OTHER
let us|ayo|OTHER
there is|ada|V
there are|ada|V
there was|ada|V
there were|ada|V
is there|apakah ada|V
are there|apakah ada|V
going to|akan|MODAL
have to|harus|MODAL
has to|harus|MODAL
had to|harus|MODAL
need to|perlu|MODAL
want to|ingin|MODAL
able to|dapat|MODAL
used to|dulu|ADV
would like|ingin|V
"""

    private val WORDS = HashMap<String, Pair<String, C>>()
    private val PHRASES = HashMap<String, Pair<String, C>>()
    private var MAXP = 2

    init {
        for (line in LEX_TEXT.lines()) {
            val p = line.trim().split("|")
            if (p.size != 3) continue
            val c = runCatching { C.valueOf(p[2].trim()) }.getOrNull() ?: continue
            val key = p[0].trim()
            if (key.contains(' ')) {
                PHRASES[key] = p[1].trim() to c
                MAXP = maxOf(MAXP, key.split(' ').size)
            } else {
                WORDS[key] = p[1].trim() to c
            }
        }
    }

    // ------------------------------------------------------------------ kata kerja / jamak tak beraturan: bentuk=dasar:FORM
    private val IRR: Map<String, Pair<String, F>> = """
went=go:PAST gone=go:PART saw=see:PAST seen=see:PART ate=eat:PAST eaten=eat:PART
drank=drink:PAST drunk=drink:PART came=come:PAST took=take:PAST taken=take:PART
gave=give:PAST given=give:PART made=make:PAST got=get:PAST gotten=get:PART said=say:PAST
told=tell:PAST knew=know:PAST known=know:PART thought=think:PAST bought=buy:PAST
brought=bring:PAST wrote=write:PAST written=write:PART spoke=speak:PAST spoken=speak:PART
ran=run:PAST began=begin:PAST begun=begin:PART sat=sit:PAST stood=stand:PAST found=find:PAST
felt=feel:PAST left=leave:PAST kept=keep:PAST met=meet:PAST paid=pay:PAST sent=send:PAST
built=build:PAST lost=lose:PAST won=win:PAST heard=hear:PAST held=hold:PAST taught=teach:PAST
caught=catch:PAST fell=fall:PAST slept=sleep:PAST drove=drive:PAST driven=drive:PART
flew=fly:PAST wore=wear:PAST worn=wear:PART chose=choose:PAST forgot=forget:PAST
forgotten=forget:PART understood=understand:PAST sang=sing:PAST sung=sing:PART
swam=swim:PAST became=become:PAST men=man:S women=woman:S children=child:S
feet=foot:S teeth=tooth:S mice=mouse:S
""".trim().split(Regex("\\s+")).mapNotNull { e ->
        val a = e.split('=', ':')
        if (a.size == 3) a[0] to (a[1] to F.valueOf(a[2])) else null
    }.toMap()

    private val CONTR = mapOf(
        "can't" to "can not", "cannot" to "can not", "won't" to "will not", "shan't" to "shall not",
        "ain't" to "is not", "let's" to "let us", "y'all" to "you all",
        "gonna" to "going to", "wanna" to "want to", "gotta" to "have to"
    )
    private val IS_SUBJ = setOf("he", "she", "it", "that", "there", "here", "what", "who", "where", "how", "when", "why")

    private val ID_MARK = setOf(
        "yang", "dan", "di", "ke", "dari", "ini", "itu", "saya", "aku", "kamu", "anda", "dia", "kami", "kita",
        "mereka", "tidak", "bukan", "ada", "adalah", "untuk", "dengan", "pada", "akan", "sudah", "belum", "sedang",
        "apa", "siapa", "mana", "bagaimana", "kenapa", "mengapa", "karena", "atau", "tetapi", "juga", "sangat",
        "sekali", "bisa", "harus", "mau", "ingin", "sini", "sana", "lagi", "masih", "oleh", "dalam", "tentang"
    )

    private val NP_SET = setOf(C.DET, C.DEM, C.POSS, C.NUM, C.QUANT, C.ADJ, C.N)
    private val OPENERS = setOf("(", "[", "{", "¿", "¡")
    private val TOKEN_RE = Regex("\\p{L}+(?:['-]\\p{L}+)*|\\d+(?:[.,]\\d+)*|\\S")
    private val POS_RE = Regex("^(n|v|adj|adv)\\|(.*)$")

    // ================================================================== API publik

    /** Skor 0.0..1.0: seberapa "Inggris" teks ini (kata fungsi/kata inti Inggris vs penanda Indonesia). */
    fun score(text: String): Double {
        val ws = Regex("[a-z']+").findAll(text.lowercase().replace('’', '\'')).map { it.value }.toList()
        if (ws.isEmpty()) return 0.0
        var en = 0.0
        var id = 0.0
        for (w in ws) {
            val hit = WORDS[w]
            when {
                w in ID_MARK -> id += 1.0
                hit != null -> en += if (hit.second == C.N || hit.second == C.V || hit.second == C.ADJ) 0.7 else 1.0
                w.endsWith("'s") || w.endsWith("n't") || w.endsWith("'re") || w.endsWith("'ll") -> en += 0.8
                w.endsWith("ing") || w.endsWith("tion") || w.endsWith("ly") -> en += 0.3
            }
        }
        return ((en - id) / ws.size).coerceIn(0.0, 1.0)
    }

    fun translate(raw: String, gloss: (String) -> String? = { null }): String {
        val text = raw.replace('’', '\'').replace('‘', '\'').trim()
        if (text.isEmpty()) return ""
        val cache = HashMap<String, Pair<String, C>?>()
        val out = StringBuilder()
        for ((li, line) in text.split('\n').withIndex()) {
            if (li > 0) out.append('\n')
            val sentences = line.trim().split(Regex("(?<=[.!?])\\s+")).filter { it.isNotBlank() }
            out.append(sentences.joinToString(" ") { sentence(it, gloss, cache) })
        }
        return out.toString().trim()
    }

    // ================================================================== leksikon + stemmer

    private fun isFunc(c: C) = c != C.N && c != C.V && c != C.ADJ && c != C.UNK

    private fun accept(f: F, c: C): Boolean = when (f) {
        F.BASE -> true
        F.ING, F.PAST, F.PART -> !isFunc(c)
        F.S -> c == C.N || c == C.V || c == C.UNK
        F.CMP, F.SUP, F.LY -> c == C.ADJ
    }

    private fun lex1(w: String, gloss: (String) -> String?, cache: HashMap<String, Pair<String, C>?>): Pair<String, C>? {
        if (cache.containsKey(w)) return cache[w]
        var res: Pair<String, C>? = WORDS[w]
        if (res == null) {
            val g = try { gloss(w) } catch (e: Exception) { null }
            if (!g.isNullOrBlank()) {
                var text = g.trim()
                var c = C.UNK
                val m = POS_RE.find(text)
                if (m != null) {
                    c = when (m.groupValues[1]) { "n" -> C.N; "v" -> C.V; "adj" -> C.ADJ; else -> C.ADV }
                    text = m.groupValues[2].trim()
                }
                text = text.substringBefore("/").substringBefore(";").substringBefore(",").trim()
                if (text.isNotEmpty()) res = text to c
            }
        }
        cache[w] = res
        return res
    }

    private fun candidates(w: String): List<Pair<String, F>> {
        val out = ArrayList<Pair<String, F>>()
        fun add(s: String, f: F) { if (s.length >= 2) out.add(s to f) }
        fun dbl(b: String) = b.length > 2 && b[b.length - 1] == b[b.length - 2]
        val n = w.length
        if (w.endsWith("ing") && n > 4) {
            val b = w.dropLast(3)
            add(b, F.ING); add(b + "e", F.ING)
            if (dbl(b)) add(b.dropLast(1), F.ING)
        }
        if (w.endsWith("ied") && n > 4) add(w.dropLast(3) + "y", F.PAST)
        if (w.endsWith("ed") && n > 3) {
            val b = w.dropLast(2)
            add(b, F.PAST); add(b + "e", F.PAST)
            if (dbl(b)) add(b.dropLast(1), F.PAST)
        }
        if (w.endsWith("ies") && n > 4) add(w.dropLast(3) + "y", F.S)
        if (n > 3 && (w.endsWith("ses") || w.endsWith("xes") || w.endsWith("zes") ||
                w.endsWith("ches") || w.endsWith("shes") || w.endsWith("oes"))) add(w.dropLast(2), F.S)
        if (w.endsWith("s") && !w.endsWith("ss") && n > 3) add(w.dropLast(1), F.S)
        if (w.endsWith("iest") && n > 5) {
            add(w.dropLast(4) + "y", F.SUP)
        } else if (w.endsWith("est") && n > 4) {
            val b = w.dropLast(3)
            add(b, F.SUP); add(b + "e", F.SUP)
            if (dbl(b)) add(b.dropLast(1), F.SUP)
        }
        if (w.endsWith("ier") && n > 4) {
            add(w.dropLast(3) + "y", F.CMP)
        } else if (w.endsWith("er") && n > 3) {
            val b = w.dropLast(2)
            add(b, F.CMP); add(b + "e", F.CMP)
            if (dbl(b)) add(b.dropLast(1), F.CMP)
        }
        if (w.endsWith("ily") && n > 4) {
            add(w.dropLast(3) + "y", F.LY)
        } else if (w.endsWith("ly") && n > 3) {
            add(w.dropLast(2), F.LY)
        }
        return out
    }

    private fun mk(b: String, f: F, hit: Pair<String, C>): T = when (f) {
        F.ING, F.PAST, F.PART -> T(b, hit.first, C.V, f)
        F.CMP -> T(b, "lebih " + hit.first, C.ADJ, f)
        F.SUP -> T(b, "paling " + hit.first, C.ADJ, f)
        F.LY -> T(b, "dengan " + hit.first, C.ADV, f)
        else -> T(b, hit.first, hit.second, f)
    }

    private fun resolveWord(w: String, gloss: (String) -> String?, cache: HashMap<String, Pair<String, C>?>): T? {
        WORDS[w]?.let { return T(w, it.first, it.second) }
        IRR[w]?.let { (b, f) ->
            val hit = lex1(b, gloss, cache)
            if (hit != null) return mk(b, f, hit)
        }
        lex1(w, gloss, cache)?.let { return T(w, it.first, it.second) }
        for ((b, f) in candidates(w)) {
            val hit = lex1(b, gloss, cache) ?: continue
            if (accept(f, hit.second)) return mk(b, f, hit)
        }
        return null
    }

    private fun expand(w: String): List<String> {
        val lw = w.lowercase()
        if (lw == "i'm") return listOf("I", "am")
        CONTR[lw]?.let { return it.split(' ') }
        if (lw.endsWith("n't") && w.length > 3) return listOf(w.dropLast(3), "not")
        if (lw.endsWith("'m")) return listOf(w.dropLast(2), "am")
        if (lw.endsWith("'re")) return listOf(w.dropLast(3), "are")
        if (lw.endsWith("'ve")) return listOf(w.dropLast(3), "have")
        if (lw.endsWith("'ll")) return listOf(w.dropLast(3), "will")
        if (lw.endsWith("'d")) return listOf(w.dropLast(2), "would")
        if (lw.endsWith("'s") && lw.dropLast(2) in IS_SUBJ) return listOf(w.dropLast(2), "is")
        return listOf(w)
    }

    private fun capFirst(s: String): String {
        for (i in s.indices) {
            if (s[i].isLetter()) return s.substring(0, i) + s[i].toString().uppercase() + s.substring(i + 1)
        }
        return s
    }

    // ================================================================== satu kalimat

    private fun sentence(s: String, gloss: (String) -> String?, cache: HashMap<String, Pair<String, C>?>): String {
        // ---- 1. tokenisasi + kontraksi
        val toks = ArrayList<String>()
        for (m in TOKEN_RE.findAll(s)) {
            val t = m.value
            if (t[0].isLetter()) toks.addAll(expand(t)) else toks.add(t)
        }
        if (toks.isEmpty()) return ""
        val isQuestion = toks.last() == "?"

        // ---- 2. token -> T (frasa dulu, lalu kata)
        val ts = ArrayList<T>()
        var i = 0
        while (i < toks.size) {
            val t = toks[i]
            if (!t[0].isLetter()) {
                ts.add(T(t, t, if (t[0].isDigit()) C.NUM else C.PUNCT))
                i++
                continue
            }
            var matched = false
            var k = minOf(MAXP, toks.size - i)
            while (k >= 2) {
                val seg = toks.subList(i, i + k)
                if (seg.all { it[0].isLetter() && !it.lowercase().endsWith("'s") }) {
                    val key = seg.joinToString(" ") { it.lowercase() }
                    val hit = PHRASES[key]
                    if (hit != null) {
                        ts.add(T(key, hit.first, hit.second))
                        i += k
                        matched = true
                        break
                    }
                }
                k--
            }
            if (matched) continue

            val lw = t.lowercase()
            val atStart = ts.none { it.c != C.PUNCT }
            val isCap = t[0].isUpperCase() && !atStart && lw != "i"
            if (lw.endsWith("'s")) {
                val stem = lw.dropLast(2)
                val r = resolveWord(stem, gloss, cache)
                val tk = T(stem, r?.id ?: t.dropLast(2), C.POSS)
                tk.cap = isCap
                ts.add(tk)
            } else {
                val r = resolveWord(lw, gloss, cache)
                if (r != null) {
                    r.cap = isCap
                    ts.add(r)
                } else {
                    val tk = T(lw, t, C.UNK)
                    tk.name = t[0].isUpperCase() && lw != "i"
                    ts.add(tk)
                }
            }
            i++
        }

        fun nxt(from: Int): T? {
            var j = from + 1
            while (j < ts.size) { if (!ts[j].drop) return ts[j]; j++ }
            return null
        }
        fun prv(from: Int): T? {
            var j = from - 1
            while (j >= 0) { if (!ts[j].drop) return ts[j]; j-- }
            return null
        }

        // ---- 3. kalimat tanya ya/tidak -> awalan "apakah" (+ inversi modal/have)
        var qPrefix = false
        val firstIdx = ts.indexOfFirst { it.c != C.PUNCT }
        if (isQuestion && firstIdx >= 0) {
            val f0 = ts[firstIdx]
            if (f0.c == C.DO || f0.c == C.BE || f0.c == C.MODAL || f0.c == C.HAVE) {
                qPrefix = true
                val f1 = ts.getOrNull(firstIdx + 1)
                if (f1 != null && f1.c == C.PRON && (f0.c == C.MODAL || f0.c == C.HAVE)) {
                    ts[firstIdx] = f1
                    ts[firstIdx + 1] = f0
                }
            }
        }

        // ---- 4. Pass A: disambiguasi leksikal + kelas kata kata tak dikenal
        for (idx in ts.indices) {
            val t = ts[idx]
            val p = prv(idx)
            val n = nxt(idx)
            if (t.c == C.POSS && t.src == "her" && (n == null || n.c == C.PUNCT || n.c == C.PREP || n.c == C.CONJ || n.c == C.TO)) {
                t.c = C.PRON
            } else if (t.src == "like" && t.c == C.PREP) {
                if (p != null && (p.c == C.PRON || p.c == C.DO || p.c == C.MODAL || p.c == C.NEG || p.c == C.TO)) {
                    t.c = C.V; t.id = "suka"
                }
            } else if (t.src == "that" && t.c == C.DEM && n != null && (n.c == C.PRON || n.c == C.DET)) {
                t.c = C.CONJ; t.id = "bahwa"
            } else if ((t.src == "who" || t.src == "which") && p != null && (p.c == C.N || p.c == C.UNK)) {
                t.c = C.CONJ; t.id = "yang"
            } else if (t.src == "when" && p != null && p.c != C.PUNCT) {
                t.c = C.CONJ; t.id = "ketika"
            } else if (t.c == C.V && t.f != F.BASE && p != null &&
                (p.c == C.DET || p.c == C.POSS || p.c == C.NUM || p.c == C.QUANT || p.c == C.ADJ) &&
                n != null && (n.c == C.N || n.c == C.UNK)) {
                t.c = C.ADJ            // "a broken window", "running water"
            } else if (t.c == C.UNK) {
                t.c = when {
                    t.name -> C.N
                    p != null && (p.c == C.PRON || p.c == C.DO || p.c == C.MODAL || p.c == C.NEG || p.c == C.TO) -> C.V
                    p != null && p.c == C.BE -> C.ADJ
                    p != null && (p.c == C.DET || p.c == C.DEM || p.c == C.POSS || p.c == C.NUM || p.c == C.QUANT || p.c == C.ADJ) -> C.N
                    t.f == F.ING || t.f == F.PAST || t.f == F.PART -> C.V
                    else -> C.N
                }
            }
        }

        // ---- 5. Pass B: auxiliary, negasi, "to", intensifier, "of"
        for (idx in ts.indices) {
            val t = ts[idx]
            if (t.drop) continue
            val p = prv(idx)
            val n = nxt(idx)
            when (t.c) {
                C.BE -> {
                    t.drop = true
                    if (n != null && t.src != "been" && !(p != null && p.c == C.WH)) {
                        if (n.c == C.NEG) {
                            val a = nxt(ts.indexOf(n))
                            n.id = if (a != null && (a.c == C.DET || a.c == C.POSS || a.c == C.NUM || a.c == C.N || a.c == C.PRON)) "bukan" else "tidak"
                            n.fixed = true
                        } else if (n.c == C.V && n.f == F.ING) {
                            n.pre = "sedang"
                        } else if (n.c == C.V && (n.f == F.PAST || n.f == F.PART)) {
                            n.fixed = true
                        } else if (n.c == C.DEM) {
                            val a = nxt(ts.indexOf(n))
                            if (a != null && (a.c == C.DET || a.c == C.POSS || a.c == C.NUM || a.c == C.N)) n.solo = true
                        } else if (n.c == C.DET || n.c == C.POSS || n.c == C.N) {
                            t.drop = false; t.id = "adalah"; t.c = C.OTHER
                        }
                    }
                }
                C.DO -> {
                    t.drop = true
                    if (t.src == "did") {
                        var j = idx + 1
                        while (j < ts.size && j <= idx + 4) {
                            val u = ts[j]
                            if (u.c == C.NEG || u.c == C.PUNCT) break
                            if (u.c == C.V && !u.drop) {
                                if (u.pre.isEmpty()) u.pre = "sudah"
                                u.fixed = true
                                break
                            }
                            j++
                        }
                    }
                }
                C.HAVE -> {
                    var j = idx + 1
                    var neg: T? = null
                    while (j < ts.size && (ts[j].c == C.ADV || ts[j].c == C.NEG || ts[j].drop)) {
                        if (ts[j].c == C.NEG) neg = ts[j]
                        j++
                    }
                    val u = if (j < ts.size) ts[j] else null
                    val perfect = u != null &&
                        ((u.c == C.V && (u.f == F.PAST || u.f == F.PART)) || (u.c == C.BE && u.src == "been"))
                    if (perfect) {
                        t.c = C.ADV
                        t.id = "sudah"
                        if (neg != null) { neg.drop = true; neg.soft = true; t.id = "belum" }
                        if (u != null && u.c == C.V) u.fixed = true
                    } else {
                        t.c = C.V
                        t.id = "punya"
                    }
                }
                C.V -> {
                    if ((t.f == F.PAST || t.f == F.PART) && !t.fixed && t.pre.isEmpty()) t.pre = "sudah"
                }
                C.TO -> {
                    t.id = when {
                        n == null || n.c == C.PUNCT -> "ke"
                        n.c == C.DET || n.c == C.DEM || n.c == C.POSS || n.c == C.NUM || n.c == C.QUANT || n.c == C.N || n.name -> "ke"
                        n.c == C.PRON -> "kepada"
                        p != null && (p.c == C.V || p.c == C.MODAL) -> ""
                        else -> "untuk"
                    }
                }
                C.ADV -> {
                    if (n != null && n.c == C.ADJ) {
                        when (t.src) {
                            "very", "really", "extremely" -> { n.id = n.id + " sekali"; t.drop = true; t.soft = true }
                            "too" -> { n.id = "terlalu " + n.id; t.drop = true; t.soft = true }
                            "more", "most", "less", "quite" -> { n.id = t.id + " " + n.id; t.drop = true; t.soft = true }
                        }
                    }
                    if (t.src == "no" && n != null && (n.c == C.N || n.c == C.ADJ || n.c == C.QUANT || n.c == C.NUM)) t.id = "tidak ada"
                }
                C.CONJ -> {
                    if (t.src == "so" && n != null && n.c == C.ADJ) { n.id = "begitu " + n.id; t.drop = true; t.soft = true }
                }
                C.PREP -> {
                    if (t.src == "of" && p != null && p.c == C.N && n != null &&
                        (n.c == C.DET || n.c == C.N || n.c == C.POSS || n.c == C.ADJ || n.c == C.NUM)) t.drop = true
                }
                else -> {}
            }
        }

        // ---- 6. Pass C: frasa nominal, urutan M-D -> D-M
        val parts = ArrayList<Pair<String, Boolean>>()
        fun txt(t: T): String {
            val x = (t.pre + " " + t.id).trim()
            return if (t.cap && x.isNotEmpty()) capFirst(x) else x
        }
        fun emit(t: T) {
            val x = txt(t)
            if (x.isNotEmpty()) parts.add(x to (t.c == C.PUNCT))
        }

        var q = 0
        while (q < ts.size) {
            val t = ts[q]
            if (t.drop) { q++; continue }
            if (t.c !in NP_SET || t.solo) { emit(t); q++; continue }
            val run = ArrayList<T>()
            var j = q
            while (j < ts.size) {
                val u = ts[j]
                if (u.drop) { if (u.soft) { j++; continue } else break }
                if (u.c !in NP_SET || (u.solo && j > q)) break
                run.add(u)
                j++
            }
            val h = run.indexOfLast { it.c == C.N }
            if (h < 0) {
                run.forEach { emit(it) }
                q = j
                continue
            }
            val head = run[h]
            var before: List<T> = run.subList(0, h)
            val after = run.subList(h + 1, run.size)
            var headText = txt(head)
            if (head.name) {
                val names = before.filter { it.name }
                if (names.isNotEmpty()) {
                    headText = (names + head).joinToString(" ") { txt(it) }
                    before = before.filter { !it.name }
                }
            }
            val dems = before.filter { it.c == C.DEM }
            if (dems.any { it.src == "these" || it.src == "those" } && headText.isNotEmpty() && !headText.contains(' ')) {
                headText = "$headText-$headText"
            }
            before.filter { it.c == C.NUM || it.c == C.QUANT }.forEach { emit(it) }
            if (headText.isNotEmpty()) parts.add(headText to false)
            before.filter { it.c == C.ADJ || (it.c == C.N && !it.name) }.reversed().forEach { emit(it) }
            before.filter { it.c == C.POSS }.reversed().forEach { emit(it) }
            dems.forEach { emit(it) }
            after.forEach { emit(it) }
            q = j
        }

        // ---- 7. rangkai teks + tanda baca
        val sb = StringBuilder()
        if (qPrefix) sb.append("apakah")
        var noSpace = false
        var quoteOpen = false
        for ((x, isP) in parts) {
            if (isP) {
                val opener = x in OPENERS || (x == "\"" && !quoteOpen)
                if (x == "\"") quoteOpen = !quoteOpen
                if (opener) {
                    if (sb.isNotEmpty()) sb.append(' ')
                    sb.append(x)
                    noSpace = true
                } else {
                    sb.append(x)
                    noSpace = false
                }
            } else {
                if (sb.isNotEmpty() && !noSpace) sb.append(' ')
                sb.append(x)
                noSpace = false
            }
        }
        return capFirst(sb.toString().trim())
    }
}
