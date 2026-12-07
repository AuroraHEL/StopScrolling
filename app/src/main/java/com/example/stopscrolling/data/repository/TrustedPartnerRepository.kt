package com.example.stopscrolling.data.repository

import com.example.stopscrolling.data.TrustedPartner
import kotlinx.coroutines.flow.Flow

/*
 * Repository for the trusted partner (US-26).
 * The unlock request (US-23) reads it to know who to ask.
 */
interface TrustedPartnerRepository {

    /*
     * Observes the saved partner. It is null when no partner is chosen.
     */
    val partner: Flow<TrustedPartner?>

    /*
     * Saves [partner]. It replaces the old one.
     */
    suspend fun savePartner(partner: TrustedPartner)

    /*
     * Removes the saved partner.
     */
    suspend fun clearPartner()
}
