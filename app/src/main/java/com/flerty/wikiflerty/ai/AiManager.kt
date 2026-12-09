package com.flerty.wikiflerty.ai

import com.flerty.wikiflerty.tr
import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed class KeyCheck {
    data object Loading : KeyCheck()
    data class Ok(val models: Int) : KeyCheck()
    data class Failed(val message: String) : KeyCheck()
}

class AiManager(context: Context) {
    val vault = KeyVault(context)
    val store = AiSettingsStore(context)
    val settings: StateFlow<AiSettings> get() = store.settings

    private val _checks = MutableStateFlow<Map<String, KeyCheck>>(emptyMap())
    val checks: StateFlow<Map<String, KeyCheck>> = _checks.asStateFlow()

    fun connected(): List<AiProvider> = settings.value.allProviders.filter { vault.get(it) != null }

    fun provider(id: String?): AiProvider? = settings.value.providerOf(id)

    fun current(): AiProvider? {
        val chosen = settings.value.activeProvider
        return if (chosen != null && vault.get(chosen) != null) chosen else connected().firstOrNull()
    }

    suspend fun saveKey(provider: AiProvider, key: String) {
        vault.set(provider, key)
        if (key.isBlank()) {
            _checks.value = _checks.value - provider.id
            store.update { s ->
                s.copy(
                    modelLists = s.modelLists - provider.id,
                    provider = if (s.provider == provider.id) null else s.provider,
                )
            }
            return
        }
        check(provider)
    }

    suspend fun detect(rawKey: String): Result<AiProvider> {
        val key = rawKey.trim().removePrefix("Bearer ").trim()
        val candidates = AiProvider.candidates(key)
        if (candidates.isEmpty()) {
            return Result.failure(AiException(tr("Не узнал этот ключ. Выбери нейросеть в списке или «Другое»")))
        }
        val errors = mutableListOf<String>()
        for (provider in candidates) {
            try {
                val models = AiClient.listModels(provider, key)
                vault.set(provider, key)
                remember(provider, models)
                _checks.value = _checks.value + (provider.id to KeyCheck.Ok(models.size))
                return Result.success(provider)
            } catch (e: Exception) {
                errors += e.message ?: tr("Ключ не подошёл")
            }
        }
        val message = when {
            errors.all { it.startsWith(tr("Нет связи")) } -> errors.first()
            candidates.size == AiProvider.builtIn.size -> tr("Ключ не подошёл ни к одной нейросети. Проверь его или выбери «Другое»")
            candidates.size > 1 -> tr("Ключ не подошёл. Проверены: {0}", candidates.joinToString { it.title })
            else -> "${candidates.first().title}: ${errors.first()}"
        }
        return Result.failure(AiException(message))
    }

    suspend fun connectCustom(title: String, baseUrl: String, model: String, key: String, port: Int? = null, kind: String = "custom"): Result<AiProvider> {
        val raw = baseUrl.trim()
        if (raw.isBlank()) return Result.failure(AiException(tr("Укажи адрес сервера")))
        val url = normalizeUrl(raw, port)
        val cleanKey = key.trim().removePrefix("Bearer ").trim()
        val hasPath = url.substringAfter("://").contains('/')
        val candidates = if (hasPath) listOf(url) else listOf("$url/v1", url)
        var failure: Exception? = null
        for (candidate in candidates) {
            val item = CustomAi(kind + "_" + System.currentTimeMillis().toString(36), title.trim().ifBlank { tr("Другое") }, candidate, model.trim())
            val provider = item.provider()
            try {
                val models = AiClient.listModels(provider, cleanKey.ifBlank { "none" })
                store.update { it.copy(custom = it.custom + item) }
                vault.set(provider, cleanKey.ifBlank { "none" })
                remember(provider, models)
                _checks.value = _checks.value + (provider.id to KeyCheck.Ok(models.size))
                return Result.success(provider)
            } catch (e: Exception) {
                if (failure == null) failure = e
            }
        }
        return Result.failure(failure ?: AiException(tr("Не получилось")))
    }

    private fun normalizeUrl(raw: String, port: Int? = null): String {
        val hasScheme = raw.startsWith("http://") || raw.startsWith("https://")
        val host = raw.substringAfter("://").substringBefore('/').substringBefore(':')
        val local = AiClient.isLocalHost(host)
        var url = if (hasScheme) raw else (if (local) "http://" else "https://") + raw
        if (port != null) {
            val authority = url.substringAfter("://").substringBefore('/')
            if (!authority.contains(':')) {
                val scheme = url.substringBefore("://")
                val rest = url.substringAfter("://").removePrefix(authority)
                url = "$scheme://$authority:$port$rest"
            }
        }
        return url.trimEnd('/').removeSuffix("/chat/completions").removeSuffix("/models").trimEnd('/')
    }

    fun removeCustom(id: String) {
        vault.set(id, null)
        _checks.value = _checks.value - id
        store.update { s ->
            s.copy(
                custom = s.custom.filterNot { it.id == id },
                modelLists = s.modelLists - id,
                models = s.models - id,
                provider = if (s.provider == id) null else s.provider,
            )
        }
    }

    private fun remember(provider: AiProvider, models: List<AiModel>) {
        store.update { s ->
            val chosen = s.models[provider.id]?.takeIf { id -> models.any { it.id == id } }
                ?: provider.fallbackModels.firstOrNull { id -> models.any { it.id == id } }
                ?: models.first().id
            s.copy(
                modelLists = s.modelLists + (provider.id to models),
                models = s.models + (provider.id to chosen),
                provider = s.provider?.takeIf { id -> vault.get(id) != null } ?: provider.id,
            )
        }
    }

    suspend fun check(provider: AiProvider) {
        val key = vault.get(provider) ?: return
        _checks.value = _checks.value + (provider.id to KeyCheck.Loading)
        try {
            val models = AiClient.listModels(provider, key)
            remember(provider, models)
            _checks.value = _checks.value + (provider.id to KeyCheck.Ok(models.size))
        } catch (e: Exception) {
            _checks.value = _checks.value + (provider.id to KeyCheck.Failed(e.message ?: tr("Не удалось проверить ключ")))
        }
    }

    fun chat(provider: AiProvider, model: String, system: String, messages: List<ChatMessage>): Flow<String> {
        val key = vault.get(provider) ?: throw AiException(tr("Нет ключа для {0}", provider.title))
        return flow {
            var started = false
            try {
                AiClient.streamChat(provider, key, model, system, messages).collect { piece ->
                    started = true
                    emit(piece)
                }
            } catch (e: AiModelGoneException) {
                if (started) throw e
                val fresh = runCatching { AiClient.listModels(provider, key) }.getOrNull()?.takeIf { it.isNotEmpty() } ?: throw e
                if (fresh.any { it.id == model }) throw e
                remember(provider, fresh)
                val next = store.settings.value.models[provider.id]?.takeIf { it != model } ?: fresh.firstOrNull { it.id != model }?.id ?: throw e
                emitAll(AiClient.streamChat(provider, key, next, system, messages))
            }
        }
    }
}
