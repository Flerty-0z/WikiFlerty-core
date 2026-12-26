package com.flerty.wikiflerty.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

@Composable
@ReadOnlyComposable
fun typed(size: TextUnit, line: TextUnit = TextUnit.Unspecified, weight: FontWeight? = null, align: TextAlign = TextAlign.Unspecified): TextStyle =
    LocalTextStyle.current.merge(TextStyle(color = AppColors.Text, fontSize = size, lineHeight = if (line == TextUnit.Unspecified && size.value > 20f) (size.value * 1.3f).sp else line, fontWeight = weight, textAlign = align))
