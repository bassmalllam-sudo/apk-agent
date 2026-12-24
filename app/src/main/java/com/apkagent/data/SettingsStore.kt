package com.apkagent.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "apk_agent_settings")

private val json = Json { ignoreUnknownKeys = true }

class SettingsStore(private val context: Context) {
    private object Keys {
        val BASE_URL = stringPreferencesKey("base_url")
        val API_KEY = stringPreferencesKey("api_key")
        val MODEL = stringPreferencesKey("model")
        val PROVIDER_ENABLED = booleanPreferencesKey("provider_enabled")
        val ASK_BEFORE_EDIT = booleanPreferencesKey("ask_before_edit")
        val MAX_ROUNDS = intPreferencesKey("max_rounds")
        val MAX_TOOLS = intPreferencesKey("max_tools")
        val COLORS = stringPreferencesKey("agent_colors")
        val CUSTOM_SKILLS = stringPreferencesKey("custom_skills")
        val ENABLED_SKILLS = stringPreferencesKey("enabled_skills")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        val savedColors = runCatching {
            json.decodeFromString<Map<String, Long>>(p[Keys.COLORS] ?: "{}")
        }.getOrDefault(emptyMap())
        val colors = AgentRole.entries.associateWith { role -> savedColors[role.name] ?: role.defaultColor }
        val customSkills = runCatching {
            json.decodeFromString<List<Skill>>(p[Keys.CUSTOM_SKILLS] ?: "[]")
        }.getOrDefault(emptyList())
        val enabledSkills = runCatching {
            json.decodeFromString<List<String>>(p[Keys.ENABLED_SKILLS] ?: "[]")
        }.getOrDefault(emptyList()).toSet()

        AppSettings(
            provider = ProviderConfig(
                baseUrl = p[Keys.BASE_URL] ?: ProviderConfig().baseUrl,
                apiKey = p[Keys.API_KEY] ?: "",
                model = p[Keys.MODEL] ?: ProviderConfig().model,
                enabled = p[Keys.PROVIDER_ENABLED] ?: true,
            ),
            agentColors = colors,
            askBeforeEdit = p[Keys.ASK_BEFORE_EDIT] ?: false,
            maxAgentRounds = p[Keys.MAX_ROUNDS] ?: 0,
            maxToolCalls = p[Keys.MAX_TOOLS] ?: 0,
            customSkills = customSkills,
            enabledSkills = enabledSkills,
        )
    }

    suspend fun saveProvider(config: ProviderConfig) {
        context.dataStore.edit { p ->
            p[Keys.BASE_URL] = config.baseUrl.trim().trimEnd('/')
            p[Keys.API_KEY] = config.apiKey.trim()
            p[Keys.MODEL] = config.model.trim()
            p[Keys.PROVIDER_ENABLED] = config.enabled
        }
    }

    suspend fun setAgentColor(role: AgentRole, color: Long) {
        context.dataStore.edit { p ->
            val map = runCatching {
                json.decodeFromString<MutableMap<String, Long>>(p[Keys.COLORS] ?: "{}")
            }.getOrDefault(mutableMapOf())
            map[role.name] = color
            p[Keys.COLORS] = json.encodeToString(map)
        }
    }

    suspend fun setAskBeforeEdit(value: Boolean) {
        context.dataStore.edit { p -> p[Keys.ASK_BEFORE_EDIT] = value }
    }

    suspend fun setLimits(rounds: Int, tools: Int) {
        context.dataStore.edit { p ->
            p[Keys.MAX_ROUNDS] = rounds
            p[Keys.MAX_TOOLS] = tools
        }
    }

    suspend fun addCustomSkill(title: String, description: String = "") {
        context.dataStore.edit { p ->
            val list = runCatching {
                json.decodeFromString<MutableList<Skill>>(p[Keys.CUSTOM_SKILLS] ?: "[]")
            }.getOrDefault(mutableListOf())
            list.add(Skill("custom_${System.currentTimeMillis()}", title, description, builtIn = false))
            p[Keys.CUSTOM_SKILLS] = json.encodeToString(list)
        }
    }

    suspend fun deleteCustomSkill(id: String) {
        context.dataStore.edit { p ->
            val list = runCatching {
                json.decodeFromString<List<Skill>>(p[Keys.CUSTOM_SKILLS] ?: "[]")
            }.getOrDefault(emptyList()).filterNot { it.id == id }
            p[Keys.CUSTOM_SKILLS] = json.encodeToString(list)
        }
    }

    suspend fun toggleSkill(id: String, enabled: Boolean) {
        context.dataStore.edit { p ->
            val set = runCatching {
                json.decodeFromString<List<String>>(p[Keys.ENABLED_SKILLS] ?: "[]")
            }.getOrDefault(emptyList()).toMutableSet()
            if (enabled) set.add(id) else set.remove(id)
            p[Keys.ENABLED_SKILLS] = json.encodeToString(set.toList())
        }
    }
}
