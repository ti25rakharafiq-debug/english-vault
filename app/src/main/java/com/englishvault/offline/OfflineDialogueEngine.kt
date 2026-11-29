package com.englishvault.offline

import android.content.Context
import com.englishvault.offline.ElephantMood.CONFUSED
import com.englishvault.offline.ElephantMood.HAPPY
import com.englishvault.offline.ElephantMood.NEUTRAL
import com.englishvault.offline.ElephantMood.SAD
import com.englishvault.offline.ElephantMood.SHOCKED
import java.util.Random
import kotlin.math.min

enum class ElephantMood { NEUTRAL, HAPPY, CONFUSED, SHOCKED, THINKING, SAD }

class CallSegment(val mood: ElephantMood, val en: String, val idn: String)

class CallTurn(
    val segments: List<CallSegment>,
    val hint: String,
    val tip: String?,
    val ended: Boolean,
    val slow: Boolean = false
)

class CallSummary(
    val topicLabel: String,
    val turns: Int,
    val fluency: Int,
    val newWords: List<String>,
    val grammarFixes: Int,
    val xp: Int
)

/**
 * Mesin dialog 100% offline untuk Video Call Maskot Gajah.
 * Data: assets/videocall_dialogue_pack.tsv (>= 10.000 node, dibangkitkan tools/gen_videocall_pack.py).
 * NLU: deteksi entitas (390 kata kunci multi-topik), kata kunci generik, sentimen + negasi, intent
 * (preferensi/lampau/rencana/alasan/deskripsi/ulang/tidak tahu/tanya balik/pamit), detektor kata kasar,
 * kata aneh, gibberish, bahasa Indonesia, dan 25+ aturan koreksi grammar ringan.
 */
class OfflineDialogueEngine private constructor() {

    class Node(val en: String, val idn: String, val hint: String)
    class Ent(val key: String, val display: String, val topic: String, val idn: String)
    class TopicInfo(val key: String, val emoji: String, val labelEn: String, val labelId: String)
    private class GRule(val rx: Regex, val f: (MatchResult) -> Pair<String, String>?)

    private val openers = HashMap<String, ArrayList<Node>>()
    private val gens = HashMap<String, ArrayList<Node>>()
    private val asks = HashMap<String, ArrayList<Node>>()
    private val reacts = HashMap<String, ArrayList<Node>>()
    private val selfs = HashMap<String, ArrayList<Node>>()
    private val entIndex = HashMap<String, Ent>()
    private val sets = HashMap<String, HashSet<String>>()
    private val rng = Random()

    val topics = LinkedHashMap<String, TopicInfo>()
    var nodeCount = 0
        private set

    fun isReady(): Boolean = topics.isNotEmpty() && asks.isNotEmpty() && openers.isNotEmpty()

    fun newSession(seen: Set<String>, preferTopic: String? = null): Session = Session(seen, preferTopic)

    // ------------------------------------------------------------------ muat data

    private fun bucket(m: HashMap<String, ArrayList<Node>>, k: String): ArrayList<Node> = m.getOrPut(k) { ArrayList() }

    private fun parse(ctx: Context) {
        ctx.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { r ->
            for (line in r.lineSequence()) {
                if (line.isEmpty() || line[0] == '#') continue
                val c = line.split('\t')
                if (c.size < 6) continue
                val topic = c[1]
                val tag = c[2]
                when (c[0]) {
                    "TOPIC" -> topics[topic] = TopicInfo(topic, tag, c[3], c[4])
                    "SET" -> {
                        val s = sets.getOrPut(tag) { HashSet() }
                        for (w in c[3].split(' ')) if (w.isNotEmpty()) s.add(w)
                    }
                    "LEX" -> addEntity(Ent(tag, c[3], topic, c[4]), c[5])
                    "OPEN" -> { bucket(openers, topic).add(Node(c[3], c[4], c[5])); nodeCount++ }
                    "GEN" -> { bucket(gens, topic).add(Node(c[3], c[4], c[5])); nodeCount++ }
                    "ASK" -> { bucket(asks, tag).add(Node(c[3], c[4], c[5])); nodeCount++ }
                    "REACT" -> { bucket(reacts, tag).add(Node(c[3], c[4], "")); nodeCount++ }
                    "SELF" -> { bucket(selfs, topic).add(Node(c[3], c[4], "")); nodeCount++ }
                }
            }
        }
    }

