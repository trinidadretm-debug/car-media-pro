package com.carmedia.pro.presentation.dashboard.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.platform.LocalContext

/**
 * Estado de UI (categoría/vista elegida) que persiste al cambiar de módulo y
 * entre reinicios de la app, hasta que el usuario lo cambie.
 */
private const val UI_PREFS = "ui_view_state"

private class PrefsBackedState<T>(
    initial: T,
    private val save: (T) -> Unit
) : MutableState<T> {
    private val inner = mutableStateOf(initial, structuralEqualityPolicy<T>())
    override var value: T
        get() = inner.value
        set(v) {
            if (v != inner.value) {
                inner.value = v
                save(v)
            }
        }
    override fun component1(): T = value
    override fun component2(): (T) -> Unit = { value = it }
}

@Composable
fun rememberPersistedString(key: String, default: String): MutableState<String> {
    val prefs = LocalContext.current.applicationContext
        .getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
    return remember(key) {
        PrefsBackedState(prefs.getString(key, default) ?: default) {
            prefs.edit().putString(key, it).apply()
        }
    }
}

@Composable
fun rememberPersistedNullableString(key: String): MutableState<String?> {
    val prefs = LocalContext.current.applicationContext
        .getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
    return remember(key) {
        PrefsBackedState(prefs.getString(key, null)) {
            if (it == null) prefs.edit().remove(key).apply()
            else prefs.edit().putString(key, it).apply()
        }
    }
}

@Composable
fun rememberPersistedBoolean(key: String, default: Boolean): MutableState<Boolean> {
    val prefs = LocalContext.current.applicationContext
        .getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
    return remember(key) {
        PrefsBackedState(prefs.getBoolean(key, default)) {
            prefs.edit().putBoolean(key, it).apply()
        }
    }
}
