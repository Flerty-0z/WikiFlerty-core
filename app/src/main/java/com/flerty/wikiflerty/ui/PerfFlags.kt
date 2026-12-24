package com.flerty.wikiflerty.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object PerfFlags {
    var backdrop by mutableStateOf(true)
    var season by mutableStateOf(true)
    var garland by mutableStateOf(true)
    var shadows by mutableStateOf(true)
    var books by mutableStateOf(true)
    var planks by mutableStateOf(true)
    var frozen by mutableStateOf(true)
}
