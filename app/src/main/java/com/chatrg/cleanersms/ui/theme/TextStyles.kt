package com.chatrg.cleanersms.ui.theme

import androidx.compose.ui.text.TextStyle

/** Digits that keep their width as values change or animate. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")
