package com.englishvault.offline

object LearningContentBank {

    val slangList: List<SlangEntry> = listOf(
        SlangEntry("dude", "US", "A2", "Kawan / bro. Dipakai untuk menyapa atau menarik perhatian orang.", "Dude, that's awesome!", "Wah, itu keren banget!", "Netral dan santai. Aman ke teman sebaya, kurang cocok ke atasan atau orang yang lebih tua."),
        SlangEntry("bro", "US", "A2", "Kawan akrab (dari brother).", "Thanks, bro. I owe you one.", "Makasih, bro. Aku utang budi sama kamu.", "Dipakai antar teman dekat. Bisa terdengar sok akrab kalau ke orang asing."),
        TripleOrSlang("vibe", "US", "B1", "Suasana, perasaan, atau energi dari suatu tempat/orang.", "The vibe in this cafe is super chill.", "Suasana di kafe ini santai banget.", "Sangat umum di obrolan kasual dan media sosial."),
        TripleOrSlang("lowkey", "US", "B1", "Diam-diam / sebenarnya / agak (tidak terlalu mencolok).", "I'm lowkey excited for the trip.", "Sebenarnya aku agak bersemangat buat jalan-jalan.", "Cocok untuk mengungkapkan perasaan yang tidak ingin dibesar-besarkan."),
        TripleOrSlang("highkey", "US", "B2", "Terang-terangan / sangat jelas terasa.", "That coffee is highkey amazing.", "Kopi itu beneran enak banget.", "Kebalikan dari lowkey; dipakai saat ingin menegaskan sesuatu."),
        TripleOrSlang("hit different", "US", "B1", "Terasa beda dan jauh lebih ngena dibanding biasanya.", "Cold water after running hits different.", "Air dingin setelah lari rasanya beda banget.", "Sering dipakai untuk makanan, musik, atau momen tertentu."),
        TripleOrSlang("no cap", "US", "B1", "Beneran / tidak bohong / serius.", "This app is super fast, no cap.", "Aplikasi ini kencang banget, beneran.", "Slang modern Amerika yang populer di kalangan anak muda."),
        TripleOrSlang("my bad", "US", "A2", "Salahku / maaf ya (untuk kesalahan kecil).", "Oh, my bad! I took the wrong bag.", "Oh, maaf salahku! Aku salah ambil tas.", "Pas untuk kesalahan ringan sehari-hari, bukan situasi formal."),
        TripleOrSlang("mate", "UK", "A1", "Teman / kawan (sapaan sangat umum di Inggris & Australia).", "Cheers mate, see you tomorrow!", "Makasih kawan, sampai jumpa besok!", "Sangat natural di percakapan sehari-hari Inggris."),
        TripleOrSlang("cheers", "UK", "A1", "Terima kasih / sampai jumpa / bersulang.", "Cheers for helping me out!", "Makasih ya sudah bantu aku!", "Di Inggris sering dipakai sebagai pengganti 'thanks' yang santai."),
        TripleOrSlang("brilliant", "UK", "A2", "Hebat / mantap / cerdas sekali.", "That idea is brilliant!", "Ide itu keren banget!", "Dipakai luas di Inggris untuk memuji sesuatu yang bagus."),
        TripleOrSlang("knackered", "UK", "B2", "Capek banget / kehabisan tenaga.", "After a long shift, I'm completely knackered.", "Setelah shift panjang, aku capek banget.", "Slang kasual Inggris; hindari di rapat resmi."),
        TripleOrSlang("sorted", "UK", "B1", "Sudah beres / sudah diatur.", "Don't worry about tickets, I've got it sorted.", "Jangan khawatir soal tiket, sudah aku bereskan.", "Artinya masalah atau rencana sudah kelar ditangani."),
        TripleOrSlang("faff", "UK", "B2", "Buang-buang waktu dengan hal ribet/tidak perlu.", "Stop faffing around and let's go.", "Jangan kelamaan ribet, ayo berangkat.", "Sering dipakai saat seseorang bertele-tele sebelum mulai."),
        TripleOrSlang("gonna / wanna", "Street", "A1", "Bentuk santai dari 'going to' dan 'want to'.", "I'm gonna grab some food.", "Aku mau ambil makanan dulu.", "Hanya untuk percakapan lisan/chat santai, jangan dipakai di tulisan formal."),
        TripleOrSlang("gotta", "Street", "A2", "Bentuk santai dari 'got to' / 'have to' (harus).", "I gotta go now, class starts soon.", "Aku harus pergi sekarang, kelas sebentar lagi mulai.", "Sangat sering muncul di dialog film dan obrolan cepat."),
        TripleOrSlang("heads up", "Street", "B1", "Pemberitahuan awal / info singkat sebelum kejadian.", "Just a heads up, the quiz is today.", "Sekadar info ya, kuisnya hari ini.", "Berguna untuk mengingatkan teman sebelum sesuatu terjadi."),
        TripleOrSlang("hang tight", "Street", "A2", "Tunggu sebentar / sabar dulu.", "Hang tight, I'm checking the file.", "Tunggu sebentar, aku lagi cek filenya.", "Kasual dan ramah saat meminta orang menunggu."),
        TripleOrSlang("sick", "Street", "B1", "Keren banget / luar biasa (dalam konteks pujian).", "That new skate trick was sick!", "Trik skate baru itu keren parah!", "Perhatikan konteks: bisa berarti sakit secara harfiah atau keren di slang.")
    )

