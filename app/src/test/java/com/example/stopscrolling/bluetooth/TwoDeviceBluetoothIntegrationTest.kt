package com.example.stopscrolling.bluetooth

import com.example.stopscrolling.data.TrustedPartner
import com.example.stopscrolling.friendrequest.DecisionResult
import com.example.stopscrolling.friendrequest.FriendUnlockError
import com.example.stopscrolling.friendrequest.FriendUnlockRequestManager
import com.example.stopscrolling.friendrequest.FriendUnlockState
import com.example.stopscrolling.friendrequest.IncomingRequestHandler
import com.example.stopscrolling.friendrequest.IncomingUnlockRequestRepository
import com.example.stopscrolling.friendrequest.PendingUnlockRequest
import com.example.stopscrolling.friendrequest.ReceiveResult
import com.example.stopscrolling.friendrequest.RfcommFriendUnlockTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.PipedInputStream
import java.io.PipedOutputStream

/**
 * End-to-end two-device Classic Bluetooth integration test suite (PC-04 / US-23, US-24, US-25, US-26).
 *
 * Simulates real-time physical device interaction between Device A (Requester Phone)
 * and Device B (Partner Phone) over socket pipe channels, verifying:
 * 1. Device A sends an unlock request to Device B over RFCOMM transport.
 * 2. Device B verifies caller MAC address against US-26 trusted partner configuration.
 * 3. Device B receives request into [IncomingUnlockRequestRepository] and approves/denies it.
 * 4. Response is transmitted back across RFCOMM socket framing to Device A.
 * 5. Device A receives [FriendUnlockState.Approved] or [FriendUnlockState.Denied].
 * 6. US-25 single extension enforcement: [consumeApprovalForExtension] grants +15 min once per request ID.
 * 7. Security: Untrusted device MAC addresses are rejected immediately without storing or notifying.
 * 8. Fallback: Partner disconnects or timeouts are caught cleanly without hanging or crashing.
 */
class TwoDeviceBluetoothIntegrationTest {

    private val requesterMac = "11:22:33:44:55:66"
    private val partnerMac = "AA:BB:CC:DD:EE:FF"
    private val untrustedMac = "99:88:77:66:55:44"

    private fun createConnectedPipes(
        remoteAddressForA: String,
        remoteAddressForB: String
    ): Pair<FakeConnection, FakeConnection> {
        val pipeAtoB_out = PipedOutputStream()
        val pipeAtoB_in = PipedInputStream(pipeAtoB_out, 4096)

        val pipeBtoA_out = PipedOutputStream()
        val pipeBtoA_in = PipedInputStream(pipeBtoA_out, 4096)

        val connectionA = FakeConnection(
            remoteAddress = remoteAddressForA,
            input = pipeBtoA_in,
            output = pipeAtoB_out
        )

        val connectionB = FakeConnection(
            remoteAddress = remoteAddressForB,
            input = pipeAtoB_in,
            output = pipeBtoA_out
        )

        return Pair(connectionA, connectionB)
    }

    @Test
    fun twoDeviceFlow_approvalRoundtrip_grantsExtensionOnce() = runBlocking {
        val (connA, connB) = createConnectedPipes(
            remoteAddressForA = partnerMac,
            remoteAddressForB = requesterMac
        )

        val repoB = IncomingUnlockRequestRepository()
        val trustedPartnerB = TrustedPartner(name = "Adeline's Phone", address = requesterMac)

        val handlerB = IncomingRequestHandler(
            repository = repoB,
            trustedPartner = { trustedPartnerB },
            scope = this,
            onAccepted = { true }
        )

        val clientA = RfcommClient(connector = FakeConnector { connA })
        val transportA = RfcommFriendUnlockTransport(client = clientA, timeoutMillis = 5_000L)
        val managerA = FriendUnlockRequestManager(
            transport = transportA,
            timeoutMillis = 5_000L,
            requestIdGenerator = { "req-two-device-approve" }
        )

        // Device B listens for incoming request on background job
        val deviceBJob = launch(Dispatchers.IO) {
            val lineFromA = LineFraming.readLine(connB.input)
            assertNotNull(lineFromA)
            val incoming = IncomingRequest(connection = connB, line = lineFromA!!)
            val accepted = handlerB.handle(incoming)
            assertTrue(accepted)
        }

        // Device A sends unlock request asynchronously
        val requestAJob = async(Dispatchers.IO) {
            managerA.sendRequest(partnerAddress = partnerMac, groupName = "Social Media")
        }

        // Wait for Device B to receive request in repository
        withTimeout(5_000L) {
            while (repoB.requests.value.isEmpty()) {
                delay(20L)
            }
        }

        val pendingList = repoB.requests.value
        assertEquals(1, pendingList.size)
        val pendingRequest: PendingUnlockRequest = pendingList.first()
        assertEquals("req-two-device-approve", pendingRequest.payload.requestId)
        assertEquals("Social Media", pendingRequest.payload.groupName)
        assertEquals("Adeline's Phone", pendingRequest.requesterName)

        // Device B approves the request
        val decision = repoB.decide("req-two-device-approve", approve = true)
        assertTrue(decision is DecisionResult.Sent && (decision as DecisionResult.Sent).approved)

        // Device A receives approval response
        val finalState = requestAJob.await()
        deviceBJob.join()

        assertEquals(FriendUnlockState.Approved("req-two-device-approve"), finalState)

        // US-25: +15 minute extension granted exactly once
        assertTrue(managerA.consumeApprovalForExtension("req-two-device-approve"))
        assertFalse(managerA.consumeApprovalForExtension("req-two-device-approve"))

        assertTrue(connA.closed)
        assertTrue(connB.closed)
    }

