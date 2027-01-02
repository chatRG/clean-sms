package com.chatrg.cleanersms.ui.legal

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.chatrg.cleanersms.R
import com.chatrg.cleanersms.ui.adaptive.readableWidth
import com.chatrg.cleanersms.ui.components.BulletList
import com.chatrg.cleanersms.ui.components.ScreenHeader
import com.chatrg.cleanersms.ui.theme.Spacing

/** The legal documents shown inside the app, never in a browser. */
enum class LegalDocument(@param:StringRes val title: Int) {
    PRIVACY(R.string.legal_privacy_title),
    TERMS(R.string.legal_terms_title),
}

object LegalTestTags {
    fun screen(document: LegalDocument) = "legal_screen_${document.name.lowercase()}"
}

private sealed interface LegalBlock {
    data class Paragraph(@param:StringRes val text: Int) : LegalBlock
    data class Bullets(@param:StringRes val items: List<Int>) : LegalBlock
}

private data class LegalSection(@param:StringRes val heading: Int, val blocks: List<LegalBlock>)

private data class LegalContent(val intro: List<Int>, val sections: List<LegalSection>)

private fun LegalDocument.content(): LegalContent = when (this) {
    LegalDocument.PRIVACY -> LegalContent(
        intro = listOf(R.string.legal_privacy_intro_source, R.string.legal_privacy_intro_summary),
        sections = listOf(
            LegalSection(
                R.string.legal_privacy_access_heading,
                listOf(
                    LegalBlock.Bullets(
                        listOf(
                            R.string.legal_privacy_access_sms,
                            R.string.legal_privacy_access_contacts,
                            R.string.legal_privacy_access_phone_state,
                            R.string.legal_privacy_access_notifications,
                            R.string.legal_privacy_access_startup,
                            R.string.legal_privacy_access_battery,
                        ),
                    ),
                    LegalBlock.Paragraph(R.string.legal_privacy_access_none),
                ),
            ),
            LegalSection(
                R.string.legal_privacy_processing_heading,
                listOf(LegalBlock.Paragraph(R.string.legal_privacy_processing_body)),
            ),
            LegalSection(
                R.string.legal_privacy_leaves_heading,
                listOf(
                    LegalBlock.Paragraph(R.string.legal_privacy_leaves_intro),
                    LegalBlock.Bullets(listOf(R.string.legal_privacy_leaves_sms, R.string.legal_privacy_leaves_spam)),
                    LegalBlock.Paragraph(R.string.legal_privacy_leaves_clipboard),
                ),
            ),
            LegalSection(
                R.string.legal_privacy_stored_heading,
                listOf(
                    LegalBlock.Bullets(
                        listOf(
                            R.string.legal_privacy_stored_messages,
                            R.string.legal_privacy_stored_private,
                            R.string.legal_privacy_stored_backup,
                        ),
                    ),
                ),
            ),
            LegalSection(
                R.string.legal_privacy_deleting_heading,
                listOf(LegalBlock.Paragraph(R.string.legal_privacy_deleting_body)),
            ),
            LegalSection(
                R.string.legal_privacy_not_do_heading,
                listOf(LegalBlock.Paragraph(R.string.legal_privacy_not_do_body)),
            ),
            LegalSection(
                R.string.legal_privacy_play_heading,
                listOf(LegalBlock.Paragraph(R.string.legal_privacy_play_body)),
            ),
            LegalSection(
                R.string.legal_privacy_children_heading,
                listOf(LegalBlock.Paragraph(R.string.legal_privacy_children_body)),
            ),
            LegalSection(
                R.string.legal_privacy_logos_heading,
                listOf(LegalBlock.Paragraph(R.string.legal_privacy_logos_body)),
            ),
            LegalSection(
                R.string.legal_privacy_changes_heading,
                listOf(LegalBlock.Paragraph(R.string.legal_privacy_changes_body)),
            ),
            LegalSection(
                R.string.legal_privacy_contact_heading,
                listOf(LegalBlock.Paragraph(R.string.legal_privacy_contact_body)),
            ),
        ),
    )
    LegalDocument.TERMS -> LegalContent(
        intro = listOf(R.string.legal_terms_intro_body),
        sections = listOf(
            LegalSection(
                R.string.legal_terms_app_heading,
                listOf(LegalBlock.Paragraph(R.string.legal_terms_app_body)),
            ),
            LegalSection(
                R.string.legal_terms_default_heading,
                listOf(LegalBlock.Paragraph(R.string.legal_terms_default_body)),
            ),
            LegalSection(
                R.string.legal_terms_responsibilities_heading,
                listOf(
                    LegalBlock.Bullets(
                        listOf(
                            R.string.legal_terms_responsibilities_own,
                            R.string.legal_terms_responsibilities_charges,
                            R.string.legal_terms_responsibilities_secure,
                        ),
                    ),
                ),
            ),
            LegalSection(
                R.string.legal_terms_automatic_heading,
                listOf(LegalBlock.Paragraph(R.string.legal_terms_automatic_body)),
            ),
            LegalSection(
                R.string.legal_terms_deleting_heading,
                listOf(LegalBlock.Paragraph(R.string.legal_terms_deleting_body)),
            ),
            LegalSection(
                R.string.legal_terms_trai_heading,
                listOf(LegalBlock.Paragraph(R.string.legal_terms_trai_body)),
            ),
            LegalSection(
                R.string.legal_terms_trademarks_heading,
                listOf(
                    LegalBlock.Paragraph(R.string.legal_terms_trademarks_ownership),
                    LegalBlock.Paragraph(R.string.legal_terms_trademarks_removal),
                ),
            ),
            LegalSection(
                R.string.legal_terms_warranty_heading,
                listOf(LegalBlock.Paragraph(R.string.legal_terms_warranty_body)),
            ),
            LegalSection(
                R.string.legal_terms_law_heading,
                listOf(LegalBlock.Paragraph(R.string.legal_terms_law_body)),
            ),
            LegalSection(
                R.string.legal_terms_changes_heading,
                listOf(LegalBlock.Paragraph(R.string.legal_terms_changes_body)),
            ),
            LegalSection(
                R.string.legal_terms_contact_heading,
                listOf(LegalBlock.Paragraph(R.string.legal_terms_contact_body)),
            ),
        ),
    )
}

@Composable
fun LegalScreen(document: LegalDocument, onBack: () -> Unit) {
    val content = document.content()
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ScreenHeader(title = stringResource(document.title), onBack = onBack)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .readableWidth()
                    .testTag(LegalTestTags.screen(document))
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.Page)
                    .padding(top = Spacing.Lg, bottom = Spacing.Xxl),
            ) {
                Text(
                    text = stringResource(R.string.legal_effective_date),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                )
                content.intro.forEach { paragraph ->
                    Text(
                        text = stringResource(paragraph),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(top = Spacing.Md),
                    )
                }
                content.sections.forEach { section ->
                    Text(
                        text = stringResource(section.heading),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        modifier = Modifier
                            .padding(top = Spacing.Xl)
                            .semantics { heading() },
                    )
                    section.blocks.forEach { block ->
                        when (block) {
                            is LegalBlock.Paragraph -> Text(
                                text = stringResource(block.text),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(top = Spacing.Sm),
                            )
                            is LegalBlock.Bullets -> BulletList(
                                points = block.items.map { stringResource(it) },
                                modifier = Modifier.fillMaxWidth().padding(top = Spacing.Sm),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
