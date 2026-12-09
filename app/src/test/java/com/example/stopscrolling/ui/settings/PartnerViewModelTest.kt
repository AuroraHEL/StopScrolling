package com.example.stopscrolling.ui.settings

import com.example.stopscrolling.bluetooth.PairedDevice
import com.example.stopscrolling.bluetooth.PairedDevicesProvider
import com.example.stopscrolling.data.TrustedPartner
import com.example.stopscrolling.data.repository.TrustedPartnerRepository
import com.example.stopscrolling.permission.PermissionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PartnerViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val pixel = PairedDevice(name = "Pixel", address = "AA:AA:AA:AA:AA:01")
    private val galaxy = PairedDevice(name = "Galaxy", address = "AA:AA:AA:AA:AA:02")

    private lateinit var repository: FakeTrustedPartnerRepository
    private lateinit var bluetooth: FakePairedDevices

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        repository = FakeTrustedPartnerRepository()
        bluetooth = FakePairedDevices(devices = listOf(pixel, galaxy))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = PartnerViewModel(repository, bluetooth)

    // ---------- saved partner ----------

    @Test
    fun `the saved partner is shown`() = runTest {
        val saved = TrustedPartner(name = "Pixel", address = "AA:AA:AA:AA:AA:01")
        repository.saved.value = saved

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(saved, viewModel.uiState.value.partner)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `without a saved partner there is none`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.partner)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    // ---------- the list of paired phones ----------

    @Test
    fun `the paired phones are listed when everything works`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertEquals(PartnerPickerStatus.READY, state.status)
        assertEquals(listOf(pixel, galaxy), state.pairedDevices)
    }

    @Test
    fun `no paired phone is reported`() = runTest {
        bluetooth.devices = emptyList()

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(PartnerPickerStatus.NO_PAIRED_DEVICES, viewModel.uiState.value.status)
    }

    @Test
    fun `Bluetooth turned off hides the list`() = runTest {
        bluetooth.bluetoothOn = false

        val viewModel = createViewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertEquals(PartnerPickerStatus.BLUETOOTH_OFF, state.status)
        assertTrue(state.pairedDevices.isEmpty())
    }

    @Test
    fun `a phone without Bluetooth is reported`() = runTest {
        bluetooth.bluetoothPresent = false

        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(PartnerPickerStatus.NOT_SUPPORTED, viewModel.uiState.value.status)
    }

    @Test
    fun `a missing permission is reported and the list stays empty`() = runTest {
        bluetooth.permissionGranted = false

        val viewModel = createViewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertEquals(PartnerPickerStatus.PERMISSION_MISSING, state.status)
        assertEquals(PermissionStatus.NOT_GRANTED, state.permission)
        assertTrue(state.pairedDevices.isEmpty())
    }

    @Test
    fun `an old Android version needs no permission`() = runTest {
        bluetooth.permissionNeeded = false

        val viewModel = createViewModel()
        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertEquals(PermissionStatus.NOT_NEEDED, state.permission)
        assertEquals(PartnerPickerStatus.READY, state.status)
    }

    // ---------- choosing and removing ----------

    @Test
    fun `choosing a phone saves its name and address`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.choosePartner(pixel)
        advanceUntilIdle()

        val expected = TrustedPartner(name = "Pixel", address = "AA:AA:AA:AA:AA:01")

        assertEquals(expected, repository.saved.value)
        assertEquals(expected, viewModel.uiState.value.partner)
    }

    @Test
    fun `choosing another phone replaces the partner`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.choosePartner(pixel)
        advanceUntilIdle()
        viewModel.choosePartner(galaxy)
        advanceUntilIdle()

        assertEquals("AA:AA:AA:AA:AA:02", viewModel.uiState.value.partner?.address)
    }

    @Test
    fun `removing the partner clears it`() = runTest {
        repository.saved.value = TrustedPartner(name = "Pixel", address = "AA:AA:AA:AA:AA:01")

        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.removePartner()
        advanceUntilIdle()

        assertNull(repository.saved.value)
        assertNull(viewModel.uiState.value.partner)
    }

    @Test
    fun `a failed save shows an error and the next save clears it`() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        repository.shouldFail = true
        viewModel.choosePartner(pixel)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.hasError)
        assertNull(repository.saved.value)

        repository.shouldFail = false
        viewModel.choosePartner(pixel)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.hasError)
        assertEquals("Pixel", repository.saved.value?.name)
    }

    // ---------- the permission question ----------

    @Test
    fun `the permission question is explained first`() = runTest {
        bluetooth.permissionGranted = false

        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.requestPermission()
        assertTrue(viewModel.uiState.value.showPermissionExplanation)

        viewModel.dismissPermissionExplanation()
        assertFalse(viewModel.uiState.value.showPermissionExplanation)
    }

    @Test
    fun `granting the permission shows the list`() = runTest {
        bluetooth.permissionGranted = false

        val viewModel = createViewModel()
        advanceUntilIdle()

        // The user says yes in the system question
        bluetooth.permissionGranted = true
        viewModel.onPermissionResult(granted = true, shouldShowRationale = false)

        val state = viewModel.uiState.value

        assertEquals(PermissionStatus.GRANTED, state.permission)
        assertEquals(PartnerPickerStatus.READY, state.status)
        assertEquals(listOf(pixel, galaxy), state.pairedDevices)
    }

    @Test
    fun `after a no the user can be asked again`() = runTest {
        bluetooth.permissionGranted = false

        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onPermissionResult(granted = false, shouldShowRationale = true)
        assertEquals(PermissionStatus.DENIED, viewModel.uiState.value.permission)
        assertEquals(PartnerPickerStatus.PERMISSION_MISSING, viewModel.uiState.value.status)

        viewModel.requestPermission()
        assertTrue(viewModel.uiState.value.showPermissionExplanation)
    }

    @Test
    fun `after dont ask again the question is not shown`() = runTest {
        bluetooth.permissionGranted = false

        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onPermissionResult(granted = false, shouldShowRationale = false)
        assertEquals(PermissionStatus.DENIED_PERMANENTLY, viewModel.uiState.value.permission)

        viewModel.requestPermission()
        assertFalse(viewModel.uiState.value.showPermissionExplanation)
    }

    // ---------- looking again when the screen is shown ----------

    @Test
    fun `refresh sees Bluetooth turned on and a new pairing`() = runTest {
        bluetooth.bluetoothOn = false
        bluetooth.devices = emptyList()

        val viewModel = createViewModel()
        advanceUntilIdle()
        assertEquals(PartnerPickerStatus.BLUETOOTH_OFF, viewModel.uiState.value.status)

        // The user turns Bluetooth on and pairs a phone in the Android settings
        bluetooth.bluetoothOn = true
        bluetooth.devices = listOf(pixel)
        viewModel.refresh()

        assertEquals(PartnerPickerStatus.READY, viewModel.uiState.value.status)
        assertEquals(listOf(pixel), viewModel.uiState.value.pairedDevices)
    }

    @Test
    fun `refresh remembers a denied permission`() = runTest {
        bluetooth.permissionGranted = false

        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onPermissionResult(granted = false, shouldShowRationale = false)
        viewModel.refresh()

        assertEquals(PermissionStatus.DENIED_PERMANENTLY, viewModel.uiState.value.permission)
    }

    @Test
    fun `refresh sees a permission granted in the Android settings`() = runTest {
        bluetooth.permissionGranted = false

        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onPermissionResult(granted = false, shouldShowRationale = false)

        // The user allows it in the Android settings
        bluetooth.permissionGranted = true
        viewModel.refresh()

        val state = viewModel.uiState.value

        assertEquals(PermissionStatus.GRANTED, state.permission)
        assertEquals(PartnerPickerStatus.READY, state.status)
    }

    // ---------- test doubles ----------

    private class FakeTrustedPartnerRepository : TrustedPartnerRepository {

        val saved = MutableStateFlow<TrustedPartner?>(null)

        override val partner: Flow<TrustedPartner?> = saved

        var shouldFail = false

        override suspend fun savePartner(partner: TrustedPartner) {
            if (shouldFail) {
                throw IllegalStateException("Saving failed")
            }

            saved.value = partner
        }

        override suspend fun clearPartner() {
            if (shouldFail) {
                throw IllegalStateException("Saving failed")
            }

            saved.value = null
        }
    }

    /* Like the real class: without the permission, the list of paired phones is empty. */
    private class FakePairedDevices(
        var permissionNeeded: Boolean = true,
        var permissionGranted: Boolean = true,
        var bluetoothPresent: Boolean = true,
        var bluetoothOn: Boolean = true,
        var devices: List<PairedDevice> = emptyList()
    ) : PairedDevicesProvider {

        override fun permissionToRequest(): String? {
            return if (permissionNeeded) "android.permission.BLUETOOTH_CONNECT" else null
        }

        override fun isPermissionGranted(): Boolean = !permissionNeeded || permissionGranted

        override fun hasBluetooth(): Boolean = bluetoothPresent

        override fun isBluetoothOn(): Boolean = bluetoothOn

        override fun pairedDevices(): List<PairedDevice> {
            return if (isPermissionGranted()) devices else emptyList()
        }
    }
}
