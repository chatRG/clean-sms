package com.cleanersms.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Dedicated danger palette for suspected-spam warnings. Deliberately not Material's
 * errorContainer/onErrorContainer pair: that is a pastel pink in light and a pale salmon error in
 * dark, while a spam warning should read as a real alert in both themes. One deep crimson container
 * with warm near-white ink keeps the warning dark red in light and dark mode alike.
 */

/** Deep crimson alert background, dark in both light and dark themes. */
val SpamDangerContainer = Color(0xFF8B1111)

/** Warm near-white ink for spam text and icons: 8.71:1 on [SpamDangerContainer]. */
val SpamDangerContent = Color(0xFFFFF1EC)

/** Deeper crimson edge that frames the alert shape. */
val SpamDangerOutline = Color(0xFF5C0A0A)
