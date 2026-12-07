package com.flerty.wikiflerty.sync

import androidx.compose.runtime.mutableStateMapOf

object Names {
    private val map = mutableStateMapOf<String, String>()

    fun of(login: String): String = map[login]?.takeIf { it.isNotBlank() } ?: login

    fun custom(login: String?): String? = login?.let { map[it] }?.takeIf { it.isNotBlank() }

    fun replace(all: Map<String, String>) {
        map.keys.retainAll(all.keys)
        all.forEach { (k, v) -> if (map[k] != v) map[k] = v }
    }

    fun put(login: String, name: String) {
        if (name.isBlank()) map.remove(login) else map[login] = name
    }
}
