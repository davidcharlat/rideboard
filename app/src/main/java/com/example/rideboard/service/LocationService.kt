package com.example.rideboard.service

import android.Manifest
import android.app.Application
import android.app.*
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.SystemClock
import android.location.Location
import android.util.Log
import androidx.annotation.RequiresPermission
import androidx.core.app.NotificationCompat
import com.example.rideboard.AppEvents
import com.example.rideboard.AppSettings
import com.example.rideboard.buffer.GpsBuffer
import com.example.rideboard.buffer.GpsSample
import com.example.rideboard.config.AppConfig
import com.example.rideboard.server.RideBoardServer
import com.example.rideboard.server.getUserId
import com.example.rideboard.utils.LightSensorReader
import com.example.rideboard.utils.calculateValuesForBuffer
import com.google.android.gms.location.*
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin


class LocationService : Service() {

    companion object {
        const val ACTION_START_UPDATES = "com.example.rideboard.action.START_UPDATES"
        const val ACTION_STOP_UPDATES = "com.example.rideboard.action.STOP_UPDATES"
        const val IDLE_INTERVAL_MS = 30_000L
    }

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var highRequest: LocationRequest
    private lateinit var lowRequest: LocationRequest
    private lateinit var locationCallback: LocationCallback
    private lateinit var lightReader: LightSensorReader

    private val serviceScope = CoroutineScope(Dispatchers.Default + Job())

    private var userId: Long = 0L
    private val positionSendInProgress = AtomicBoolean(false)
    private var lastPositionSendElapsedMs: Long? = null
    // Dernier mode demandé au GPS (true = enregistrement à 1 s)
    private var recordingRequested = false

    private fun sendCurrentPosition(sample: GpsSample) =
        sendPosition(
            sample.gpsPointLatitude ?: sample.latitude,
            sample.gpsPointLongitude ?: sample.longitude,
            sample.timestamp
        )

