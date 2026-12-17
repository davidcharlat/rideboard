package com.example.rideboard.ui

import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import com.example.rideboard.AppSettings
import com.example.rideboard.R
import com.example.rideboard.RideViewModel
import com.example.rideboard.config.AppConfig
import com.example.rideboard.server.SharedPosition
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polyline
import androidx.core.graphics.withRotation
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import com.example.rideboard.server.parseUserKey
import com.example.rideboard.server.userKey

private const val MIN_SPEED_FOR_ROTATION = 1.0     // m/s (environ 3,6 km/h)

@Composable
fun MapScreen(
    latitude: Double,
    longitude: Double,
    direction: Double, // -pi..pi, 0=est, pi/2=nord
    trackPoints: List<Pair<Double, Double>>,
    plannedRoute: List<GeoPoint>,
    showTrace: Boolean,
    onToggleTrace: () -> Unit,
    isToggleBlocked: Boolean,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    onNavClick: () -> Unit = {},
    routeRemaining: RideViewModel.RouteRemaining? = null,
    speed: Double = 0.0,
    rideViewModel: RideViewModel
) {
    val scaleOverlay = remember { MapScaleOverlay() }
    val bottomInsetPx = with(LocalDensity.current) { bottomInset.toPx() }
    val textMeasurer = rememberTextMeasurer()
    val context = LocalContext.current
    val isNavShown = plannedRoute.isNotEmpty()
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.OpenTopo)  //MAPNIK
            setMultiTouchControls(true)
            controller.setZoom(AppConfig.mapZoom)
        }
    }
    val headingUp = AppSettings.mapHeadingUp
    val sharedPositions by rideViewModel.sharedPositions.collectAsState()
    val selectedKeys by rideViewModel.selectedSharedKeys.collectAsState()
    var showUsersDialog by remember { mutableStateOf(false) }
    val sharedOverlay = remember { SharedPositionsOverlay(context.resources.displayMetrics.density) }

    DisposableEffect(mapView, sharedOverlay) {
        mapView.overlays.add(0, sharedOverlay)      // sous la flèche de ma propre position
        onDispose { mapView.overlays.remove(sharedOverlay) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L.milliseconds)
            mapView.invalidate()
        }
    }

    LaunchedEffect(sharedPositions, selectedKeys) {
        sharedOverlay.positions = sharedPositions.filter { it.userKey() in selectedKeys }
        mapView.invalidate()
    }

    LaunchedEffect(isToggleBlocked) {
        mapView.setMultiTouchControls(!isToggleBlocked)
    }
    val positionMarker = remember {
        Marker(mapView).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = ContextCompat.getDrawable(context, R.drawable.ic_position_arrow)
            setFlat(false) // reste orientée vers le haut de l'écran, ne suit PAS la rotation de la carte
            setInfoWindow(null) // pas de popup au clic
        }
    }

    val polyline = remember {
        Polyline(mapView).apply {
            outlinePaint.color = android.graphics.Color.BLUE
            outlinePaint.strokeWidth = 10f
        }
    }

    val routePolyline = remember {
        Polyline(mapView).apply {
            outlinePaint.color = android.graphics.Color.RED
            outlinePaint.strokeWidth = 12f
        }
    }

    DisposableEffect(mapView, positionMarker) {
        mapView.overlays.add(positionMarker)
        onDispose { mapView.overlays.remove(positionMarker) }
    }

    DisposableEffect(mapView, scaleOverlay) {
        mapView.overlays.add(scaleOverlay)
        onDispose { mapView.overlays.remove(scaleOverlay) }
    }
    LaunchedEffect(bottomInsetPx) {
        scaleOverlay.bottomInsetPx = bottomInsetPx
        mapView.invalidate()
    }

    LaunchedEffect(Unit) {
        rideViewModel.startPositionsPolling()
    }

    DisposableEffect(Unit) {
        onDispose {
            rideViewModel.stopPositionsPolling()
        }
    }

    var autoRecenter by remember { mutableStateOf(true) }

    LaunchedEffect(latitude, longitude, direction, autoRecenter, headingUp) {
        val compassBearing = mathAngleToCompassBearing(direction)

        positionMarker.position = GeoPoint(latitude, longitude)
        if (headingUp) {
            positionMarker.rotation = 0f                      // la flèche pointe toujours vers le haut de l'écran
            if (speed >= MIN_SPEED_FOR_ROTATION) {            // à l'arrêt, on garde l'orientation précédente
                mapView.mapOrientation = compassBearing
            }
        } else {
            positionMarker.rotation = compassBearing          // la flèche pointe selon le cap réel
            mapView.mapOrientation = 0f                       // nord en haut
        }
        mapView.invalidate()

        if (autoRecenter) {
            mapView.controller.setCenter(GeoPoint(latitude, longitude))
        }
    }

    DisposableEffect(mapView, routePolyline) {
        mapView.overlays.add(0, routePolyline)   // en dessous du marqueur de position
        onDispose { mapView.overlays.remove(routePolyline) }
    }

    LaunchedEffect(plannedRoute) {
        routePolyline.setPoints(plannedRoute)
        mapView.invalidate()
    }

    LaunchedEffect(trackPoints, showTrace) {
        if (showTrace) {
            val geoPoints = trackPoints.map { GeoPoint(it.first, it.second) }
            polyline.setPoints(geoPoints)
            if (!mapView.overlays.contains(polyline)) {
                mapView.overlays.add(0, polyline) // ajoute au fond
            }
        } else {
            mapView.overlays.remove(polyline)
        }
        mapView.invalidate()
    }

    DisposableEffect(Unit) {
        onDispose { mapView.onDetach() }
    }


    DisposableEffect(mapView, isToggleBlocked) {
        val touchListener = View.OnTouchListener(fun(_: View, event: MotionEvent): Boolean {
            if (isToggleBlocked) return true // bloque tout geste simple (drag)
            if (event.action == MotionEvent.ACTION_MOVE) {
                autoRecenter = false
            }
            return false
        })
        mapView.setOnTouchListener(touchListener)
        onDispose { mapView.setOnTouchListener(null) }
    }

    BoxWithConstraints(modifier = modifier.clipToBounds()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { mapView }
        )

        routeRemaining?.let { r ->
            val text = formatRemaining(r)
            // au plus la moitié de la carte, moins le remplissage (2 × 8 dp) -> 0.5f ; 0.85f ça dépasse sur l'échalle
            val availableWidthPx = with(LocalDensity.current) { (maxWidth * 0.8f - 16.dp).toPx() }
            val font = computeFontSize(
                textMeasurer = textMeasurer,
                values = listOf(text),
                availableWidthPx = availableWidthPx,
                maxFontSize = 30.sp,
                minFontSize = 6.sp
            )
            Text(
                text = text,
                color = Color.White,
                fontSize = font,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 8.dp, bottom = bottomInset + 8.dp)
                    .background(Color.Black.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxHeight()
                .align(Alignment.TopEnd)
                .padding(8.dp)
        ) {
            IconButton(onClick = { if (!isToggleBlocked) {AppConfig.mapZoom += 1 ; mapView.controller.zoomIn() }}) {
                Icon(Icons.Default.Add, contentDescription = "Zoom +")
            }
            IconButton(onClick = { if (!isToggleBlocked) {AppConfig.mapZoom -= 1 ; mapView.controller.zoomOut() }}) {
                Icon(Icons.Default.Remove, contentDescription = "Zoom -")
            }

            // Bouton de trace
            IconButton(
                onClick = onToggleTrace,
                modifier = Modifier.background(if (showTrace) Color.Blue.copy(alpha = 0.3f) else Color.Transparent, CircleShape)
            ) {
                Icon(
                    painter = painterResource(id = R.mipmap.ic_launcher_foreground),
                    contentDescription = "Trace",
                    tint = Color.Black,
                    modifier = Modifier.size(28.dp)
                )
            }

            //bouton pour la navigation sur un itinéraire
            IconButton(
                onClick = { if (!isToggleBlocked) onNavClick() },
                modifier = Modifier
                    .background(if (isNavShown) Color.Red.copy(alpha = 0.3f) else Color.Transparent, CircleShape)
                    .align(Alignment.End)
                //.padding(end = 8.dp, bottom = 8.dp),
                //à utiliser si Button au lieu de IconButton:  contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text("Nav") }

            IconButton(
                onClick = { if (!isToggleBlocked) showUsersDialog = true },
                modifier = Modifier.background(
                    if (selectedKeys.isNotEmpty()) Color.Green.copy(alpha = 0.15f) else Color.Transparent,
                    CircleShape
                )
            ) {
                Icon(Icons.Default.Person, contentDescription = "Utilisateurs partagés")
            }
        }

        if (!autoRecenter) {
            IconButton(
                onClick = { if (!isToggleBlocked) autoRecenter = true },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = "Recentrer")
            }
        }

        if (showUsersDialog) {
            val online = sharedPositions.map { it.userKey() }.toSet()
            // utilisateurs actuels + utilisateurs cochés qui ne partagent plus
            val allKeys = (online + selectedKeys)
                .sortedBy { parseUserKey(it).second.lowercase() }

            AlertDialog(
                onDismissRequest = { showUsersDialog = false },
                title = { Text("Positions partagées") },
                text = {
                    if (allKeys.isEmpty()) {
                        Text("Personne ne partage sa position pour le moment.")
                    } else {
                        LazyColumn {
                            items(allKeys, key = { it }) { k ->
                                val (serial, name) = parseUserKey(k)
                                val checked = k in selectedKeys
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { rideViewModel.setSharedUserSelected(k, !checked) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { rideViewModel.setSharedUserSelected(k, it) }
                                    )
                                    Column {
                                        Text(name.ifEmpty { "(sans nom)" })
                                        Text(
                                            "n° $serial" + if (k in online) "" else " · ne partage plus",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showUsersDialog = false }) { Text("Fermer") }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = { rideViewModel.selectAllShared(allKeys) }) { Text("Tout cocher") }
                        TextButton(onClick = { rideViewModel.deselectAllShared() }) { Text("Tout décocher") }
                    }
                }
            )
        }
    }
}

