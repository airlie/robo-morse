package com.robomorse.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

/** Settings in the same DataStore file and keys as before the app was shared with the web. */
class DataStorePrefs(context: Context) : PrefStore {
    private val store = context.dataStore

    override val data: Flow<Map<String, Any>> = store.data.map { p -> p.asMap().mapKeys { it.key.name } }

    override suspend fun edit(block: (MutableMap<String, Any>) -> Unit) {
        store.edit { p ->
            val before = p.asMap().mapKeys { it.key.name }
            val after = before.toMutableMap().also(block)
            for (name in before.keys - after.keys) {
                p.asMap().keys.filter { it.name == name }.forEach { p.remove(it) }
            }
            for ((name, value) in after) {
                if (before[name] == value) continue
                when (value) {
                    is Boolean -> p[booleanPreferencesKey(name)] = value
                    is Int -> p[intPreferencesKey(name)] = value
                    is Long -> p[longPreferencesKey(name)] = value
                    is Float -> p[floatPreferencesKey(name)] = value
                    is String -> p[stringPreferencesKey(name)] = value
                }
            }
        }
    }
}

