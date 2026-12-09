package com.example.stopscrolling.friendrequest

import com.example.stopscrolling.bluetooth.FakeConnection
import com.example.stopscrolling.bluetooth.FakeConnector
import com.example.stopscrolling.bluetooth.LineFraming
import com.example.stopscrolling.bluetooth.RfcommClient
import com.example.stopscrolling.bluetooth.RfcommError
import com.example.stopscrolling.bluetooth.RfcommException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class RfcommFriendUnlockTransportTest {

    private val partnerAddress = "AA:BB:CC:DD:EE:FF"

    private val samplePayload = UnlockRequestPayload(
        requestId = "req-101",
        groupName = "Social Media",
        extensionMinutes = 15,
        timestampMillis = 1_700_000_000_000L
    )

    @Test
    fun sendUnlockRequest_approvedResponse_encodesRequestAndParsesApproved() = runBlocking {
        val output = ByteArrayOutputStream()
        val responseLine = UnlockMessageCodec.encodeResponse(UnlockResponse.Approved("req-101"))
        val connection = FakeConnection(
            remoteAddress = partnerAddress,
            input = ByteArrayInputStream(LineFraming.encode(responseLine)),
            output = output
        )
        val connector = FakeConnector { connection }
        val transport = RfcommFriendUnlockTransport(RfcommClient(connector))

        val result = transport.sendUnlockRequest(partnerAddress, samplePayload)

        assertEquals(partnerAddress, connector.lastAddress)
        assertEquals(
            FriendUnlockTransportResult.Response(UnlockResponse.Approved("req-101")),
            result
        )
        assertTrue(connection.closed)

        // Verify the framed wire line parses back into the exact payload on the partner phone.
        val sentLine = LineFraming.readLine(ByteArrayInputStream(output.toByteArray()))
        assertEquals(samplePayload, UnlockMessageCodec.parseRequest(sentLine!!))
    }

    @Test
    fun sendUnlockRequest_deniedResponse_returnsDenied() = runBlocking {
        val responseLine = UnlockMessageCodec.encodeResponse(UnlockResponse.Denied("req-101"))
        val connection = FakeConnection(
            remoteAddress = partnerAddress,
            input = ByteArrayInputStream(LineFraming.encode(responseLine))
        )
        val transport = RfcommFriendUnlockTransport(RfcommClient(FakeConnector { connection }))

        val result = transport.sendUnlockRequest(partnerAddress, samplePayload)

        assertEquals(
            FriendUnlockTransportResult.Response(UnlockResponse.Denied("req-101")),
            result
        )
    }

    @Test
    fun sendUnlockRequest_unparseableResponseLine_returnsInvalidResponse() = runBlocking {
        val connection = FakeConnection(
            remoteAddress = partnerAddress,
            input = ByteArrayInputStream(LineFraming.encode("""{"type":"unexpected"}"""))
        )
        val transport = RfcommFriendUnlockTransport(RfcommClient(FakeConnector { connection }))

        val result = transport.sendUnlockRequest(partnerAddress, samplePayload)

        assertTrue(result is FriendUnlockTransportResult.Failure)
        assertEquals(
            FriendUnlockError.INVALID_RESPONSE,
            (result as FriendUnlockTransportResult.Failure).error
        )
    }

    @Test
    fun sendUnlockRequest_rfcommFailure_mapsErrorToFriendUnlockError() = runBlocking {
        val connector = FakeConnector {
            throw RfcommException(RfcommError.BLUETOOTH_OFF, "Bluetooth is off")
        }
        val transport = RfcommFriendUnlockTransport(RfcommClient(connector))

        val result = transport.sendUnlockRequest(partnerAddress, samplePayload)

        assertEquals(
            FriendUnlockTransportResult.Failure(
                error = FriendUnlockError.BLUETOOTH_OFF,
                details = "Bluetooth is off"
            ),
            result
        )
    }

    @Test
    fun toFriendUnlockError_mapsEveryRfcommErrorOneToOne() {
        val expected = mapOf(
            RfcommError.TIMEOUT to FriendUnlockError.TIMEOUT,
            RfcommError.PARTNER_OFFLINE to FriendUnlockError.PARTNER_OFFLINE,
            RfcommError.CONNECTION_LOST to FriendUnlockError.CONNECTION_LOST,
            RfcommError.BLUETOOTH_OFF to FriendUnlockError.BLUETOOTH_OFF,
            RfcommError.PERMISSION_DENIED to FriendUnlockError.PERMISSION_DENIED,
            RfcommError.INVALID_RESPONSE to FriendUnlockError.INVALID_RESPONSE,
            RfcommError.UNKNOWN to FriendUnlockError.UNKNOWN
        )

        assertEquals(RfcommError.entries.toSet(), expected.keys)
        RfcommError.entries.forEach { error ->
            assertEquals(expected.getValue(error), error.toFriendUnlockError())
        }
    }

    @Test
    fun endToEndWireProtocol_requesterManagerMatchesPartnerRepositoryCodec() = runBlocking {
        val partnerRepository = IncomingUnlockRequestRepository(clock = { 1_000L })
        val partnerChannel = FakeUnlockResponseChannel()

        val connector = FakeConnector {
            val requestCapture = ByteArrayOutputStream()
            // Simulate partner receiving the encoded request and approving it via IncomingUnlockRequestRepository.
            val encodedReq = UnlockMessageCodec.encodeRequest(
                UnlockRequestPayload("req-e2e", "Social Media", 15, 5_000L)
            )
            val receiveResult = partnerRepository.receive(encodedReq, "Malak's Phone", partnerChannel)
            assertTrue(receiveResult is ReceiveResult.Accepted)
            val decision = runBlocking { partnerRepository.decide("req-e2e", approve = true) }
            assertEquals(DecisionResult.Sent(approved = true), decision)

            val responseBytes = LineFraming.encode(partnerChannel.sentLines.single())
            FakeConnection(
                remoteAddress = partnerAddress,
                input = ByteArrayInputStream(responseBytes),
                output = requestCapture
            )
        }

        val transport = RfcommFriendUnlockTransport(RfcommClient(connector))
        val manager = FriendUnlockRequestManager(
            transport = transport,
            requestIdGenerator = { "req-e2e" },
            clock = { 5_000L }
        )

        val state = manager.sendRequest(partnerAddress, "Social Media")

        assertEquals(FriendUnlockState.Approved("req-e2e"), state)
        assertTrue(manager.consumeApprovalForExtension("req-e2e"))
        assertFalse(manager.consumeApprovalForExtension("req-e2e"))
    }
}