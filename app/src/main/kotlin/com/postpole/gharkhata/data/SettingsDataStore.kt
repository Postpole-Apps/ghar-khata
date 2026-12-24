package com.postpole.gharkhata.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * Builds the app's single settings DataStore. A corrupt file is replaced by empty preferences
 * (so every setting reads as its default) and [onCorruption] is called once with the exception.
 * Room data, backups and the Play purchase live elsewhere and are not touched.
 */
internal fun createSettingsDataStore(
    scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
    onCorruption: (Throwable) -> Unit = {},
    file: () -> File,
): DataStore<Preferences> = PreferenceDataStoreFactory.create(
    corruptionHandler = ReplaceFileCorruptionHandler { e ->
        runCatching { onCorruption(e) }
        emptyPreferences()
    },
    scope = scope,
    produceFile = file,
)
