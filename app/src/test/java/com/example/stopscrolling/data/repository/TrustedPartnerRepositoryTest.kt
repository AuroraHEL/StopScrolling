package com.example.stopscrolling.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.stopscrolling.data.TrustedPartner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/*
 * Tests the repository with a DataStore that keeps the data in memory.
 * The real DataStore writes a temporary file and renames it. On Windows this
 * rename fails when the file already exists, so a test that saves twice failed.
 * With an in-memory DataStore the tests do not depend on the computer.
 */
class TrustedPartnerRepositoryTest {

    /*
     * A DataStore that does not use any file. edit() calls updateData(),
     * so the repository works the same way as with the real DataStore.
     */
    private class InMemoryDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())

        override val data: Flow<Preferences> = state

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences
        ): Preferences {
            val updated = transform(state.value)
            state.value = updated
            return updated
        }
    }

    private fun createDataStore(): DataStore<Preferences> = InMemoryDataStore()

    private val pixel = TrustedPartner(name = "Pixel", address = "AA:AA:AA:AA:AA:01")
    private val galaxy = TrustedPartner(name = "Galaxy", address = "AA:AA:AA:AA:AA:02")

    @Test
    fun `there is no partner at the start`() = runBlocking {
        val repository = TrustedPartnerRepositoryImpl(createDataStore())

        assertNull(repository.partner.first())
    }

    @Test
    fun `a saved partner is read back`() = runBlocking {
        val repository = TrustedPartnerRepositoryImpl(createDataStore())

        repository.savePartner(pixel)

        assertEquals(pixel, repository.partner.first())
    }

    @Test
    fun `saving again replaces the partner`() = runBlocking {
        val repository = TrustedPartnerRepositoryImpl(createDataStore())

        repository.savePartner(pixel)
        repository.savePartner(galaxy)

        assertEquals(galaxy, repository.partner.first())
    }

    @Test
    fun `clearing removes the partner`() = runBlocking {
        val repository = TrustedPartnerRepositoryImpl(createDataStore())

        repository.savePartner(pixel)
        repository.clearPartner()

        assertNull(repository.partner.first())
    }

    @Test
    fun `a missing name falls back to the address`() = runBlocking {
        val dataStore = createDataStore()
        val repository = TrustedPartnerRepositoryImpl(dataStore)

        dataStore.edit { it[stringPreferencesKey("partner_address")] = "AA:AA:AA:AA:AA:03" }

        assertEquals(
            TrustedPartner(name = "AA:AA:AA:AA:AA:03", address = "AA:AA:AA:AA:AA:03"),
            repository.partner.first()
        )
    }

    @Test
    fun `an empty name falls back to the address`() = runBlocking {
        val dataStore = createDataStore()
        val repository = TrustedPartnerRepositoryImpl(dataStore)

        dataStore.edit {
            it[stringPreferencesKey("partner_name")] = ""
            it[stringPreferencesKey("partner_address")] = "AA:AA:AA:AA:AA:04"
        }

        assertEquals(
            TrustedPartner(name = "AA:AA:AA:AA:AA:04", address = "AA:AA:AA:AA:AA:04"),
            repository.partner.first()
        )
    }

    @Test
    fun `a blank address means there is no partner`() = runBlocking {
        val dataStore = createDataStore()
        val repository = TrustedPartnerRepositoryImpl(dataStore)

        dataStore.edit {
            it[stringPreferencesKey("partner_name")] = "Pixel"
            it[stringPreferencesKey("partner_address")] = " "
        }

        assertNull(repository.partner.first())
    }
}
