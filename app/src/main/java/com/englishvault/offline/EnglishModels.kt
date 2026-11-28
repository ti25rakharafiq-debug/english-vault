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

data class GrammarTopic(
    val title: String,
    val level: String,
    val formula: String,
    val explanation: String,
    val examples: List<Pair<String, String>>
)
