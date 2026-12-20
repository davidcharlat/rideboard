package com.example.rideboard.ui

import android.Manifest
import android.R.attr.maxWidth
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.rideboard.RideViewModel
import com.example.rideboard.config.AppConfig
import com.example.rideboard.server.RideBoardServer
import com.example.rideboard.service.LocationService
import com.example.rideboard.utils.FitExporter
import com.example.rideboard.utils.ScreenValues
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.time.Duration.Companion.milliseconds

// pour la maps
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import com.example.rideboard.R
import androidx.core.content.ContextCompat

import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.rideboard.utils.SensorConnectionStatus
import com.example.rideboard.utils.SensorType
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import com.example.rideboard.AppSettings
import com.example.rideboard.VerticalSpeedUnit
import com.example.rideboard.buffer.GpsBuffer
import com.example.rideboard.server.getUserId
import com.example.rideboard.ui.views.EnvironmentView
import com.example.rideboard.ui.views.HeartRateView
import com.example.rideboard.ui.views.PowerView
import com.example.rideboard.ui.views.VerticalSpeedView
import org.osmdroid.views.overlay.Polyline
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


@Composable
fun RideScreen(
    rideViewModel: RideViewModel = viewModel()
) {
    val screenValues by rideViewModel.screenValues
    val plannedRoute by rideViewModel.plannedRoute
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val bluetoothPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT
        )
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    var pendingSensorType by remember { mutableStateOf<SensorType?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms.values.all { it }) {
            pendingSensorType?.let { 
                AppConfig.sensorManager?.startScan(it)
                pendingSensorType = null
            }
        }
    }
    val routeRemaining by rideViewModel.routeRemaining

    var isntOver by remember { mutableStateOf(true) }
    var isRecording by remember { mutableStateOf(AppConfig.isRecording) }
    var isToggleBlocked by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var showStravaUpload by remember { mutableStateOf(false) }
    var setValuesScreen by remember { mutableStateOf(false) }
    var setPointsScreen by remember { mutableStateOf(false) }
    // Si l'enregistrement tourne déjà (activité recréée), on reste sur l'écran de sortie
    var activityStarted by rememberSaveable { mutableStateOf(AppConfig.isRecording) }
