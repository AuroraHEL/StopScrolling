package com.example.stopscrolling.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.stopscrolling.data.TrustedPartner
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

/*
 * Tests the real DataStore code with a temporary file, so no phone is needed.
 */
class TrustedPartnerRepositoryTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun createDataStore(): DataStore<Preferences> {
        return PreferenceDataStoreFactory.create(scope = scope) {
            File(temporaryFolder.root, "partner.preferences_pb")
        }
    }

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
