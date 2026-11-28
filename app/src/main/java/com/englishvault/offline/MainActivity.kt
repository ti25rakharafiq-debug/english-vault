package com.englishvault.offline

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = EnglishLexiconDb(this)
        val tv = TextView(this).apply {
            text = "EnglishVault Ready — ${db.getTotalVocabCount()} Kosakata Terpasang"
            textSize = 18f
            setPadding(48, 96, 48, 48)
        }
        setContentView(tv)
    }
}
