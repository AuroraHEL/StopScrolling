package com.example.stopscrolling.pedometer

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Abstraction over the hardware step counter so UI ViewModels and tests do not
 * depend directly on Android's SensorManager.
 */
interface StepCounterSource {
    val state: StateFlow<StepCounterState>

    fun isStepCounterAvailable(): Boolean

    fun start(targetSteps: Int = WalkingChallengeConfig.TARGET_STEPS)

    fun stop()
}

/**
 * Android implementation of [StepCounterSource] backed by [Sensor.TYPE_STEP_COUNTER].
 *
 * Gracefully falls back to [StepCounterState.SensorUnavailable] if the device lacks a
 * step counter sensor or if listener registration fails. Automatically unregisters the
 * sensor once [StepCounterState.Completed] is reached to preserve battery.
 */
class AndroidStepCounterListener(
    private val sensorManager: SensorManager?,
    private val trackerFactory: (Int) -> StepCounterTracker = { StepCounterTracker(it) }
) : StepCounterSource {

    constructor(context: Context) : this(
        sensorManager = context.applicationContext
            .getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    )

    private val lock = Any()
    private val _state = MutableStateFlow<StepCounterState>(StepCounterState.Idle)
    override val state: StateFlow<StepCounterState> = _state.asStateFlow()

    private var activeTracker: StepCounterTracker? = null
    private var isRegistered: Boolean = false

    private val sensorEventListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            if (event == null || event.sensor?.type != Sensor.TYPE_STEP_COUNTER) return
            val values = event.values ?: return
            if (values.isEmpty()) return

            synchronized(lock) {
                val tracker = activeTracker ?: return
                val updatedState = tracker.onSensorReading(values[0])
                _state.value = updatedState

                if (updatedState is StepCounterState.Completed) {
                    unregisterLocked()
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        }
    }

    override fun isStepCounterAvailable(): Boolean {
        return sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
    }

    override fun start(targetSteps: Int) {
        synchronized(lock) {
            unregisterLocked()

            val manager = sensorManager
            val stepSensor = manager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
            if (manager == null || stepSensor == null) {
                activeTracker = null
                _state.value = StepCounterState.SensorUnavailable
                return
            }

            val tracker = trackerFactory(targetSteps)
            val initialState = tracker.start()

            val registered = try {
                manager.registerListener(
                    sensorEventListener,
                    stepSensor,
                    SensorManager.SENSOR_DELAY_UI
                )
            } catch (_: SecurityException) {
                false
            }

            if (!registered) {
                activeTracker = null
                _state.value = StepCounterState.SensorUnavailable
                return
            }

            activeTracker = tracker
            isRegistered = true
            _state.value = initialState
        }
    }

    override fun stop() {
        synchronized(lock) {
            unregisterLocked()
            activeTracker = null
            _state.value = StepCounterState.Idle
        }
    }

    private fun unregisterLocked() {
        if (isRegistered) {
            sensorManager?.unregisterListener(sensorEventListener)
            isRegistered = false
        }
    }
}