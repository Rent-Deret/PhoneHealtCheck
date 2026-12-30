package com.example.hardware

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import com.example.domain.model.SensorLiveReading
import com.example.domain.model.SensorSummary
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

interface SensorHardwareProvider {
    fun listAllSensors(): List<SensorSummary>
    fun observeSensor(sensorType: Int): Flow<SensorLiveReading>
    fun sensorCategoryName(type: Int): String
}

class AndroidSensorProvider(context: Context) : SensorHardwareProvider {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    override fun listAllSensors(): List<SensorSummary> {
        val sensors = sensorManager?.getSensorList(Sensor.TYPE_ALL).orEmpty()
        return sensors.map { s ->
            SensorSummary(
                type = s.type,
                name = s.name,
                vendor = s.vendor,
                version = s.version,
                maxRange = s.maximumRange,
                resolution = s.resolution,
                powerMa = s.power,
                minDelayUs = s.minDelay,
                isWakeUp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) s.isWakeUpSensor else false,
            )
        }.sortedBy { priorityOf(it.type) }
    }

    override fun observeSensor(sensorType: Int): Flow<SensorLiveReading> = callbackFlow {
        val sm = sensorManager
        val sensor = sm?.getDefaultSensor(sensorType)
        if (sm == null || sensor == null) {
            close()
            return@callbackFlow
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                trySend(
                    SensorLiveReading(
                        type = event.sensor.type,
                        values = event.values.toList(),
                        accuracy = event.accuracy,
                        timestampNs = event.timestamp,
                    ),
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sm.unregisterListener(listener) }
    }

    override fun sensorCategoryName(type: Int): String = when (type) {
        Sensor.TYPE_ACCELEROMETER -> "Accelerometer"
        Sensor.TYPE_GYROSCOPE -> "Gyroscope"
        Sensor.TYPE_MAGNETIC_FIELD -> "Magnetometer"
        Sensor.TYPE_PROXIMITY -> "Proximity Sensor"
        Sensor.TYPE_LIGHT -> "Ambient Light Sensor"
        Sensor.TYPE_GRAVITY -> "Gravity Sensor"
        Sensor.TYPE_ROTATION_VECTOR -> "Rotation Vector"
        Sensor.TYPE_STEP_COUNTER -> "Step Counter"
        Sensor.TYPE_STEP_DETECTOR -> "Step Detector"
        Sensor.TYPE_LINEAR_ACCELERATION -> "Linear Acceleration"
        Sensor.TYPE_PRESSURE -> "Barometer"
        Sensor.TYPE_AMBIENT_TEMPERATURE -> "Ambient Temperature"
        Sensor.TYPE_RELATIVE_HUMIDITY -> "Humidity"
        else -> "Hardware Sensor"
    }

    private fun priorityOf(type: Int): Int = when (type) {
        Sensor.TYPE_ACCELEROMETER -> 0
        Sensor.TYPE_GYROSCOPE -> 1
        Sensor.TYPE_MAGNETIC_FIELD -> 2
        Sensor.TYPE_PROXIMITY -> 3
        Sensor.TYPE_LIGHT -> 4
        Sensor.TYPE_GRAVITY -> 5
        Sensor.TYPE_ROTATION_VECTOR -> 6
        Sensor.TYPE_STEP_COUNTER -> 7
        Sensor.TYPE_PRESSURE -> 8
        else -> 20
    }
}
