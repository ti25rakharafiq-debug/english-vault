#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Generator dataset dialog Video Call EnglishVault.
Output: TSV 6 kolom  TYPE <tab> TOPIC <tab> TAG <tab> EN <tab> ID <tab> HINT
Pemakaian: python3 tools/gen_videocall_pack.py [path_output]
"""
import sys, os

OUT = sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets/videocall_dialogue_pack.tsv"
MIN_NODES = 10000

GREETINGS = [
    ("Hi there! Your elephant friend is calling. ", "Hai! Teman gajahmu menelepon. "),
    ("Hello, my friend! I'm so happy you picked up. ", "Halo, temanku! Aku senang kamu mengangkat telepon. "),
    ("Hey! It's me, your elephant buddy. ", "Hei! Ini aku, sahabat gajahmu. "),
    ("Good to see you! Let's practice English together. ", "Senang melihatmu! Ayo berlatih bahasa Inggris bersama. "),
    ("Trumpet trumpet! I'm calling you for a chat. ", "Terompet! Aku menelepon untuk ngobrol. "),
    ("Hi hi! Ready for a quick English talk? ", "Hai hai! Siap ngobrol bahasa Inggris sebentar? "),
]
GEN_PREFIX = [
    ("Let's talk more. ", "Ayo ngobrol lagi. "),
    ("Okay, here is another question. ", "Oke, ini pertanyaan lainnya. "),
]
UNIVERSAL_ASK = [
    ("Tell me more about {e}. Why did you mention it?", "Ceritakan lebih banyak tentang {i}. Kenapa kamu menyebutkannya?"),
    ("How do you feel about {e}? Please explain.", "Bagaimana perasaanmu tentang {i}? Tolong jelaskan."),
    ("What will you do with {e} next week?", "Apa yang akan kamu lakukan dengan {i} minggu depan?"),
]
HINTS = [
    "I think {e} is important to me because it makes me happy.",
    "Yesterday I talked about {e} with my friend.",
    "Next week I want to try something new with {e}.",
    "To me, {e} is interesting because it is different.",
]
SELF_FRAMES = [
    ("Me? I really like {e}! It makes my trunk wiggle with joy.", "Aku? Aku suka sekali {i}! Itu membuat belalaiku bergoyang gembira."),
    ("My favorite thing is {e}. What about you?", "Hal favoritku adalah {i}. Bagaimana denganmu?"),
    ("I think {e} is great! I talk about it with my elephant friends every day.", "Menurutku {i} itu hebat! Aku membicarakannya dengan teman-teman gajahku setiap hari."),
]
R = {
    ("pref", "pos"): [("Awesome! I can tell you really love {e}.", "Keren! Aku bisa merasakan kamu sangat suka {i}."),
                      ("Nice choice! {e} is such a great thing to enjoy.", "Pilihan bagus! {i} memang menyenangkan untuk dinikmati.")],
    ("pref", "neu"): [("I see, {e} sounds interesting to you.", "Oh begitu, {i} terdengar menarik bagimu."),
                      ("Okay, so {e} is on your list. Got it!", "Oke, jadi {i} ada di daftarmu. Paham!")],
    ("pref", "neg"): [("Oh, so {e} is not your favorite. That's okay!", "Oh, jadi {i} bukan favoritmu. Tidak apa-apa!"),
                      ("Hmm, not everyone likes {e}, and that's fine.", "Hmm, tidak semua orang suka {i}, dan itu tidak masalah.")],
    ("past", "pos"): [("Wow, that sounds like a wonderful time with {e}!", "Wow, kedengarannya waktu yang menyenangkan dengan {i}!"),
                      ("I'm so glad your experience with {e} was good!", "Aku senang pengalamanmu dengan {i} menyenangkan!")],
    ("past", "neu"): [("Okay, so that happened with {e}. Thanks for sharing!", "Oke, jadi itu terjadi dengan {i}. Terima kasih sudah berbagi!"),
                      ("I see, thanks for telling me about {e}.", "Oh begitu, terima kasih sudah bercerita tentang {i}.")],
    ("past", "neg"): [("Oh no, that sounds rough with {e}. I'm sorry to hear that.", "Aduh, kedengarannya berat dengan {i}. Aku turut menyesal."),
                      ("That must have been hard with {e}. I hear you.", "Itu pasti sulit dengan {i}. Aku mengerti.")],
    ("plan", "pos"): [("That sounds like a great plan for {e}!", "Kedengarannya rencana yang bagus untuk {i}!"),
                      ("I'm excited for you! {e} will be fun.", "Aku ikut senang! {i} pasti seru.")],
    ("plan", "neu"): [("Okay, a plan about {e}. Sounds good!", "Oke, rencana tentang {i}. Kedengarannya bagus!"),
                      ("I see, you will do something with {e}. Nice.", "Oh begitu, kamu akan melakukan sesuatu dengan {i}. Bagus.")],
    ("plan", "neg"): [("Hmm, are you worried about {e}? I hope it goes well!", "Hmm, apakah kamu khawatir soal {i}? Semoga lancar!"),
                      ("That plan with {e} sounds stressful, but you can do it!", "Rencana dengan {i} terdengar melelahkan, tapi kamu pasti bisa!")],
    ("reason", "pos"): [("That's a lovely reason to enjoy {e}!", "Itu alasan yang indah untuk menikmati {i}!"),
                        ("Great point! That explains why {e} makes you happy.", "Bagus sekali! Itu menjelaskan kenapa {i} membuatmu bahagia.")],
    ("reason", "neu"): [("That makes sense. Thanks for explaining {e}!", "Masuk akal. Terima kasih sudah menjelaskan {i}!"),
                        ("I understand your reason about {e}.", "Aku paham alasanmu tentang {i}.")],
    ("reason", "neg"): [("I understand why {e} bothers you.", "Aku paham kenapa {i} mengganggumu."),
                        ("Okay, that's a fair reason to dislike {e}.", "Oke, itu alasan yang wajar untuk tidak menyukai {i}.")],
    ("desc", "pos"): [("Nice description! {e} sounds really good.", "Deskripsi yang bagus! {i} terdengar sangat menyenangkan."),
                      ("That's lovely! You made {e} sound great.", "Indah sekali! Kamu membuat {i} terdengar hebat.")],
    ("desc", "neu"): [("Interesting! I can imagine {e} now.", "Menarik! Sekarang aku bisa membayangkan {i}."),
                      ("Got it! Thanks for describing {e}.", "Paham! Terima kasih sudah menjelaskan {i}.")],
    ("desc", "neg"): [("Hmm, {e} sounds a bit difficult.", "Hmm, {i} terdengar agak sulit."),
                      ("I see, {e} doesn't sound great to you.", "Oh begitu, {i} tidak terdengar menyenangkan bagimu.")],
}

# ----------------------------------------------------------------------------------------------
# Topik: key, emoji, label EN, label ID, pertanyaan dasar (en, id, hint), frame entitas (en, id), entitas "en=id;..."
# ----------------------------------------------------------------------------------------------
TOPICS = [
    dict(key="food", emoji="🍜", en="Food", id="Makanan",
         q=[("What did you eat today? Tell me about your meal.", "Kamu makan apa hari ini? Ceritakan makananmu.", "Today I ate fried rice for lunch."),
            ("What is your favorite food, and why do you like it?", "Apa makanan favoritmu, dan kenapa kamu suka?", "My favorite food is noodles because they are tasty."),
            ("Do you like cooking? What can you cook?", "Apakah kamu suka memasak? Apa yang bisa kamu masak?", "I can cook eggs and fried rice."),
            ("Where do you usually eat with your friends?", "Di mana biasanya kamu makan bersama teman?", "We usually eat at a small cafe near campus.")],
         a=[("What do you like most about {e}?", "Apa yang paling kamu suka dari {i}?"),
            ("When did you have {e} for the first time?", "Kapan pertama kali kamu mencicipi {i}?"),
            ("Can you describe the taste of {e}?", "Bisakah kamu menggambarkan rasa {i}?"),
            ("Do you prefer to have {e} at home or in a restaurant?", "Kamu lebih suka menikmati {i} di rumah atau di restoran?")],
         ents="pizza=pizza;fried rice=nasi goreng;noodle|noodles=mie;chicken=ayam;burger=burger;sushi=sushi;pasta=pasta;soup=sup;salad=salad;steak=steak;"
              "ice cream=es krim;chocolate=cokelat;coffee=kopi;tea=teh;milk=susu;juice=jus;cake=kue;bread=roti;egg=telur;fish=ikan;satay=sate;meatball=bakso;"
              "fruit=buah;banana=pisang;mango=mangga;sandwich=sandwich;pancake=panekuk;cheese=keju;spicy food=makanan pedas;snack=camilan"),
    dict(key="hobby", emoji="🎨", en="Hobbies", id="Hobi",
         q=[("What do you do in your free time?", "Apa yang kamu lakukan di waktu luang?", "In my free time I like to read comics."),
            ("Do you have a hobby that makes you happy?", "Apakah kamu punya hobi yang membuatmu bahagia?", "Yes, my hobby is drawing because it makes me calm."),
            ("What new hobby do you want to try?", "Hobi baru apa yang ingin kamu coba?", "I want to try photography next month."),
            ("Who taught you your favorite hobby?", "Siapa yang mengajarimu hobi favoritmu?", "My brother taught me to play chess.")],
         a=[("How did you get interested in {e}?", "Bagaimana kamu bisa tertarik pada {i}?"),
            ("How often do you spend time on {e}?", "Seberapa sering kamu meluangkan waktu untuk {i}?"),
            ("What is the hardest part of {e} for you?", "Apa bagian tersulit dari {i} bagimu?"),
            ("Would you teach {e} to your best friend?", "Maukah kamu mengajarkan {i} kepada sahabatmu?")],
         ents="reading=membaca;drawing=menggambar;painting=melukis;singing=bernyanyi;dancing=menari;cooking=memasak;gardening=berkebun;fishing=memancing;"
              "photography=fotografi;writing=menulis;cycling=bersepeda;hiking=mendaki;camping=berkemah;swimming=berenang;running=berlari;yoga=yoga;"
              "knitting=merajut;chess=catur;magic tricks|magic=sulap;origami=origami;baking=memanggang kue;badminton=bulu tangkis;football|soccer=sepak bola;"
              "basketball=bola basket;volleyball=bola voli;skateboarding=bermain skateboard;collecting=mengoleksi;podcast=podcast;blogging=ngeblog;traveling by bike=gowes"),
    dict(key="school", emoji="🎓", en="School & Campus", id="Sekolah & Kampus",
         q=[("How was your day at school or campus?", "Bagaimana harimu di sekolah atau kampus?", "My day was busy but fun. I had two classes."),
            ("What is your favorite subject, and why?", "Apa pelajaran favoritmu, dan kenapa?", "My favorite subject is English because it is useful."),
            ("Do you have any assignments or exams this week?", "Apakah kamu punya tugas atau ujian minggu ini?", "I have a presentation on Friday and a quiz tomorrow."),
            ("What do you want to become in the future?", "Kamu ingin jadi apa di masa depan?", "I want to become a software engineer.")],
         a=[("How do you feel about {e} these days?", "Bagaimana perasaanmu tentang {i} akhir-akhir ini?"),
            ("What was your best experience with {e}?", "Apa pengalaman terbaikmu dengan {i}?"),
            ("What would make {e} easier for you?", "Apa yang bisa membuat {i} lebih mudah bagimu?"),
            ("Do your friends talk about {e} a lot?", "Apakah teman-temanmu sering membicarakan {i}?")],
         ents="homework=PR;exam=ujian;teacher=guru;lecturer=dosen;classmate=teman sekelas;library=perpustakaan;assignment=tugas;presentation=presentasi;"
              "deadline=tenggat waktu;scholarship=beasiswa;math|mathematics=matematika;history=sejarah;biology=biologi;physics=fisika;chemistry=kimia;"
              "english class=kelas bahasa Inggris;thesis=skripsi;internship=magang;seminar=seminar;group project=proyek kelompok;notebook=buku catatan;"
              "campus=kampus;dormitory=asrama;lecture=kuliah;quiz=kuis;grade=nilai;uniform=seragam;canteen=kantin;graduation=wisuda;study group=kelompok belajar"),
    dict(key="travel", emoji="✈️", en="Travel", id="Perjalanan",
         q=[("Where was the best place you ever visited?", "Di mana tempat terbaik yang pernah kamu kunjungi?", "The best place I visited was Bali. The beach was beautiful."),
            ("Where do you want to travel next, and why?", "Ke mana kamu ingin bepergian berikutnya, dan kenapa?", "I want to visit Japan because I love the culture."),
            ("Do you prefer the beach or the mountains?", "Kamu lebih suka pantai atau gunung?", "I prefer the mountains because the air is fresh."),
            ("What do you always pack in your bag when you travel?", "Apa yang selalu kamu bawa di tas saat bepergian?", "I always pack my phone charger and a jacket.")],
         a=[("What was special about {e} for you?", "Apa yang istimewa tentang {i} bagimu?"),
            ("Would you experience {e} again? Why or why not?", "Maukah kamu merasakan {i} lagi? Kenapa atau kenapa tidak?"),
            ("Who would you invite to enjoy {e} with you?", "Siapa yang akan kamu ajak menikmati {i}?"),
            ("What is one tip you can give me about {e}?", "Apa satu tips yang bisa kamu berikan tentang {i}?")],
         ents="beach=pantai;mountain=gunung;airport=bandara;hotel=hotel;train=kereta;airplane|plane=pesawat;passport=paspor;suitcase=koper;bali=Bali;jakarta=Jakarta;"
              "japan=Jepang;korea=Korea;singapore=Singapura;paris=Paris;london=London;europe=Eropa;island=pulau;waterfall=air terjun;temple=candi;museum=museum;"
              "road trip=perjalanan darat;tour guide=pemandu wisata;souvenir=oleh-oleh;backpacking=backpacking;sunset=matahari terbenam;ticket=tiket;map=peta;"
              "holiday|vacation=liburan;village=desa;city=kota"),
    dict(key="shopping", emoji="🛍️", en="Shopping", id="Belanja",
         q=[("What was the last thing you bought?", "Apa barang terakhir yang kamu beli?", "The last thing I bought was a new pair of shoes."),
            ("Do you prefer shopping online or in a store?", "Kamu lebih suka belanja online atau di toko?", "I prefer shopping online because it is easier."),
            ("How do you save money when you shop?", "Bagaimana caramu berhemat saat belanja?", "I wait for discounts and compare prices."),
            ("What gift would you buy for your best friend?", "Hadiah apa yang akan kamu beli untuk sahabatmu?", "I would buy a book because he loves reading.")],
         a=[("How much would you pay for {e}?", "Berapa harga yang mau kamu bayar untuk {i}?"),
            ("Where do you usually find {e}?", "Di mana biasanya kamu menemukan {i}?"),
            ("What do you look for when you choose {e}?", "Apa yang kamu cari saat memilih {i}?"),
            ("Did you ever regret buying {e}?", "Pernahkah kamu menyesal membeli {i}?")],
         ents="clothes=pakaian;shoes=sepatu;bag=tas;shirt=kemeja;dress=gaun;jeans=jeans;jacket=jaket;hat=topi;watch=jam tangan;phone case=casing ponsel;"
              "supermarket=supermarket;mall=mal;market=pasar;discount=diskon;sale=obral;cashier=kasir;receipt=struk;online shop=toko online;delivery=pengiriman;"
              "price=harga;cash=uang tunai;credit card=kartu kredit;gift=hadiah;perfume=parfum;sunglasses=kacamata hitam;backpack=ransel;sneakers=sneakers;"
              "groceries=belanjaan;cart=keranjang;wallet=dompet"),
    dict(key="movies", emoji="🎬", en="Movies & Series", id="Film & Serial",
         q=[("What was the last movie or series you watched?", "Apa film atau serial terakhir yang kamu tonton?", "The last movie I watched was a funny comedy."),
            ("What kind of movies do you like the most?", "Film seperti apa yang paling kamu suka?", "I like action movies because they are exciting."),
            ("Who is your favorite actor or character?", "Siapa aktor atau karakter favoritmu?", "My favorite character is a brave superhero."),
            ("Would you rather watch at the cinema or at home?", "Kamu lebih suka menonton di bioskop atau di rumah?", "I would rather watch at home with snacks.")],
         a=[("What did you think about {e} the first time?", "Apa pendapatmu tentang {i} saat pertama kali?"),
            ("Can you tell me about {e} in two sentences?", "Bisakah kamu ceritakan tentang {i} dalam dua kalimat?"),
            ("Would you recommend {e} to your friends?", "Apakah kamu akan merekomendasikan {i} kepada teman-temanmu?"),
            ("What is the best part of {e}?", "Apa bagian terbaik dari {i}?")],
         ents="movie|film=film;series=serial;actor=aktor;actress=aktris;cinema=bioskop;popcorn=popcorn;comedy=komedi;horror=horor;romance=romantis;action=aksi;"
              "cartoon=kartun;anime=anime;drama=drama;documentary=dokumenter;superhero=superhero;ending=akhir cerita;trailer=trailer;subtitle=subtitle;"
              "netflix=Netflix;youtube=YouTube;tiktok=TikTok;director=sutradara;soundtrack=lagu tema;sequel=sekuel;thriller=thriller;fantasy=fantasi;"
              "character=karakter;plot=alur cerita;episode=episode;animation=animasi"),
    dict(key="games", emoji="🎮", en="Games", id="Game",
         q=[("What game are you playing these days?", "Game apa yang sedang kamu mainkan akhir-akhir ini?", "These days I am playing a racing game on my phone."),
            ("Do you play games alone or with friends?", "Kamu main game sendiri atau bersama teman?", "I play with my friends every weekend."),
            ("What was your most exciting game moment?", "Apa momen game paling seru bagimu?", "I won a hard match at the last second."),
            ("Can games help people learn English?", "Bisakah game membantu orang belajar bahasa Inggris?", "Yes, because we read and listen to English in games.")],
         a=[("What makes {e} fun for you?", "Apa yang membuat {i} seru bagimu?"),
            ("How long do you usually spend on {e}?", "Berapa lama biasanya kamu menghabiskan waktu untuk {i}?"),
            ("What is your best strategy for {e}?", "Apa strategi terbaikmu untuk {i}?"),
            ("Who is better at {e}, you or your friends?", "Siapa yang lebih jago dalam {i}, kamu atau temanmu?")],
         ents="minecraft=Minecraft;mobile legends=Mobile Legends;free fire=Free Fire;pubg=PUBG;roblox=Roblox;fortnite=Fortnite;puzzle=teka-teki;console=konsol;"
              "controller=stik game;level up=naik level;final boss=bos terakhir;teammate=rekan satu tim;ranked match=pertandingan ranked;streamer=streamer;gamer=gamer;"
              "adventure game=game petualangan;racing game=game balap;board game=permainan papan;card game=permainan kartu;multiplayer=multipemain;"
              "high score=skor tertinggi;skin=skin;quest=misi;dungeon=dungeon;sword=pedang;lag=lag;server=server;emulator=emulator;tournament=turnamen;achievement=pencapaian"),
    dict(key="daily", emoji="🌧️", en="Daily Life Problems", id="Masalah Sehari-hari",
         q=[("What was the most annoying thing that happened to you this week?", "Apa hal paling menyebalkan yang terjadi padamu minggu ini?", "This week my phone battery died during an important call."),
            ("How do you feel when you are stressed? What do you do?", "Bagaimana perasaanmu saat stres? Apa yang kamu lakukan?", "When I am stressed I listen to music and take a walk."),
            ("What is your morning routine like?", "Seperti apa rutinitas pagimu?", "I wake up at six, take a shower, and have breakfast."),
            ("How do you solve a problem when nobody can help you?", "Bagaimana kamu menyelesaikan masalah saat tidak ada yang bisa membantu?", "I stay calm and search for a solution online.")],
         a=[("How did {e} affect your day?", "Bagaimana {i} memengaruhi harimu?"),
            ("What did you do to deal with {e}?", "Apa yang kamu lakukan untuk mengatasi {i}?"),
            ("Does {e} happen to you often?", "Apakah {i} sering terjadi padamu?"),
            ("What advice would you give a friend about {e}?", "Nasihat apa yang akan kamu berikan kepada teman tentang {i}?")],
         ents="traffic jam|traffic=macet;rain=hujan;flood=banjir;alarm=alarm;wifi=wifi;battery=baterai;power outage=mati listrik;noisy neighbor=tetangga berisik;"
              "stress=stres;money problem=masalah uang;broken phone=ponsel rusak;lost wallet=dompet hilang;laundry=cucian;chores=pekerjaan rumah;rent=sewa;bills=tagihan;"
              "queue=antrean;crowd=keramaian;procrastination=menunda-nunda;flat tire=ban bocor;missed bus=ketinggalan bus;oversleeping=kesiangan;toothache=sakit gigi;"
              "homesick=rindu rumah;argument=pertengkaran;morning routine=rutinitas pagi;headache=sakit kepala;insomnia=susah tidur;lost keys=kunci hilang;bad weather=cuaca buruk"),
    dict(key="slang", emoji="💬", en="Slang & Fun Words", id="Slang & Kata Gaul",
         q=[("Do you know any English slang? Tell me your favorite one!", "Apakah kamu tahu slang bahasa Inggris? Sebutkan favoritmu!", "My favorite slang is chill. It means relax."),
            ("How do you say that something is really cool in English?", "Bagaimana cara bilang sesuatu itu keren banget dalam bahasa Inggris?", "I can say it is awesome or it is lit."),
            ("What slang do you and your friends use every day?", "Slang apa yang kamu dan temanmu pakai setiap hari?", "We say bro and bestie all the time."),
            ("When is it good to use slang, and when is it not?", "Kapan boleh memakai slang, dan kapan tidak?", "Slang is fine with friends, but not in a job interview.")],
         a=[("Can you use {e} in a full sentence for me?", "Bisakah kamu memakai {i} dalam satu kalimat lengkap?"),
            ("When would you say {e} to your friends?", "Kapan kamu akan mengatakan {i} kepada temanmu?"),
            ("Is {e} polite, or only for close friends?", "Apakah {i} sopan, atau hanya untuk teman dekat?"),
            ("Where did you first hear {e}?", "Di mana pertama kali kamu mendengar {i}?")],
         ents="cool=keren;awesome=luar biasa;lit=seru banget;no cap=serius;vibe=suasana;chill=santai;bro=bro;dude=bro;bestie=sahabat;slay=keren banget;flex=pamer;salty=kesal;"
              "ghosting=menghilang tiba-tiba;crush=gebetan;cringe=memalukan;fomo=takut ketinggalan;goat=terhebat sepanjang masa;lowkey=diam-diam;highkey=terang-terangan;"
              "sus=mencurigakan;mood=suasana hati;bruh=astaga;legit=beneran;yeet=lempar;hype=heboh;basic=biasa saja;hangry=lapar dan marah;binge=maraton;squad=geng;fam=keluarga"),
    dict(key="family", emoji="👨‍👩‍👧", en="Family & Friends", id="Keluarga & Teman",
         q=[("Tell me about your family. Who lives with you?", "Ceritakan tentang keluargamu. Siapa yang tinggal bersamamu?", "I live with my parents and my little sister."),
            ("Who is your best friend, and what are they like?", "Siapa sahabatmu, dan seperti apa dia?", "My best friend is funny and very kind."),
            ("What do you usually do with your family on weekends?", "Apa yang biasanya kamu lakukan bersama keluarga di akhir pekan?", "We usually eat together and watch a movie."),
            ("Who do you miss the most right now?", "Siapa yang paling kamu rindukan sekarang?", "I miss my grandmother because she cooks well.")],
         a=[("What is your best memory with {e}?", "Apa kenangan terbaikmu dengan {i}?"),
            ("How would you describe {e} in three words?", "Bagaimana kamu menggambarkan {i} dalam tiga kata?"),
            ("Why is {e} important to you?", "Kenapa {i} penting bagimu?"),
            ("Can you tell me a funny story about {e}?", "Bisakah kamu ceritakan kisah lucu tentang {i}?")],
         ents="mother|mom=ibu;father|dad=ayah;sister=saudari;brother=saudara laki-laki;grandmother=nenek;grandfather=kakek;cousin=sepupu;uncle=paman;aunt=bibi;"
              "best friend=sahabat;neighbor=tetangga;roommate=teman sekamar;boyfriend=pacar laki-laki;girlfriend=pacar perempuan;husband=suami;wife=istri;baby=bayi;"
              "parents=orang tua;family dinner=makan malam keluarga;birthday=ulang tahun;wedding=pernikahan;reunion=reuni;pet=hewan peliharaan;cat=kucing;dog=anjing;"
              "hometown=kampung halaman;childhood=masa kecil;friendship=persahabatan;party=pesta;family=keluarga"),
    dict(key="health", emoji="💪", en="Health & Sport", id="Kesehatan & Olahraga",
         q=[("How do you stay healthy? Do you exercise?", "Bagaimana kamu menjaga kesehatan? Apakah kamu berolahraga?", "I stay healthy by walking and drinking water."),
            ("How many hours do you sleep every night?", "Berapa jam kamu tidur setiap malam?", "I usually sleep about seven hours."),
            ("What sport do you like to play or watch?", "Olahraga apa yang kamu suka mainkan atau tonton?", "I like to play badminton with my friends."),
            ("What is one healthy habit you want to start?", "Kebiasaan sehat apa yang ingin kamu mulai?", "I want to start jogging every morning.")],
         a=[("How does {e} make you feel?", "Bagaimana {i} membuatmu merasa?"),
            ("How often do you think about {e}?", "Seberapa sering kamu memikirkan {i}?"),
            ("What is one tip you have about {e}?", "Apa satu tips yang kamu punya tentang {i}?"),
            ("Would you like to improve something about {e}?", "Apakah kamu ingin memperbaiki sesuatu tentang {i}?")],
         ents="gym=gym;exercise=olahraga;jogging=jogging;vitamins=vitamin;doctor=dokter;medicine=obat;sleep=tidur;diet=diet;water=air putih;breakfast=sarapan;"
              "stretching=peregangan;push-up|push up=push-up;meditation=meditasi;fever=demam;cough=batuk;flu=flu;dentist=dokter gigi;hospital=rumah sakit;healthy food=makanan sehat;"
              "weight=berat badan;muscle=otot;marathon=maraton;tennis=tenis;table tennis=tenis meja;martial arts=bela diri;stamina=stamina;energy=energi;sunscreen=tabir surya;"
              "walking=jalan kaki;fitness=kebugaran"),
    dict(key="tech", emoji="💻", en="Tech & Work", id="Teknologi & Pekerjaan",
         q=[("What do you use your phone for the most?", "Untuk apa kamu paling sering memakai ponselmu?", "I use my phone for chatting and learning English."),
            ("Do you want to work in an office or from home?", "Kamu mau bekerja di kantor atau dari rumah?", "I want to work from home because it is comfortable."),
            ("What is your dream job, and why?", "Apa pekerjaan impianmu, dan kenapa?", "My dream job is app developer because I love technology."),
            ("How can technology make your life easier?", "Bagaimana teknologi bisa membuat hidupmu lebih mudah?", "Technology helps me study and talk to friends.")],
         a=[("How do you use {e} in your daily life?", "Bagaimana kamu memakai {i} dalam kehidupan sehari-harimu?"),
            ("What problem does {e} solve for you?", "Masalah apa yang diselesaikan {i} untukmu?"),
            ("What do you like or dislike about {e}?", "Apa yang kamu suka atau tidak suka tentang {i}?"),
            ("Do you think {e} will change in the future?", "Menurutmu apakah {i} akan berubah di masa depan?")],
         ents="laptop=laptop;smartphone|phone=ponsel;internet=internet;app|application=aplikasi;website=situs web;email=email;password=kata sandi;social media=media sosial;"
              "instagram=Instagram;whatsapp=WhatsApp;coding|programming=pemrograman;programmer=programmer;artificial intelligence|ai=kecerdasan buatan;robot=robot;camera=kamera;"
              "headphones=headphone;keyboard=papan ketik;charger=pengisi daya;update=pembaruan;software=perangkat lunak;office=kantor;boss=atasan;meeting=rapat;salary=gaji;"
              "job interview=wawancara kerja;career=karier;colleague=rekan kerja;project=proyek;startup=startup;freelance=freelance"),
    dict(key="music", emoji="🎵", en="Music", id="Musik",
         q=[("What kind of music do you listen to the most?", "Musik apa yang paling sering kamu dengarkan?", "I listen to pop music when I study."),
            ("Who is your favorite singer or band?", "Siapa penyanyi atau band favoritmu?", "My favorite band plays soft rock."),
            ("Can you sing or play an instrument?", "Apakah kamu bisa bernyanyi atau memainkan alat musik?", "I can play a little guitar."),
            ("What song makes you feel happy right away?", "Lagu apa yang langsung membuatmu bahagia?", "A fast pop song makes me happy right away.")],
         a=[("What do you feel when you hear {e}?", "Apa yang kamu rasakan saat mendengar {i}?"),
            ("When do you usually enjoy {e}?", "Kapan biasanya kamu menikmati {i}?"),
            ("Can you recommend something about {e} to me?", "Bisakah kamu merekomendasikan sesuatu tentang {i} kepadaku?"),
            ("What memory does {e} bring back to you?", "Kenangan apa yang dibawa {i} kembali padamu?")],
         ents="song=lagu;singer=penyanyi;band=band;concert=konser;guitar=gitar;piano=piano;drums=drum;violin=biola;lyrics=lirik;playlist=daftar putar;spotify=Spotify;"
              "pop music|pop=musik pop;rock music|rock=musik rock;jazz=jazz;dangdut=dangdut;k-pop|kpop=K-pop;hip hop=hip hop;rap=rap;karaoke=karaoke;album=album;melody=melodi;"
              "rhythm=ritme;choir=paduan suara;dj=DJ;music festival=festival musik;ballad=balada;acoustic=akustik;cover song=lagu cover;ukulele=ukulele;radio=radio"),
]

SETS = {
    "POS": "good great awesome amazing love loved like liked enjoy enjoyed happy fun funny delicious tasty wonderful nice beautiful cool excellent fantastic best favorite favourite perfect super sweet exciting interesting excited glad proud lucky easy fresh brilliant lovely yummy relaxing cute helpful kind",
    "NEG": "bad terrible awful hate hated dislike boring sad angry annoying annoyed tired hard difficult worst horrible sick stress stressed stressful problem problems broken expensive lonely scared afraid worried nervous late lost failed fail hurts hurt pain cry cried disgusting rude noisy bored confused upset",
    "BAD": "fuck fucking fucker shit bullshit bitch asshole bastard dick damn crap wtf stfu idiot stupid dumb moron jerk",
    "WEIRD": "poop poo fart farts toilet butt booger boogers pee underwear armpit snot burp burps",
    "FANTASY": "alien aliens ufo martian dinosaur dinosaurs unicorn unicorns vampire vampires ghost ghosts zombie zombies monster monsters goblin wizard witch spaceship",
    "IDW": "yang dan saya aku kamu tidak nggak enggak gak ke dari untuk dengan ini itu ada apa kenapa bagaimana karena sudah belum akan mau suka makan minum pergi juga lagi banget sih dong deh kok aja bisa jadi tapi atau kalau kita mereka dia punya hari besok kemarin nanti sekarang rumah teman kamu sama",
    "STOP": "a an the and or but so if then than that this these those i you he she it we they me my your his her its our their am is are was were be been being do does did have has had will would can could should may might must to of in on at for with from by about into over after before as not no yes just very too really also there here what when where who why how which because some any much many more most lot lots dont don't doesn't didn't isn't wasn't can't",
    "GREET": "hello hi hey hola yo morning afternoon evening good",
    "INTERJ": "hmm hmmm mmm shh psst brr grr pfft tsk",
}


def clean(s):
    return s.replace("\t", " ").replace("\r", " ").replace("\n", " ").strip()


def cap(s):
    return s[:1].upper() + s[1:] if s else s


def fill(t, e, i):
    return cap(t.replace("{e}", e).replace("{i}", i))


def parse_ents(s):
    out = []
    for chunk in s.split(";"):
        chunk = chunk.strip()
        if not chunk:
            continue
        forms, idn = chunk.split("=", 1)
        fl = [f.strip() for f in forms.split("|") if f.strip()]
        display = fl[0]
        out.append((display.lower(), display, idn.strip(), [f.lower() for f in fl[1:]]))
    return out


def main():
    rows = []
    counts = {"OPEN": 0, "GEN": 0, "ASK": 0, "REACT": 0, "SELF": 0}
    seen_keys = set()
    seen_alias = set()
    path_total = 0

    def add(kind, topic, tag, en, idn, hint=""):
        rows.append("\t".join([kind, topic, clean(tag), clean(en), clean(idn), clean(hint)]))
        if kind in counts:
            counts[kind] += 1

    rows.append("# EnglishVault Video Call dialogue pack (dibangkitkan otomatis oleh tools/gen_videocall_pack.py)")
    rows.append("# TYPE\tTOPIC\tTAG\tEN\tID\tHINT")

    for t in TOPICS:
        key = t["key"]
        rows.append("\t".join(["TOPIC", key, t["emoji"], t["en"], t["id"], ""]))

    for name, words in SETS.items():
        rows.append("\t".join(["SET", "-", name, clean(words), "", ""]))

    # frame reaksi generik (placeholder {e}/{i} diisi mesin saat runtime)
    for (intent, sent), frames in R.items():
        for en, idn in frames:
            add("REACT", "-", "*|%s|%s" % (intent, sent), en, idn)

    for t in TOPICS:
        key = t["key"]
        ents = [e for e in parse_ents(t["ents"]) if e[0] not in seen_keys]
        for e in ents:
            seen_keys.add(e[0])
        # opener: sapaan x pertanyaan dasar
        n_open = 0
        for (qen, qid, qhint) in t["q"]:
            for (gen_, gid) in GREETINGS:
                add("OPEN", key, "open", gen_ + qen, gid + qid, qhint)
                n_open += 1
            for (pen, pid) in GEN_PREFIX:
                add("GEN", key, "gen", pen + qen, pid + qid, qhint)
        frames = t["a"] + UNIVERSAL_ASK
        per_ent_ask = len(frames)
        per_ent_react = sum(len(v) for v in R.values())
        for (k, display, idn, aliases) in ents:
            rows.append("\t".join(["LEX", key, k, clean(display), clean(idn), "|".join(aliases)]))
            for fi, (fen, fid) in enumerate(frames):
                hint = HINTS[fi % len(HINTS)].replace("{e}", display)
                add("ASK", key, k, fill(fen, display, idn), fill(fid, display, idn), hint)
            for (intent, sent), flist in R.items():
                for fen, fid in flist:
                    add("REACT", key, "%s|%s|%s" % (k, intent, sent), fill(fen, display, idn), fill(fid, display, idn))
            for (sen, sid) in SELF_FRAMES:
                add("SELF", key, k, fill(sen, display, idn), fill(sid, display, idn))
        # jalur 2-giliran: opener x entitas disebut pengguna x reaksi (intent,sent,var) x pertanyaan lanjutan
        path_total += n_open * len(ents) * per_ent_react * per_ent_ask

    total_nodes = sum(counts.values())
    os.makedirs(os.path.dirname(OUT) or ".", exist_ok=True)
    with open(OUT, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(rows) + "\n")

    print("Entitas unik          :", len(seen_keys))
    for k, v in counts.items():
        print("Node %-6s          : %d" % (k, v))
    print("TOTAL NODE DIALOG     :", total_nodes)
    print("Jalur 2-giliran (min.):", path_total)
    print("Output                :", OUT, "(%d KB)" % (os.path.getsize(OUT) // 1024))
    if total_nodes < MIN_NODES:
        print("GAGAL: node < %d" % MIN_NODES)
        sys.exit(2)


if __name__ == "__main__":
    main()
