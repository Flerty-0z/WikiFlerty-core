package com.flerty.wikiflerty.ui

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlin.math.floor

private data class FitSize(val min: TextUnit, val max: TextUnit, val step: TextUnit) : TextAutoSize {
    private val steps = TextAutoSize.StepBased(minFontSize = min, maxFontSize = max, stepSize = step)

    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        val low = min.toPx()
        val by = step.toPx()
        val top = (floor(((max.toPx() - low) / by).toDouble()).toFloat() * by + low).toSp()
        val r = performLayout(constraints, text, top)
        if (!r.hasVisualOverflow && (r.lineCount == 0 || !r.isLineEllipsized(r.lineCount - 1))) return top
        return with(steps) { getFontSize(constraints, text) }
    }
}

fun fitSize(minFontSize: TextUnit = 12.sp, maxFontSize: TextUnit = 112.sp, stepSize: TextUnit = 0.25.sp): TextAutoSize = FitSize(minFontSize, maxFontSize, stepSize)
