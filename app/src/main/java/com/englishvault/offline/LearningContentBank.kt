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

    val grammarTopics: List<GrammarTopic> = listOf(
        GrammarTopic(
            "Simple Past", "A2",
            "Subject + Verb-2 (past) / did not + Verb-1",
            "Dipakai untuk kejadian yang sudah selesai di waktu lampau (yesterday, last week, two days ago).",
            listOf(
                "I visited the library yesterday." to "Saya mengunjungi perpustakaan kemarin.",
                "She didn't finish the task on time." to "Dia tidak menyelesaikan tugas tepat waktu."
            )
        ),
        GrammarTopic(
            "Past Continuous", "B1",
            "Subject + was/were + Verb-ing",
            "Dipakai untuk aktivitas yang sedang berlangsung pada waktu tertentu di masa lalu.",
            listOf(
                "They were studying when I called." to "Mereka sedang belajar saat saya menelepon.",
                "He was walking home at eight." to "Dia sedang berjalan pulang jam delapan."
            )
        ),
        GrammarTopic(
            "Simple Future", "A2",
            "Subject + will / be going to + Verb-1",
            "Dipakai untuk rencana, janji, atau prediksi masa depan ('will' untuk keputusan spontan/janji, 'going to' untuk rencana).",
            listOf(
                "I will help you with the project." to "Saya akan membantumu mengerjakan proyek itu.",
                "We are going to travel next month." to "Kami akan bepergian bulan depan."
            )
        ),
        GrammarTopic(
            "Present Perfect", "B1",
            "Subject + have/has + Verb-3 (past participle)",
            "Menghubungkan masa lalu dengan sekarang: pengalaman hidup atau kejadian yang hasilnya masih terasa.",
            listOf(
                "I have practiced English every day." to "Saya sudah berlatih bahasa Inggris setiap hari.",
                "She has arrived at the office." to "Dia sudah tiba di kantor."
            )
        ),
        GrammarTopic(
            "Artikel: a / an / the", "A1",
            "a (bunyi konsonan) • an (bunyi vokal) • the (spesifik)",
            "Gunakan 'a' sebelum bunyi konsonan, 'an' sebelum bunyi vokal (bukan sekadar huruf), dan 'the' untuk benda yang sudah jelas/unik.",
            listOf(
                "She bought an apple and a notebook." to "Dia membeli sebuah apel dan sebuah buku catatan.",
                "Please close the door." to "Tolong tutup pintunya."
            )
        ),
        GrammarTopic(
            "Modal Verbs", "A2",
            "Subject + can/could/must/should + Verb-1",
            "Menyatakan kemampuan (can), izin/sopan (could), kewajiban (must), atau saran (should). Kata kerja setelah modal tidak pakai -s/-ed.",
            listOf(
                "You should drink enough water." to "Kamu sebaiknya minum cukup air.",
                "Can you speak slowly, please?" to "Bisakah kamu berbicara pelan-pelan?"
            )
        ),
        GrammarTopic(
            "Comparative & Superlative", "A2",
            "adj+er / more adj (lebih) • adj+est / most adj (paling)",
            "Kata sifat pendek umumnya ditambah -er/-est (faster, fastest); kata sifat panjang (2+ suku kata) memakai more/most.",
            listOf(
                "This method is faster than the old one." to "Metode ini lebih cepat daripada yang lama.",
                "It is the most practical solution." to "Itu solusi yang paling praktis."
            )
        ),
        GrammarTopic(
            "Preposisi: in / on / at", "A1",
            "in (bulan/tahun/ruang) • on (hari/tanggal/permukaan) • at (jam/titik spesifik)",
            "Aturan cepat waktu & tempat: 'at' untuk jam tepat, 'on' untuk hari/tanggal, 'in' untuk bulan/tahun/periode panjang.",
            listOf(
                "We have class on Monday at nine." to "Kami ada kelas pada hari Senin jam sembilan.",
                "The key is in the drawer." to "Kuncinya ada di dalam laci."
            )
        ),
        GrammarTopic(
            "Kata Tanya (Wh-)", "A1",
            "What / Where / When / Who / Why / How + Auxiliary + Subject + Verb",
            "Digunakan untuk menggali informasi spesifik: apa (what), di mana (where), kapan (when), siapa (who), mengapa (why), bagaimana (how).",
            listOf(
                "Where do you practice speaking?" to "Di mana kamu berlatih berbicara?",
                "Why did you choose this topic?" to "Mengapa kamu memilih topik ini?"
            )
        )
    )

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
