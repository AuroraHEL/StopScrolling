package com.example.stopscrolling.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stopscrolling.R
import com.example.stopscrolling.bluetooth.PairedDevice
import com.example.stopscrolling.bluetooth.PairedDevicesProvider
import com.example.stopscrolling.data.TrustedPartner
import com.example.stopscrolling.data.repository.TrustedPartnerRepository
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PartnerSectionTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val pixel = PairedDevice("Pixel", "AA:AA:AA:AA:AA:01")
    private val galaxy = PairedDevice("Galaxy", "AA:AA:AA:AA:AA:02")

    private fun text(id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun launch(
        repository: FakeRepository = FakeRepository(),
        bluetooth: FakeBluetooth = FakeBluetooth(devices = listOf(pixel, galaxy))
    ): PartnerViewModel {
        lateinit var vm: PartnerViewModel
        composeRule.runOnUiThread { vm = PartnerViewModel(repository, bluetooth) }
        composeRule.setContent {
            StopScrollingTheme {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                    PartnerSection(vm)
                }
            }
        }
        composeRule.waitUntil(5_000) { !vm.uiState.value.isLoading }
        return vm
    }

    private fun show(id: Int, vararg args: Any) {
        composeRule.onNodeWithText(text(id, *args)).performScrollTo().assertIsDisplayed()
    }

    private fun click(id: Int) {
        composeRule.onNodeWithText(text(id)).performScrollTo().performClick()
    }

    private fun choose(device: PairedDevice) {
        composeRule.onNodeWithContentDescription(text(R.string.partner_choose_description, device.name))
            .performScrollTo().assertHasClickAction().performClick()
    }

    @Test fun noPartner_showsEmptyState() {
        launch()
        show(R.string.partner_none)
    }

    @Test fun bluetoothNotSupported_showsMessage() {
        launch(bluetooth = FakeBluetooth(bluetoothPresent = false))
        show(R.string.partner_not_supported)
    }

    @Test fun bluetoothOff_showsSettingsButton() {
        launch(bluetooth = FakeBluetooth(bluetoothOn = false))
        show(R.string.partner_bluetooth_off)
        composeRule.onNodeWithText(text(R.string.partner_open_bluetooth_settings))
            .performScrollTo().assertIsDisplayed().assertHasClickAction()
    }

    @Test fun noPairedDevices_showsPairingInstructions() {
        launch(bluetooth = FakeBluetooth())
        show(R.string.partner_no_paired)
        show(R.string.partner_open_bluetooth_settings)
    }

    @Test fun pairedDevices_areDisplayed() {
        launch()
        show(R.string.partner_list_title)
        composeRule.onNodeWithText(pixel.name).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(galaxy.name).performScrollTo().assertIsDisplayed()
    }

    @Test fun choosePartner_updatesSelectedPartner() {
        val repository = FakeRepository()
        val vm = launch(repository)
        choose(pixel)
        composeRule.waitUntil(5_000) { vm.uiState.value.partner?.address == pixel.address }
        show(R.string.partner_current, pixel.name)
        show(R.string.partner_selected)
        assertEquals(TrustedPartner(pixel.name, pixel.address), repository.saved.value)
    }

    @Test fun removePartner_clearsSelection() {
        val repository = FakeRepository(TrustedPartner(pixel.name, pixel.address))
        val vm = launch(repository)
        show(R.string.partner_current, pixel.name)
        click(R.string.partner_remove)
        composeRule.waitUntil(5_000) { vm.uiState.value.partner == null }
        show(R.string.partner_none)
        assertEquals(null, repository.saved.value)
    }

    @Test fun permissionMissing_showsAllowButton() {
        launch(bluetooth = FakeBluetooth(permissionGranted = false, devices = listOf(pixel)))
        show(R.string.partner_permission_needed)
        show(R.string.permission_allow)
        composeRule.onNodeWithText(pixel.name).assertDoesNotExist()
    }

    @Test fun permissionExplanation_canBeDismissed() {
        launch(bluetooth = FakeBluetooth(permissionGranted = false))
        click(R.string.permission_allow)
        composeRule.onNodeWithText(text(R.string.partner_permission_dialog_title)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.permission_not_now)).performClick()
        composeRule.onNodeWithText(text(R.string.partner_permission_dialog_title)).assertDoesNotExist()
        show(R.string.permission_allow)
    }

    @Test fun partnerTitle_hasHeadingSemantics() {
        launch()
        composeRule.onNodeWithText(text(R.string.partner_title))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        composeRule.onNodeWithText(text(R.string.partner_list_title))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test fun chooseButtons_haveAccessibleLabels() {
        launch()
        for (device in listOf(pixel, galaxy)) {
            composeRule.onNodeWithContentDescription(text(R.string.partner_choose_description, device.name))
                .performScrollTo().assertIsDisplayed().assertHasClickAction()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @SdkSuppress(minSdkVersion = 34)
    @Test fun partnerSection_passesAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
        val vm = launch()
        choose(pixel)
        composeRule.waitUntil(5_000) { vm.uiState.value.partner?.address == pixel.address }
        click(R.string.partner_remove)
        composeRule.waitUntil(5_000) { vm.uiState.value.partner == null }
        show(R.string.partner_none)
    }

    private class FakeRepository(initial: TrustedPartner? = null) : TrustedPartnerRepository {
        val saved = MutableStateFlow(initial)
        override val partner: Flow<TrustedPartner?> = saved
        override suspend fun savePartner(partner: TrustedPartner) { saved.value = partner }
        override suspend fun clearPartner() { saved.value = null }
    }

    private class FakeBluetooth(
        private val permissionGranted: Boolean = true,
        private val bluetoothPresent: Boolean = true,
        private val bluetoothOn: Boolean = true,
        private val devices: List<PairedDevice> = emptyList()
    ) : PairedDevicesProvider {
        override fun permissionToRequest(): String = "android.permission.BLUETOOTH_CONNECT"
        override fun isPermissionGranted(): Boolean = permissionGranted
        override fun hasBluetooth(): Boolean = bluetoothPresent
        override fun isBluetoothOn(): Boolean = bluetoothOn
        override fun pairedDevices(): List<PairedDevice> = if (permissionGranted) devices else emptyList()
    }
}