    val dailyPhrases: List<DailySituationPhrase> = listOf(
        DailySituationPhrase("Sapaan & Kenalan", "A1", "Good morning! How are you today?", "Selamat pagi! Apa kabar hari ini?"),
        DailySituationPhrase("Sapaan & Kenalan", "A1", "I'm fine, thank you. And you?", "Saya baik-baik saja, terima kasih. Dan kamu?"),
        DailySituationPhrase("Sapaan & Kenalan", "A1", "Nice to meet you.", "Senang bertemu denganmu."),
        DailySituationPhrase("Sapaan & Kenalan", "A1", "See you tomorrow!", "Sampai jumpa besok!"),
        DailySituationPhrase("Sapaan & Kenalan", "A1", "Have a nice day!", "Semoga harimu menyenangkan!"),
        DailySituationPhrase("Restoran & Kafe", "A1", "Can I see the menu, please?", "Boleh saya lihat menunya?"),
        DailySituationPhrase("Restoran & Kafe", "A2", "I would like an iced coffee, less sweet.", "Saya mau pesan kopi es, kurang manis."),
        DailySituationPhrase("Restoran & Kafe", "A2", "Excuse me, could we get the bill?", "Permisi, boleh minta tagihannya?"),
        DailySituationPhrase("Kampus & Belajar", "A2", "Could you explain this part once more?", "Bisakah kamu jelaskan bagian ini sekali lagi?"),
        DailySituationPhrase("Kampus & Belajar", "B1", "When is the deadline for this assignment?", "Kapan tenggat waktu untuk tugas ini?"),
        DailySituationPhrase("Kampus & Belajar", "B1", "Let's review the notes before the exam.", "Mari kita ulang catatannya sebelum ujian."),
        DailySituationPhrase("Perjalanan & Arah", "A2", "Excuse me, how do I get to the station?", "Permisi, bagaimana cara ke stasiun?"),
        DailySituationPhrase("Perjalanan & Arah", "A2", "Is it within walking distance?", "Apakah masih bisa ditempuh jalan kaki?"),
        DailySituationPhrase("Belanja & Harga", "A1", "How much does this cost?", "Berapa harga barang ini?"),
        DailySituationPhrase("Belanja & Harga", "A2", "Do you have this in a larger size?", "Apakah ada ukuran yang lebih besar?"),
        DailySituationPhrase("Pekerjaan & Rapat", "B1", "Let's start with a quick update.", "Mari mulai dengan kabar singkat dulu."),
        DailySituationPhrase("Pekerjaan & Rapat", "B2", "I will send the summary by this afternoon.", "Saya akan kirim ringkasannya sore ini.")
    )

    // >>> GRAMMAR_TOPICS_V2_BEGIN
    private fun patPlus(formula: String, vararg ex: Pair<String, String>): GrammarPattern =
        GrammarPattern("+", formula, ex.toList())

    private fun patMinus(formula: String, vararg ex: Pair<String, String>): GrammarPattern =
        GrammarPattern("-", formula, ex.toList())

    private fun patAsk(formula: String, vararg ex: Pair<String, String>): GrammarPattern =
        GrammarPattern("?", formula, ex.toList())

    private fun patFree(sign: String, label: String, formula: String, vararg ex: Pair<String, String>): GrammarPattern =
        GrammarPattern(sign, formula, ex.toList(), label)

    private fun grammarTopic(
        title: String, level: String, formula: String, explanation: String,
        plus: GrammarPattern, minus: GrammarPattern, ask: GrammarPattern,
        rules: List<String>, markers: List<String>, tips: List<String>
    ): GrammarTopic = GrammarTopic(
        title, level, formula, explanation,
        plus.examples + minus.examples + ask.examples,
        listOf(plus, minus, ask), rules, markers, tips
    )

    private fun grammarFree(
        title: String, level: String, formula: String, explanation: String,
        patterns: List<GrammarPattern>,
        rules: List<String>, markers: List<String>, tips: List<String>
    ): GrammarTopic = GrammarTopic(
        title, level, formula, explanation,
        patterns.flatMap { it.examples },
        patterns, rules, markers, tips
    )

