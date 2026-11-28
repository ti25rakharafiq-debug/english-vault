package com.englishvault.offline

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.Calendar
import java.util.Locale

class EnglishLexiconDb(private val appContext: Context) : SQLiteOpenHelper(appContext, "english_vault_full.db", null, 4) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE vocab (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                english TEXT NOT NULL UNIQUE,
                indonesian TEXT NOT NULL,
                category TEXT NOT NULL,
                level TEXT NOT NULL,
                pos TEXT NOT NULL,
                example_en TEXT NOT NULL,
                example_id TEXT NOT NULL,
                mastered INTEGER NOT NULL DEFAULT 0
            )
        """)
        db.execSQL("CREATE INDEX idx_vocab_en ON vocab(english)")
        db.execSQL("CREATE INDEX idx_vocab_id ON vocab(indonesian)")
        db.execSQL("CREATE INDEX idx_vocab_cat ON vocab(category)")

        db.execSQL("""
            CREATE TABLE stats (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL
            )
        """)
        seed3000PlusVocabulary(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS vocab")
        db.execSQL("DROP TABLE IF EXISTS stats")
        onCreate(db)
    }

    fun getStat(key: String, defaultVal: String): String {
        readableDatabase.rawQuery("SELECT value FROM stats WHERE key = ?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return defaultVal
    }

    fun setStat(key: String, value: String) {
        val cv = ContentValues().apply {
            put("key", key)
            put("value", value)
        }
        writableDatabase.insertWithOnConflict("stats", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun addXpAndCheckStreak(xpGain: Int) {
        val curXp = getStat("xp", "0").toIntOrNull() ?: 0
        setStat("xp", (curXp + xpGain).toString())

        val todayKey = Calendar.getInstance().let { "${it.get(Calendar.YEAR)}-${it.get(Calendar.DAY_OF_YEAR)}" }
        val lastDay = getStat("last_active_day", "")
        if (lastDay != todayKey) {
            val streak = (getStat("streak", "0").toIntOrNull() ?: 0) + 1
            setStat("streak", streak.toString())
            setStat("last_active_day", todayKey)
        }
    }

    fun getTotalVocabCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM vocab", null).use { c ->
            if (c.moveToFirst()) return c.getInt(0)
        }
        return 0
    }

    fun getMasteredCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM vocab WHERE mastered = 1", null).use { c ->
            if (c.moveToFirst()) return c.getInt(0)
        }
        return 0
    }

    fun setMastered(id: Int, mastered: Boolean) {
        val cv = ContentValues().apply { put("mastered", if (mastered) 1 else 0) }
        writableDatabase.update("vocab", cv, "id = ?", arrayOf(id.toString()))
    }

    fun getCategoryStats(): List<Triple<String, Int, Int>> {
        val res = mutableListOf<Triple<String, Int, Int>>()
        readableDatabase.rawQuery(
            "SELECT category, COUNT(*), SUM(mastered) FROM vocab GROUP BY category ORDER BY COUNT(*) DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                res.add(Triple(c.getString(0), c.getInt(1), c.getInt(2)))
            }
        }
        return res
    }

    fun getVocabByCategory(category: String): List<VocabEntry> {
        val list = mutableListOf<VocabEntry>()
        readableDatabase.rawQuery(
            "SELECT id, english, indonesian, category, level, pos, example_en, example_id, mastered FROM vocab WHERE category = ? ORDER BY id ASC",
            arrayOf(category)
        ).use { c ->
            while (c.moveToNext()) list.add(readCursorRow(c))
        }
        return list
    }

    fun getVocabForDifficulty(modeIndex: Int, limit: Int): List<VocabEntry> {
        val levelsClause = when (modeIndex) {
            0 -> "level IN ('A1')"
            1 -> "level IN ('A1','A2')"
            2 -> "level IN ('A2','B1')"
            3 -> "level IN ('B1','B2')"
            else -> "level IN ('B2','C1')"
        }
        val list = mutableListOf<VocabEntry>()
        readableDatabase.rawQuery(
            "SELECT id, english, indonesian, category, level, pos, example_en, example_id, mastered FROM vocab WHERE $levelsClause ORDER BY RANDOM() LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) list.add(readCursorRow(c))
        }
        return list
    }

    fun searchDictionary(query: String, limit: Int = 60): List<VocabEntry> {
        val q = "%${query.trim().lowercase(Locale.US)}%"
        val list = mutableListOf<VocabEntry>()
        readableDatabase.rawQuery(
            "SELECT id, english, indonesian, category, level, pos, example_en, example_id, mastered FROM vocab WHERE LOWER(english) LIKE ? OR LOWER(indonesian) LIKE ? ORDER BY LENGTH(english) ASC LIMIT ?",
            arrayOf(q, q, limit.toString())
        ).use { c ->
            while (c.moveToNext()) list.add(readCursorRow(c))
        }
        return list
    }

    fun isValidEnglishWord(word: String): VocabEntry? {
        val clean = word.trim().lowercase(Locale.US)
        readableDatabase.rawQuery(
            "SELECT id, english, indonesian, category, level, pos, example_en, example_id, mastered FROM vocab WHERE LOWER(english) = ? LIMIT 1",
            arrayOf(clean)
        ).use { c ->
            if (c.moveToFirst()) return readCursorRow(c)
        }
        return null
    }

    fun findWordStartingWith(prefixChar: Char, excludeSet: Set<String>): VocabEntry? {
        val p = "${prefixChar.lowercaseChar()}%"
        readableDatabase.rawQuery(
            "SELECT id, english, indonesian, category, level, pos, example_en, example_id, mastered FROM vocab WHERE LOWER(english) LIKE ? AND english NOT LIKE '% %' ORDER BY RANDOM() LIMIT 30",
            arrayOf(p)
        ).use { c ->
            while (c.moveToNext()) {
                val entry = readCursorRow(c)
                if (entry.english.lowercase(Locale.US) !in excludeSet) return entry
            }
        }
        return null
    }

    fun getWordOfTheDay(): VocabEntry {
        val daySeed = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val total = getTotalVocabCount().coerceAtLeast(1)
        val targetOffset = daySeed % total
        readableDatabase.rawQuery(
            "SELECT id, english, indonesian, category, level, pos, example_en, example_id, mastered FROM vocab LIMIT 1 OFFSET ?",
            arrayOf(targetOffset.toString())
        ).use { c ->
            if (c.moveToFirst()) return readCursorRow(c)
        }
        return VocabEntry(1, "resilient", "tangguh / cepat bangkit", "Sifat & Emosi", "B2", "adj", "She is very resilient under pressure.", "Dia sangat tangguh di bawah tekanan.")
    }

    private fun readCursorRow(c: android.database.Cursor): VocabEntry {
        return VocabEntry(
            id = c.getInt(0),
            english = c.getString(1),
            indonesian = c.getString(2),
            category = c.getString(3),
            level = c.getString(4),
            pos = c.getString(5),
            exampleEn = c.getString(6),
            exampleId = c.getString(7),
            mastered = c.getInt(8) == 1
        )
    }

    private fun seed3000PlusVocabulary(db: SQLiteDatabase) {
        db.beginTransaction()
        try {
            val stmt = db.compileStatement(
                "INSERT OR IGNORE INTO vocab (english, indonesian, category, level, pos, example_en, example_id, mastered) VALUES (?, ?, ?, ?, ?, ?, ?, 0)"
            )

            fun addWord(en: String, id: String, cat: String, lvl: String, pos: String, exEn: String = "", exId: String = "") {
                stmt.clearBindings()
                stmt.bindString(1, en)
                stmt.bindString(2, id)
                stmt.bindString(3, cat)
                stmt.bindString(4, lvl)
                stmt.bindString(5, pos)
                stmt.bindString(6, exEn.ifBlank { "We use the word '$en' in daily English." })
                stmt.bindString(7, exId.ifBlank { "Kita memakai kata '$en' ($id) sehari-hari." })
                stmt.executeInsert()
            }

            val bank: Map<String, List<Triple<String, String, String>>> = mapOf(
                "Hewan" to listOf(
                    Triple("ant", "semut", "A1"), Triple("bear", "beruang", "A1"), Triple("bee", "lebah", "A1"),
                    Triple("bird", "burung", "A1"), Triple("butterfly", "kupu-kupu", "A1"), Triple("camel", "unta", "A2"),
                    Triple("cat", "kucing", "A1"), Triple("cheetah", "citah", "B1"), Triple("chicken", "ayam", "A1"),
                    Triple("cow", "sapi", "A1"), Triple("crab", "kepiting", "A2"), Triple("crocodile", "buaya", "A2"),
                    Triple("deer", "rusa", "A2"), Triple("dog", "anjing", "A1"), Triple("dolphin", "lumba-lumba", "A2"),
                    Triple("donkey", "keledai", "A2"), Triple("duck", "bebek", "A1"), Triple("eagle", "elang", "A2"),
                    Triple("elephant", "gajah", "A1"), Triple("fish", "ikan", "A1"), Triple("fox", "rubah", "A2"),
                    Triple("frog", "katak", "A1"), Triple("giraffe", "jerapah", "A1"), Triple("goat", "kambing", "A1"),
                    Triple("gorilla", "gorila", "A2"), Triple("hamster", "hamster", "A2"), Triple("horse", "kuda", "A1"),
                    Triple("jellyfish", "ubur-ubur", "B1"), Triple("kangaroo", "kanguru", "A2"), Triple("lion", "singa", "A1"),
                    Triple("lizard", "kadal", "A2"), Triple("lobster", "lobster", "B1"), Triple("monkey", "monyet", "A1"),
                    Triple("mosquito", "nyamuk", "A2"), Triple("mouse", "tikus", "A1"), Triple("octopus", "gurita", "B1"),
                    Triple("owl", "burung hantu", "A2"), Triple("panda", "panda", "A1"), Triple("parrot", "burung beo", "A2"),
                    Triple("penguin", "penguin", "A1"), Triple("rabbit", "kelinci", "A1"), Triple("rhino", "badak", "B1"),
                    Triple("shark", "hiu", "A2"), Triple("sheep", "domba", "A1"), Triple("snake", "ular", "A1"),
                    Triple("spider", "laba-laba", "A1"), Triple("squirrel", "tupai", "B1"), Triple("tiger", "harimau", "A1"),
                    Triple("turtle", "kura-kura", "A2"), Triple("whale", "paus", "A2"), Triple("wolf", "serigala", "A2"),
                    Triple("zebra", "zebra", "A1"), Triple("peacock", "merak", "B1"), Triple("flamingo", "flamingo", "B1"),
                    Triple("falcon", "alap-alap", "B2"), Triple("hawk", "elang rajawali", "B1"), Triple("swan", "angsa putih", "B1")
                ),
                "Pekerjaan" to listOf(
                    Triple("accountant", "akuntan", "A2"), Triple("actor", "aktor", "A1"), Triple("architect", "arsitek", "A2"),
                    Triple("artist", "seniman", "A1"), Triple("astronaut", "astronot", "A2"), Triple("auditor", "auditor pemeriksa", "B2"),
                    Triple("author", "penulis buku", "A2"), Triple("baker", "pembuat roti", "A2"), Triple("banker", "bankir", "B1"),
                    Triple("barber", "tukang cukur", "A2"), Triple("barista", "peracik kopi", "A2"), Triple("carpenter", "tukang kayu", "B1"),
                    Triple("cashier", "kasir", "A2"), Triple("chef", "koki kepala", "A1"), Triple("cleaner", "petugas kebersihan", "A1"),
                    Triple("consultant", "konsultan", "B1"), Triple("dentist", "dokter gigi", "A1"), Triple("designer", "desainer", "A2"),
                    Triple("developer", "pengembang aplikasi", "B1"), Triple("director", "direktur", "B1"), Triple("doctor", "dokter", "A1"),
                    Triple("driver", "pengemudi", "A1"), Triple("editor", "penyunting", "B1"), Triple("electrician", "teknisi listrik", "B1"),
                    Triple("engineer", "insinyur", "A2"), Triple("entrepreneur", "wirausahawan", "B2"), Triple("farmer", "petani", "A1"),
                    Triple("firefighter", "pemadam kebakaran", "A2"), Triple("fisherman", "nelayan", "A2"), Triple("journalist", "jurnalis", "B1"),
                    Triple("judge", "hakim", "B1"), Triple("lawyer", "pengacara", "A2"), Triple("lecturer", "dosen", "B1"),
                    Triple("librarian", "pustakawan", "B1"), Triple("manager", "manajer", "A2"), Triple("mechanic", "montir", "A2"),
                    Triple("nurse", "perawat", "A1"), Triple("pharmacist", "apoteker", "B1"), Triple("photographer", "fotografer", "A2"),
                    Triple("pilot", "pilot", "A1"), Triple("plumber", "tukang ledeng", "B1"), Triple("police", "polisi", "A1"),
                    Triple("programmer", "pemrogram", "B1"), Triple("receptionist", "resepsionis", "A2"), Triple("researcher", "peneliti", "B1"),
                    Triple("scientist", "ilmuwan", "A2"), Triple("secretary", "sekretaris", "A2"), Triple("soldier", "tentara", "A2"),
                    Triple("surgeon", "dokter bedah", "B2"), Triple("tailor", "penjahit", "B1"), Triple("teacher", "guru", "A1"),
                    Triple("translator", "penerjemah", "B1"), Triple("veterinarian", "dokter hewan", "B2"), Triple("waiter", "pelayan restoran", "A1")
                ),
                "Makanan & Minuman" to listOf(
                    Triple("apple", "apel", "A1"), Triple("avocado", "alpukat", "A2"), Triple("banana", "pisang", "A1"),
                    Triple("beef", "daging sapi", "A1"), Triple("biscuit", "biskuit", "A1"), Triple("bread", "roti", "A1"),
                    Triple("breakfast", "sarapan", "A1"), Triple("broccoli", "brokoli", "A2"), Triple("butter", "mentega", "A1"),
                    Triple("cabbage", "kubis", "A2"), Triple("cake", "kue", "A1"), Triple("carrot", "wortel", "A1"),
                    Triple("cheese", "keju", "A1"), Triple("chocolate", "cokelat", "A1"), Triple("cinnamon", "kayu manis", "B2"),
                    Triple("coconut", "kelapa", "A2"), Triple("coffee", "kopi", "A1"), Triple("cookie", "kue kering", "A1"),
                    Triple("corn", "jagung", "A1"), Triple("cucumber", "mentimun", "A2"), Triple("dessert", "hidangan penutup", "A2"),
                    Triple("dinner", "makan malam", "A1"), Triple("egg", "telur", "A1"), Triple("flour", "tepung", "A2"),
                    Triple("garlic", "bawang putih", "A2"), Triple("ginger", "jahe", "B1"), Triple("grape", "anggur", "A1"),
                    Triple("honey", "madu", "A2"), Triple("ice cream", "es krim", "A1"), Triple("juice", "jus", "A1"),
                    Triple("lemon", "lemon", "A1"), Triple("lettuce", "selada", "B1"), Triple("lunch", "makan siang", "A1"),
                    Triple("mango", "mangga", "A1"), Triple("meat", "daging", "A1"), Triple("milk", "susu", "A1"),
                    Triple("mushroom", "jamur", "A2"), Triple("noodle", "mi", "A1"), Triple("oatmeal", "bubur gandum", "B1"),
                    Triple("oil", "minyak", "A1"), Triple("onion", "bawang merah", "A2"), Triple("orange", "jeruk", "A1"),
                    Triple("pasta", "pasta", "A1"), Triple("peanut", "kacang tanah", "A2"), Triple("pepper", "merica", "A2"),
                    Triple("pineapple", "nanas", "A2"), Triple("potato", "kentang", "A1"), Triple("rice", "nasi / beras", "A1"),
                    Triple("salad", "salad", "A1"), Triple("salt", "garam", "A1"), Triple("sandwich", "roti lapis", "A1"),
                    Triple("sausage", "sosis", "A2"), Triple("seafood", "makanan laut", "A2"), Triple("soup", "sup", "A1"),
                    Triple("spinach", "bayam", "B1"), Triple("strawberry", "stroberi", "A1"), Triple("sugar", "gula", "A1"),
                    Triple("tea", "teh", "A1"), Triple("tomato", "tomat", "A1"), Triple("vinegar", "cuka", "B1"),
                    Triple("water", "air", "A1"), Triple("watermelon", "semangka", "A1"), Triple("yogurt", "yogurt", "A2")
                ),
                "Tubuh & Kesehatan" to listOf(
                    Triple("ankle", "pergelangan kaki", "B1"), Triple("arm", "lengan", "A1"), Triple("back", "punggung", "A1"),
                    Triple("bandage", "perban", "B1"), Triple("blood", "darah", "A2"), Triple("bone", "tulang", "A2"),
                    Triple("brain", "otak", "A2"), Triple("breath", "napas", "A2"), Triple("cheek", "pipi", "A2"),
                    Triple("chest", "dada", "A2"), Triple("chin", "dagu", "B1"), Triple("cough", "batuk", "A2"),
                    Triple("diagnosis", "diagnosis medis", "B2"), Triple("ear", "telinga", "A1"), Triple("elbow", "siku", "B1"),
                    Triple("eye", "mata", "A1"), Triple("eyebrow", "alis", "B1"), Triple("face", "wajah", "A1"),
                    Triple("fever", "demam", "A2"), Triple("finger", "jari tangan", "A1"), Triple("foot", "kaki", "A1"),
                    Triple("forehead", "dahi", "B1"), Triple("hair", "rambut", "A1"), Triple("hand", "tangan", "A1"),
                    Triple("head", "kepala", "A1"), Triple("headache", "sakit kepala", "A2"), Triple("health", "kesehatan", "A1"),
                    Triple("heart", "jantung", "A1"), Triple("heel", "tumit", "B1"), Triple("immune", "kekebalan tubuh", "B2"),
                    Triple("injury", "cedera", "B1"), Triple("kidney", "ginjal", "B2"), Triple("knee", "lutut", "A2"),
                    Triple("leg", "tungkai kaki", "A1"), Triple("lip", "bibir", "A2"), Triple("liver", "hati / liver", "B2"),
                    Triple("lung", "paru-paru", "B1"), Triple("medicine", "obat", "A1"), Triple("mouth", "mulut", "A1"),
                    Triple("muscle", "otot", "A2"), Triple("neck", "leher", "A1"), Triple("nose", "hidung", "A1"),
                    Triple("nutrition", "nutrisi", "B1"), Triple("pain", "rasa sakit", "A2"), Triple("pharmacy", "apotek", "A2"),
                    Triple("prescription", "resep dokter", "B2"), Triple("shoulder", "bahu", "A2"), Triple("skin", "kulit", "A2"),
                    Triple("stomach", "perut", "A1"), Triple("symptom", "gejala", "B1"), Triple("teeth", "gigi", "A1"),
                    Triple("throat", "tenggorokan", "A2"), Triple("thumb", "ibu jari", "B1"), Triple("tongue", "lidah", "A2"),
                    Triple("vaccine", "vaksin", "B1"), Triple("vitamin", "vitamin", "A2"), Triple("wrist", "pergelangan tangan", "B1")
                ),
                "Kata Kerja Sehari-hari" to listOf(
                    Triple("accept", "menerima", "A2"), Triple("achieve", "mencapai", "B1"), Triple("adapt", "beradaptasi", "B1"),
                    Triple("add", "menambahkan", "A1"), Triple("adjust", "menyesuaikan", "B1"), Triple("admire", "mengagumi", "B1"),
                    Triple("admit", "mengakui", "B1"), Triple("advise", "menasihati", "B1"), Triple("afford", "mampu membeli", "B1"),
                    Triple("agree", "setuju", "A2"), Triple("allow", "mengizinkan", "A2"), Triple("analyze", "menganalisis", "B1"),
                    Triple("announce", "mengumumkan", "B1"), Triple("answer", "menjawab", "A1"), Triple("apologize", "meminta maaf", "A2"),
                    Triple("appear", "muncul", "A2"), Triple("apply", "menerapkan / melamar", "A2"), Triple("approve", "menyetujui", "B1"),
                    Triple("argue", "berdebat", "B1"), Triple("arrange", "mengatur", "A2"), Triple("arrive", "tiba", "A1"),
                    Triple("ask", "bertanya", "A1"), Triple("assist", "membantu", "B1"), Triple("assume", "mengasumsikan", "B2"),
                    Triple("attach", "melampirkan", "B1"), Triple("attempt", "mencoba", "B1"), Triple("attend", "menghadiri", "A2"),
                    Triple("avoid", "menghindari", "A2"), Triple("bake", "memanggang", "A2"), Triple("balance", "menyeimbangkan", "B1"),
                    Triple("begin", "memulai", "A1"), Triple("believe", "percaya", "A2"), Triple("belong", "milik", "A2"),
                    Triple("borrow", "meminjam", "A2"), Triple("break", "memecahkan / istirahat", "A1"), Triple("breathe", "bernapas", "A2"),
                    Triple("bring", "membawa", "A1"), Triple("build", "membangun", "A1"), Triple("buy", "membeli", "A1"),
                    Triple("calculate", "menghitung", "B1"), Triple("call", "menelepon / memanggil", "A1"), Triple("cancel", "membatalkan", "A2"),
                    Triple("carry", "membawa / mengangkut", "A1"), Triple("catch", "menangkap", "A1"), Triple("celebrate", "merayakan", "A2"),
                    Triple("change", "mengubah", "A1"), Triple("charge", "mengisi daya / menagih", "A2"), Triple("check", "memeriksa", "A1"),
                    Triple("choose", "memilih", "A1"), Triple("clean", "membersihkan", "A1"), Triple("climb", "memanjat", "A2"),
                    Triple("close", "menutup", "A1"), Triple("collect", "mengumpulkan", "A2"), Triple("combine", "menggabungkan", "B1"),
                    Triple("communicate", "berkomunikasi", "B1"), Triple("compare", "membandingkan", "A2"), Triple("compete", "bersaing", "B1"),
                    Triple("complain", "mengeluh", "A2"), Triple("complete", "menyelesaikan", "A2"), Triple("concentrate", "berkonsentrasi", "B1"),
                    Triple("confirm", "mengonfirmasi", "B1"), Triple("connect", "menghubungkan", "A2"), Triple("consider", "mempertimbangkan", "B1"),
                    Triple("construct", "membangun konstruksi", "B2"), Triple("contain", "mengandung / berisi", "A2"), Triple("continue", "melanjutkan", "A2"),
                    Triple("contribute", "berkontribusi", "B2"), Triple("control", "mengendalikan", "A2"), Triple("cook", "memasak", "A1"),
                    Triple("copy", "menyalin", "A1"), Triple("correct", "memperbaiki", "A2"), Triple("count", "menghitung jumlah", "A1"),
                    Triple("create", "menciptakan", "A2"), Triple("cross", "menyeberang", "A2"), Triple("cry", "menangis", "A1"),
                    Triple("cut", "memotong", "A1"), Triple("dance", "menari", "A1"), Triple("decide", "memutuskan", "A2"),
                    Triple("deliver", "mengirimkan", "B1"), Triple("demand", "menuntut", "B2"), Triple("demonstrate", "mendemonstrasikan", "B2"),
                    Triple("depend", "bergantung", "A2"), Triple("describe", "menggambarkan", "A2"), Triple("design", "merancang", "A2"),
                    Triple("destroy", "menghancurkan", "B1"), Triple("develop", "mengembangkan", "A2"), Triple("discover", "menemukan", "A2"),
                    Triple("discuss", "berdiskusi", "A2"), Triple("divide", "membagi", "B1"), Triple("download", "mengunduh", "A2"),
                    Triple("draw", "menggambar", "A1"), Triple("dream", "bermimpi", "A1"), Triple("drink", "minum", "A1"),
                    Triple("drive", "menyetir", "A1"), Triple("earn", "menghasilkan uang", "A2"), Triple("eat", "makan", "A1"),
                    Triple("educate", "mendidik", "B1"), Triple("encourage", "mendorong / menyemangati", "B1"), Triple("enjoy", "menikmati", "A1"),
                    Triple("enter", "memasuki", "A2"), Triple("escape", "melarikan diri", "B1"), Triple("establish", "mendirikan", "B2"),
                    Triple("estimate", "memperkirakan", "B2"), Triple("evaluate", "mengevaluasi", "B2"), Triple("examine", "memeriksa teliti", "B1"),
                    Triple("exchange", "menukar", "B1"), Triple("exist", "ada / eksis", "B1"), Triple("expand", "memperluas", "B1"),
                    Triple("expect", "mengharapkan", "A2"), Triple("explain", "menjelaskan", "A2"), Triple("explore", "menjelajahi", "A2"),
                    Triple("express", "mengungkapkan", "B1"), Triple("extend", "memperpanjang", "B1"), Triple("fail", "gagal", "A2"),
                    Triple("fall", "jatuh", "A1"), Triple("feel", "merasakan", "A1"), Triple("find", "menemukan", "A1"),
                    Triple("finish", "menyelesaikan", "A1"), Triple("fix", "memperbaiki", "A2"), Triple("fly", "terbang", "A1"),
                    Triple("focus", "fokus", "A2"), Triple("follow", "mengikuti", "A1"), Triple("forget", "melupakan", "A1"),
                    Triple("forgive", "memaafkan", "B1"), Triple("freeze", "membeku", "B1"), Triple("gain", "memperoleh", "B1"),
                    Triple("gather", "berkumpul", "B1"), Triple("generate", "menghasilkan", "B2"), Triple("give", "memberi", "A1"),
                    Triple("grow", "tumbuh", "A1"), Triple("guess", "menebak", "A2"), Triple("guide", "membimbing", "B1"),
                    Triple("handle", "menangani", "B1"), Triple("happen", "terjadi", "A1"), Triple("hear", "mendengar", "A1"),
                    Triple("help", "membantu", "A1"), Triple("hide", "bersembunyi", "A2"), Triple("hold", "memegang", "A1"),
                    Triple("hope", "berharap", "A1"), Triple("identify", "mengidentifikasi", "B1"), Triple("ignore", "mengabaikan", "B1"),
                    Triple("imagine", "membayangkan", "A2"), Triple("implement", "mengimplementasikan", "B2"), Triple("improve", "meningkatkan", "A2"),
                    Triple("include", "menyertakan", "A2"), Triple("increase", "meningkat", "B1"), Triple("indicate", "menunjukkan", "B1"),
                    Triple("influence", "memengaruhi", "B1"), Triple("inform", "memberi tahu", "B1"), Triple("inspect", "menginspeksi", "B2"),
                    Triple("inspire", "menginspirasi", "B1"), Triple("install", "memasang", "A2"), Triple("instruct", "menginstruksikan", "B1"),
                    Triple("integrate", "mengintegrasikan", "B2"), Triple("intend", "berniat", "B1"), Triple("introduce", "memperkenalkan", "A1"),
                    Triple("invent", "menciptakan penemuan", "B1"), Triple("invest", "berinvestasi", "B1"), Triple("investigate", "menyelidiki", "B2"),
                    Triple("invite", "mengundang", "A2"), Triple("join", "bergabung", "A1"), Triple("jump", "melompat", "A1"),
                    Triple("keep", "menjaga / menyimpan", "A1"), Triple("know", "mengetahui", "A1"), Triple("laugh", "tertawa", "A1"),
                    Triple("launch", "meluncurkan", "B1"), Triple("lead", "memimpin", "B1"), Triple("learn", "belajar", "A1"),
                    Triple("leave", "meninggalkan", "A1"), Triple("lend", "meminjamkan", "A2"), Triple("listen", "mendengarkan", "A1"),
                    Triple("live", "tinggal / hidup", "A1"), Triple("locate", "menemukan lokasi", "B1"), Triple("look", "melihat", "A1"),
                    Triple("lose", "kehilangan / kalah", "A1"), Triple("maintain", "memelihara", "B2"), Triple("manage", "mengelola", "B1"),
                    Triple("measure", "mengukur", "B1"), Triple("meet", "bertemu", "A1"), Triple("memorize", "menghafal", "B1"),
                    Triple("mention", "menyebutkan", "B1"), Triple("move", "bergerak / pindah", "A1"), Triple("negotiate", "bernegosiasi", "B2"),
                    Triple("notice", "memperhatikan", "A2"), Triple("observe", "mengamati", "B1"), Triple("obtain", "memperoleh", "B2"),
                    Triple("offer", "menawarkan", "A2"), Triple("open", "membuka", "A1"), Triple("operate", "mengoperasikan", "B1"),
                    Triple("order", "memesan", "A1"), Triple("organize", "mengorganisir", "A2"), Triple("overcome", "mengatasi", "B2"),
                    Triple("participate", "berpartisipasi", "B1"), Triple("pay", "membayar", "A1"), Triple("perform", "tampil / melakukan", "B1"),
                    Triple("persuade", "membujuk", "B2"), Triple("plan", "merencanakan", "A1"), Triple("play", "bermain", "A1"),
                    Triple("practice", "berlatih", "A1"), Triple("predict", "memprediksi", "B1"), Triple("prefer", "lebih memilih", "A2"),
                    Triple("prepare", "mempersiapkan", "A2"), Triple("present", "menyajikan", "B1"), Triple("prevent", "mencegah", "B1"),
                    Triple("produce", "memproduksi", "B1"), Triple("promise", "berjanji", "A2"), Triple("protect", "melindungi", "A2"),
                    Triple("prove", "membuktikan", "B1"), Triple("provide", "menyediakan", "B1"), Triple("publish", "menerbitkan", "B1"),
                    Triple("purchase", "membeli", "B1"), Triple("push", "mendorong", "A1"), Triple("reach", "mencapai", "A2"),
                    Triple("read", "membaca", "A1"), Triple("realize", "menyadari", "B1"), Triple("receive", "menerima", "A2"),
                    Triple("recognize", "mengenali", "B1"), Triple("recommend", "merekomendasikan", "B1"), Triple("record", "merekam / mencatat", "A2"),
                    Triple("recover", "pulih", "B1"), Triple("reduce", "mengurangi", "B1"), Triple("reflect", "merefleksikan", "B2"),
                    Triple("refuse", "menolak", "B1"), Triple("register", "mendaftar", "A2"), Triple("regret", "menyesal", "B1"),
                    Triple("relax", "bersantai", "A1"), Triple("release", "merilis", "B1"), Triple("remember", "mengingat", "A1"),
                    Triple("remind", "mengingatkan", "B1"), Triple("remove", "menghapus", "A2"), Triple("repair", "memperbaiki", "A2"),
                    Triple("repeat", "mengulangi", "A1"), Triple("replace", "menggantikan", "B1"), Triple("reply", "membalas", "A2"),
                    Triple("report", "melaporkan", "A2"), Triple("represent", "mewakili", "B1"), Triple("request", "meminta", "B1"),
                    Triple("require", "membutuhkan", "B1"), Triple("research", "meneliti", "B1"), Triple("resolve", "menyelesaikan masalah", "B2"),
                    Triple("respect", "menghormati", "A2"), Triple("respond", "merespons", "B1"), Triple("return", "kembali", "A1"),
                    Triple("review", "meninjau ulang", "A2"), Triple("run", "berlari", "A1"), Triple("save", "menyimpan / menabung", "A1"),
                    Triple("search", "mencari", "A1"), Triple("select", "memilih", "B1"), Triple("send", "mengirim", "A1"),
                    Triple("share", "berbagi", "A1"), Triple("show", "menunjukkan", "A1"), Triple("sleep", "tidur", "A1"),
                    Triple("solve", "memecahkan masalah", "A2"), Triple("speak", "berbicara", "A1"), Triple("spend", "menghabiskan", "A2"),
                    Triple("start", "memulai", "A1"), Triple("stay", "tinggal", "A1"), Triple("study", "belajar", "A1"),
                    Triple("succeed", "berhasil", "B1"), Triple("suggest", "menyarankan", "A2"), Triple("support", "mendukung", "A2"),
                    Triple("survive", "bertahan hidup", "B1"), Triple("swim", "berenang", "A1"), Triple("take", "mengambil", "A1"),
                    Triple("talk", "berbicara", "A1"), Triple("teach", "mengajar", "A1"), Triple("test", "menguji", "A1"),
                    Triple("think", "berpikir", "A1"), Triple("throw", "melempar", "A2"), Triple("train", "melatih", "A2"),
                    Triple("transfer", "mentransfer", "B1"), Triple("translate", "menerjemahkan", "A2"), Triple("travel", "bepergian", "A1"),
                    Triple("trust", "mempercayai", "A2"), Triple("try", "mencoba", "A1"), Triple("understand", "memahami", "A1"),
                    Triple("update", "memperbarui", "A2"), Triple("upload", "mengunggah", "A2"), Triple("use", "menggunakan", "A1"),
                    Triple("verify", "memverifikasi", "B2"), Triple("visit", "mengunjungi", "A1"), Triple("wait", "menunggu", "A1"),
                    Triple("walk", "berjalan", "A1"), Triple("want", "menginginkan", "A1"), Triple("watch", "menonton", "A1"),
                    Triple("win", "menang", "A1"), Triple("work", "bekerja", "A1"), Triple("write", "menulis", "A1")
                ),
                "Sifat & Emosi" to listOf(
                    Triple("accurate", "akurat", "B1"), Triple("active", "aktif", "A2"), Triple("afraid", "takut", "A1"),
                    Triple("ambitious", "ambisius", "B1"), Triple("angry", "marah", "A1"), Triple("anxious", "cemas", "B1"),
                    Triple("authentic", "autentik / asli", "B2"), Triple("awesome", "luar biasa", "A2"), Triple("brave", "berani", "A2"),
                    Triple("bright", "cerah / cerdas", "A2"), Triple("brilliant", "cemerlang", "B1"), Triple("busy", "sibuk", "A1"),
                    Triple("calm", "tenang", "A2"), Triple("careful", "hati-hati", "A2"), Triple("cheerful", "ceria", "B1"),
                    Triple("clever", "pintar", "A2"), Triple("comfortable", "nyaman", "A2"), Triple("confident", "percaya diri", "B1"),
                    Triple("confused", "bingung", "A2"), Triple("consistent", "konsisten", "B2"), Triple("creative", "kreatif", "A2"),
                    Triple("curious", "penasaran", "B1"), Triple("dangerous", "berbahaya", "A2"), Triple("determined", "bertekad kuat", "B2"),
                    Triple("different", "berbeda", "A1"), Triple("difficult", "sulit", "A1"), Triple("diligent", "rajin", "B1"),
                    Triple("disciplined", "disiplin", "B1"), Triple("eager", "bersemangat", "B2"), Triple("easy", "mudah", "A1"),
                    Triple("efficient", "efisien", "B1"), Triple("embarrassed", "malu", "B1"), Triple("energetic", "penuh energi", "B1"),
                    Triple("enthusiastic", "antusias", "B2"), Triple("essential", "sangat penting", "B1"), Triple("excited", "bersemangat", "A1"),
                    Triple("exhausted", "sangat lelah", "B1"), Triple("expensive", "mahal", "A1"), Triple("fair", "adil", "A2"),
                    Triple("famous", "terkenal", "A1"), Triple("fast", "cepat", "A1"), Triple("flexible", "fleksibel", "B1"),
                    Triple("focused", "fokus", "B1"), Triple("friendly", "ramah", "A1"), Triple("furious", "sangat marah", "B2"),
                    Triple("generous", "dermawan", "B1"), Triple("gentle", "lembut", "B1"), Triple("grateful", "bersyukur", "B1"),
                    Triple("happy", "bahagia", "A1"), Triple("hardworking", "pekerja keras", "A2"), Triple("healthy", "sehat", "A1"),
                    Triple("helpful", "suka menolong", "A2"), Triple("honest", "jujur", "A2"), Triple("humble", "rendah hati", "B1"),
                    Triple("hungry", "lapar", "A1"), Triple("important", "penting", "A1"), Triple("independent", "mandiri", "B1"),
                    Triple("innovative", "inovatif", "B2"), Triple("intelligent", "cerdas", "B1"), Triple("jealous", "cemburu", "B1"),
                    Triple("kind", "baik hati", "A1"), Triple("lazy", "malas", "A2"), Triple("loyal", "setia", "B1"),
                    Triple("lucky", "beruntung", "A2"), Triple("modern", "modern", "A1"), Triple("motivated", "termotivasi", "B1"),
                    Triple("nervous", "gugup", "A2"), Triple("optimistic", "optimis", "B1"), Triple("patient", "sabar", "A2"),
                    Triple("peaceful", "damai", "B1"), Triple("polite", "sopan", "A2"), Triple("positive", "positif", "A2"),
                    Triple("powerful", "kuat", "B1"), Triple("practical", "praktis", "B1"), Triple("proud", "bangga", "A2"),
                    Triple("punctual", "tepat waktu", "B2"), Triple("quiet", "tenang / sepi", "A1"), Triple("rational", "rasional", "B2"),
                    Triple("reliable", "dapat diandalkan", "B1"), Triple("resilient", "tangguh", "C1"), Triple("responsible", "bertanggung jawab", "B1"),
                    Triple("rich", "kaya", "A1"), Triple("rude", "kasar", "A2"), Triple("sad", "sedih", "A1"),
                    Triple("safe", "aman", "A2"), Triple("satisfied", "puas", "B1"), Triple("serious", "serius", "A2"),
                    Triple("shy", "pemalu", "A2"), Triple("silent", "hening", "B1"), Triple("simple", "sederhana", "A2"),
                    Triple("sincere", "tulus", "B2"), Triple("smart", "pintar", "A1"), Triple("strict", "tegas / ketat", "B1"),
                    Triple("strong", "kuat", "A1"), Triple("successful", "sukses", "A2"), Triple("surprised", "terkejut", "A2"),
                    Triple("talented", "berbakat", "B1"), Triple("thirsty", "haus", "A1"), Triple("thoughtful", "penuh perhatian", "B2"),
                    Triple("tired", "lelah", "A1"), Triple("unique", "unik", "B1"), Triple("urgent", "mendesak", "B1"),
                    Triple("valuable", "berharga", "B1"), Triple("wise", "bijaksana", "B1"), Triple("worried", "khawatir", "A2")
                ),
                "Teknologi & Kampus" to listOf(
                    Triple("algorithm", "algoritma", "B2"), Triple("application", "aplikasi", "A2"), Triple("assignment", "tugas kuliah", "B1"),
                    Triple("bandwidth", "lebar pita", "C1"), Triple("battery", "baterai", "A2"), Triple("browser", "peramban", "A2"),
                    Triple("campus", "kampus", "A2"), Triple("certificate", "sertifikat", "B1"), Triple("cloud", "komputasi awan", "B1"),
                    Triple("compiler", "kompilator kode", "C1"), Triple("curriculum", "kurikulum", "B2"), Triple("cybersecurity", "keamanan siber", "B2"),
                    Triple("database", "basis data", "B1"), Triple("deadline", "tenggat waktu", "B1"), Triple("degree", "gelar akademik", "B1"),
                    Triple("device", "perangkat", "A2"), Triple("dictionary", "kamus", "A1"), Triple("diploma", "ijazah", "B1"),
                    Triple("encryption", "enkripsi", "C1"), Triple("exam", "ujian", "A1"), Triple("experiment", "eksperimen", "B1"),
                    Triple("faculty", "fakultas", "B2"), Triple("firewall", "tembok api jaringan", "B2"), Triple("firmware", "perangkat tegar", "C1"),
                    Triple("framework", "kerangka kerja", "B2"), Triple("graduation", "wisuda", "B1"), Triple("hardware", "perangkat keras", "B1"),
                    Triple("internship", "magang", "B1"), Triple("keyboard", "papan ketik", "A1"), Triple("knowledge", "pengetahuan", "A2"),
                    Triple("laboratory", "laboratorium", "A2"), Triple("laptop", "laptop", "A1"), Triple("lecture", "kuliah / ceramah", "B1"),
                    Triple("library", "perpustakaan", "A1"), Triple("memory", "memori", "A2"), Triple("microphone", "mikrofon", "A2"),
                    Triple("network", "jaringan", "B1"), Triple("notebook", "buku catatan", "A1"), Triple("offline", "luring / tanpa internet", "A2"),
                    Triple("online", "daring", "A1"), Triple("password", "kata sandi", "A2"), Triple("presentation", "presentasi", "B1"),
                    Triple("professor", "profesor", "A2"), Triple("project", "proyek", "A2"), Triple("repository", "repositori kode", "C1"),
                    Triple("scholarship", "beasiswa", "B1"), Triple("semester", "semester", "A2"), Triple("server", "peladen", "B1"),
                    Triple("software", "perangkat lunak", "A2"), Triple("storage", "penyimpanan", "B1"), Triple("student", "mahasiswa / siswa", "A1"),
                    Triple("syllabus", "silabus", "B2"), Triple("thesis", "skripsi / tesis", "B2"), Triple("tuition", "biaya kuliah", "B2"),
                    Triple("university", "universitas", "A1"), Triple("variable", "variabel", "B2"), Triple("wireless", "nirkabel", "B1")
                ),
                "Bisnis & Keuangan" to listOf(
                    Triple("account", "rekening / akun", "A2"), Triple("asset", "aset", "B2"), Triple("audit", "audit keuangan", "B2"),
                    Triple("balance", "saldo", "A2"), Triple("bank", "bank", "A1"), Triple("bankruptcy", "kebangkrutan", "C1"),
                    Triple("bill", "tagihan", "A2"), Triple("budget", "anggaran", "B1"), Triple("capital", "modal", "B1"),
                    Triple("cash", "uang tunai", "A1"), Triple("coin", "koin", "A1"), Triple("commerce", "perdagangan", "B2"),
                    Triple("commission", "komisi", "B1"), Triple("company", "perusahaan", "A1"), Triple("contract", "kontrak", "B1"),
                    Triple("cost", "biaya", "A2"), Triple("credit", "kredit", "A2"), Triple("currency", "mata uang", "B1"),
                    Triple("customer", "pelanggan", "A2"), Triple("debt", "utang", "B1"), Triple("deposit", "setoran", "B1"),
                    Triple("discount", "diskon", "A2"), Triple("dividend", "dividen", "C1"), Triple("economy", "ekonomi", "B1"),
                    Triple("equity", "ekuitas", "C1"), Triple("exchange", "nilai tukar", "B1"), Triple("expense", "pengeluaran", "B1"),
                    Triple("export", "ekspor", "B1"), Triple("finance", "keuangan", "B1"), Triple("fund", "dana", "B1"),
                    Triple("import", "impor", "B1"), Triple("income", "pendapatan", "B1"), Triple("inflation", "inflasi", "B2"),
                    Triple("insurance", "asuransi", "B1"), Triple("interest", "bunga bank", "B1"), Triple("inventory", "inventaris", "B2"),
                    Triple("investment", "investasi", "B1"), Triple("invoice", "faktur tagihan", "B1"), Triple("liability", "kewajiban / utang", "C1"),
                    Triple("loan", "pinjaman", "B1"), Triple("loss", "kerugian", "B1"), Triple("market", "pasar", "A1"),
                    Triple("merchant", "pedagang", "B2"), Triple("negotiation", "negosiasi", "B2"), Triple("payment", "pembayaran", "A2"),
                    Triple("portfolio", "portofolio", "B2"), Triple("price", "harga", "A1"), Triple("profit", "keuntungan", "B1"),
                    Triple("receipt", "struk / kuitansi", "A2"), Triple("refund", "pengembalian dana", "B1"), Triple("revenue", "pendapatan kotor", "B2"),
                    Triple("salary", "gaji", "A2"), Triple("savings", "tabungan", "A2"), Triple("shareholder", "pemegang saham", "C1"),
                    Triple("stock", "saham", "B1"), Triple("supplier", "pemasok", "B1"), Triple("tax", "pajak", "A2"),
                    Triple("transaction", "transaksi", "B1"), Triple("wealth", "kekayaan", "B1"), Triple("withdraw", "menarik tunai", "B1")
                ),
                "Rumah & Benda" to listOf(
                    Triple("air conditioner", "pendingin ruangan", "A2"), Triple("apartment", "apartemen", "A2"), Triple("armchair", "kursi berlengan", "A2"),
                    Triple("balcony", "balkon", "B1"), Triple("bathroom", "kamar mandi", "A1"), Triple("bedroom", "kamar tidur", "A1"),
                    Triple("blanket", "selimut", "A2"), Triple("bookshelf", "rak buku", "A2"), Triple("bottle", "botol", "A1"),
                    Triple("bowl", "mangkuk", "A1"), Triple("broom", "sapu", "A2"), Triple("bucket", "ember", "A2"),
                    Triple("cabinet", "lemari kabinet", "B1"), Triple("carpet", "karpet", "A2"), Triple("ceiling", "langit-langit", "B1"),
                    Triple("chair", "kursi", "A1"), Triple("clock", "jam dinding", "A1"), Triple("closet", "lemari pakaian", "A2"),
                    Triple("curtain", "tirai / gorden", "A2"), Triple("cushion", "bantal sofa", "B1"), Triple("desk", "meja belajar", "A1"),
                    Triple("door", "pintu", "A1"), Triple("drawer", "laci", "B1"), Triple("fan", "kipas angin", "A1"),
                    Triple("faucet", "keran air", "B1"), Triple("floor", "lantai", "A1"), Triple("fork", "garpu", "A1"),
                    Triple("fridge", "kulkas", "A1"), Triple("furniture", "perabotan", "A2"), Triple("garage", "garasi", "A2"),
                    Triple("garden", "taman", "A1"), Triple("glass", "gelas", "A1"), Triple("hammer", "palu", "B1"),
                    Triple("key", "kunci", "A1"), Triple("kitchen", "dapur", "A1"), Triple("knife", "pisau", "A1"),
                    Triple("lamp", "lampu", "A1"), Triple("mirror", "cermin", "A1"), Triple("oven", "oven", "A2"),
                    Triple("pillow", "bantal", "A1"), Triple("plate", "piring", "A1"), Triple("roof", "atap", "A2"),
                    Triple("scissors", "gunting", "A2"), Triple("shelf", "rak", "A2"), Triple("shower", "pancuran mandi", "A1"),
                    Triple("sink", "wastafel", "A2"), Triple("soap", "sabun", "A1"), Triple("sofa", "sofa", "A1"),
                    Triple("spoon", "sendok", "A1"), Triple("stairs", "tangga", "A2"), Triple("stove", "kompor", "A2"),
                    Triple("table", "meja", "A1"), Triple("towel", "handuk", "A1"), Triple("umbrella", "payung", "A1"),
                    Triple("wall", "dinding", "A1"), Triple("window", "jendela", "A1")
                ),
                "Alam & Cuaca" to listOf(
                    Triple("atmosphere", "atmosfer", "B2"), Triple("beach", "pantai", "A1"), Triple("breeze", "angin sepoi-sepoi", "B1"),
                    Triple("canyon", "ngarai", "B2"), Triple("climate", "iklim", "B1"), Triple("cloud", "awan", "A1"),
                    Triple("coast", "pesisir pantai", "B1"), Triple("desert", "gurun", "A2"), Triple("drought", "kekeringan", "B2"),
                    Triple("earthquake", "gempa bumi", "B1"), Triple("eclipse", "gerhana", "B2"), Triple("environment", "lingkungan", "A2"),
                    Triple("flood", "banjir", "B1"), Triple("flower", "bunga", "A1"), Triple("fog", "kabut", "A2"),
                    Triple("forest", "hutan", "A1"), Triple("glacier", "gletser", "C1"), Triple("grass", "rumput", "A1"),
                    Triple("hill", "bukit", "A2"), Triple("horizon", "cakrawala", "B2"), Triple("humidity", "kelembapan", "B2"),
                    Triple("hurricane", "badai topan", "B2"), Triple("island", "pulau", "A1"), Triple("jungle", "hutan rimba", "A2"),
                    Triple("lake", "danau", "A1"), Triple("leaf", "daun", "A1"), Triple("lightning", "kilat petir", "B1"),
                    Triple("moon", "bulan", "A1"), Triple("mountain", "gunung", "A1"), Triple("ocean", "samudra", "A1"),
                    Triple("planet", "planet", "A2"), Triple("pollution", "polusi", "B1"), Triple("rain", "hujan", "A1"),
                    Triple("rainbow", "pelangi", "A1"), Triple("river", "sungai", "A1"), Triple("rock", "batu", "A1"),
                    Triple("sand", "pasir", "A1"), Triple("sea", "laut", "A1"), Triple("season", "musim", "A1"),
                    Triple("sky", "langit", "A1"), Triple("snow", "salju", "A1"), Triple("soil", "tanah", "B1"),
                    Triple("star", "bintang", "A1"), Triple("storm", "badai", "A2"), Triple("sun", "matahari", "A1"),
                    Triple("sunrise", "matahari terbit", "A2"), Triple("sunset", "matahari terbenam", "A2"), Triple("temperature", "suhu", "A2"),
                    Triple("thunder", "guntur", "B1"), Triple("tree", "pohon", "A1"), Triple("valley", "lembah", "B1"),
                    Triple("volcano", "gunung berapi", "B1"), Triple("waterfall", "air terjun", "A2"), Triple("weather", "cuaca", "A1"),
                    Triple("wind", "angin", "A1")
                ),
                "Transportasi & Perjalanan" to listOf(
                    Triple("airport", "bandara", "A1"), Triple("ambulance", "ambulans", "A2"), Triple("arrival", "kedatangan", "B1"),
                    Triple("backpack", "tas ransel", "A2"), Triple("bicycle", "sepeda", "A1"), Triple("boarding pass", "tiket naik pesawat", "B1"),
                    Triple("boat", "perahu", "A1"), Triple("bridge", "jembatan", "A2"), Triple("bus", "bus", "A1"),
                    Triple("car", "mobil", "A1"), Triple("compass", "kompas", "B1"), Triple("customs", "bea cukai", "B2"),
                    Triple("departure", "keberangkatan", "B1"), Triple("destination", "tujuan perjalanan", "B1"), Triple("engine", "mesin", "A2"),
                    Triple("ferry", "kapal feri", "B1"), Triple("flight", "penerbangan", "A2"), Triple("fuel", "bahan bakar", "B1"),
                    Triple("harbor", "pelabuhan", "B1"), Triple("helicopter", "helikopter", "A2"), Triple("helmet", "helm", "A2"),
                    Triple("highway", "jalan raya tol", "B1"), Triple("hotel", "hotel", "A1"), Triple("intersection", "persimpangan jalan", "B2"),
                    Triple("itinerary", "rencana perjalanan", "C1"), Triple("journey", "perjalanan", "A2"), Triple("luggage", "bagasi", "A2"),
                    Triple("map", "peta", "A1"), Triple("motorcycle", "sepeda motor", "A1"), Triple("passenger", "penumpang", "A2"),
                    Triple("passport", "paspor", "A2"), Triple("pedestrian", "pejalan kaki", "B2"), Triple("platform", "peron stasiun", "B1"),
                    Triple("railway", "jalur kereta api", "B1"), Triple("reservation", "reservasi", "B1"), Triple("road", "jalan", "A1"),
                    Triple("route", "rute", "B1"), Triple("schedule", "jadwal", "A2"), Triple("ship", "kapal laut", "A1"),
                    Triple("sidewalk", "trotoar", "B1"), Triple("station", "stasiun", "A1"), Triple("street", "jalanan", "A1"),
                    Triple("subway", "kereta bawah tanah", "A2"), Triple("suitcase", "koper", "A2"), Triple("taxi", "taksi", "A1"),
                    Triple("ticket", "tiket", "A1"), Triple("traffic", "lalu lintas", "A2"), Triple("train", "kereta api", "A1"),
                    Triple("vehicle", "kendaraan", "B1"), Triple("visa", "visa", "B1"), Triple("voyage", "pelayaran", "B2")
                ),
                "Waktu & Kalender" to listOf(
                    Triple("afternoon", "sore", "A1"), Triple("always", "selalu", "A1"), Triple("annual", "tahunan", "B2"),
                    Triple("century", "abad", "B1"), Triple("daily", "harian", "A2"), Triple("dawn", "fajar", "B2"),
                    Triple("day", "hari", "A1"), Triple("decade", "dekade", "B1"), Triple("dusk", "senja", "B2"),
                    Triple("early", "awal / lebih cepat", "A1"), Triple("evening", "petang / malam", "A1"), Triple("forever", "selamanya", "A2"),
                    Triple("Friday", "Jumat", "A1"), Triple("future", "masa depan", "A2"), Triple("hour", "jam", "A1"),
                    Triple("immediately", "segera", "B1"), Triple("late", "terlambat", "A1"), Triple("midnight", "tengah malam", "A2"),
                    Triple("minute", "menit", "A1"), Triple("Monday", "Senin", "A1"), Triple("month", "bulan", "A1"),
                    Triple("monthly", "bulanan", "A2"), Triple("morning", "pagi", "A1"), Triple("never", "tidak pernah", "A1"),
                    Triple("night", "malam", "A1"), Triple("noon", "tengah hari", "A2"), Triple("now", "sekarang", "A1"),
                    Triple("often", "sering", "A1"), Triple("past", "masa lalu", "A2"), Triple("present", "masa kini", "A2"),
                    Triple("rarely", "jarang", "B1"), Triple("Saturday", "Sabtu", "A1"), Triple("second", "detik", "A1"),
                    Triple("sometimes", "kadang-kadang", "A1"), Triple("soon", "segera", "A1"), Triple("Sunday", "Minggu", "A1"),
                    Triple("Thursday", "Kamis", "A1"), Triple("today", "hari ini", "A1"), Triple("tomorrow", "besok", "A1"),
                    Triple("tonight", "malam ini", "A1"), Triple("Tuesday", "Selasa", "A1"), Triple("usually", "biasanya", "A1"),
                    Triple("Wednesday", "Rabu", "A1"), Triple("week", "minggu / pekan", "A1"), Triple("weekend", "akhir pekan", "A1"),
                    Triple("weekly", "mingguan", "A2"), Triple("year", "tahun", "A1"), Triple("yesterday", "kemarin", "A1")
                )
            )

            for ((cat, items) in bank) {
                for ((en, id, lvl) in items) {
                    val pos = when (cat) {
                        "Kata Kerja Sehari-hari" -> "verb"
                        "Sifat & Emosi" -> "adj"
                        "Waktu & Kalender" -> "adv"
                        else -> "noun"
                    }
                    addWord(en, id, cat, lvl, pos)

                    if (pos == "verb" && !en.contains(" ")) {
                        val ingForm = if (en.endsWith("e") && !en.endsWith("ee")) en.dropLast(1) + "ing" else en + "ing"
                        val pastForm = when {
                            en.endsWith("e") -> en + "d"
                            en.endsWith("y") && en.length > 2 && en[en.length - 2] !in "aeiou" -> en.dropLast(1) + "ied"
                            else -> en + "ed"
                        }
                        val agentForm = if (en.endsWith("e")) en + "r" else en + "er"
                        addWord(ingForm, "sedang $id", "Bentuk Kata Kerja (-ing)", lvl, "verb", "I am $ingForm right now.", "Saya sedang $id sekarang.")
                        addWord(pastForm, "telah $id", "Bentuk Lampau (-ed)", lvl, "verb", "They $pastForm yesterday.", "Mereka telah $id kemarin.")
                        addWord(agentForm, "pelaku yang $id", "Kata Benda Pelaku (-er)", "B1", "noun", "A person who can $en.", "Seseorang yang $id.")
                    } else if (pos == "adj" && !en.contains(" ")) {
                        val advForm = when {
                            en.endsWith("y") -> en.dropLast(1) + "ily"
                            en.endsWith("le") -> en.dropLast(1) + "y"
                            else -> en + "ly"
                        }
                        val nounForm = if (en.endsWith("y")) en.dropLast(1) + "iness" else en + "ness"
                        addWord(advForm, "dengan cara $id", "Kata Keterangan (-ly)", "B1", "adv", "She acted $advForm.", "Dia bertindak dengan cara $id.")
                        addWord(nounForm, "sifat $id", "Kata Benda Abstrak (-ness)", "B2", "noun", "We value $nounForm.", "Kita menghargai sifat $id.")
                    } else if (pos == "noun" && !en.contains(" ") && en.length >= 3) {
                        val plural = when {
                            en.endsWith("y") && en[en.length - 2] !in "aeiou" -> en.dropLast(1) + "ies"
                            en.endsWith("s") || en.endsWith("x") || en.endsWith("ch") || en.endsWith("sh") -> en + "es"
                            else -> en + "s"
                        }
                        addWord(plural, "banyak $id", "Kata Benda Jamak", lvl, "noun", "There are many $plural here.", "Ada banyak $id di sini.")
                    }
                }
            }

            val extraCategories = listOf(
                "Phrasal Verbs" to listOf(
                    Triple("wake up", "bangun tidur", "A1"), Triple("get up", "bangun dari kasur", "A1"), Triple("give up", "menyerah", "A2"),
                    Triple("look for", "mencari", "A1"), Triple("look after", "merawat / menjaga", "A2"), Triple("look forward to", "menantikan", "B1"),
                    Triple("find out", "mencari tahu", "A2"), Triple("figure out", "memecahkan / memahami", "B1"), Triple("turn on", "menyalakan", "A1"),
                    Triple("turn off", "mematikan", "A1"), Triple("pick up", "menjemput / mengambil", "A2"), Triple("put off", "menunda", "B1"),
                    Triple("put on", "memakai pakaian", "A1"), Triple("take off", "lepas landas / melepas", "A2"), Triple("carry on", "melanjutkan", "B1"),
                    Triple("break down", "mogok / rusak", "B1"), Triple("run out of", "kehabisan", "B1"), Triple("set up", "menyiapkan / mendirikan", "B1"),
                    Triple("work out", "berolahraga / berhasil", "B1"), Triple("check in", "lapor masuk", "A2"), Triple("check out", "lapor keluar / memeriksa", "A2"),
                    Triple("calm down", "tenanglah", "A2"), Triple("catch up", "mengejar ketertinggalan", "B1"), Triple("come across", "menemukan secara kebetulan", "B2"),
                    Triple("cut down on", "mengurangi konsumsi", "B2"), Triple("deal with", "menangani", "B1"), Triple("end up", "berakhir dengan", "B1"),
                    Triple("get along", "akur / rukun", "B1"), Triple("get over", "melupakan / sembuh dari", "B1"), Triple("hang out", "nongkrong", "A2"),
                    Triple("keep up", "mempertahankan", "B1"), Triple("log in", "masuk akun", "A1"), Triple("log out", "keluar akun", "A1"),
                    Triple("make up", "berbaikan / mengarang", "B1"), Triple("pass away", "meninggal dunia", "B1"), Triple("point out", "menunjukkan fakta", "B2"),
                    Triple("show up", "muncul / hadir", "B1"), Triple("slow down", "memperlambat", "A2"), Triple("stand out", "menonjol", "B2"),
                    Triple("take over", "mengambil alih", "B2"), Triple("throw away", "membuang", "A2"), Triple("turn down", "menolak / mengecilkan", "B1")
                ),
                "Kata Penghubung & Preposisi" to listOf(
                    Triple("although", "meskipun", "B1"), Triple("however", "namun demikian", "B1"), Triple("therefore", "oleh karena itu", "B1"),
                    Triple("meanwhile", "sementara itu", "B1"), Triple("furthermore", "selain itu", "B2"), Triple("nevertheless", "walaupun begitu", "C1"),
                    Triple("because", "karena", "A1"), Triple("unless", "kecuali jika", "B1"), Triple("until", "sampai", "A2"),
                    Triple("whether", "apakah", "B1"), Triple("whereas", "sedangkan", "B2"), Triple("despite", "terlepas dari", "B1"),
                    Triple("during", "selama", "A2"), Triple("between", "di antara dua", "A1"), Triple("among", "di antara banyak", "A2"),
                    Triple("through", "melalui", "A2"), Triple("toward", "menuju", "B1"), Triple("without", "tanpa", "A1"),
                    Triple("within", "di dalam batas", "B1"), Triple("beyond", "melampaui", "B2"), Triple("beneath", "di bawah", "B2"),
                    Triple("beside", "di samping", "A2"), Triple("besides", "di samping itu", "B1"), Triple("instead", "sebagai gantinya", "A2"),
                    Triple("otherwise", "jika tidak", "B1"), Triple("moreover", "lebih jauh lagi", "B2"), Triple("consequently", "akibatnya", "C1"),
                    Triple("subsequently", "selanjutnya", "C1"), Triple("accordingly", "sesuai dengan itu", "C1"), Triple("approximately", "kira-kira", "B2")
                ),
                "Olahraga & Seni" to listOf(
                    Triple("archery", "panahan", "B2"), Triple("athletics", "atletik", "B1"), Triple("badminton", "bulu tangkis", "A1"),
                    Triple("basketball", "bola basket", "A1"), Triple("boxing", "tinju", "A2"), Triple("championship", "kejuaraan", "B1"),
                    Triple("chess", "catur", "A2"), Triple("cycling", "bersepeda", "A2"), Triple("football", "sepak bola", "A1"),
                    Triple("gymnastics", "senam", "B1"), Triple("marathon", "maraton", "B1"), Triple("medal", "medali", "A2"),
                    Triple("opponent", "lawan tanding", "B1"), Triple("referee", "wasit", "B1"), Triple("stadium", "stadion", "A2"),
                    Triple("swimming", "renang", "A1"), Triple("tennis", "tenis", "A1"), Triple("tournament", "turnamen", "B1"),
                    Triple("trophy", "piala", "A2"), Triple("volleyball", "bola voli", "A1"), Triple("cinema", "bioskop", "A1"),
                    Triple("concert", "konser", "A2"), Triple("exhibition", "pameran", "B1"), Triple("gallery", "galeri", "B1"),
                    Triple("guitar", "gitar", "A1"), Triple("melody", "melodi", "B1"), Triple("museum", "museum", "A1"),
                    Triple("novel", "novel", "A2"), Triple("orchestra", "orkestra", "B2"), Triple("painting", "lukisan", "A2"),
                    Triple("piano", "piano", "A1"), Triple("poetry", "puisi", "B1"), Triple("sculpture", "patung pahat", "B2"),
                    Triple("symphony", "simfoni", "C1"), Triple("theater", "teater", "A2"), Triple("violin", "biola", "A2")
                ),
                "Hukum & Pemerintahan" to listOf(
                    Triple("agreement", "perjanjian", "B1"), Triple("ambassador", "duta besar", "B2"), Triple("amendment", "amandemen", "C1"),
                    Triple("ballot", "surat suara", "C1"), Triple("citizen", "warga negara", "B1"), Triple("constitution", "konstitusi", "B2"),
                    Triple("court", "pengadilan", "B1"), Triple("crime", "kejahatan", "A2"), Triple("democracy", "demokrasi", "B1"),
                    Triple("diplomacy", "diplomasi", "C1"), Triple("election", "pemilihan umum", "B1"), Triple("evidence", "barang bukti", "B1"),
                    Triple("freedom", "kebebasan", "A2"), Triple("government", "pemerintah", "A2"), Triple("justice", "keadilan", "B1"),
                    Triple("law", "hukum", "A2"), Triple("legislation", "undang-undang", "C1"), Triple("license", "lisensi / izin", "B1"),
                    Triple("ministry", "kementerian", "B2"), Triple("parliament", "parlemen", "B2"), Triple("policy", "kebijakan", "B1"),
                    Triple("president", "presiden", "A1"), Triple("regulation", "peraturan", "B2"), Triple("rights", "hak-hak", "A2"),
                    Triple("treaty", "traktat", "C1"), Triple("verdict", "putusan hakim", "C1"), Triple("witness", "saksi", "B2")
                )
            )

            for ((cat, items) in extraCategories) {
                for ((en, id, lvl) in items) {
                    addWord(en, id, cat, lvl, "phrase")
                }
            }

            try {
                appContext.assets.open("lexicon_en_id.tsv").bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        val p = line.split("\t")
                        if (p.size >= 5) {
                            addWord(p[0], p[1], p[2], p[3], p[4])
                        }
                    }
                }
            } catch (_: Exception) {}

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getByCategory(categoryName: String, limit: Int = 100): List<VocabEntry> {
        val list = mutableListOf<VocabEntry>()
        val cur = readableDatabase.rawQuery(
            "SELECT id, english, indonesian, category, level, pos, example_en, example_id, mastered FROM vocab WHERE category = ? ORDER BY id ASC LIMIT ?",
            arrayOf(categoryName, limit.toString())
        )
        cur.use {
            while (it.moveToNext()) {
                list.add(
                    VocabEntry(
                        id = it.getInt(0),
                        english = it.getString(1),
                        indonesian = it.getString(2),
                        category = it.getString(3),
                        level = it.getString(4),
                        pos = it.getString(5),
                        exampleEn = it.getString(6),
                        exampleId = it.getString(7),
                        mastered = it.getInt(8) == 1
                    )
                )
            }
        }
        return list
    }

}
