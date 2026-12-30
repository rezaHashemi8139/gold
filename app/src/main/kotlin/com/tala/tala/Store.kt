package com.tala.tala

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.first

/**
 * Settings saved on the phone. The file name and all the keys are the ones the
 * earlier (Flutter) version of the app used, so updating keeps the user's
 * settings. Don't rename them.
 */
val Context.store: DataStore<Preferences> by preferencesDataStore("FlutterSharedPreferences")

/** The saved value, or null if there is none or the store can't be read. */
suspend fun <T> DataStore<Preferences>.read(key: Preferences.Key<T>): T? = try {
    data.first()[key]
} catch (e: IOException) {
    Log.w(TAG, "Loading ${key.name} failed", e)
    null
}

/** Applies all changes made by [change] at once. */
suspend fun DataStore<Preferences>.write(change: (MutablePreferences) -> Unit) {
    try {
        edit { change(it) }
    } catch (e: IOException) {
        Log.w(TAG, "Saving settings failed", e)
    }
}