    private fun addEntity(e: Ent, aliasStr: String) {
        val forms = ArrayList<String>()
        forms.add(e.key)
        if (aliasStr.isNotEmpty()) {
            for (a in aliasStr.split('|')) if (a.isNotBlank()) forms.add(a.trim().lowercase())
        }
        for (f in forms) {
            entIndex[f] = e
            entIndex[f + "s"] = e
            entIndex[f + "es"] = e
            if (f.endsWith("y") && f.length > 2) entIndex[f.dropLast(1) + "ies"] = e
        }
    }

    // ------------------------------------------------------------------ utilitas NLU

    private fun has(set: String, w: String): Boolean = sets[set]?.contains(w) == true

    private fun <T> pick(l: List<T>?): T? = if (l == null || l.isEmpty()) null else l[rng.nextInt(l.size)]

    private fun pickTopic(prefer: String?): String {
        if (prefer != null && topics.containsKey(prefer)) return prefer
        val keys = topics.keys.toList()
        return keys[rng.nextInt(keys.size)]
    }

    private fun looksGibberish(t: String): Boolean {
        if (t.length < 3 || has("INTERJ", t)) return false
        var v = 0
        for (ch in t) if (ch == 'a' || ch == 'e' || ch == 'i' || ch == 'o' || ch == 'u' || ch == 'y') v++
        if (v == 0) return true
        if (v.toFloat() / t.length < 0.15f) return true
        if (RX_REPEATCHAR.containsMatchIn(t)) return true
        if (RX_CONSONANTS.containsMatchIn(t)) return true
        return false
    }

    private fun findEntities(toks: List<String>): List<Ent> {
        val out = ArrayList<Ent>()
        var i = 0
        while (i < toks.size) {
            var found: Ent? = null
            var len = 1
            var n = 3
            while (n >= 1) {
                if (i + n <= toks.size) {
                    val e = entIndex[toks.subList(i, i + n).joinToString(" ")]
                    if (e != null) {
                        found = e
                        len = n
                        break
                    }
                }
                n--
            }
            val hit = found
            if (hit != null) {
                var dup = false
                for (o in out) if (o === hit) dup = true
                if (!dup) out.add(hit)
                i += len
            } else {
                i++
            }
        }
        return out
    }

    private fun extractKeyword(toks: List<String>): String? {
        for (i in toks.indices) {
            if (toks[i] !in TRIG) continue
            var j = i + 1
            while (j < toks.size && toks[j] in DET) j++
            if (j >= toks.size) continue
            val w = toks[j]
            if (has("STOP", w) || w.length < 3 || looksGibberish(w)) continue
            val nx = if (j + 1 < toks.size) toks[j + 1] else ""
            return if (nx.length >= 3 && !has("STOP", nx) && !looksGibberish(nx)) "$w $nx" else w
        }
        return null
    }

    private fun sentiment(toks: List<String>): String {
        var s = 0
        for (i in toks.indices) {
            val t = toks[i]
            val p = has("POS", t)
            val n = has("NEG", t)
            if (!p && !n) continue
            val negated = (i > 0 && toks[i - 1] in NEGW) || (i > 1 && toks[i - 2] in NEGW)
            val v = if (p) 1 else -1
            s += if (negated) -v else v
        }
        return if (s > 0) "pos" else if (s < 0) "neg" else "neu"
    }

    private fun intentOf(c: String): String {
        if (RX_REASON.containsMatchIn(c)) return "reason"
        if (RX_PLAN.containsMatchIn(c)) return "plan"
        if (RX_PAST.containsMatchIn(c)) return "past"
        if (RX_PREF.containsMatchIn(c)) return "pref"
        return "desc"
    }

