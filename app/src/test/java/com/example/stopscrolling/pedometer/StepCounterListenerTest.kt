package com.example.stopscrolling.pedometer

import android.hardware.Sensor
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.mockito.Mockito.any
import org.mockito.Mockito.anyInt
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class StepCounterListenerTest {

    @Test
    fun nullSensorManager_reportsUnavailableAndEmitsSensorUnavailableWithoutCrashing() {
        val listener = AndroidStepCounterListener(sensorManager = null)

        assertFalse(listener.isStepCounterAvailable())
        assertEquals(StepCounterState.Idle, listener.state.value)

        listener.start(targetSteps = 100)

        assertEquals(StepCounterState.SensorUnavailable, listener.state.value)

        listener.stop()
        assertEquals(StepCounterState.Idle, listener.state.value)
    }

    @Test
    fun missingStepCounterSensor_fallsBackToSensorUnavailableAndDoesNotRegisterListener() {
        val sensorManager = mock(SensorManager::class.java)
        `when`(sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)).thenReturn(null)
        val listener = AndroidStepCounterListener(sensorManager = sensorManager)

        assertFalse(listener.isStepCounterAvailable())

        listener.start(targetSteps = 100)

        assertEquals(StepCounterState.SensorUnavailable, listener.state.value)
        verify(sensorManager, never()).registerListener(
            any(SensorEventListener::class.java),
            any(),
            anyInt()
        )

        listener.stop()
        assertEquals(StepCounterState.Idle, listener.state.value)
    }
}