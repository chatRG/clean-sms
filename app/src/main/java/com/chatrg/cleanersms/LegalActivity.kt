package com.chatrg.cleanersms

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.chatrg.cleanersms.ui.legal.LegalDocument
import com.chatrg.cleanersms.ui.legal.LegalScreen
import com.chatrg.cleanersms.ui.theme.CleanSmsTheme
import com.chatrg.cleanersms.ui.useSlideTransitions

/** Shows the privacy policy or terms in the app, without leaving it for a browser. */
class LegalActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        FontThemeHelper.apply(this)
        AppCompatDelegate.setDefaultNightMode(AppSettings.getThemeMode(this))
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        useSlideTransitions()
        val document = LegalDocument.entries.find { it.name == intent.getStringExtra(EXTRA_DOCUMENT) }
            ?: LegalDocument.PRIVACY
        setContent {
            CleanSmsTheme {
                LegalScreen(document = document, onBack = { onBackPressedDispatcher.onBackPressed() })
            }
        }
    }

    companion object {
        private const val EXTRA_DOCUMENT = "document"

        fun intent(context: Context, document: LegalDocument): Intent =
            Intent(context, LegalActivity::class.java).putExtra(EXTRA_DOCUMENT, document.name)
    }
}
