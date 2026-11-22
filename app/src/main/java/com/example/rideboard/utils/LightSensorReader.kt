
package com.example.rideboard.utils

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log
import kotlin.math.min

/** Dernière valeur du capteur de lumière du téléphone (celui de la luminosité automatique), en lux. */
class LightSensorReader(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val lightSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

    @Volatile var lux: Float? = null
        private set
    @Volatile var adjustedLux: Float? = null
        private set

    fun start() {
        val sensor = lightSensor
        if (sensor == null) {
            Log.w("LightSensor", "Aucun capteur de lumière sur ce téléphone")
            return
        }
        Log.d("LightSensor", "Capteur : ${sensor.name}, valeur maximale = ${sensor.maximumRange} lux, résolution = ${sensor.resolution}")
        sensorManager.registerListener(this, sensor, 500_000)       // une mesure toutes les 0,5 s au plus
    }

    fun stop() {
        sensorManager.unregisterListener(this)
        lux = null
        adjustedLux = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        lux = event.values[0]
        adjustedLux = lux?.let {
            if (lightSensor != null && it == lightSensor.maximumRange)
                min(100000f, 1.7f * it)
            else it
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}