    private fun thirdPerson(v: String): String = when {
        v == "have" -> "has"
        v == "do" -> "does"
        v == "go" -> "goes"
        v.endsWith("y") && v.length > 2 && v[v.length - 2] !in "aeiou" -> v.dropLast(1) + "ies"
        v.endsWith("s") || v.endsWith("sh") || v.endsWith("ch") || v.endsWith("x") -> v + "es"
        else -> v + "s"
    }

    private fun pastOf(v: String): String = PAST[v] ?: when {
        v.endsWith("e") -> v + "d"
        v.endsWith("y") && v.length > 2 && v[v.length - 2] !in "aeiou" -> v.dropLast(1) + "ied"
        else -> v + "ed"
    }

    private fun feelFix(w: String): String = when (w) {
        "boring" -> "bored"
        "confusing" -> "confused"
        "exciting" -> "excited"
        "interesting" -> "interested"
        else -> "embarrassed"
    }

    private fun pastTip(c: String): Pair<String, String>? {
        if (!RX_PASTMARK.containsMatchIn(c)) return null
        if (RX_FUTURE.containsMatchIn(c) || RX_HASPAST.containsMatchIn(c)) return null
        val m = RX_SUBJVERB.find(c) ?: return null
        val subj = m.groupValues[1]
        val v = m.groupValues[2]
        val p = pastOf(v)
        return Pair(
            "for the past, say \"$subj $p\" instead of \"$subj $v\".",
            "untuk masa lalu, katakan \"$subj $p\", bukan \"$subj $v\"."
        )
    }

