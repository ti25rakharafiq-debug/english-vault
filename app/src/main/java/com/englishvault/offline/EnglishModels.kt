package com.englishvault.offline

data class VocabEntry(
    val id: Int,
    val english: String,
    val indonesian: String,
    val category: String,
    val level: String, // A1, A2, B1, B2, C1
    val pos: String,   // noun, verb, adj, adv, phrase
    val exampleEn: String,
    val exampleId: String,
    val mastered: Boolean = false
)

data class SlangEntry(
    val term: String,
    val region: String, // "US", "UK", "Street"
    val level: String,
    val meaning: String,
    val exampleEn: String,
    val exampleId: String,
    val usageNote: String
)

data class DailySituationPhrase(
    val situation: String,
    val level: String,
    val english: String,
    val indonesian: String
)

// >>> GRAMMAR_MODEL_V2_BEGIN
data class GrammarPattern(
    val sign: String,
    val formula: String,
    val examples: List<Pair<String, String>>,
    val label: String = ""
)

data class GrammarTopic(
    val title: String,
    val level: String,
    val formula: String,
    val explanation: String,
    val examples: List<Pair<String, String>>,
    val patterns: List<GrammarPattern> = emptyList(),
    val rules: List<String> = emptyList(),
    val markers: List<String> = emptyList(),
    val tips: List<String> = emptyList()
)
// <<< GRAMMAR_MODEL_V2_END
