package com.postpole.gharkhata.data

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsDataStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val key = stringPreferencesKey("k")

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun corruptFile_readsDefaults_reportsOnce_andLaterWriteSucceeds() = runBlocking {
        val file = File(tmp.root, "settings.preferences_pb").apply {
            writeBytes(byteArrayOf(0x7F, 0x00, 0x13, 0x37, 0xFF.toByte(), 0xAB.toByte(), 0x01))
        }
        val reported = mutableListOf<Throwable>()
        val store = createSettingsDataStore(scope, { reported += it }) { file }

        assertNull(store.data.first()[key])
        assertNull(store.data.first()[key])
        assertEquals(1, reported.size)

        store.edit { it[key] = "v" }
        assertEquals("v", store.data.first()[key])
        assertEquals(1, reported.size)
    }

    @Test
    fun validFile_roundTripsUnchanged_andReportsNothing() = runBlocking {
        val file = File(tmp.root, "settings.preferences_pb")
        val reported = mutableListOf<Throwable>()
        val first = createSettingsDataStore(scope, { reported += it }) { file }
        first.edit { it[key] = "kept" }

        val secondScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val second = createSettingsDataStore(secondScope, { reported += it }) { file }
            // Reading a fresh store over the same file needs the first one to release it; the
            // first store's write is already durable, so cancel it before reopening.
            scope.cancel()
            assertEquals("kept", second.data.first()[key])
        } finally {
            secondScope.cancel()
        }
        assertEquals(0, reported.size)
    }
}