    private val rules: List<GRule> = listOf(
        GRule(Regex("""\b(he|she|it)\s+(don't|dont|do not)\b""")) { m ->
            val s = m.groupValues[1]
            Pair("with \"$s\" we say \"$s doesn't\", not \"don't\".", "dengan \"$s\" kita pakai \"doesn't\", bukan \"don't\".")
        },
        GRule(Regex("""\b(i|you|we|they)\s+(doesn't|doesnt|does not)\b""")) { m ->
            val s = m.groupValues[1]
            Pair("with \"$s\" we say \"$s don't\", not \"doesn't\".", "dengan \"$s\" kita pakai \"don't\", bukan \"doesn't\".")
        },
        GRule(Regex("""\bi\s+(is|are)\b""")) { _ ->
            Pair("say \"I am\" (not \"I is\" or \"I are\").", "katakan \"I am\" (bukan \"I is\" atau \"I are\").")
        },
        GRule(Regex("""\b(you|we|they)\s+(is|am)\b""")) { m ->
            val s = m.groupValues[1]
            Pair("use \"are\" with \"$s\": \"$s are\".", "pakai \"are\" dengan \"$s\": \"$s are\".")
        },
        GRule(Regex("""\b(he|she|it)\s+(are|am)\b""")) { m ->
            val s = m.groupValues[1]
            Pair("use \"is\" with \"$s\": \"$s is\".", "pakai \"is\" dengan \"$s\": \"$s is\".")
        },
        GRule(Regex("""\b(i|you|we|they)\s+has\b""")) { m ->
            val s = m.groupValues[1]
            Pair("say \"$s have\", not \"$s has\".", "katakan \"$s have\", bukan \"$s has\".")
        },
        GRule(Regex("""\b(he|she|it)\s+(go|like|have|want|need|love|play|eat|watch|study|work|live|make|take|think|know|enjoy|prefer|speak|do)\b""")) { m ->
            val s = m.groupValues[1]
            val t = thirdPerson(m.groupValues[2])
            Pair("add -s or -es after he/she/it: \"$s $t\".", "tambahkan -s/-es setelah he/she/it: \"$s $t\".")
        },
        GRule(Regex("""\b(didn't|did not|didnt)\s+(went|ate|saw|bought|had|made|took|came|got|gave|wrote|drank|ran|swam|met|felt|thought|told|said|played|watched|visited|studied|worked|liked|loved|wanted|needed|enjoyed|cooked)\b""")) { _ ->
            Pair("after \"didn't\" use the base verb, like \"didn't go\".", "setelah \"didn't\" pakai kata kerja dasar, misalnya \"didn't go\".")
        },
        GRule(Regex("""\b(can|could|will|should|must|might)\s+to\b""")) { m ->
            val md = m.groupValues[1]
            Pair("after \"$md\" we don't use \"to\".", "setelah \"$md\" kita tidak memakai \"to\".")
        },
        GRule(Regex("""\b(am|is|are|i'm)\s+agree\b""")) { _ ->
            Pair("say \"I agree\", not \"I am agree\".", "katakan \"I agree\", bukan \"I am agree\".")
        },
        GRule(Regex("""\bi(?:'m| am)\s+(boring|confusing|exciting|interesting|embarrassing)\b""")) { m ->
            val fx = feelFix(m.groupValues[1])
            Pair("to describe your feeling use \"$fx\": \"I am $fx\".", "untuk perasaanmu pakai \"$fx\": \"I am $fx\".")
        },
        GRule(Regex("""\bmore\s+(better|bigger|cheaper|easier|faster|smaller|worse|happier)\b""")) { m ->
            val w = m.groupValues[1]
            Pair("don't use \"more\" with \"$w\". Just say \"$w\".", "jangan pakai \"more\" dengan \"$w\". Cukup \"$w\".")
        },
        GRule(Regex("""\bi\s+very\s+(like|love|enjoy)\b""")) { m ->
            val v = m.groupValues[1]
            Pair("say \"I really $v\" or \"I $v it very much\".", "katakan \"I really $v\" atau \"I $v it very much\".")
        },
        GRule(Regex("""\bi\s+very\s+(hungry|tired|happy|sad|busy|sleepy|excited|bored|sick|angry|good|bad)\b""")) { m ->
            val w = m.groupValues[1]
            Pair("say \"I am very $w\".", "katakan \"I am very $w\".")
        },
        GRule(Regex("""\benjoy\s+to\b""")) { _ ->
            Pair("after \"enjoy\" use -ing, like \"enjoy playing\".", "setelah \"enjoy\" pakai -ing, misalnya \"enjoy playing\".")
        },
        GRule(Regex("""\blisten\s+(music|songs?|radio|podcasts?)\b""")) { m ->
            val w = m.groupValues[1]
            Pair("say \"listen to $w\".", "katakan \"listen to $w\".")
        },
        GRule(Regex("""\bdiscuss\s+about\b""")) { _ ->
            Pair("say \"discuss\" without \"about\".", "katakan \"discuss\" tanpa \"about\".")
        },
        GRule(Regex("""\b(peoples|informations|advices|furnitures|homeworks|knowledges)\b""")) { m ->
            val w = m.groupValues[1]
            val fx = if (w == "peoples") "people" else w.dropLast(1)
            Pair("say \"$fx\" (no -s).", "katakan \"$fx\" (tanpa -s).")
        },
        GRule(Regex("""\bme\s+(like|love|want|go|eat|have|play|need)\b""")) { m ->
            val v = m.groupValues[1]
            Pair("say \"I $v\", not \"me $v\".", "katakan \"I $v\", bukan \"me $v\".")
        },
        GRule(Regex("""\bi\s+no\s+(like|want|know|have|eat|play|go|understand|speak)\b""")) { m ->
            val v = m.groupValues[1]
            Pair("say \"I don't $v\".", "katakan \"I don't $v\".")
        },
        GRule(Regex("""\ba\s+([aeiou][a-z]*)""")) { m ->
            val w = m.groupValues[1]
            if (w.startsWith("uni") || w.startsWith("use") || w.startsWith("usu") || w.startsWith("uti") ||
                w.startsWith("one") || w.startsWith("once") || w.startsWith("eu") || w.startsWith("ura")
            ) null
            else Pair("before a vowel sound use \"an\": \"an $w\".", "sebelum bunyi vokal pakai \"an\": \"an $w\".")
        },
        GRule(Regex("""\ban\s+([bcdfghjklmnpqrstvwxyz][a-z]*)""")) { m ->
            val w = m.groupValues[1]
            var skip = false
            for (p in AN_EXC) if (w.startsWith(p)) skip = true
            if (skip) null
            else Pair("before a consonant sound use \"a\": \"a $w\".", "sebelum bunyi konsonan pakai \"a\": \"a $w\".")
        }
    )

