package com.example.stopscrolling.data

/*
 * The phone of the trusted partner (US-26): the person who can approve our unlock requests.
 * It is identified by its Bluetooth [address]. The [name] is only shown to the user.
 */
data class TrustedPartner(
    val name: String,
    val address: String
)