    private fun sendPosition(latitude: Double, longitude: Double, timestamp: Long) {
        val now = SystemClock.elapsedRealtime()

        synchronized(this) {
            val last = lastPositionSendElapsedMs
            val sendIntervalMs = AppSettings.positionSendIntervalSeconds * 1_000L
            if (last != null && now - last < sendIntervalMs) return
            if (!positionSendInProgress.compareAndSet(false, true)) return
            lastPositionSendElapsedMs = now
        }
        val serialNb = AppSettings.serialNumber
        val name = AppSettings.userName

        serviceScope.launch {
            try {
                RideBoardServer.sendPosition(
                    userId = userId,
                    serialNb = serialNb,
                    name = name,
                    latitude = latitude,
                    longitude = longitude,
                    timestamp = timestamp
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { Log.e("RideBoard", "Erreur envoi position", e) }
            finally { positionSendInProgress.set(false) }
        }
    }

    /** Échantillon reçu en mode économie : on publie la position et on la partage, sans calcul. */
    private fun handleIdleLocation(location: Location) {
        AppEvents.publishPosition(location.latitude, location.longitude, location.time)
        if (AppSettings.isPositionSharingEnabled) {
            sendPosition(location.latitude, location.longitude, location.time)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @RequiresPermission(allOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
    override fun onCreate() {
        super.onCreate()
        //lecture de l'userId
        userId = getUserId(applicationContext)

        //mesure de l'irradiance
        lightReader = LightSensorReader(applicationContext)

        // Initialisation du GPS
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        highRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
            .setMinUpdateIntervalMillis(1000L).build()

        // Si la batterie prime sur la précision, on peut remplacer par PRIORITY_BALANCED_POWER_ACCURACY
        lowRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, IDLE_INTERVAL_MS)
            .setMinUpdateIntervalMillis(IDLE_INTERVAL_MS).build()

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {

                for (location in locationResult.locations) {
                    if (!AppConfig.isRecording) {          // mode économie : pas de calcul
                        handleIdleLocation(location)
                        continue
                    }

                    val sample = GpsSample(
                        latitude = location.latitude,
                        longitude = location.longitude,
                        timestamp = location.time,
                        accuracy = AppSettings.gpsUncertaintyFactor1 * (
                        location.accuracy +
                                max(0F, location.accuracy - AppSettings.gpsUncertaintyDistance) * AppSettings.gpsUncertaintyFactor2 +
                                max(0F, location.accuracy - 2 * AppSettings.gpsUncertaintyDistance) * AppSettings.gpsUncertaintyFactor2
                    ),
                        altitudeGps = location.altitude,
                        altitudeAccuracy = location.verticalAccuracyMeters,
                        speedGps = location.speed,
                        speedAccuracy = location.speedAccuracyMetersPerSecond,
                        altitudeSrtm = null,
                        altitudeIgn = null,
                        altitudeLidarHdMnt = null,
                        altitudeLidarHdMns = null,
                        heartRate = AppConfig.sensorManager?.heartRate,
                        power = AppConfig.sensorManager?.power,
                        cadence = AppConfig.sensorManager?.cadence,
                        outTemperature = AppConfig.sensorManager?.freshEnvTemperature,
                        outHumidity = AppConfig.sensorManager?.freshEnvHumidity,
                        irradiance = lightReader.adjustedLux,

                        gpsPointSpeed = 0.0,
                        gpsPointAcceleration = 0.0,
                        gpsPointVerticalSpeed   = 0.0,
                        gpsPointDirection   = null,
                        gpsPointAltitude   = null,
                        gpsPointLatitude   = null,
                        gpsPointLongitude   = null,
                        gpsPointGpsAltitudeAccuracy   = 299.9,
                        gpsPointAltitudeSourceMntMnsOrGps = "",
                        gpsPointSpreadAltitudeAndAltitudeGps   = null,
                        gpsPointCoefficientOfSpreadAltitudeAndAltitudeGps   = 0.0,
                        gpsPointDurationAltitudeNotMnt = 0,
                        gpsPointIsMoving = false,
                        gpsPointIsStarted = false,
                        gpsPointCumulatedGpsPrecision = 0.0,
                        gpsPointIsAltitudeGot = false,
                        gpsPointIsGpsAltitudeGot = false,
                        gpsPointUncorrectedGpsAltitude = null,
                        gpsPointDisplayedVerticalSpeed = 0.0,
                        gpsPointDisplayedAltitude = null,
                        gpsPointDisplayedSpeed = 0.0,
                        gpsPointDurationHighSpreadAltitude = 0

                        /*
                        gpsPointScreenValueDouble1 = 0.0,
                        gpsPointScreenValueDouble2 = 0.0,
                        gpsPointScreenValueDouble3 = 0.0,
                        gpsPointScreenValue = false,
                        gpsPointScreenValueString = "",
                        gpsPointScreenValueString2 = "",
                        gpsPointScreenValueString3 = "",
                        gpsPointScreenValueString4 = "",
                        gpsPointScreenValueBoolean = false,
                        gpsPointScreenValueLong = 0,
                        gpsPointScreenValueInt = 0

                         */

                    )

                    // Enregistre dans le buffer
                    GpsBuffer.add(sample)
                    AppConfig.sensorManager?.applyCachedSensorValuesToGpsBuffer() //CyclingSensorManager(applicationContext).applyCachedSensorValuesToGpsBuffer()
                    correctGpsPosition1MeterToLeft(GpsBuffer)
                    processSampleForAltitudeAccuracy(sample)
                    calculateValuesForBuffer(applicationContext, GpsBuffer)
                    if (AppSettings.isPositionSharingEnabled) sendCurrentPosition(sample)
                    AppConfig.gpsUpdatesFlow.tryEmit(Unit)
                    // Lance la récupération d'altitude
                    serviceScope.launch {
                        AppConfig.altitudeManager?.onNewGpsLocation(sample)   // null si l'activité n'a pas (encore) démarré
                    }

                    serviceScope.launch {
                        AppEvents.emitGpsSample(sample)
                    }
                }
            }
        }
        // Démarre la localisation
        try {
            fusedLocationClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) AppEvents.publishPosition(loc.latitude, loc.longitude, loc.time)
            }
            startForeground(1, createNotification())
            startLowPowerUpdates()
        } catch (e: Exception) {
            Log.e("LocationService", "Erreur au démarrage du service", e)
        }
    }
    @RequiresPermission(allOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_UPDATES -> {            // pause : on passe en mode économie
                startLowPowerUpdates()
                lightReader.stop()
            }
            ACTION_START_UPDATES -> {           // enregistrement : 1 s
                startHighFrequencyUpdates()
                lightReader.start()
            }
            else -> {   // Intent sans action : (re)création de l'Activity ou redémarrage du service
                try {
                    startForeground(1, createNotification())
                    // On redemande le mode en cours, sans jamais en changer
                    if (recordingRequested) startHighFrequencyUpdates() else startLowPowerUpdates()
                } catch (e: Exception) {
                    Log.e("LocationService", "Erreur au démarrage du service", e)
                }
            }
        }
        return START_STICKY
    }