    private fun grammarTip(c: String): Pair<String, String>? {
        pastTip(c)?.let { return it }
        for (r in rules) {
            val m = r.rx.find(c) ?: continue
            val t = r.f(m)
            if (t != null) return t
        }
        return null
    }

    // ------------------------------------------------------------------ sesi panggilan

    inner class Session(private val seen: Set<String>, preferTopic: String?) {
        private val usedNodes = HashSet<Node>()
        private val scores = ArrayList<Int>()
        private val visited = LinkedHashSet<String>()
        private val newWordList = ArrayList<String>()
        private var current: Node = Node("Tell me about your day.", "Ceritakan harimu.", "My day was good.")
        private var turns = 0
        private var strikes = 0
        private var fixes = 0

        var topic: String = pickTopic(preferTopic)
            private set
        val maxTurns = 6
        val newWords: List<String> get() = newWordList
        val answeredTurns: Int get() = turns

        fun topicInfo(): TopicInfo = topics[topic] ?: TopicInfo(topic, "💬", topic, topic)
        fun currentHint(): String = current.hint
        fun currentQuestion(): CallSegment = CallSegment(NEUTRAL, current.en, current.idn)

        private fun seg(m: ElephantMood, en: String, idn: String) = CallSegment(m, en, idn)
        private fun funTopic(): Boolean = topic == "movies" || topic == "games" || topic == "slang"
        private fun fluency(): Int = if (scores.isEmpty()) 0 else scores.sum() / scores.size

        private fun again(prefix: List<CallSegment>): CallTurn =
            CallTurn(prefix + currentQuestion(), current.hint, null, false)

        private fun closing(prefix: List<CallSegment>, tip: String?): CallTurn {
            val segs = ArrayList<CallSegment>(prefix)
            if (turns == 0) {
                segs.add(seg(HAPPY, "Okay, no problem! Let's talk again soon. Bye bye!", "Oke, tidak masalah! Ayo ngobrol lagi nanti. Dadah!"))
            } else {
                val f = fluency()
                segs.add(
                    seg(
                        HAPPY,
                        "Great talking with you! Your fluency score is $f out of 100. Let's call again soon. Bye bye!",
                        "Senang ngobrol denganmu! Skor kelancaranmu $f dari 100. Ayo telepon lagi nanti. Dadah!"
                    )
                )
            }
            return CallTurn(segs, "", tip, true)
        }

        fun begin(): CallTurn {
            visited.add(topic)
            val n = pick(openers[topic]) ?: current
            current = n
            usedNodes.add(n)
            return CallTurn(listOf(seg(HAPPY, n.en, n.idn)), n.hint, null, false)
        }

        private fun reaction(ent: Ent?, kw: String?, intent: String, sent: String): CallSegment {
            val mood = when (sent) {
                "pos" -> HAPPY
                "neg" -> SAD
                else -> NEUTRAL
            }
            val list = (if (ent != null) reacts["${ent.key}|$intent|$sent"] else null) ?: reacts["*|$intent|$sent"]
            val n = pick(list) ?: return seg(mood, "I see! Thanks for sharing.", "Oh begitu! Terima kasih sudah berbagi.")
            val wEn = kw ?: "that"
            val wId = kw ?: "itu"
            val en = n.en.replace("{e}", wEn)
            val id = n.idn.replace("{i}", wId)
            return seg(mood, en.substring(0, 1).uppercase() + en.substring(1), id.substring(0, 1).uppercase() + id.substring(1))
        }

        private fun nextNode(ent: Ent?): Node {
            if (ent != null) {
                val l = asks[ent.key]
                if (l != null) {
                    val fresh = l.filter { it !in usedNodes }
                    if (fresh.isNotEmpty()) return pick(fresh) ?: current
                }
            }
            val g = gens[topic]
            if (g != null) {
                val fresh = g.filter { it !in usedNodes }
                if (fresh.isNotEmpty()) return pick(fresh) ?: current
            }
            return pick(openers[topic]) ?: current
        }

        private fun trackVocab(toks: List<String>) {
            for (t in toks) {
                if (t.length < 5 || newWordList.size >= 40) continue
                var ok = true
                for (ch in t) if (ch < 'a' || ch > 'z') ok = false
                if (!ok) continue
                if (has("STOP", t) || has("IDW", t) || has("BAD", t) || looksGibberish(t)) continue
                if (t in seen || t in newWordList) continue
                newWordList.add(t)
            }
        }

        fun finish(): CallSummary {
            val f = fluency()
            val nw = newWordList.toList()
            val xp = if (turns == 0) 0 else min(90, 10 + f / 4 + turns * 4 + min(nw.size, 10) * 2)
            val label = visited.joinToString(" • ") { k ->
                val ti = topics[k]
                if (ti != null) ti.emoji + " " + ti.labelId else k
            }
            return CallSummary(label, turns, f, nw, fixes, xp)
        }

        fun respond(raw: String): CallTurn {
            val clean = raw.lowercase().replace('’', '\'').replace('‘', '\'')
                .replace(RX_NONWORD, " ").replace(RX_SPACES, " ").trim()
            val toks: List<String> = if (clean.isEmpty()) emptyList() else clean.split(' ')

            if (toks.isEmpty()) {
                return again(listOf(seg(CONFUSED, "Hmm, I couldn't hear you. Please say it again!", "Hmm, aku tidak mendengarmu. Tolong ulangi!")))
            }

            if (toks.any { has("BAD", it) }) {
                strikes++
                val shock = seg(SHOCKED, "Wait, what did you just say?!", "Tunggu, kamu bilang apa barusan?!")
                if (strikes >= 3) {
                    return CallTurn(
                        listOf(shock, seg(SAD, "Let's stop here and talk again when we can be friendly. Bye bye!", "Kita sudahi dulu, ngobrol lagi saat bisa santun ya. Dadah!")),
                        "", null, true
                    )
                }
                return again(listOf(shock, seg(CONFUSED, "That sounds rude. Let's keep it friendly, okay? Try again.", "Itu terdengar kasar. Ayo tetap sopan, ya? Coba lagi.")))
            }

            val idCount = toks.count { has("IDW", it) }
            if (toks.size >= 2 && idCount * 3 >= toks.size) {
                return again(
                    listOf(
                        seg(
                            CONFUSED,
                            "Ooh, I think you spoke Indonesian! Please try in English. Tap the hint if you need help.",
                            "Ooh, sepertinya kamu bicara bahasa Indonesia! Coba pakai bahasa Inggris. Ketuk hint kalau butuh bantuan."
                        )
                    )
                )
            }

            val gib = toks.count { looksGibberish(it) }
            if (gib * 2 >= toks.size) {
                return again(listOf(seg(CONFUSED, "Hmm, I couldn't understand that. Can you say it again?", "Hmm, aku tidak mengerti itu. Bisa ulangi lagi?")))
            }

            if (RX_BYE.containsMatchIn(clean)) return closing(emptyList(), null)

            if (RX_REPEAT.containsMatchIn(clean)) {
                return CallTurn(
                    listOf(seg(HAPPY, "Sure! Let me say it more slowly.", "Tentu! Kuulangi pelan-pelan."), currentQuestion()),
                    current.hint, null, false, true
                )
            }

            if (RX_DUNNO.containsMatchIn(clean)) {
                return again(
                    listOf(
                        seg(
                            HAPPY,
                            "No worries! Here is an idea: ${current.hint} Now you try!",
                            "Tenang! Ini contoh jawabannya: ${current.hint} Sekarang coba kamu!"
                        )
                    )
                )
            }

            if (RX_ASKBACK.containsMatchIn(clean)) {
                val s = pick(selfs[topic])
                val line = if (s != null) seg(HAPPY, s.en, s.idn) else seg(HAPPY, "I love talking about this with you!", "Aku suka membahas ini denganmu!")
                return again(listOf(line))
            }

            if (toks.size <= 3 && toks.all { has("GREET", it) } && !(toks.size == 1 && toks[0] == "good")) {
                return again(listOf(seg(HAPPY, "Hello hello! It's nice to hear your voice.", "Halo halo! Senang mendengar suaramu.")))
            }

            val ents = findEntities(toks)
            val ent: Ent? = ents.firstOrNull { it.topic == topic } ?: ents.firstOrNull()
            val kw: String? = if (ent == null) extractKeyword(toks) else null
            val sent = sentiment(toks)
            val intent = intentOf(clean)
            val weird: String? = toks.firstOrNull { has("WEIRD", it) || (!funTopic() && has("FANTASY", it)) }
            val tip: Pair<String, String>? = if (weird == null) grammarTip(clean) else null

            val segs = ArrayList<CallSegment>()
            if (weird != null) {
                segs.add(seg(SHOCKED, "Wait, what did you just say?!", "Tunggu, kamu bilang apa barusan?!"))
                segs.add(
                    seg(
                        CONFUSED,
                        "Did you say \"$weird\"? That's so random! Let's get back to our chat.",
                        "Kamu bilang \"$weird\"? Random banget! Ayo kembali ke obrolan kita."
                    )
                )
            } else {
                if (ent != null && ent.topic != topic && ent.key !in AMBIG) {
                    topic = ent.topic
                    visited.add(topic)
                    val ti = topicInfo()
                    segs.add(
                        seg(
                            HAPPY,
                            "Ooh, ${ent.display}! Let's talk about ${ti.labelEn} then.",
                            "Ooh, ${ent.idn}! Kalau begitu, kita bahas ${ti.labelId}."
                        )
                    )
                }
                segs.add(reaction(ent, kw, intent, sent))
                if (tip != null) {
                    fixes++
                    segs.add(seg(CONFUSED, "Hmm, one small tip: ${tip.first}", "Hmm, satu tips kecil: ${tip.second}"))
                }
            }

            turns++
            var sc = min(toks.size, 12) * 3 + (if (tip == null) 30 else 12) + 20
            if (ent != null || kw != null) sc += 8
            if (intent == "reason") sc += 6
            if (weird != null) sc /= 2
            scores.add(sc.coerceIn(0, 100))
            trackVocab(toks)

            if (turns >= maxTurns) return closing(segs, tip?.first)

            val next = nextNode(ent)
            current = next
            usedNodes.add(next)
            segs.add(seg(if (weird != null) NEUTRAL else HAPPY, next.en, next.idn))
            return CallTurn(segs, next.hint, tip?.first, false)
        }
    }