fun formatRemaining(r: RideViewModel.RouteRemaining): String {
    val km = r.meters / 1000.0
    val dist = if (km >= 100) "%.0f km".format(km) else "%.1f km".format(km)
    return "$dist · D+ ${Math.round(r.ascentM)} m"
}

fun mathAngleToCompassBearing(angleRad: Double): Float {
    val angleDeg = Math.toDegrees(angleRad)
    val bearing =  angleDeg - 90.0
    return ((bearing % 360.0 + 360.0) % 360.0).toFloat()
}

private class SharedPositionsOverlay(density: Float) : Overlay() {

    var positions: List<SharedPosition> = emptyList()

    private val radius = 5f * density

    private val fillPaint = Paint().apply {
        style = Paint.Style.FILL
        color = android.graphics.Color.rgb(255, 140, 0)
        isAntiAlias = true
    }
    private val borderPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = android.graphics.Color.WHITE
        isAntiAlias = true
    }
    private val textPaint = Paint().apply {
        color = android.graphics.Color.BLACK
        textSize = 10f * density
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
    }
    private val textOutline = Paint().apply {
        color = android.graphics.Color.WHITE
        textSize = 10f * density
        textAlign = Paint.Align.CENTER
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        isAntiAlias = true
    }

    private val stalePaint = Paint().apply {
        style = Paint.Style.FILL
        color = android.graphics.Color.RED
        isAntiAlias = true
    }
    private val point = Point()

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val now = System.currentTimeMillis()
        val proj = mapView.projection
        for (p in positions) {
            proj.toPixels(GeoPoint(p.latitude, p.longitude), point)
            val x = point.x.toFloat()
            val y = point.y.toFloat()

            canvas.withRotation(-mapView.mapOrientation, x, y) {
                // annule la rotation de la carte pour que le point et le nom restent droits
                val stale = now - p.timestamp > 5 * 60_000L
                drawCircle(x, y, radius, if (stale) stalePaint else fillPaint)
                drawCircle(x, y, radius, borderPaint)
                drawText(p.name, x, y - radius - 4f, textOutline)
                drawText(p.name, x, y - radius - 4f, textPaint)
            }
        }
    }
}