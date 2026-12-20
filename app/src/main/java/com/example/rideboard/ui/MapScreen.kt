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
import androidx.compose.material3.OutlinedTextField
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
import androidx.core.graphics.withRotation
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import com.example.rideboard.AppSettings
import com.example.rideboard.R
import com.example.rideboard.RideViewModel
import com.example.rideboard.config.AppConfig
import com.example.rideboard.server.SharedPosition
import com.example.rideboard.server.SharedUserEntry
import com.example.rideboard.server.toEntry
import com.example.rideboard.server.userKey
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polyline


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
    val selected by rideViewModel.selectedShared.collectAsState()
    var editedUser by remember { mutableStateOf<SharedUserEntry?>(null) }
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

    LaunchedEffect(sharedPositions, selected) {
        sharedOverlay.markers = sharedPositions.mapNotNull { p ->
            selected[p.userKey()]?.let { SharedMarker(p, it.colorRgb, it.nickname.ifBlank { p.name }) }
        }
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
                    if (selected.isNotEmpty()) Color.Green.copy(alpha = 0.15f) else Color.Transparent,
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
            val onlineEntries = sharedPositions.map { it.toEntry() }
            val onlineKeys = onlineEntries.map { it.key }.toSet()
            // utilisateurs en ligne (valeurs par défaut) + utilisateurs cochés (personnalisés, même hors ligne)
            val allUsers = (
                    onlineEntries.associateBy { it.key }.mapValues { (k, online) ->
                        selected[k]?.copy(serial = online.serial, name = online.name) ?: online
                    } + selected.filterKeys { it !in onlineKeys }
                    ).values.sortedBy { it.label.lowercase() }

            AlertDialog(
                onDismissRequest = { showUsersDialog = false },
                title = { Text("Positions partagées") },
                text = {
                    if (allUsers.isEmpty()) {
                        Text("Personne ne partage sa position pour le moment.")
                    } else {
                        LazyColumn {
                            items(allUsers, key = { it.key }) { user ->
                                val checked = user.key in selected
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { rideViewModel.setSharedUserSelected(user, !checked) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { rideViewModel.setSharedUserSelected(user, it) }
                                    )
                                    Box(
                                        Modifier
                                            .size(14.dp)
                                            .background(Color(user.argb), CircleShape)
                                    )
                                    Column(
                                        Modifier
                                            .weight(1f)
                                            .padding(start = 8.dp)
                                    ) {
                                        Text(user.label.ifEmpty { "(sans nom)" })
                                        Text(
                                            "n° ${user.serial}" +
                                                    (if (user.label != user.name) " · ${user.name}" else "") +
                                                    (if (user.key in onlineKeys) "" else " · ne partage plus"),
                                            style = MaterialTheme.typography.bodySmall
                                        )

                                        /* // pour ajouter le debut de l'userId :
                                           // voir aussi userStyleDialog
                                        Text("n° ${user.serial} · #${user.id.take(4)}" +(if (user.label != user.name) " · ${user.name}" else "") + (if (user.key in onlineKeys) "" else " · ne partage plus"),
                                            style = MaterialTheme.typography.bodySmall)
                                         */
                                    }
                                    IconButton(onClick = { editedUser = user }) {
                                        Icon(Icons.Default.Add, contentDescription = "Personnaliser")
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
                        TextButton(onClick = { rideViewModel.selectAllShared(allUsers) }) { Text("Tout cocher") }
                        TextButton(onClick = { rideViewModel.deselectAllShared() }) { Text("Tout décocher") }
                    }
                }
            )
        }

        editedUser?.let { user ->
            UserStyleDialog(
                user = user,
                onSave = { rideViewModel.saveSharedUser(it); editedUser = null },
                onDismiss = { editedUser = null }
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

//boite de dialogue pour personnaliser l'affichage du partage des positions
private class SharedMarker(val position: SharedPosition, val colorRgb: Int, val label: String)

private class SharedPositionsOverlay(private val density: Float) : Overlay() {

    var markers: List<SharedMarker> = emptyList()

    private val fillPaint = Paint().apply {
        style = Paint.Style.FILL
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
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
    }
    private val textOutline = Paint().apply {
        color = android.graphics.Color.WHITE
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
        // lus à chaque dessin : un changement dans les réglages est pris en compte immédiatement
        val radius = AppSettings.sharedDotRadius * density
        val textSize = AppSettings.sharedTextSize * density
        textPaint.textSize = textSize
        textOutline.textSize = textSize

        val now = System.currentTimeMillis()
        val proj = mapView.projection
        for (m in markers) {
            val p = m.position
            proj.toPixels(GeoPoint(p.latitude, p.longitude), point)
            val x = point.x.toFloat()
            val y = point.y.toFloat()

            canvas.withRotation(-mapView.mapOrientation, x, y) {
                // annule la rotation de la carte pour que le point et le nom restent droits
                val stale = now - p.timestamp > 5 * 60_000L
                fillPaint.color = 0xFF000000.toInt() or m.colorRgb
                drawCircle(x, y, radius, if (stale) stalePaint else fillPaint)
                drawCircle(x, y, radius, borderPaint)
                drawText(m.label, x, y - radius - 4f, textOutline)
                drawText(m.label, x, y - radius - 4f, textPaint)
            }
        }
    }
}

private val SHARED_COLOR_CHOICES = listOf(
    //gris
    0xFFFFFF, 0xC6C6C6, 0xAAAAAA, 0x808080, 0x565656, 0x2A2A2A, 0x000000,
    //rouges orangés
    0xFFD0C0, 0xFFA080, 0xFF7040, 0xFF4000, 0xC03000, 0x802000, 0x401000,
    //jaunes orangés
    0xFFF0C0, 0xFFE080, 0xFFD040, 0xFFC000, 0xC09000, 0x806000, 0x403000,
    //vert-jaune
    0xF0FFC0, 0xE0FF80, 0xD0FF40, 0xC0FF00, 0x90C000, 0x608000, 0x304000,
    //vert
    0xD0FFC0, 0xA0FF80, 0x70FF40, 0x40FF00, 0x30C000, 0x208000, 0x104000,
    //turquoise
    0xC0FFF0, 0x80FFE0, 0x40FFD0, 0x00FFC0, 0x00C090, 0x008060, 0x004030,
    //bleu
    0xC0F0FF, 0x80E0FF, 0x40D0FF, 0x00C0FF, 0x0090C0, 0x006080, 0x003040,
    //marine
    0xC0D0FF, 0x80A0FF, 0x4070FF, 0x0040FF, 0x0030C0, 0x002080, 0x001040,
    //violet
    0xD0C0FF, 0xA080FF, 0x7040FF, 0x4000FF, 0x3000C0, 0x200080, 0x100040,
    //mauve
    0xF0C0FF, 0xE080FF, 0xD040FF, 0xC000FF, 0x9000C0, 0x600080, 0x300040,
    //rose
    0xFFC0F0, 0xFF80E0, 0xFF40D0, 0xFF00C0, 0xC00090, 0x800060, 0x400030,
)

@Composable
private fun UserStyleDialog(
    user: SharedUserEntry,
    onSave: (SharedUserEntry) -> Unit,
    onDismiss: () -> Unit
) {
    var color by remember(user) { mutableStateOf(user.colorRgb) }
    var nickname by remember(user) { mutableStateOf(user.label) }     // le nom par défaut

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${user.name.ifEmpty { "(sans nom)" }} · n° ${user.serial}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = nickname,
                    onValueChange = {
                        nickname = it.filter { c -> c != '|' && c != '\n' && c != '\r' }
                            .take(AppSettings.MAX_USER_NAME_LENGTH)
                    },
                    label = { Text("Surnom") },
                    singleLine = true
                )
                Text("Couleur du point")
                SHARED_COLOR_CHOICES.chunked(7).forEach { rowColors ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowColors.forEach { c ->
                            val isChosen = c == color
                            Box(
                                Modifier
                                    .size(25.dp)
                                    .background(Color(0xFF000000.toInt() or c), CircleShape)
                                    .border(
                                        if (isChosen) 3.dp else 1.dp,
                                        if (isChosen) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.outline,
                                        CircleShape
                                    )
                                    .clickable { color = c }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(user.copy(colorRgb = color, nickname = nickname.trim()))
            }) { Text("Enregistrer") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}