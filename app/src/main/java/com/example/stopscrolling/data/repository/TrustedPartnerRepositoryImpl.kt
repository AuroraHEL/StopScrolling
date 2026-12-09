package com.example.stopscrolling.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.stopscrolling.data.TrustedPartner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.trustedPartnerDataStore by preferencesDataStore(
    name = "trusted_partner"
)

/*
 * DataStore implementation of TrustedPartnerRepository.
 * The partner stays saved when the app is closed.
 */
class TrustedPartnerRepositoryImpl(
    private val dataStore: DataStore<Preferences>
) : TrustedPartnerRepository {

    constructor(context: Context) : this(
        context.applicationContext.trustedPartnerDataStore
    )

    private companion object {
        val PARTNER_NAME = stringPreferencesKey("partner_name")
        val PARTNER_ADDRESS = stringPreferencesKey("partner_address")
    }

    /*
     * Reads the saved partner. Without an address there is no partner.
     * If the name is missing or empty, the address is shown instead.
     */
    override val partner: Flow<TrustedPartner?> =
        dataStore.data.map { saved ->
            val address = saved[PARTNER_ADDRESS]

            if (address.isNullOrBlank()) {
                null
            } else {
                TrustedPartner(
                    name = saved[PARTNER_NAME]?.takeIf { it.isNotBlank() } ?: address,
                    address = address
                )
            }
        }

    override suspend fun savePartner(partner: TrustedPartner) {
        dataStore.edit { saved ->
            saved[PARTNER_NAME] = partner.name
            saved[PARTNER_ADDRESS] = partner.address
        }
    }

    override suspend fun clearPartner() {
        dataStore.edit { saved ->
            saved.remove(PARTNER_NAME)
            saved.remove(PARTNER_ADDRESS)
        }
    }
}