    val grammarTopics: List<GrammarTopic> = listOf(
        // ===================== LEVEL A1 =====================
        grammarFree(
            "Artikel: a / an / the", "A1",
            "a (bunyi konsonan) • an (bunyi vokal) • the (spesifik)",
            "Gunakan 'a' sebelum bunyi konsonan, 'an' sebelum bunyi vokal (bukan sekadar huruf), dan 'the' untuk benda yang sudah jelas atau unik.",
            listOf(
                patFree(
                    "a", "a — bunyi konsonan", "a + kata benda tunggal berawal bunyi konsonan",
                    "She bought a notebook." to "Dia membeli sebuah buku catatan.",
                    "He is a university student." to "Dia seorang mahasiswa."
                ),
                patFree(
                    "an", "an — bunyi vokal", "an + kata benda tunggal berawal bunyi vokal",
                    "She bought an apple." to "Dia membeli sebuah apel.",
                    "It takes an hour." to "Itu memakan waktu satu jam."
                ),
                patFree(
                    "the", "the — benda spesifik", "the + benda yang sudah jelas / sudah disebut / unik",
                    "Please close the door." to "Tolong tutup pintunya.",
                    "The sun rises in the east." to "Matahari terbit di timur."
                )
            ),
            listOf(
                "Yang menentukan a/an adalah bunyi, bukan huruf: an hour, a university.",
                "a/an hanya untuk benda tunggal yang bisa dihitung; benda jamak atau tak terhitung tidak memakai a/an.",
                "Pertama kali disebut pakai a/an, kedua kali pakai the: I saw a dog. The dog was big.",
                "Hal umum yang jamak atau tak terhitung tanpa artikel: I like music. Dogs are loyal."
            ),
            listOf("a / an = satu (belum spesifik)", "the = yang itu (sudah jelas)", "the + superlative (the best)", "the + benda unik (the sun, the moon)"),
            listOf(
                "Tanya diri sendiri: pendengar sudah tahu benda yang mana? Ya, pakai the. Belum, pakai a/an.",
                "Ucapkan kata bendanya dulu. Kalau bunyi awalnya vokal (a, e, i, o, u), pakai an."
            )
        ),
        grammarFree(
            "Preposisi: in / on / at", "A1",
            "in (bulan/tahun/ruang) • on (hari/tanggal/permukaan) • at (jam/titik spesifik)",
            "Aturan cepat waktu & tempat: 'at' untuk jam tepat, 'on' untuk hari/tanggal, 'in' untuk bulan/tahun/periode panjang.",
            listOf(
                patFree(
                    "AT", "AT — titik waktu & tempat spesifik", "at + jam / titik waktu / alamat spesifik",
                    "The class starts at nine o'clock." to "Kelasnya mulai jam sembilan.",
                    "I'm waiting at the bus stop." to "Saya menunggu di halte bus."
                ),
                patFree(
                    "ON", "ON — hari, tanggal, permukaan", "on + hari / tanggal / permukaan",
                    "We have class on Monday at nine." to "Kami ada kelas pada hari Senin jam sembilan.",
                    "The book is on the table." to "Bukunya ada di atas meja."
                ),
                patFree(
                    "IN", "IN — periode panjang & ruang", "in + bulan / tahun / musim / ruang tertutup",
                    "She was born in 2002." to "Dia lahir pada tahun 2002.",
                    "The key is in the drawer." to "Kuncinya ada di dalam laci."
                )
            ),
            listOf(
                "Waktu: at (jam), on (hari/tanggal), in (bulan/tahun/musim/bagian hari seperti in the morning).",
                "Pengecualian yang sering muncul: at night, at noon, at the weekend (British).",
                "Tempat: at (titik), on (permukaan/jalan), in (di dalam area, ruang, kota, negara).",
                "Tanpa preposisi di depan next, last, this, every: next week, bukan in next week."
            ),
            listOf("at 7 o'clock", "at night", "on Sunday", "on 5 May", "on the table", "in May", "in 2024", "in the morning", "in the room"),
            listOf(
                "Pola segitiga: at (paling spesifik), on (sedang), in (paling luas).",
                "Hafalkan frasa tetap: in the morning, on time, at home, in love."
            )
        ),
        grammarFree(
            "Kata Tanya (Wh-)", "A1",
            "What / Where / When / Who / Why / How + Auxiliary + Subject + Verb",
            "Digunakan untuk menggali informasi spesifik: apa (what), di mana (where), kapan (when), siapa (who), mengapa (why), bagaimana (how).",
            listOf(
                patFree(
                    "?", "Dengan kata kerja biasa (do/does/did)", "WH-word + do/does/did + Subject + V1 ?",
                    "Where do you practice speaking?" to "Di mana kamu berlatih berbicara?",
                    "Why did you choose this topic?" to "Mengapa kamu memilih topik ini?"
                ),
                patFree(
                    "?", "Dengan to be (am/is/are/was/were)", "WH-word + am/is/are/was/were + Subject ?",
                    "Where is the library?" to "Di mana perpustakaannya?",
                    "How old are you?" to "Berapa umurmu?"
                ),
                patFree(
                    "?", "Who / What sebagai subjek (tanpa do/does)", "Who / What + Verb ?",
                    "Who called you last night?" to "Siapa yang menelepon kamu tadi malam?",
                    "What happened yesterday?" to "Apa yang terjadi kemarin?"
                )
            ),
            listOf(
                "What = apa, Where = di mana, When = kapan, Who = siapa, Why = mengapa, How = bagaimana, Which = yang mana, Whose = milik siapa.",
                "Urutan: WH-word + auxiliary + subject + verb. Jangan lupa auxiliary: Where do you live?",
                "Kalau WH-word adalah subjek, tidak butuh do/does/did: Who lives here?",
                "How bisa digabung: how much (harga/tak terhitung), how many (terhitung), how long, how often, how old."
            ),
            listOf("what", "where", "when", "who", "whom", "whose", "why", "which", "how many", "how much", "how often"),
            listOf(
                "Jawab dengan pola yang sama: Where do you live? Jawab: I live in Jakarta.",
                "Latihan 5W1H: tanyakan what, where, when, who, why, how pada setiap berita pendek."
            )
        ),
        grammarTopic(
            "Simple Present", "A1",
            "Subject + V1 (he / she / it + V-s/es)",
            "Dipakai untuk kebiasaan, fakta umum, dan jadwal tetap. Subjek he / she / it membuat kata kerja berakhiran -s/-es.",
            patPlus(
                "Subject + V1 (he / she / it + V-s/es)",
                "I study English every night." to "Saya belajar bahasa Inggris setiap malam.",
                "She works at a bank." to "Dia bekerja di bank."
            ),
            patMinus(
                "Subject + do/does + not + V1",
                "He doesn't drink coffee." to "Dia tidak minum kopi."
            ),
            patAsk(
                "Do/Does + Subject + V1 ?",
                "Do you live near the campus?" to "Apakah kamu tinggal dekat kampus?"
            ),
            listOf(
                "Subjek he, she, it membuat verb ditambah s/es: works, watches, studies.",
                "Setelah does/doesn't, verb kembali ke bentuk dasar: She doesn't work, bukan She doesn't works.",
                "Verb berakhiran -s, -sh, -ch, -x, -o ditambah -es; konsonan + y menjadi -ies (study menjadi studies).",
                "Fakta ilmiah dan jadwal resmi juga memakai Simple Present: The sun rises in the east."
            ),
            listOf("always", "usually", "often", "sometimes", "never", "every day", "every week", "on Mondays", "once a week"),
            listOf(
                "Cek cepat: kalau subjeknya satu orang atau benda (he/she/it), jangan lupa -s di kata kerja.",
                "Kata frekuensi diletakkan sebelum verb utama, tetapi sesudah to be: She is never late."
            )
        ),
        grammarTopic(
            "Present Continuous", "A1",
            "Subject + am/is/are + V-ing",
            "Dipakai untuk kejadian yang sedang berlangsung sekarang, atau rencana dekat yang sudah diatur.",
            patPlus(
                "Subject + am/is/are + V-ing",
                "I am studying for the exam now." to "Saya sedang belajar untuk ujian sekarang.",
                "They are waiting outside." to "Mereka sedang menunggu di luar."
            ),
            patMinus(
                "Subject + am/is/are + not + V-ing",
                "She isn't answering the phone." to "Dia tidak sedang menjawab telepon."
            ),
            patAsk(
                "Am/Is/Are + Subject + V-ing ?",
                "Are you listening to me?" to "Apakah kamu sedang mendengarkan saya?"
            ),
            listOf(
                "Pasangkan subjek dengan to be: I am, he/she/it is, you/we/they are.",
                "Kata kerja diam (know, like, want, need, understand) umumnya tidak dipakai dalam bentuk -ing.",
                "Akhiran -e dihilangkan (make menjadi making); konsonan tunggal digandakan (run menjadi running)."
            ),
            listOf("now", "right now", "at the moment", "currently", "today", "this week", "Look!", "Listen!"),
            listOf(
                "Kata Look! atau Listen! di awal kalimat adalah isyarat kuat untuk Present Continuous.",
                "Rencana dekat yang sudah dijadwalkan: We are meeting at 7 tonight."
            )
        ),
        // ===================== LEVEL A2 =====================
        grammarTopic(
            "Simple Past", "A2",
            "Subject + Verb-2 (past) / did not + Verb-1",
            "Dipakai untuk kejadian yang sudah selesai di waktu lampau (yesterday, last week, two days ago).",
            patPlus(
                "Subject + V2 (bentuk lampau)",
                "I visited the library yesterday." to "Saya mengunjungi perpustakaan kemarin.",
                "They went to Bali last year." to "Mereka pergi ke Bali tahun lalu."
            ),
            patMinus(
                "Subject + did not (didn't) + V1",
                "She didn't finish the task on time." to "Dia tidak menyelesaikan tugas tepat waktu."
            ),
            patAsk(
                "Did + Subject + V1 ?",
                "Did you call him last night?" to "Apakah kamu menelepon dia tadi malam?"
            ),
            listOf(
                "Verb beraturan ditambah -ed (visit menjadi visited); verb tidak beraturan harus dihafal (go menjadi went, buy menjadi bought).",
                "Setelah did / didn't, verb kembali ke bentuk dasar: Did she go?, bukan Did she went?",
                "To be di masa lampau: I/he/she/it was, you/we/they were.",
                "Konsonan + y menjadi -ied (study menjadi studied)."
            ),
            listOf("yesterday", "last night", "last week", "two days ago", "in 2020", "when I was a child"),
            listOf(
                "Ada penanda waktu yang sudah lewat (yesterday, ago, last ...)? Hampir pasti Simple Past.",
                "Buat kartu hafalan untuk 20 verb tidak beraturan paling sering: go, see, eat, take, make, buy, come, get, give, have."
            )
        ),
        grammarTopic(
            "Simple Future", "A2",
            "Subject + will / be going to + Verb-1",
            "Dipakai untuk rencana, janji, atau prediksi masa depan ('will' untuk keputusan spontan/janji, 'going to' untuk rencana).",
            patPlus(
                "Subject + will + V1   |   Subject + am/is/are going to + V1",
                "I will help you with the project." to "Saya akan membantumu mengerjakan proyek itu.",
                "We are going to travel next month." to "Kami akan bepergian bulan depan."
            ),
            patMinus(
                "Subject + will not (won't) + V1   |   am/is/are not going to + V1",
                "She won't come to the party tonight." to "Dia tidak akan datang ke pesta malam ini."
            ),
            patAsk(
                "Will + Subject + V1 ?   |   Am/Is/Are + Subject + going to + V1 ?",
                "Will you join us tomorrow?" to "Apakah kamu akan bergabung dengan kami besok?"
            ),
            listOf(
                "will: keputusan spontan, janji, tawaran, atau prediksi tanpa bukti kuat.",
                "be going to: rencana yang sudah dipikirkan, atau prediksi berdasarkan bukti yang terlihat: Look at those clouds! It is going to rain.",
                "Setelah will selalu verb bentuk dasar untuk semua subjek, tanpa -s."
            ),
            listOf("tomorrow", "next week", "next month", "soon", "in two days", "tonight", "later", "someday"),
            listOf(
                "Spontan? Pakai will. Sudah direncanakan? Pakai going to.",
                "Dalam percakapan, I will disingkat I'll dan will not menjadi won't."
            )
        ),
        grammarTopic(
            "Modal Verbs", "A2",
            "Subject + can/could/must/should + Verb-1",
            "Menyatakan kemampuan (can), izin/sopan (could), kewajiban (must), atau saran (should). Kata kerja setelah modal tidak pakai -s/-ed.",
            patPlus(
                "Subject + can / could / must / should / may + V1",
                "You should drink enough water." to "Kamu sebaiknya minum cukup air.",
                "She can play the piano very well." to "Dia bisa bermain piano dengan sangat baik."
            ),
            patMinus(
                "Subject + modal + not + V1",
                "You mustn't use your phone in the exam." to "Kamu tidak boleh memakai ponsel saat ujian.",
                "He can't swim yet." to "Dia belum bisa berenang."
            ),
            patAsk(
                "Modal + Subject + V1 ?",
                "Can you speak slowly, please?" to "Bisakah kamu berbicara pelan-pelan?",
                "Could I borrow your pen?" to "Bolehkah saya meminjam penamu?"
            ),
            listOf(
                "Setelah modal selalu verb bentuk dasar, tanpa to, -s, atau -ed: She can swim.",
                "can = bisa/boleh (santai), could = lebih sopan atau lampau, may = izin formal.",
                "must = keharusan kuat, should = saran, have to = keharusan karena aturan luar.",
                "mustn't = dilarang; don't have to = tidak wajib. Artinya berbeda!"
            ),
            listOf("can", "could", "may", "might", "must", "should", "would", "ought to"),
            listOf(
                "Meminta dengan sopan: Could you ...? atau Would you mind ...?",
                "Modal tidak punya bentuk -s: He can, bukan He cans."
            )
        ),
        grammarFree(
            "Comparative & Superlative", "A2",
            "adj+er / more adj (lebih) • adj+est / most adj (paling)",
            "Kata sifat pendek umumnya ditambah -er/-est (faster, fastest); kata sifat panjang (2+ suku kata) memakai more/most.",
            listOf(
                patFree(
                    "+", "Comparative (membandingkan dua hal)", "adj + er  /  more + adj  +  than",
                    "This method is faster than the old one." to "Metode ini lebih cepat daripada yang lama.",
                    "This book is more interesting than that one." to "Buku ini lebih menarik daripada yang itu."
                ),
                patFree(
                    "++", "Superlative (paling)", "the + adj + est  /  the most + adj",
                    "It is the most practical solution." to "Itu solusi yang paling praktis.",
                    "She is the tallest student in the class." to "Dia murid paling tinggi di kelas."
                ),
                patFree(
                    "=", "Sama dengan (as ... as)", "as + adj + as",
                    "He is as tall as his father." to "Dia setinggi ayahnya.",
                    "This test is not as difficult as the last one." to "Tes ini tidak sesulit tes yang lalu."
                )
            ),
            listOf(
                "Adjective 1 suku kata: tambah -er/-est (tall, taller, tallest).",
                "Adjective 2+ suku kata: more/most (beautiful, more beautiful, the most beautiful).",
                "Akhiran -y menjadi -ier/-iest (happy, happier, happiest).",
                "Tidak beraturan: good, better, best; bad, worse, worst; far, farther, farthest."
            ),
            listOf("than", "as ... as", "the -est", "the most", "more", "less", "the least"),
            listOf(
                "Dua hal dibandingkan: comparative + than. Tiga hal atau lebih: the + superlative.",
                "less dan the least adalah kebalikan more dan the most: less expensive, the least expensive."
            )
        ),
        // ===================== LEVEL B1 =====================
        grammarTopic(
            "Past Continuous", "B1",
            "Subject + was/were + Verb-ing",
            "Dipakai untuk aktivitas yang sedang berlangsung pada waktu tertentu di masa lalu.",
            patPlus(
                "Subject + was/were + V-ing",
                "They were studying when I called." to "Mereka sedang belajar saat saya menelepon.",
                "He was walking home at eight." to "Dia sedang berjalan pulang jam delapan."
            ),
            patMinus(
                "Subject + was/were + not + V-ing",
                "I wasn't sleeping when the phone rang." to "Saya tidak sedang tidur ketika telepon berdering."
            ),
            patAsk(
                "Was/Were + Subject + V-ing ?",
                "Were you watching TV at that time?" to "Apakah kamu sedang menonton TV saat itu?"
            ),
            listOf(
                "I/he/she/it memakai was; you/we/they memakai were.",
                "Pola klasik: aksi panjang (Past Continuous) disela aksi pendek (Simple Past): I was cooking when he arrived.",
                "Dua aksi berjalan bersamaan: while + Past Continuous. She was reading while he was cooking."
            ),
            listOf("while", "when", "at 8 o'clock yesterday", "all day yesterday", "at that moment", "the whole evening"),
            listOf(
                "while biasanya bertemu Past Continuous; when sering bertemu Simple Past sebagai aksi yang menyela.",
                "Bayangkan film yang sedang diputar, lalu tiba-tiba ada kejadian lain menyela."
            )
        ),
        grammarTopic(
            "Present Perfect", "B1",
            "Subject + have/has + Verb-3 (past participle)",
            "Menghubungkan masa lalu dengan sekarang: pengalaman hidup atau kejadian yang hasilnya masih terasa.",
            patPlus(
                "Subject + have/has + V3",
                "I have practiced English every day." to "Saya sudah berlatih bahasa Inggris setiap hari.",
                "She has arrived at the office." to "Dia sudah tiba di kantor."
            ),
            patMinus(
                "Subject + have/has + not + V3",
                "We haven't finished the report yet." to "Kami belum menyelesaikan laporannya."
            ),
            patAsk(
                "Have/Has + Subject + V3 ?",
                "Have you ever visited Yogyakarta?" to "Pernahkah kamu mengunjungi Yogyakarta?"
            ),
            listOf(
                "I/you/we/they memakai have; he/she/it memakai has.",
                "Jangan dipasangkan dengan waktu lampau yang pasti (yesterday, in 2020): pakai Simple Past.",
                "Dipakai untuk pengalaman hidup (ever/never), hasil yang masih terasa, dan kejadian yang baru selesai (just).",
                "since + titik waktu (since 2020), for + durasi (for three years)."
            ),
            listOf("already", "yet", "just", "ever", "never", "since", "for", "so far", "recently", "lately"),
            listOf(
                "Bandingkan: I lost my key (kejadian selesai) dengan I have lost my key (sekarang belum ketemu).",
                "yet dipakai di kalimat negatif dan tanya; already di kalimat positif."
            )
        ),
        grammarTopic(
            "Future Continuous", "B1",
            "Subject + will be + V-ing",
            "Dipakai untuk aktivitas yang akan sedang berlangsung pada waktu tertentu di masa depan, atau untuk menanyakan rencana secara sopan.",
            patPlus(
                "Subject + will be + V-ing",
                "I will be studying at 8 tonight." to "Saya akan sedang belajar jam 8 malam nanti.",
                "This time tomorrow, we will be flying to Bali." to "Besok jam segini, kami akan sedang terbang ke Bali."
            ),
            patMinus(
                "Subject + will not (won't) be + V-ing",
                "She won't be working next Friday." to "Dia tidak akan sedang bekerja Jumat depan."
            ),
            patAsk(
                "Will + Subject + be + V-ing ?",
                "Will you be using the laptop this evening?" to "Apakah kamu akan memakai laptop sore nanti?"
            ),
            listOf(
                "Fokusnya pada proses yang sedang berjalan di satu titik waktu di masa depan.",
                "Dipakai untuk bertanya rencana orang lain dengan halus, tanpa terdengar memerintah.",
                "Kata kerja diam (know, like, want) tidak dipakai di sini; pakai Simple Future."
            ),
            listOf("this time tomorrow", "at 9 pm tomorrow", "next Monday at 10", "in the next hour", "all day tomorrow", "when you arrive"),
            listOf(
                "Bayangkan jam tertentu di masa depan, lalu tanya: apa yang akan sedang kamu lakukan saat itu?",
                "Pertanyaan Will you be ...? sering terdengar lebih halus untuk menanyakan rencana orang."
            )
        ),
        grammarTopic(
            "Passive Voice", "B1",
            "Subject + to be (sesuai tense) + Verb-3 (+ by agent)",
            "Dipakai ketika pelaku tidak penting atau tidak diketahui, atau ketika yang ditekankan adalah objek atau hasil perbuatan.",
            patPlus(
                "Object + to be + V3 (+ by Subject)",
                "The report is written every Monday." to "Laporannya ditulis setiap hari Senin.",
                "The window was broken by the storm." to "Jendelanya pecah karena badai."
            ),
            patMinus(
                "Subject + to be + not + V3",
                "The homework wasn't finished on time." to "PR itu tidak diselesaikan tepat waktu."
            ),
            patAsk(
                "To be + Subject + V3 ?",
                "Was the package delivered yesterday?" to "Apakah paketnya diantar kemarin?"
            ),
            listOf(
                "Ubah dulu: objek kalimat aktif menjadi subjek kalimat pasif.",
                "Bentuk to be mengikuti tense: is/are (Present), was/were (Past), will be (Future), has/have been (Perfect).",
                "Pelaku (by ...) boleh dihilangkan kalau tidak penting.",
                "Hanya transitive verb (yang punya objek) yang bisa dipasifkan."
            ),
            listOf("by", "is/are + V3", "was/were + V3", "has/have been + V3", "will be + V3"),
            listOf(
                "Aktif: The chef cooks the meal. Pasif: The meal is cooked by the chef.",
                "Ragu? Tulis rumus to be + V3, lalu sesuaikan to be dengan waktunya."
            )
        ),
        grammarTopic(
            "Conditional Type 1 (If 1)", "B1",
            "If + Simple Present, Subject + will + V1",
            "Dipakai untuk kemungkinan yang nyata di masa depan: jika syarat terpenuhi, hasilnya akan terjadi.",
            patPlus(
                "If + Simple Present, Subject + will + V1",
                "If it rains, we will stay at home." to "Jika hujan, kami akan tinggal di rumah.",
                "If you study hard, you will pass the exam." to "Jika kamu belajar giat, kamu akan lulus ujian."
            ),
            patMinus(
                "If + S + do/does not + V1, S + will not (won't) + V1",
                "If you don't hurry, you won't catch the bus." to "Jika kamu tidak bergegas, kamu tidak akan kebagian bus."
            ),
            patAsk(
                "Will + Subject + V1 + if + Subject + Simple Present ?",
                "Will she be angry if I come late?" to "Apakah dia akan marah jika saya datang terlambat?"
            ),
            listOf(
                "Jangan pakai will di klausa if: If it rains (benar), bukan If it will rain.",
                "Urutan boleh dibalik: We will stay at home if it rains (tanpa koma).",
                "Hasilnya boleh memakai modal lain: can, may, must, should.",
                "unless = if ... not: Unless you hurry, you will be late."
            ),
            listOf("if", "unless", "as long as", "provided that", "in case", "when (pasti terjadi)"),
            listOf(
                "Ucapkan sebagai: kalau (sekarang) terjadi, maka nanti akan terjadi.",
                "Koma dipakai saat klausa if berada di depan kalimat."
            )
        ),
        // ===================== LEVEL B2 =====================
        grammarTopic(
            "Present Perfect Continuous", "B2",
            "Subject + have/has + been + V-ing",
            "Dipakai untuk aktivitas yang dimulai di masa lalu dan masih berlangsung sampai sekarang, atau baru berhenti dan hasilnya terlihat.",
            patPlus(
                "Subject + have/has + been + V-ing",
                "I have been learning English for two years." to "Saya sudah belajar bahasa Inggris selama dua tahun.",
                "She has been waiting since morning." to "Dia sudah menunggu sejak pagi."
            ),
            patMinus(
                "Subject + have/has + not + been + V-ing",
                "They haven't been sleeping well lately." to "Belakangan ini mereka tidak tidur nyenyak."
            ),
            patAsk(
                "(WH) + have/has + Subject + been + V-ing ?",
                "How long have you been working here?" to "Sudah berapa lama kamu bekerja di sini?",
                "Have you been exercising regularly?" to "Apakah kamu rutin berolahraga belakangan ini?"
            ),
            listOf(
                "Fokus pada proses dan durasi, bukan hasil akhir.",
                "Present Perfect (I have read three books) menekankan hasil; Continuous (I have been reading) menekankan aktivitasnya.",
                "Kata kerja diam (know, belong) tidak dipakai di sini; pakai Present Perfect."
            ),
            listOf("for", "since", "how long", "all day", "all morning", "lately", "recently"),
            listOf(
                "Ada bukti sekarang (mata merah, baju basah)? Sering memakai bentuk ini: You have been crying.",
                "Pertanyaan How long ...? hampir selalu dijawab dengan for atau since."
            )
        ),
        grammarTopic(
            "Past Perfect", "B2",
            "Subject + had + Verb-3",
            "Dipakai untuk kejadian yang sudah selesai lebih dulu sebelum kejadian lain di masa lalu.",
            patPlus(
                "Subject + had + V3",
                "When I arrived, the class had already started." to "Saat saya tiba, kelasnya sudah mulai.",
                "She had finished her homework before dinner." to "Dia sudah menyelesaikan PR-nya sebelum makan malam."
            ),
            patMinus(
                "Subject + had not (hadn't) + V3",
                "He hadn't eaten anything before the exam." to "Dia belum makan apa pun sebelum ujian."
            ),
            patAsk(
                "Had + Subject + V3 ?",
                "Had you met her before the party?" to "Apakah kamu sudah pernah bertemu dia sebelum pesta?"
            ),
            listOf(
                "Dua kejadian di masa lalu: yang lebih dulu memakai Past Perfect, yang kemudian memakai Simple Past.",
                "had sama untuk semua subjek (I, you, he, they).",
                "Sering dipakai dengan before, after, by the time, already, just."
            ),
            listOf("before", "after", "by the time", "already", "just", "until", "when"),
            listOf(
                "Gambar garis waktu: kejadian A (had + V3), lalu kejadian B (Simple Past).",
                "Kalau urutan sudah jelas dari after/before, Simple Past boleh dipakai dalam percakapan santai."
            )
        ),
        grammarTopic(
            "Conditional Type 2 (If 2)", "B2",
            "If + Simple Past, Subject + would + V1",
            "Dipakai untuk pengandaian yang tidak nyata atau kecil kemungkinannya terjadi di masa kini/mendatang.",
            patPlus(
                "If + Simple Past, Subject + would + V1",
                "If I had more time, I would learn Spanish." to "Seandainya saya punya lebih banyak waktu, saya akan belajar bahasa Spanyol.",
                "If she lived closer, she would visit us often." to "Seandainya dia tinggal lebih dekat, dia akan sering mengunjungi kami."
            ),
            patMinus(
                "If + S + did not + V1, S + would not (wouldn't) + V1",
                "If he didn't work so late, he wouldn't feel so tired." to "Seandainya dia tidak bekerja selarut itu, dia tidak akan selelah ini."
            ),
            patAsk(
                "Would + Subject + V1 + if + Simple Past ?",
                "Would you travel the world if you were rich?" to "Maukah kamu keliling dunia seandainya kamu kaya?"
            ),
            listOf(
                "To be di klausa if boleh memakai were untuk semua subjek: If I were you, I would apologize.",
                "Simple Past di klausa if tidak berarti masa lalu; maknanya pengandaian masa kini.",
                "would boleh diganti could atau might untuk makna yang lebih longgar."
            ),
            listOf("if", "suppose", "imagine", "If I were you", "wish"),
            listOf(
                "If I were you, I would ... adalah pola favorit untuk memberi saran dengan sopan.",
                "Situasi nyata yang mungkin terjadi pakai If 1; pengandaian pakai If 2."
            )
        ),
        grammarFree(
            "Reported Speech", "B2",
            "Subject + reported verb (said/told/asked) + (that) + clause (tense mundur)",
            "Dipakai untuk menyampaikan ulang perkataan orang lain tanpa mengutip langsung; tense biasanya mundur satu langkah.",
            listOf(
                patFree(
                    "+", "Pernyataan (statement)", "said (that) / told + object + (that) + clause (tense mundur)",
                    "She said that she was tired." to "Dia bilang bahwa dia lelah.",
                    "He told me that he had finished the work." to "Dia memberi tahu saya bahwa dia sudah menyelesaikan pekerjaannya."
                ),
                patFree(
                    "?", "Pertanyaan (question)", "asked + if / whether / WH-word + subject + verb",
                    "She asked if I liked coffee." to "Dia bertanya apakah saya suka kopi.",
                    "He asked where I lived." to "Dia bertanya di mana saya tinggal."
                ),
                patFree(
                    "!", "Perintah & permintaan (command)", "told / asked + object + (not) to + V1",
                    "The teacher told us to open the book." to "Guru menyuruh kami membuka buku.",
                    "She asked him not to be late." to "Dia memintanya agar tidak terlambat."
                )
            ),
            listOf(
                "Mundur satu tense: am/is menjadi was, do/does menjadi did, will menjadi would, can menjadi could, have/has menjadi had.",
                "Kata ganti dan keterangan waktu ikut berubah: now menjadi then, today menjadi that day, tomorrow menjadi the next day, yesterday menjadi the day before.",
                "Pertanyaan yang dilaporkan memakai urutan kalimat biasa: He asked where I lived, bukan where did I live.",
                "say tidak langsung diikuti orang; gunakan tell + orang: She told me, atau She said to me."
            ),
            listOf("said", "told", "asked", "explained", "replied", "mentioned", "that", "if / whether"),
            listOf(
                "Fakta umum yang masih benar boleh tidak mundur: She said the earth is round.",
                "Kata that boleh dihilangkan dalam percakapan: She said she was tired."
            )
        ),
        grammarFree(
            "Gerund vs Infinitive", "B2",
            "Verb + V-ing (gerund)   |   Verb + to + V1 (infinitive)",
            "Beberapa kata kerja harus diikuti V-ing, sebagian lain harus diikuti to + V1; ada juga yang bisa keduanya dengan makna berbeda.",
            listOf(
                patFree(
                    "ing", "Diikuti gerund (V-ing)", "enjoy / avoid / finish / mind / suggest + V-ing",
                    "I enjoy reading novels at night." to "Saya senang membaca novel di malam hari.",
                    "She avoids eating fast food." to "Dia menghindari makan makanan cepat saji."
                ),
                patFree(
                    "to", "Diikuti infinitive (to + V1)", "want / need / decide / hope / plan + to + V1",
                    "He decided to study abroad." to "Dia memutuskan untuk kuliah di luar negeri.",
                    "We hope to see you soon." to "Kami berharap segera bertemu denganmu."
                ),
                patFree(
                    "±", "Bisa keduanya, maknanya berbeda", "stop / remember / try + V-ing  vs  + to + V1",
                    "He stopped smoking." to "Dia berhenti merokok.",
                    "He stopped to smoke." to "Dia berhenti (sejenak) untuk merokok."
                )
            ),
            listOf(
                "Gerund: enjoy, avoid, finish, mind, keep, suggest, consider, practice, imagine.",
                "Infinitive: want, need, decide, hope, plan, learn, promise, agree, refuse, would like.",
                "Setelah preposisi selalu gerund: She is good at drawing. Thank you for helping me.",
                "remember to do = ingat untuk melakukan; remember doing = ingat pernah melakukan."
            ),
            listOf("enjoy", "avoid", "finish", "mind", "suggest", "want", "need", "decide", "hope", "plan", "would like", "stop", "remember", "try"),
            listOf(
                "Kata kunci gerund: menikmati, menghindari, menyelesaikan. Kata kunci infinitive: ingin, berencana, memutuskan, berharap.",
                "Hafalkan per kelompok kata kerja, bukan satu per satu."
            )
        ),
        grammarTopic(
            "Conditional Type 3 (If 3)", "B2",
            "If + Past Perfect, Subject + would have + V3",
            "Dipakai untuk menyesali atau membayangkan hal yang berbeda di masa lalu; kejadiannya sudah tidak bisa diubah.",
            patPlus(
                "If + had + V3, Subject + would have + V3",
                "If I had studied harder, I would have passed the test." to "Seandainya dulu saya belajar lebih giat, saya pasti lulus tes itu.",
                "If they had left earlier, they would have caught the train." to "Seandainya mereka berangkat lebih awal, mereka pasti sempat naik kereta."
            ),
            patMinus(
                "If + had not + V3, S + would not have + V3",
                "If she hadn't missed the bus, she wouldn't have been late." to "Seandainya dia tidak ketinggalan bus, dia tidak akan terlambat."
            ),
            patAsk(
                "Would + Subject + have + V3 + if + had + V3 ?",
                "Would you have accepted the job if they had offered more money?" to "Apakah kamu akan menerima pekerjaan itu seandainya mereka menawarkan gaji lebih tinggi?"
            ),
            listOf(
                "Klausa if memakai Past Perfect (had + V3); hasilnya would have + V3.",
                "Fakta yang sebenarnya terjadi adalah kebalikan dari kalimat pengandaian.",
                "would have boleh diganti could have atau might have."
            ),
            listOf("if ... had", "would have", "could have", "might have", "If only", "wish ... had"),
            listOf(
                "Kalimat penyesalan: If only I had listened to you.",
                "Ingat urutan tiga tipe: If 1 (nyata), If 2 (khayal masa kini), If 3 (khayal masa lalu)."
            )
        )
    )
    // <<< GRAMMAR_TOPICS_V2_END

    private fun TripleOrSlang(
        term: String,
        region: String,
        level: String,
        meaning: String,
        exampleEn: String,
        exampleId: String,
        usageNote: String
    ): SlangEntry = SlangEntry(term, region, level, meaning, exampleEn, exampleId, usageNote)
}