    @RequiresPermission(allOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
    private fun startHighFrequencyUpdates() = requestUpdates(highRequest, recording = true)

    @RequiresPermission(allOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
    private fun startLowPowerUpdates() = requestUpdates(lowRequest, recording = false)

    @RequiresPermission(allOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
    private fun requestUpdates(request: LocationRequest, recording: Boolean) {
        recordingRequested = recording
        if (!::locationCallback.isInitialized) {
            Log.e("LocationService", "locationCallback non initialisé")
            return
        }
        try {
            // Avec le même callback, la nouvelle requête remplace la précédente
            fusedLocationClient.requestLocationUpdates(request, locationCallback, mainLooper)
                .addOnSuccessListener { AppConfig.isRecording = recording }
                .addOnFailureListener { e -> Log.e("LocationService", "Échec du changement de mode GPS", e) }
        } catch (e: SecurityException) {
            Log.e("LocationService", "Permission de localisation refusée", e)
        } catch (e: Exception) {
            Log.e("LocationService", "Erreur au démarrage de la localisation", e)
        }
    }

    private fun stopLocationUpdates() {
        if (!::locationCallback.isInitialized) {
            AppConfig.isRecording = false
            return
        }
        try {
            fusedLocationClient.removeLocationUpdates(locationCallback)
                .addOnSuccessListener { AppConfig.isRecording = false }
                .addOnFailureListener { e ->
                    // l'arrêt a échoué : la localisation tourne encore, l'indicateur reste donc à true
                    Log.e("LocationService", "Échec de l'arrêt de la localisation", e)
                }
        } catch (e: Exception) {
            Log.e("LocationService", "Erreur à l'arrêt de la localisation", e)
        }
    }

    private fun createNotification(): Notification {
        val channelId = "ride_tracking_channel"
        val channel = NotificationChannel(
            channelId,
            "Ride Tracking",
            NotificationManager.IMPORTANCE_LOW
        )
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)

        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Enregistrement en cours")
            .setContentText("Votre sortie est en cours d’enregistrement…")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .build()
    }

    override fun onDestroy() {
        stopLocationUpdates()
        AppConfig.isRecording = false
        if (::lightReader.isInitialized) lightReader.stop()
        serviceScope.cancel()
        super.onDestroy()
    }

}
fun processSampleForAltitudeAccuracy(sample: GpsSample): GpsSample {
    val last = GpsBuffer.getNthBeforeLast(2) ?: return sample

    val currAlt: Double? = sample.altitudeGps
    val lastAlt: Double? = last.altitudeGps

    var markInvalid = false

    //pour trouver pq des accuracy sont marquée 9999 à tort
    var test : Float = 0.0F

    // Règle 1 : saut brutal (> 5m)
    if (currAlt != null && lastAlt != null && abs(currAlt - lastAlt) > 6.0) {
        markInvalid = true
        test = 1F
    }
    // Règle 2 : suite d'erreurs (dernier invalide + même altitude)
    else if (
        last.altitudeAccuracy == 9999f &&
        currAlt != null && lastAlt != null &&
        currAlt == lastAlt
    ) {
        markInvalid = true
        test = 2F
    }
    // Règle 3 : blocage sur valeur incohérente (résiduel d'arrondi identique et non nul)
    else if (currAlt != null && lastAlt != null) {
        val residualSample = roundToMillimeter(currAlt) - currAlt
        // val residualLast   = roundToMillimeter(lastAlt) - lastAlt
        if (currAlt == lastAlt && residualSample != 0.0) {
            markInvalid = true
            test = 3F

            // Marquer rétroactivement l’échantillon précédent comme invalide (accuracy = 999999f)
            if (GpsBuffer.size > 1)
                GpsBuffer.getNthBeforeLast(2)?.altitudeAccuracy = (9999f - test)
            }
        }

    val finalAccuracy: Float? = if (markInvalid) (9999f-test) else sample.altitudeAccuracy
    return sample.copy(altitudeAccuracy = finalAccuracy)
}

private fun roundToMillimeter(v: Double): Double {
    // Arrondi au 0.001 m le plus proche
    return ((v+0.0002) * 1000.0).roundToInt() / 1000.0
}

fun correctGpsPosition1MeterToLeft(buffer: GpsBuffer) {
    if (buffer.size < 3) return
    val lastDirection = buffer.getNthBeforeLast(3)?.gpsPointDirection
    val lastSpeed = min(((buffer.getNthBeforeLast(2)?.speedGps)?:0.0).toDouble(), (buffer.getNthBeforeLast(3)?.gpsPointSpeed)?:0.0)
    val correctionRate = if (lastSpeed < 1) 0.0 else if (lastSpeed < 2) lastSpeed/2.0 else 1.0
    if (lastDirection != null) {
        val sample = buffer.getNthBeforeLast(1) ?: return
        sample.latitude += cos(lastDirection) * 0.000013 * correctionRate //- en roulant à gauche
        sample.longitude -= sin(lastDirection) * 0.000013 * correctionRate //+= idem
    }
}