    companion object {
        private const val ASSET = "videocall_dialogue_pack.tsv"

        @Volatile
        private var cache: OfflineDialogueEngine? = null

        fun get(ctx: Context): OfflineDialogueEngine {
            val c = cache
            if (c != null) return c
            return synchronized(OfflineDialogueEngine::class.java) {
                val c2 = cache
                if (c2 != null) {
                    c2
                } else {
                    val e = OfflineDialogueEngine()
                    try {
                        e.parse(ctx.applicationContext)
                    } catch (ex: Exception) {
                        // asset hilang/rusak: engine tetap dikembalikan, isReady() = false
                    }
                    if (e.isReady()) cache = e
                    e
                }
            }
        }

        private val RX_NONWORD = Regex("""[^a-z0-9' ]""")
        private val RX_SPACES = Regex("""\s+""")
        private val RX_REPEATCHAR = Regex("""(.)\1{3,}""")
        private val RX_CONSONANTS = Regex("""[^aeiouy]{6,}""")
        private val RX_REASON = Regex("""\b(because|that's why|thats why|so that)\b""")
        private val RX_PLAN = Regex("""\b(will|going to|gonna|tomorrow|tonight|next (week|month|year|weekend)|plan to|want to|would like to)\b""")
        private val RX_PAST = Regex("""\b(yesterday|last (night|week|month|year|weekend|time)|ago|was|were|went|ate|saw|bought|had|did)\b""")
        private val RX_PREF = Regex("""\b(like|love|enjoy|prefer|favorite|favourite|fan of|into|adore)\b""")
        private val RX_BYE = Regex("""\b(bye|goodbye|good bye|see you|end the call|hang up|i have to go|i need to go|talk later)\b""")
        private val RX_REPEAT = Regex("""\b(repeat|say that again|say it again|once more|pardon|come again|what did you say|say again|sorry what)\b|^(what|sorry|again|huh)$""")
        private val RX_DUNNO = Regex("""\b(i don't know|i dont know|no idea|idk|not sure|i dunno|dunno|i have no idea|i can't think|hint|help me|give me a hint|i am confused|i'm confused)\b""")
        private val RX_ASKBACK = Regex("""\b(what about you|how about you|and you|what do you like|what is your favorite|what's your favorite|how are you|who are you|do you like)\b""")
        private val RX_PASTMARK = Regex("""\b(yesterday|last (night|week|month|year|weekend)|ago)\b""")
        private val RX_FUTURE = Regex("""\b(will|going to|gonna|tomorrow|next)\b""")
        private val RX_HASPAST = Regex("""\b(went|ate|saw|bought|had|made|took|came|got|gave|wrote|drank|ran|swam|met|felt|thought|told|said|was|were|did|\w{3,}ed)\b""")
        private val RX_SUBJVERB = Regex("""\b(i|we|they|he|she)\s+(go|eat|see|buy|have|make|take|come|get|give|write|drink|run|swim|meet|feel|think|tell|say|do|play|watch|visit|study|work|like|love|want|need|enjoy|cook)\b""")

        private val NEGW = setOf("not", "no", "never", "dont", "don't", "doesn't", "didn't", "isn't", "wasn't", "can't", "cannot", "hardly")
        private val TRIG = setOf(
            "like", "love", "enjoy", "prefer", "eat", "ate", "drink", "drank", "play", "played", "watch", "watched",
            "visit", "visited", "buy", "bought", "read", "listen", "go", "went", "want", "have", "had", "cook", "cooked",
            "study", "studied", "use", "used", "try", "tried", "miss"
        )
        private val DET = setOf(
            "a", "an", "the", "some", "my", "your", "our", "many", "this", "that", "to", "with", "at", "in", "on",
            "very", "really", "so", "much", "lot", "lots", "of"
        )
        private val AMBIG = setOf(
            "cool", "mood", "level up", "sale", "price", "update", "project", "grade", "action", "drama", "city", "map",
            "pet", "party", "gift", "sleep", "water", "energy", "weight", "office", "lit", "basic", "hype", "family",
            "walking", "exercise", "alarm", "server", "skin", "quest", "rock", "pop", "radio", "episode", "character", "lag"
        )
        private val AN_EXC = listOf("hour", "hono", "hone", "heir", "mba", "fbi", "sms", "mri", "mvp", "html", "faq", "nba", "fifa")
        private val PAST = mapOf(
            "go" to "went", "eat" to "ate", "see" to "saw", "buy" to "bought", "have" to "had", "make" to "made",
            "take" to "took", "come" to "came", "get" to "got", "give" to "gave", "write" to "wrote", "drink" to "drank",
            "run" to "ran", "swim" to "swam", "meet" to "met", "feel" to "felt", "think" to "thought", "tell" to "told",
            "say" to "said", "do" to "did"
        )
    }
}
