package com.cap0.studio.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cap0.studio.BuildConfig
import com.cap0.studio.data.model.BodyProfile
import com.cap0.studio.data.model.FitState
import com.cap0.studio.data.model.Slot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.cap0Prefs by preferencesDataStore(name = "cap0_settings")

data class Settings(
    val darkTheme: Boolean = true,
    val body: BodyProfile = BodyProfile(),
    val geminiKey: String = "",
    val geminiModel: String = DEFAULT_MODEL,
    val haptics: Boolean = true,
    val equipped: Map<Slot, Long> = emptyMap(),
    val fit: FitState = FitState(),
    val seeded: Boolean = false,
    val loaded: Boolean = false,
) {
    val effectiveGeminiKey: String get() = geminiKey.ifBlank { BuildConfig.GEMINI_API_KEY }

    companion object {
        const val DEFAULT_MODEL = "gemini-2.5-flash"
    }
}

class SettingsStore(private val context: Context) {
    private object K {
        val dark = booleanPreferencesKey("dark")
        val height = floatPreferencesKey("body_height")
        val build = floatPreferencesKey("body_build")
        val shoulders = floatPreferencesKey("body_shoulders")
        val skin = intPreferencesKey("body_skin")
        val key = stringPreferencesKey("gemini_key")
        val model = stringPreferencesKey("gemini_model")
        val haptics = booleanPreferencesKey("haptics")
        val equipped = stringPreferencesKey("equipped")
        val fit = stringPreferencesKey("fit")
        val seeded = booleanPreferencesKey("seeded")
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val equippedSer = MapSerializer(Slot.serializer(), Long.serializer())

    val settings: Flow<Settings> = context.cap0Prefs.data.map { p -> read(p) }

    private fun read(p: Preferences) = Settings(
        darkTheme = p[K.dark] ?: true,
        body = BodyProfile(
            heightCm = p[K.height] ?: 178f,
            build = p[K.build] ?: 0.5f,
            shoulders = p[K.shoulders] ?: 0.5f,
            skinTone = p[K.skin] ?: 2,
        ),
        geminiKey = p[K.key] ?: "",
        geminiModel = p[K.model] ?: Settings.DEFAULT_MODEL,
        haptics = p[K.haptics] ?: true,
        equipped = p[K.equipped]?.let { runCatching { json.decodeFromString(equippedSer, it) }.getOrNull() } ?: emptyMap(),
        fit = p[K.fit]?.let { runCatching { json.decodeFromString(FitState.serializer(), it) }.getOrNull() } ?: FitState(),
        seeded = p[K.seeded] ?: false,
        loaded = true,
    )

    suspend fun current(): Settings = settings.first()

    suspend fun setDark(v: Boolean) = context.cap0Prefs.edit { it[K.dark] = v }
    suspend fun setBody(b: BodyProfile) = context.cap0Prefs.edit {
        it[K.height] = b.heightCm; it[K.build] = b.build; it[K.shoulders] = b.shoulders; it[K.skin] = b.skinTone
    }
    suspend fun setGemini(key: String, model: String) = context.cap0Prefs.edit {
        it[K.key] = key.trim(); it[K.model] = model.trim().ifBlank { Settings.DEFAULT_MODEL }
    }
    suspend fun setHaptics(v: Boolean) = context.cap0Prefs.edit { it[K.haptics] = v }
    suspend fun setEquipped(map: Map<Slot, Long>, fit: FitState) = context.cap0Prefs.edit {
        it[K.equipped] = json.encodeToString(equippedSer, map)
        it[K.fit] = json.encodeToString(FitState.serializer(), fit)
    }
    suspend fun setSeeded(v: Boolean) = context.cap0Prefs.edit { it[K.seeded] = v }
}