/*
    val rideFile = remember { File(context.filesDir, "ride.tsv") }
    var showStartupDialog by remember {
        mutableStateOf(rideFile.exists() && rideFile.length() > 0)
    }

    if (showStartupDialog) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.9f)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp).background(Color.DarkGray).padding(24.dp)
            ) {
                Text(
                    "Une sortie précédente a été trouvée.",
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = { showStartupDialog = false },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Green)
                ) {
                    Text("Continuer la sortie", color = Color.Black)
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        rideFile.writeText("")
                        (File(context.filesDir, "gps_debug.txt")).writeText("")
                        rideViewModel.clearTrack()
                        showStartupDialog = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                ) {
                    Text("Nouvelle sortie", color = Color.White)
                }
            }
        }
        return
    }
*/
    if (isExporting) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.material3.CircularProgressIndicator(color = Color.Green)
                Spacer(Modifier.height(16.dp))
                Text("Génération du fichier .fit...", color = Color.White)
            }
        }
        return
    }

    if (showStravaUpload) {
        //LaunchedEffect(Unit) { FitExporter.exportInGpx(context, File(context.filesDir, "ride.tsv")) }
        StravaUploadScreen(
            onContinueRide = {
                showStravaUpload = false
                isntOver = true // relance le tracking GPS si besoin
            },
            onExportElsewhere = {
                val fitFile = File(context.getExternalFilesDir(null), "ride.fit")
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    fitFile
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/octet-stream"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Export .fit"))
            },
            onDone = {
                // Copie de ride.fit avec un nom horodaté (format AAMMJJHHMMSS), dans le sous-dossier "rides"
                val dateFormat = SimpleDateFormat("yyMMddHHmmss", Locale.getDefault())
                val timestamp = dateFormat.format(Date())
                val sourceFile = File(context.getExternalFilesDir(null), "ride.fit")
                val ridesDir = File(context.filesDir, "rides")
                ridesDir.mkdirs() // crée le dossier (et ses parents si besoin) s'il n'existe pas déjà
                val backupFile = File(ridesDir, "$timestamp.fit")
                if (sourceFile.exists()) {
                    sourceFile.copyTo(backupFile, overwrite = true)
                }
                (File(context.filesDir, "gps_debug.txt")).writeText("")
                (File(context.filesDir, "ride.tsv")).writeText("")
                (File(context.filesDir, "ride.gpx")).delete()
                (File(context.filesDir, "ride.tcx")).delete()
                GpsBuffer.clear()
                rideViewModel.clearTrack()
                context.stopService(Intent(context, LocationService::class.java))
                AppConfig.sensorManager?.release()
                AppConfig.sensorManager = null

// On arrête le service d'abord, pour qu'il n'envoie plus de position, puis on supprime celle du serveur
                val userId = getUserId(context)
                val activity = context as? Activity
                scope.launch {
                    try {
                        withTimeoutOrNull(3_000L) { RideBoardServer.deletePosition(userId) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e("RideBoard", "Erreur suppression position", e)
                    } finally {
                        activity?.finish()
                    }
                }
            }
        )
        return
    }

    if (setValuesScreen) {
        SetValuesScreen(
            onDone = { setValuesScreen = false },
            rideViewModel = rideViewModel,
            currentPosition = rideViewModel.currentPosition()
        )
        return
    }

    if (setPointsScreen) {
        SetPointsScreen(
            rideViewModel = rideViewModel,
            onDone = { setPointsScreen = false }
        )
        return
    }

    if (!activityStarted) {
        IdleMapScreen(
            rideViewModel = rideViewModel,
            onStart = {
                val serviceIntent = Intent(context, LocationService::class.java)
                    .apply { action = LocationService.ACTION_START_UPDATES }
                context.startService(serviceIntent)
                activityStarted = true
            }
        )
        return
    }

    LaunchedEffect(Unit) {
        snapshotFlow { AppConfig.isRecording }
            .collect { isRecording = it }
    }

    Scaffold(
        containerColor = Color.Black,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            RideBottomBar(
                isntOver = isntOver,
                isToggleBlocked = isToggleBlocked,
                isRecording = isRecording,
                onToggleGps = {
                    if (isToggleBlocked || isRecording) {} else {
                        val intent = Intent(context, LocationService::class.java)
                        isntOver = !isntOver

                        if (!isntOver) {
                            isExporting = true
                            scope.launch(Dispatchers.IO) {
                                FitExporter.export(
                                    context,
                                    File(context.filesDir, "ride.tsv")
                                )
                                isExporting = false
                                showStravaUpload = true
                            }

                            // la suite c'était avant le test d'export vers strava
                            //FitExporter.export(context, File(context.filesDir, "ride.tsv"))
                            //FitExporter.exportInGpx(context, File(context.filesDir, "ride.tsv"))
                            //FitExporter.exportInTcx(context, File(context.filesDir, "ride.tsv"))
                            //context.stopService(intent)
                        } else
                            context.startForegroundService(intent)
                    }
                },
                onToggleBlocked = {
                    isToggleBlocked = !isToggleBlocked
                   // AppConfig.isToggleBlocked = !AppConfig.isToggleBlocked
                },
                onTogglePoints = {
                    if (!isToggleBlocked) setPointsScreen = true
                },
                onToggleSettings = {
                    if (!isToggleBlocked && !isRecording) setValuesScreen = true
                },
                onToggleRecording = {
                    if (!isToggleBlocked) {
                        val action = if (AppConfig.isRecording) LocationService.ACTION_STOP_UPDATES
                        else LocationService.ACTION_START_UPDATES
                        val serviceIntent = Intent(context, LocationService::class.java).apply { this.action = action }
                        context.startService(serviceIntent)
                        // AppConfig.isRecording est mis à jour par le service, quand la localisation démarre ou s'arrête réellement
                    }
                }
            )
        }
    ) { padding ->

        RideContent(
            routeRemaining = routeRemaining,
            modifier = Modifier.padding(padding),
            screenValues = screenValues,
            trackPoints = rideViewModel.trackPoints.value,
            plannedRoute = plannedRoute,
            isToggleBlocked = isToggleBlocked,
            isRecording = isRecording,
            rideViewModel = rideViewModel,
            onConnectSensor = { type ->
                pendingSensorType = type
                permissionLauncher.launch(bluetoothPermissions)
            },
            onNavClick = {
                rideViewModel.toggleNav {
                    Toast.makeText(context, "Aucun parcours enregistré", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

@Composable
fun RideContent(
    routeRemaining: RideViewModel.RouteRemaining?,
    modifier: Modifier,
    screenValues: ScreenValues,
    trackPoints: List<Pair<Double, Double>>,
    plannedRoute: List<GeoPoint>,
    isToggleBlocked: Boolean,
    isRecording: Boolean,
    onConnectSensor: (SensorType) -> Unit,
    onNavClick: () -> Unit,
    rideViewModel: RideViewModel
) {
    var currentTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var zoomedCard by remember { mutableStateOf<String?>(null) }
    var showTrace by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            currentTime = System.currentTimeMillis()
            delay(1000.milliseconds)
        }
    }
    /*val configuration = LocalConfiguration.current
    //val primFont = android.view.WindowMetrics.getBounds
    val primaryFont = (configuration.screenHeightDp/25).sp
    val secondaryFont = (configuration.screenHeightDp/40).sp */
    val density = LocalDensity.current
    val screenHeightDp = with(density) {
        LocalWindowInfo.current.containerSize.height.toDp().value
    }
    val primaryFont = (screenHeightDp / 25).sp
    val secondaryFont = (screenHeightDp / 40).sp

    Column(
        modifier = if (isRecording) {
            modifier
                .fillMaxSize()
                .background(Color.Black)
        } else {
            modifier
                .fillMaxSize()
                .background(Color.Yellow)
        }
    ) {
//-------------------------------------------------------
// Zone carte ou specificView + barre capteurs (fusionnées)
//-------------------------------------------------------

        BoxWithConstraints(
            modifier = Modifier
                .weight(1.12f)
                .fillMaxWidth()
        ) {
            val sensorBarHeight = maxHeight * (0.12f / 1.12f)
            val mainZoneHeight = maxHeight * (1f / 1.12f)

            if (zoomedCard == null) {
                MapScreen(
                    latitude = screenValues.latitude ?: 0.0,
                    longitude = screenValues.longitude ?: 0.0,
                    direction = screenValues.direction ?: (3.1416 / 2.0),
                    trackPoints = trackPoints,
                    plannedRoute = plannedRoute,
                    showTrace = showTrace,
                    onToggleTrace = { showTrace = !showTrace },
                    isToggleBlocked = isToggleBlocked,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(maxHeight) // toute la zone 1.12f, donc déborde sous la barre capteurs
                        .border(1.dp, Color.DarkGray),
                    bottomInset = sensorBarHeight,
                    onNavClick = onNavClick,
                    routeRemaining = routeRemaining,
                    speed = screenValues.speed,
                    rideViewModel = rideViewModel
                )
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(mainZoneHeight) // seulement la zone "1f", pas de débordement
                        .padding(1.dp)
                        .border(1.dp, Color.DarkGray)
                ) {
                    when (zoomedCard) {
                        "Speed" -> {
                            SpecificView(
                                cardName = zoomedCard!!,
                                screenValues = screenValues,
                                currentTime = currentTime,
                                numberOfValues = 3,
                                resetBoutons = listOf(0, 2, 1, 0, 0, 0)
                            )
                        }
                        "DurationDistance", "Elevation" -> {
                            SpecificView(
                                cardName = zoomedCard!!,
                                screenValues = screenValues,
                                currentTime = currentTime,
                                numberOfValues = 2,
                                resetBoutons = listOf(2, 2, 0, 0, 0, 0)
                            )
                        }
                        "Altitude", "Slope" -> {
                            SpecificView(
                                cardName = zoomedCard!!,
                                screenValues = screenValues,
                                currentTime = currentTime,
                                numberOfValues = 3,
                                resetBoutons = listOf(0, 1, 1, 0, 0, 0)
                            )
                        }
                        "VerticalSpeed" -> {
                            VerticalSpeedView(screenValues = screenValues)
                        }
                        "heartRate" -> {
                            HeartRateView(screenValues = screenValues)
                        }
                        "power" -> {
                            PowerView(screenValues = screenValues)
                        }
                        "environment" -> {
                            EnvironmentView(screenValues = screenValues)
                        }
                        "Direction" -> {
                            SpecificView(
                                cardName = zoomedCard!!,
                                screenValues = screenValues,
                                currentTime = currentTime,
                                numberOfValues = 3,
                                resetBoutons = listOf(0, 0, 0, 0, 0, 0)
                            )
                        }
                        "cadence" -> {
                            SpecificView(
                                cardName = zoomedCard!!,
                                screenValues = screenValues,
                                currentTime = currentTime,
                                numberOfValues = 1,
                                resetBoutons = listOf(0, 1, 1, 1, 0, 0)
                            )
                        }
                        else -> {
                            SpecificView(
                                cardName = zoomedCard!!,
                                screenValues = screenValues,
                                currentTime = currentTime,
                                numberOfValues = 3,
                                resetBoutons = listOf(0, 0, 0, 0, 0, 0, 0)
                            )
                        }
                    }
                }
            }

            // ---- SensorView, désormais À L'INTÉRIEUR du même BoxWithConstraints ----
            SensorView(
                screenValues = screenValues,
                onConnectClick = onConnectSensor,
                onSensorClick = { zoomedCard = it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(2.dp)
                    .height(sensorBarHeight)
                    .background(
                        //if (zoomedCard == null)
                            Color.Black.copy(alpha = 0.15f) // transparent sur la carte
                        //else Color.Black // opaque sur une SpecificView
                    )
            )
        }

        //-------------------------------------------------------
        // 8 rectangles
        //-------------------------------------------------------
        val unit = AppSettings.verticalSpeedUnit
        Column(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(0.65f)
                    .background(Color.Black)
        ) {

            Row(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {

                MetricCard(
                    modifier = Modifier.weight(1f),
                    //title = "Vitesse",
                    primaryValues = listOf("%.1f km/h".format(screenValues.speed * 3.6)),
                    primaryFont = primaryFont,
                    isToggleBlocked = isToggleBlocked,
                    isRecording = isRecording,
                    secondaryFont = secondaryFont,
                    secondaryValues = listOf("Moy %.1f".format((screenValues.averageSpeed?:0.0) * 3.6),
                    "Max %.1f".format(screenValues.maxSpeed * 3.6)),
                    onClick = { zoomedCard = "Speed" }
                )

                MetricCard(
                    modifier = Modifier.weight(1f),
                   // title = "Date et Heure",
                    primaryValues = listOf(formatTime(currentTime)),
                    primaryFont = primaryFont,
                    isToggleBlocked = isToggleBlocked,
                    isRecording = isRecording,
                    secondaryFont = secondaryFont,
                    secondaryValues = listOf(formatDate(currentTime)),
                    onClick = { zoomedCard = "Time" }
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {

                MetricCard(
                    modifier = Modifier.weight(1f),
                    //title = "Durée / Distance",
                    primaryValues = listOf(formatDuration(screenValues.durationSeconds.toInt())),
                    primaryFont = primaryFont,
                    isToggleBlocked = isToggleBlocked,
                    isRecording = isRecording,
                    secondaryFont = secondaryFont,
                    secondaryValues = listOf("%.2f km".format(screenValues.distance / 1000.0)),
                    onClick = { zoomedCard = "DurationDistance" }
                )

                MetricCard(
                    modifier = Modifier.weight(1f),
                    //title = "Altitude",
                    primaryValues = listOf("%.1f m".format(screenValues.altitude)),
                    primaryFont = primaryFont,
                    isToggleBlocked = isToggleBlocked,
                    isRecording = isRecording,
                    secondaryFont = secondaryFont,
                    secondaryValues = listOf("Min %.1f".format(screenValues.minAltitude),
                    "Max %.1f".format(screenValues.maxAltitude)),
                    onClick = { zoomedCard = "Altitude" }
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {

                MetricCard(
                    modifier = Modifier.weight(1f),
                    //title = "Pente",
                    primaryValues = listOf("%.1f ".format(screenValues.slope) + " %  " + screenValues.screenValueString),
                    primaryFont = primaryFont,
                    isToggleBlocked = isToggleBlocked,
                    isRecording = isRecording,
                    secondaryFont = secondaryFont,
                    secondaryValues = listOf("Min %.1f".format(screenValues.minSlope),
                    "Max %.1f".format(screenValues.maxSlope)),
                    onClick = { zoomedCard = "Slope" }
                )

                MetricCard(
                    modifier = Modifier.weight(1f),
                    isToggleBlocked = isToggleBlocked,
                    isRecording = isRecording,
                    primaryValues = listOf("%.1f m".format(screenValues.elevationGain)),
                    primaryFont = primaryFont,
                    secondaryFont = secondaryFont,
                    secondaryValues = listOf("dénivelé cumulé"),
                    onClick = { zoomedCard = "Elevation" }
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {

                MetricCard(
                    modifier = Modifier.weight(1f),
                    isToggleBlocked = isToggleBlocked,
                    isRecording = isRecording,
                    primaryValues = listOf(screenValues.directionString),
                    primaryFont = primaryFont,
                    secondaryFont = secondaryFont,
                    secondaryValues = listOf("direction"),
                    onClick = { 
                        if (zoomedCard != null) zoomedCard = null 
                        else zoomedCard = "Direction" 
                    }
                )

                MetricCard(
                    modifier = Modifier.weight(1f),
                    //title = "vertical speed+",
                    primaryValues = listOf("↑: " + if (unit == VerticalSpeedUnit.METERS_PER_HOUR) "%.0f %s".format(screenValues.verticalSpeed * unit.factor, unit.label)
                        else "%.2f %s".format(screenValues.verticalSpeed * unit.factor, unit.label)),
                    primaryFont = primaryFont,
                    secondaryFont = secondaryFont,
                    secondaryValues = if (unit == VerticalSpeedUnit.METERS_PER_HOUR)listOf("%.0f ".format(10.0 * (screenValues.minVerticalSpeed * unit.factor/10.0 + 0.5).toInt()), " %.0f".format(10.0 * (screenValues.maxVerticalSpeed * unit.factor/10.0 + 0.5).toInt()))
                    else listOf("%.2f ".format(screenValues.minVerticalSpeed * unit.factor), " %.2f".format(screenValues.maxVerticalSpeed * unit.factor)),
                    onClick = { zoomedCard = "VerticalSpeed" },
                    isToggleBlocked = isToggleBlocked,
                    isRecording = isRecording,
                    )
            }
        }
    }
}

@Composable
fun MetricCard(
    modifier: Modifier,
    isToggleBlocked: Boolean,
    isRecording: Boolean,
    primaryValues: List<String>,
    primaryFont: TextUnit,
    secondaryFont: TextUnit,
    secondaryValues: List<String>,
    onClick: () -> Unit = {}
) {
    val textMeasurer = rememberTextMeasurer()

    Card(
        modifier = modifier
            .padding(0.dp)
            .fillMaxHeight(),
        shape = RectangleShape,
        colors = CardDefaults.cardColors(containerColor = if (!isRecording) Color.Red else Color.Black),
        onClick = onClick
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .border(1.dp, Color.DarkGray)
                .padding(0.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
        ) {

            // ---------------- PRIMARY ----------------
            BoxWithConstraints {
                val widthPerValuePx = this.constraints.maxWidth.toFloat() / max(1, primaryValues.size)

                val font = computeFontSize(
                    textMeasurer = textMeasurer,
                    values = primaryValues,
                    availableWidthPx = widthPerValuePx,
                    maxFontSize = primaryFont,
                    minFontSize = secondaryFont
                )

                Row(Modifier.fillMaxWidth()) {

                    primaryValues.forEach {

                        Text(
                            text = it,
                            fontSize = font,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            color = Color.White
                        )
                    }
                }
            }

            // ---------------- SECONDARY ----------------
            BoxWithConstraints {
                val widthPerValuePx = this.constraints.maxWidth.toFloat() / max(1, secondaryValues.size)

                val font = computeFontSize(
                    textMeasurer = textMeasurer,
                    values = secondaryValues,
                    availableWidthPx = widthPerValuePx,
                    maxFontSize = secondaryFont,
                    minFontSize = 6.sp
                )

                Row(Modifier.fillMaxWidth()) {

                    secondaryValues.forEach {

                        Text(
                            text = it,
                            fontSize = font,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RideBottomBar(
    isntOver: Boolean,
    isToggleBlocked: Boolean,
    isRecording: Boolean,
    onToggleGps: () -> Unit,
    onToggleBlocked: () -> Unit,
    onToggleRecording: () -> Unit,
    onToggleSettings: () -> Unit,
    onTogglePoints: () -> Unit
) {
    Surface(
        color = Color.Black,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
        ) {
            val buttonWidth = maxWidth * 0.25f
            val buttonSetValuesWidth = maxWidth * 0.07f

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onTogglePoints,
                    modifier = Modifier.width(buttonSetValuesWidth),
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isToggleBlocked) Color.Black else if (isRecording) Color.DarkGray else Color.Cyan
                    )
                ) {
                    Icon(
                        painter = painterResource(id = R.mipmap.ic_launcher_foreground),
                        contentDescription = "Route",
                        tint = Color.Black,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Button(
                    onClick = onToggleGps,
                    modifier = Modifier.width(buttonWidth),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRecording || isToggleBlocked) Color.DarkGray else Color.Green
                    )

                ) {
                    Text(
                        text = if (isRecording || isToggleBlocked) " " else "Terminer",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = onToggleBlocked,
                    modifier = Modifier.size(20.dp),
                    contentPadding = PaddingValues(0.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isToggleBlocked) Color(0xFF991100) else Color.Yellow//Color(0xCC77CC00)
                    )
                ) { }

                Button(
                    onClick = onToggleRecording,
                    modifier = Modifier.width(buttonWidth),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isToggleBlocked) Color.DarkGray else if (isRecording) Color.Red else Color.Green
                    )
                ) {
                    Text(
                        text = if (isRecording) "Pause" else "Reprendre",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = onToggleSettings,
                    modifier = Modifier.width(buttonSetValuesWidth),
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRecording) Color.Black else Color.Cyan
                    )
                ) {
                    Text(
                    text = if (isRecording) " " else "+",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun SpecificView(
    cardName: String,
    screenValues: ScreenValues,
    currentTime: Long,
    numberOfValues: Int,
    resetBoutons: List<Int>

) {
    val items = when (cardName) {
        "Speed" -> listOf(
            "Vitesse" to "%.1f km/h".format(screenValues.speed * 3.6) to "Speed",
            "Moyenne" to "%.2f km/h".format((screenValues.averageSpeed ?: 0.0) * 3.6) to "averageSpeed",
            "Maximum" to "%.1f km/h".format(screenValues.maxSpeed * 3.6) to "maxSpeed"
        )
        "Time" -> listOf(
            "Heure" to formatTime(currentTime) to "Time",
            "Date" to formatDate(currentTime) to "Date"
        )
        "DurationDistance" -> listOf(
            "Durée" to formatDuration(screenValues.durationSeconds.toInt()) to "Duration",
            "Distance" to "%.2f km".format(screenValues.distance / 1000.0) to "Distance"
        )
        "Altitude" -> listOf(
            "Altitude" to "%.1f m".format(screenValues.altitude) to "Altitude",
            "Min" to "%.1f m".format(screenValues.minAltitude) to "minAltitude",
            "Max" to "%.1f m".format(screenValues.maxAltitude) to "maxAltitude"
        )
        "Slope" -> listOf(
            "Pente" to "%.1f %%".format(screenValues.slope) to "Slope",
            "Min" to "%.1f %%".format(screenValues.minSlope) to "minSlope",
            "Max" to "%.1f %%".format(screenValues.maxSlope) to "maxSlope"
        )
        "Elevation" -> listOf(
            "D+" to "%.1f m".format(screenValues.elevationGain) to "ElevationGain"
        )
        "Direction" -> listOf(
            "Direction" to screenValues.directionString to "Direction"
        )
        "power" -> listOf(
            "Puissance" to (screenValues.power?.toString() ?: "--") to "power",
            //"Équilibre L/R" to (screenValues.powerPercentRightLeft?.toString() ?: "--") to "powerPercentRightLeft",
            //"Couple" to (screenValues.powerTorque?.toString() ?: "--") to "powerTorque"
        )
        "cadence" -> listOf(
            "Cadence" to (screenValues.cadence?.toString() ?: "--") to "cadence",
            "Nb de tours" to (screenValues.totalRevolutions.toString()) to "tours",
            "moyenne" to (screenValues.averageCadence?.let { "%.1f".format(it) } ?: "--") to "averageCadence",
            "max" to (screenValues.maxCadence?.toString() ?: "--") to "maxCadence"
        )
        else -> emptyList()
    }

        val textMeasurer = rememberTextMeasurer()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            items.forEachIndexed { index, (labels, resetValue) ->
                val (label, displayValue) = labels
                val weight = if (index == 0) 2f else 1f
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(weight) // chaque rectangle occupe une part égale de la hauteur restante sauf le 1er
                        .background(Color.DarkGray.copy(alpha = 0.3f))
                        //.border(1.dp, Color.Gray)
                        .padding(5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                )
                {
                    Column (
                        modifier = Modifier.width(25.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (resetBoutons[index] > 1)
                            Button(
                                onClick = {
                                    com.example.rideboard.buffer.GpsBuffer.getLast()?.gpsPointStringToReset = resetValue + "Renewed"
                                },
                                modifier = Modifier.size(20.dp),
                                contentPadding = PaddingValues(0.dp),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC0CA33))
                            ) { Text("T")
                            }
                    }

                    BoxWithConstraints(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        val availableWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
                        val availableHeightPx = with(LocalDensity.current) { maxHeight.toPx() }

                        // Taille max bornée à la fois par la hauteur du bloc et par la largeur du texte
                        val maxLabelFont = with(LocalDensity.current) { (availableHeightPx * 0.3f).toSp() }
                        val maxValueFont = with(LocalDensity.current) { (availableHeightPx * 0.6f).toSp() }

                        val labelFont = computeFontSize(
                            textMeasurer = textMeasurer,
                            values = listOf("  $label  "),
                            availableWidthPx = availableWidthPx,
                            maxFontSize = maxLabelFont,
                            minFontSize = 6.sp
                        )
                        val valueFont = computeFontSize(
                            textMeasurer = textMeasurer,
                            values = listOf("  $displayValue  "),
                            availableWidthPx = availableWidthPx,
                            maxFontSize = maxValueFont,
                            minFontSize = 8.sp
                        )

                        Column  (
                            horizontalAlignment = Alignment.CenterHorizontally
                        ){
                            Text(
                                text = "$label  ",
                                color = Color.Gray,
                                fontSize = labelFont,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "  $displayValue  ",
                                color = Color.White,
                                fontSize = valueFont,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Column (
                        modifier = Modifier.width(25.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (resetBoutons[index] > 0)
                            Button(
                                onClick = {
                                    com.example.rideboard.buffer.GpsBuffer.getLast()?.gpsPointStringToReset = resetValue
                                },
                                modifier = Modifier.size(20.dp),
                                contentPadding = PaddingValues(0.dp),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFBF5700))
                            ) { Text("0")
                            }
                    }
                }
            }
        }
    }


fun formatDate(timestamp: Long): String {
    val instant = Instant.ofEpochMilli(timestamp)
    val formatter = DateTimeFormatter.ofPattern("EEE dd/MM/yy")
        .withZone(ZoneId.systemDefault())
    return formatter.format(instant)
}
fun formatDuration(seconds: Int): String {
    val duration = Duration.ofSeconds(seconds.toLong())

    val hours = duration.toHours()
    val minutes = duration.toMinutes() % 60
    val secs = duration.seconds % 60

    return if (hours > 0)
        "%d:%02d:%02d".format(hours, minutes, secs)
    else
        "%02d:%02d".format(minutes, secs)
}

fun formatTime(timestamp: Long): String {
    val instant = Instant.ofEpochMilli(timestamp)
    val formatter = DateTimeFormatter.ofPattern("HH:mm:ss")
        .withZone(ZoneId.systemDefault())
    return formatter.format(instant)
}

fun computeFontSize(
    textMeasurer: TextMeasurer,
    values: List<String>,
    availableWidthPx: Float,
    maxFontSize: TextUnit,
    minFontSize: TextUnit
): TextUnit {

    var font = maxFontSize

    while (font.value >= minFontSize.value) {

        val ok = values.all { value ->

            val result = textMeasurer.measure(
                text = value,
                style = TextStyle(fontSize = font)
            )

            result.size.width <= availableWidthPx
        }

        if (ok) return font

        font = (font.value - 2).sp // plus stable que -1.sp
    }

    return minFontSize
}



//*/