    @Test
    fun twoDeviceFlow_denialRoundtrip_refusesExtensionAndKeepsBlocked() = runBlocking {
        val (connA, connB) = createConnectedPipes(
            remoteAddressForA = partnerMac,
            remoteAddressForB = requesterMac
        )

        val repoB = IncomingUnlockRequestRepository()
        val trustedPartnerB = TrustedPartner(name = "Adeline's Phone", address = requesterMac)

        val handlerB = IncomingRequestHandler(
            repository = repoB,
            trustedPartner = { trustedPartnerB },
            scope = this,
            onAccepted = { true }
        )

        val clientA = RfcommClient(connector = FakeConnector { connA })
        val transportA = RfcommFriendUnlockTransport(client = clientA, timeoutMillis = 5_000L)
        val managerA = FriendUnlockRequestManager(
            transport = transportA,
            timeoutMillis = 5_000L,
            requestIdGenerator = { "req-two-device-deny" }
        )

        val deviceBJob = launch(Dispatchers.IO) {
            val lineFromA = LineFraming.readLine(connB.input)
            assertNotNull(lineFromA)
            val incoming = IncomingRequest(connection = connB, line = lineFromA!!)
            handlerB.handle(incoming)
        }

        val requestAJob = async(Dispatchers.IO) {
            managerA.sendRequest(partnerAddress = partnerMac, groupName = "Gaming")
        }

        withTimeout(5_000L) {
            while (repoB.requests.value.isEmpty()) {
                delay(20L)
            }
        }

        // Device B denies request
        val decision = repoB.decide("req-two-device-deny", approve = false)
        assertTrue(decision is DecisionResult.Sent && !(decision as DecisionResult.Sent).approved)

        val finalState = requestAJob.await()
        deviceBJob.join()

        assertEquals(FriendUnlockState.Denied("req-two-device-deny"), finalState)

        // Extension is refused for denied requests
        assertFalse(managerA.consumeApprovalForExtension("req-two-device-deny"))

        assertTrue(connA.closed)
        assertTrue(connB.closed)
    }

    @Test
    fun security_untrustedDeviceMac_isRejectedWithoutNotifyingOrStoring() = runBlocking {
        val (connC, connB) = createConnectedPipes(
            remoteAddressForA = partnerMac,
            remoteAddressForB = untrustedMac // Untrusted MAC address!
        )

        val repoB = IncomingUnlockRequestRepository()
        val trustedPartnerB = TrustedPartner(name = "Adeline's Phone", address = requesterMac)

        var notified = false
        val handlerB = IncomingRequestHandler(
            repository = repoB,
            trustedPartner = { trustedPartnerB },
            scope = this,
            onAccepted = {
                notified = true
                true
            }
        )

        // Untrusted phone sends encoded request
        val payloadStr = "{\"type\":\"unlock_request\",\"version\":1,\"requestId\":\"req-untrusted\",\"groupName\":\"Social\",\"extensionMinutes\":15,\"timestampMillis\":1700000000000}\n"
        connC.output.write(payloadStr.toByteArray(Charsets.UTF_8))
        connC.output.flush()

        val lineFromC = LineFraming.readLine(connB.input)
        assertNotNull(lineFromC)
        val incoming = IncomingRequest(connection = connB, line = lineFromC!!)

        val accepted = handlerB.handle(incoming)

        // Rejected immediately by IncomingRequestHandler
        assertFalse(accepted)
        assertFalse(notified)
        assertTrue(repoB.requests.value.isEmpty())
        assertTrue(connB.closed)
    }

    @Test
    fun fallback_partnerDisconnectMidTransmission_handlesErrorSafely() = runBlocking {
        val connA = FakeConnection(
            remoteAddress = partnerMac,
            input = WaitingInputStream().apply { release() }, // Disconnected input
            output = BrokenOutputStream() // Fails output write
        )

        val clientA = RfcommClient(connector = FakeConnector { connA })
        val transportA = RfcommFriendUnlockTransport(client = clientA, timeoutMillis = 1_000L)
        val managerA = FriendUnlockRequestManager(
            transport = transportA,
            timeoutMillis = 1_000L,
            requestIdGenerator = { "req-disconnect" }
        )

        val result = managerA.sendRequest(partnerAddress = partnerMac, groupName = "Social")

        assertTrue(result is FriendUnlockState.Error)
        val errorState = result as FriendUnlockState.Error
        assertTrue(
            errorState.error == FriendUnlockError.PARTNER_OFFLINE ||
                errorState.error == FriendUnlockError.CONNECTION_LOST ||
                errorState.error == FriendUnlockError.TIMEOUT
        )

        // Verify overlay extension cannot be consumed
        assertFalse(managerA.consumeApprovalForExtension("req-disconnect"))
    }
}
