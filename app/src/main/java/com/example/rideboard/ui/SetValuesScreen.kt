package com.example.rideboard.ui

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.rideboard.AppSettings
import com.example.rideboard.RideViewModel
import com.example.rideboard.VerticalSpeedUnit
import com.example.rideboard.brouter.BRouterFiles
import com.example.rideboard.brouter.SegmentDownloader
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Overlay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class SettingsPage(val parent: SettingsPage?) {
    MENU(null),

    // 1 - Préférences
    PREFERENCES(MENU),
    SHARE_POSITION(PREFERENCES),
    ROTATION(PREFERENCES),
    UNITS(PREFERENCES),
    RINGING(PREFERENCES),

    // 2 - Réglages
    SETTINGS(MENU),
    ZONES(SETTINGS),
    USER_NAME(SETTINGS),
    SERIAL_NUMBER(SETTINGS),
    SENSORS(SETTINGS),
    GPS_UNCERTAINTY(SETTINGS),

    // 3 - Gestion des fichiers
    FILES(MENU),
    EXPORT(FILES),
    DELETE(FILES),
    NAV_FILES(FILES),

    //4 - units
    VERTICAL_SPEED(UNITS)
}

private class MenuEntry(val label: String, val onClick: () -> Unit)

@Composable
fun SetValuesScreen(
    onDone: () -> Unit,
    rideViewModel: RideViewModel? = null,
    currentPosition: GeoPoint? = null
) {
    var page by remember { mutableStateOf(SettingsPage.MENU) }

    // Un niveau en arrière ; depuis le menu principal, on quitte les réglages
    val goBack: () -> Unit = {
        val parent = page.parent
        if (parent == null) {
            onDone()
        } else {
            page = parent
        }
    }

    BackHandler { goBack() }

    Surface(
        modifier = Modifier.fillMaxSize().systemBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        when (page) {
            SettingsPage.MENU -> MenuPage(
                title = "Paramètres",
                entries = listOf(
                    MenuEntry("Préférences") { page = SettingsPage.PREFERENCES },
                    MenuEntry("Réglages") { page = SettingsPage.SETTINGS },
                    MenuEntry("Gestion des fichiers") { page = SettingsPage.FILES }
                ),
                onBack = goBack
            )

            // 1 - Préférences
            SettingsPage.PREFERENCES -> MenuPage(
                title = "Préférences",
                entries = listOf(
                    MenuEntry("Partage de position") { page = SettingsPage.SHARE_POSITION },
                    MenuEntry("Rotation de la carte") { page = SettingsPage.ROTATION },
                    MenuEntry("Unités") { page = SettingsPage.UNITS },
                    MenuEntry("Sonnerie") { page = SettingsPage.RINGING }
                ),
                onBack = goBack
            )
            SettingsPage.SHARE_POSITION -> SharePositionPage (onBack = goBack)
            SettingsPage.ROTATION -> MapSettingsPage(onBack = goBack)
            SettingsPage.UNITS -> MenuPage(
                title = "Unités",
                entries = listOf(
                    MenuEntry("vitesse verticale") { page = SettingsPage.VERTICAL_SPEED },
                ),
                onBack = goBack
            )
            SettingsPage.VERTICAL_SPEED -> VerticalSpeedPage(onBack = goBack)
            SettingsPage.RINGING -> RingingPage(onBack = goBack)

            // 2 - Réglages
            SettingsPage.SETTINGS -> MenuPage(
                title = "Réglages",
                entries = listOf(
                    MenuEntry("Définir les zones (W & bpm)") { page = SettingsPage.ZONES },
                    MenuEntry("Nom d'utilisateur") { page = SettingsPage.USER_NAME },
                    MenuEntry("Numéro de série") { page = SettingsPage.SERIAL_NUMBER },
                    MenuEntry("Réglage du capteur de température") { page = SettingsPage.SENSORS },
                    MenuEntry("Réglage de l'incertitude GPS") { page = SettingsPage.GPS_UNCERTAINTY }
                ),
                onBack = goBack
            )
            SettingsPage.ZONES -> ZonesPage(onBack = goBack)
            SettingsPage.USER_NAME -> UserNamePage(onBack = goBack)
            SettingsPage.SERIAL_NUMBER -> SerialNumberPage(onBack = goBack)
            SettingsPage.SENSORS -> SensorsPage(onBack = goBack)
            SettingsPage.GPS_UNCERTAINTY -> GpsUncertaintyPage(onBack = goBack)

            // 3 - Gestion des fichiers
            SettingsPage.FILES -> MenuPage(
                title = "Gestion des fichiers",
                entries = listOf(
                    MenuEntry("Exporter une sortie") { page = SettingsPage.EXPORT },
                    MenuEntry("Supprimer des sorties") { page = SettingsPage.DELETE },
                    MenuEntry("Actualiser les fichiers de navigation") { page = SettingsPage.NAV_FILES }
                ),
                onBack = goBack
            )
            SettingsPage.EXPORT -> ExportRidePage(onBack = goBack)
            SettingsPage.DELETE -> DeleteRidePage(onBack = goBack)
            SettingsPage.NAV_FILES -> NavFilesPage(currentPosition = currentPosition, onBack = goBack)
        }
    }
}
// ---------------------------------------------------------------
// Menu générique : un titre, une liste de boutons, un bouton Retour
// ---------------------------------------------------------------
@Composable
private fun MenuPage(title: String, entries: List<MenuEntry>, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        entries.forEach { entry ->
            Button(onClick = entry.onClick, modifier = Modifier.fillMaxWidth()) {
                Text(entry.label)
            }
        }
        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Retour") }
    }
}
// ---------------------------------------------------------------
// Page 2 : zones (champs compacts, 2 par ligne, scrollable)
// ---------------------------------------------------------------
@Composable
private fun ZonesPage(onBack: () -> Unit) {
    val context = LocalContext.current

    var p2 by remember { mutableStateOf(AppSettings.powerZone2.toString()) }
    var p3 by remember { mutableStateOf(AppSettings.powerZone3.toString()) }
    var p4 by remember { mutableStateOf(AppSettings.powerZone4.toString()) }
    var p5 by remember { mutableStateOf(AppSettings.powerZone5.toString()) }
    var h2 by remember { mutableStateOf(AppSettings.hrZone2.toString()) }
    var h3 by remember { mutableStateOf(AppSettings.hrZone3.toString()) }
    var h4 by remember { mutableStateOf(AppSettings.hrZone4.toString()) }
    var h5 by remember { mutableStateOf(AppSettings.hrZone5.toString()) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Zones de puissance", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ZoneField("Zone 2 (W)", p2, { p2 = it }, Modifier.weight(1f))
                ZoneField("Zone 3 (W)", p3, { p3 = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ZoneField("Zone 4 (W)", p4, { p4 = it }, Modifier.weight(1f))
                ZoneField("Zone 5 (W)", p5, { p5 = it }, Modifier.weight(1f))
            }

            Text("Zones de fréquence cardiaque", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ZoneField("Zone 2 (bpm)", h2, { h2 = it }, Modifier.weight(1f))
                ZoneField("Zone 3 (bpm)", h3, { h3 = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ZoneField("Zone 4 (bpm)", h4, { h4 = it }, Modifier.weight(1f))
                ZoneField("Zone 5 (bpm)", h5, { h5 = it }, Modifier.weight(1f))
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) {
                Text("Retour")
            }
            Button(
                onClick = {
                    p2.toIntOrNull()?.let { AppSettings.powerZone2 = it }
                    p3.toIntOrNull()?.let { AppSettings.powerZone3 = it }
                    p4.toIntOrNull()?.let { AppSettings.powerZone4 = it }
                    p5.toIntOrNull()?.let { AppSettings.powerZone5 = it }
                    h2.toIntOrNull()?.let { AppSettings.hrZone2 = it }
                    h3.toIntOrNull()?.let { AppSettings.hrZone3 = it }
                    h4.toIntOrNull()?.let { AppSettings.hrZone4 = it }
                    h5.toIntOrNull()?.let { AppSettings.hrZone5 = it }
                    AppSettings.save(context)
                    onBack()
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Enregistrer")
            }
        }
    }
}

@Composable
private fun ZoneField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}

// ---------------------------------------------------------------
// Page : sonnerie
// ---------------------------------------------------------------
@Composable
private fun RingingPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var ringing by remember { mutableStateOf(AppSettings.isRinging) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Émettre un son lorsqu'on s'arrête ou redémarre ?",
            style = MaterialTheme.typography.titleMedium
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(if (ringing) "Oui" else "Non")
            Switch(
                checked = ringing,
                onCheckedChange = {
                    ringing = it
                    AppSettings.isRinging = it
                    AppSettings.save(context)
                }
            )
        }
        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text("Retour")
        }
    }
}

@Composable
private fun DeleteRidePage(onBack: () -> Unit) {
    val context = LocalContext.current
    var files by remember { mutableStateOf(listRides(context)) }
    var pendingDelete by remember { mutableStateOf<List<File>?>(null) }

    RideSelectionPage(
        title = "Supprimer des sorties",
        actionLabel = "Supprimer",
        files = files,
        onAction = { pendingDelete = it },
        onBack = onBack
    )

    pendingDelete?.let { toDelete ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Confirmer la suppression") },
            text = { Text("Supprimer définitivement ${toDelete.size} sortie(s) ?") },
            confirmButton = {
                TextButton(onClick = {
                    toDelete.forEach { it.delete() }
                    files = listRides(context)
                    pendingDelete = null
                }) { Text("Supprimer") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Annuler") }
            }
        )
    }
}

@Composable
private fun ExportRidePage(onBack: () -> Unit) {
    val context = LocalContext.current
    val files = remember { listRides(context) }

    RideSelectionPage(
        title = "Exporter des sorties",
        actionLabel = "Exporter",
        files = files,
        onAction = { selectedFiles ->
            val uris = ArrayList(selectedFiles.map {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it)
            })
            val intent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = "application/octet-stream"
                    putExtra(Intent.EXTRA_STREAM, uris[0])
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "application/octet-stream"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                }
            }
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(intent, "Exporter les sorties"))
        },
        onBack = onBack
    )
}

private fun listRides(context: Context): List<File> =
    File(context.filesDir, "rides")
        .listFiles { f -> f.extension == "fit" }
        ?.sortedByDescending { it.name }
        ?: emptyList()

private fun prettyName(file: File): String = try {
    val parsed = SimpleDateFormat("yyMMddHHmmss", Locale.getDefault()).parse(file.nameWithoutExtension)
    SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(parsed!!)
} catch (e: Exception) {
    file.name
}

@Composable
private fun RideSelectionPage(
    title: String,
    actionLabel: String,
    files: List<File>,
    onAction: (List<File>) -> Unit,
    onBack: () -> Unit
) {
    var selected by remember(files) { mutableStateOf(setOf<String>()) }
    val allSelected = files.isNotEmpty() && selected.size == files.size

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)

        if (files.isEmpty()) {
            Text("Aucune sortie enregistrée.")
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = allSelected,
                    onCheckedChange = {
                        selected = if (it) files.map { f -> f.name }.toSet() else emptySet()
                    }
                )
                Text("Tout sélectionner")
            }
            HorizontalDivider()
        }

        LazyColumn(modifier = Modifier.weight(1f)) {
            items(files, key = { it.name }) { file ->
                val checked = file.name in selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selected = if (checked) selected - file.name else selected + file.name
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = {
                            selected = if (it) selected + file.name else selected - file.name
                        }
                    )
                    Column {
                        Text(prettyName(file))
                        Text(
                            "${file.length() / 1024} Ko",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("Retour") }
            Button(
                onClick = { onAction(files.filter { it.name in selected }) },
                enabled = selected.isNotEmpty(),
                modifier = Modifier.weight(1f)
            ) {
                Text("$actionLabel (${selected.size})")
            }
        }
    }
}

private class TileGridOverlay : Overlay() {
    var downloaded: Set<String> = emptySet()
    var selected: Set<String> = emptySet()

    private val gridLine = Paint().apply {
        style = Paint.Style.STROKE; strokeWidth = 2f; isAntiAlias = true
        color = android.graphics.Color.argb(170, 70, 70, 70)
    }
    private val downloadedFill = Paint().apply {
        style = Paint.Style.FILL; color = android.graphics.Color.argb(110, 90, 90, 90)
    }
    private val selectedFill = Paint().apply {
        style = Paint.Style.FILL; color = android.graphics.Color.argb(120, 30, 100, 255)
    }
    private val selectedLine = Paint().apply {
        style = Paint.Style.STROKE; strokeWidth = 6f; isAntiAlias = true
        color = android.graphics.Color.rgb(30, 100, 255)
    }
    private val label = Paint().apply {
        color = android.graphics.Color.BLACK; textSize = 32f
        textAlign = Paint.Align.CENTER; isAntiAlias = true
    }
    private val topLeft = Point()
    private val bottomRight = Point()

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val box = mapView.boundingBox
        val proj = mapView.projection

        val latFrom = (floor(max(box.latSouth, -85.0) / 5.0) * 5).toInt()
        val latTo = (floor(min(box.latNorth, 84.9) / 5.0) * 5).toInt()
        val lonFrom = (floor(max(box.lonWest, -180.0) / 5.0) * 5).toInt()
        val lonTo = (floor(min(box.lonEast, 179.9) / 5.0) * 5).toInt()

        var latBase = latFrom
        while (latBase <= latTo) {
            var lonBase = lonFrom
            while (lonBase <= lonTo) {
                val name = SegmentDownloader.tileName(latBase, lonBase)
                proj.toPixels(GeoPoint(latBase + 5.0, lonBase.toDouble()), topLeft)
                proj.toPixels(GeoPoint(latBase.toDouble(), lonBase + 5.0), bottomRight)
                val l = topLeft.x.toFloat(); val t = topLeft.y.toFloat()
                val r = bottomRight.x.toFloat(); val b = bottomRight.y.toFloat()

                if (name in selected) canvas.drawRect(l, t, r, b, selectedFill)
                else if (name in downloaded) canvas.drawRect(l, t, r, b, downloadedFill)
                canvas.drawRect(l, t, r, b, if (name in selected) selectedLine else gridLine)

                if (r - l > 120f) {
                    canvas.drawText(name.removeSuffix(".rd5"), (l + r) / 2f, (t + b) / 2f, label)
                }
                lonBase += 5
            }
            latBase += 5
        }
    }

    /** Nom du fichier correspondant à un point de la carte, ou null hors limites. */
    fun tileAt(p: GeoPoint): String? {
        if (p.latitude < -85.0 || p.latitude >= 85.0 || p.longitude < -180.0 || p.longitude >= 180.0) return null
        val latBase = (floor(p.latitude / 5.0) * 5).toInt()
        val lonBase = (floor(p.longitude / 5.0) * 5).toInt()
        return SegmentDownloader.tileName(latBase, lonBase)
    }
}

private fun listDownloadedTiles(context: Context): Set<String> =
    BRouterFiles.segmentsDir(context)
        .listFiles { f -> f.extension == "rd5" }
        ?.map { it.name }
        ?.toSet()
        ?: emptySet()

@Composable
private fun NavFilesPage(currentPosition: GeoPoint?, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var downloaded by remember { mutableStateOf(listDownloadedTiles(context)) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var confirm by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    var status by remember { mutableStateOf("") }
    var progress by remember { mutableStateOf(0f) }

    // ---------------- La carte ----------------
    val overlay = remember { TileGridOverlay() }
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.OpenTopo)
            setMultiTouchControls(true)
            isHorizontalMapRepetitionEnabled = false
            isVerticalMapRepetitionEnabled = false
            controller.setZoom(6.0)
            controller.setCenter(currentPosition ?: GeoPoint(46.6, 2.4))
        }
    }
    DisposableEffect(Unit) { onDispose { mapView.onDetach() } }

    DisposableEffect(mapView) {
        val receiver = object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                if (downloading) return true
                val name = overlay.tileAt(p) ?: return true
                selected = if (name in selected) selected - name else selected + name
                return true
            }
            override fun longPressHelper(p: GeoPoint): Boolean = false
        }
        val events = MapEventsOverlay(receiver)
        mapView.overlays.add(events)
        mapView.overlays.add(overlay)
        onDispose {
            mapView.overlays.remove(events)
            mapView.overlays.remove(overlay)
        }
    }

    LaunchedEffect(downloaded, selected) {
        overlay.downloaded = downloaded
        overlay.selected = selected
        mapView.invalidate()
    }

    // ---------------- Le téléchargement ----------------
    fun startDownload() {
        val names = selected.sorted()
        downloading = true
        status = ""
        job = scope.launch {
            val failed = mutableListOf<String>()
            var cancelled = false
            try {
                names.forEachIndexed { i, name ->
                    var lastUpdate = 0L
                    val ok = SegmentDownloader.download(context, name, force = true) { done, total ->
                        val now = System.currentTimeMillis()
                        if (now - lastUpdate > 250) {
                            lastUpdate = now
                            progress = if (total > 0) done.toFloat() / total else 0f
                            status = "Téléchargement de ${name.removeSuffix(".rd5")} (${i + 1}/${names.size}) — " +
                                    Formatter.formatShortFileSize(context, done) +
                                    (if (total > 0) " / " + Formatter.formatShortFileSize(context, total) else "")
                        }
                    }
                    if (!ok) failed += name
                    downloaded = listDownloadedTiles(context)
                }
            } catch (e: CancellationException) {
                cancelled = true
                throw e
            } finally {
                downloading = false
                progress = 0f
                selected = selected - names.filter { it !in failed }.toSet()
                status = when {
                    cancelled -> "Téléchargement annulé."
                    failed.isEmpty() -> "${names.size} fichier(s) à jour."
                    else -> "Échec : ${failed.joinToString { it.removeSuffix(".rd5") }}. " +
                            "Le fichier n'existe peut-être pas sur le serveur (zone en mer), ou la connexion a été perdue."
                }
            }
        }
    }

    // ---------------- La mise en page ----------------
    Column(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("Fichiers de navigation", style = MaterialTheme.typography.titleMedium)

        Box(modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
        }

        Text(
            "Gris : déjà téléchargé · Bleu : sélectionné. Touche une case pour la (dé)sélectionner.",
            style = MaterialTheme.typography.bodySmall
        )

        if (downloading) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        if (status.isNotEmpty()) Text(status)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (downloading) {
                OutlinedButton(onClick = { job?.cancel() }, modifier = Modifier.weight(1f)) {
                    Text("Annuler le téléchargement", maxLines = 1)
                }
            } else {
                OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("Retour", maxLines = 1) }
                Button(
                    onClick = { confirm = true },
                    enabled = selected.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) { Text("Télécharger (${selected.size})", maxLines = 1) }
            }
        }
    }

    if (confirm) {
        val free = Formatter.formatShortFileSize(context, context.filesDir.usableSpace)
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Télécharger ${selected.size} fichier(s) ?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(selected.sorted().joinToString(", ") { it.removeSuffix(".rd5") })
                    Text("Les fichiers déjà présents seront remplacés. Chaque fichier peut peser plus de 100 Mo : le Wi-Fi est recommandé.")
                    Text("Espace libre : $free")
                }
            },
            confirmButton = {
                TextButton(onClick = { confirm = false; startDownload() }) { Text("Télécharger") }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) { Text("Annuler") }
            }
        )
    }
}

//pour les reglages des sensors (thermometre)
@Composable
private fun SensorsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var delaySeconds by remember { mutableStateOf(AppSettings.envRescanSeconds.coerceIn(5, 300).toFloat()) }
    var correction by remember { mutableStateOf(AppSettings.tempCorrection) }
    var radiation by remember { mutableStateOf(AppSettings.tempRadiationSensibility) }
    var wind by remember { mutableStateOf(AppSettings.tempWindSensibility) }
    var timeConstant by remember { mutableStateOf(AppSettings.tempTimeConstant) }

    fun setTimeConstant(newValue: Int) {
        val v = newValue.coerceIn(1, 900)
        timeConstant = v
        AppSettings.tempTimeConstant = v
        AppSettings.save(context)
    }

    fun setCorrection(newValue: Float) {
        val rounded = (Math.round(newValue * 10f) / 10f).coerceIn(-20f, 20f)
        correction = rounded
        AppSettings.tempCorrection = rounded
        AppSettings.save(context)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Thermomètre", style = MaterialTheme.typography.titleMedium)

            Text("Lecture du thermomètre : toutes les ${delaySeconds.roundToInt()} s")
            Slider(
                value = delaySeconds,
                onValueChange = { delaySeconds = it },
                onValueChangeFinished = {
                    AppSettings.envRescanSeconds = delaySeconds.roundToInt()
                    AppSettings.save(context)
                },
                valueRange = 5f..300f,
                steps = 58                                   // pas de 5 secondes
            )
            Text(
                "Pendant l'enregistrement, le thermomètre est lu quelques secondes à cet intervalle. " +
                        "Plus il est court, plus la batterie est sollicitée. Aucune lecture n'a lieu hors enregistrement.",
                style = MaterialTheme.typography.bodySmall
            )

            HorizontalDivider()

            Text("Correction de température", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = { setCorrection(correction - 1f) }, modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp)) { Text("−1") }
                OutlinedButton(onClick = { setCorrection(correction - 0.1f) }, modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp)) { Text("−0,1") }
                Text(
                    "%+.1f °C".format(correction),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1.5f)
                )
                OutlinedButton(onClick = { setCorrection(correction + 0.1f) }, modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp)) { Text("+0,1") }
                OutlinedButton(onClick = { setCorrection(correction + 1f) }, modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp)) { Text("+1") }
            }
            TextButton(onClick = { setCorrection(0f) }) { Text("Remettre à zéro") }
            Text(
                "Cette valeur est ajoutée à toutes les températures d'ambiance enregistrées. " +
                        "Elle ne modifie pas les sorties déjà enregistrées.",
                style = MaterialTheme.typography.bodySmall
            )

            HorizontalDivider()

            Text("Réglages avancés du thermomètre", style = MaterialTheme.typography.titleMedium)

            SensibilitySlider(
                label = "Sensibilité au rayonnement",
                value = radiation,
                onValueChange = { radiation = it },
                onValueChangeFinished = {
                    AppSettings.tempRadiationSensibility = radiation
                    AppSettings.save(context)
                },
                help = "0 = sonde parfaitement protégée du soleil. Plus la valeur est grande, plus la sonde chauffe au soleil (sonde sombre et exposée)."
            )

            SensibilitySlider(
                label = "Sensibilité au vent",
                value = wind,
                onValueChange = { wind = it },
                onValueChangeFinished = {
                    AppSettings.tempWindSensibility = wind
                    AppSettings.save(context)
                },
                help = "0 = le vent n'influence pas la mesure. Plus la valeur est grande, plus le vent atténue l'influence d'une surexposition au soleil."
            )

            Text("Constante de temps : $timeConstant s")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = { setTimeConstant(timeConstant - 10) }, modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp)) { Text("−10") }
                OutlinedButton(onClick = { setTimeConstant(timeConstant - 1) }, modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp)) { Text("−1") }
                Text("$timeConstant s", style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1.5f))
                OutlinedButton(onClick = { setTimeConstant(timeConstant + 1) }, modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp)) { Text("+1") }
                OutlinedButton(onClick = { setTimeConstant(timeConstant + 10) }, modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp)) { Text("+10") }
            }
            Text(
                "Temps que met la sonde à rattraper environ 63 % d'un changement de température de l'air.",
                style = MaterialTheme.typography.bodySmall
            )

        }

        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Retour") }
    }
}

@Composable
private fun GpsUncertaintyPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var factor1 by remember { mutableFloatStateOf(AppSettings.gpsUncertaintyFactor1.coerceIn(0.1f, 10f)) }
    var factor2 by remember { mutableFloatStateOf(AppSettings.gpsUncertaintyFactor2.coerceIn(0.1f, 10f)) }
    var distance by remember { mutableFloatStateOf(AppSettings.gpsUncertaintyDistance.coerceIn(0.1f, 100f)) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Incertitude GPS", style = MaterialTheme.typography.titleMedium)
            Text(
                "Plus les deux premiers facteurs sont élevés, plus l'algorithme considère les données brutes du GPS comme imprécises. " +
                        "La distance définit le seuil d'incertitude en mètres au-delà duquel le deuxième facteur agit.",
                style = MaterialTheme.typography.bodyMedium
            )

            Text("Facteur global : %.1f".format(Locale.FRANCE, factor1))
            Slider(
                value = factor1,
                onValueChange = { factor1 = (Math.round(it * 10f) / 10f).coerceAtLeast(0.1f) },
                onValueChangeFinished = { AppSettings.gpsUncertaintyFactor1 = factor1; AppSettings.save(context) },
                valueRange = 0.1f..10f
            )

            Text("Facteur au-delà du seuil : %.1f".format(Locale.FRANCE, factor2))
            Slider(
                value = factor2,
                onValueChange = { factor2 = (Math.round(it * 10f) / 10f).coerceAtLeast(0.1f) },
                onValueChangeFinished = { AppSettings.gpsUncertaintyFactor2 = factor2; AppSettings.save(context) },
                valueRange = 0.1f..10f
            )

            Text("Seuil : %.1f m".format(Locale.FRANCE, distance))
            Slider(
                value = distance,
                onValueChange = { distance = (Math.round(it * 10f) / 10f).coerceAtLeast(0.1f) },
                onValueChangeFinished = { AppSettings.gpsUncertaintyDistance = distance; AppSettings.save(context) },
                valueRange = 0.1f..100f
            )
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Retour") }
    }
}

//pour l'orientation de la map
@Composable
private fun MapSettingsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var headingUp by remember { mutableStateOf(AppSettings.mapHeadingUp) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Carte", style = MaterialTheme.typography.titleMedium)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("La carte tourne avec le cap")
                Text(
                    if (headingUp) "La flèche pointe toujours vers le haut, c'est la carte qui tourne."
                    else "Le nord reste en haut, c'est la flèche qui tourne.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Switch(
                checked = headingUp,
                onCheckedChange = {
                    headingUp = it
                    AppSettings.mapHeadingUp = it
                    AppSettings.save(context)
                }
            )
        }

        Text(
            "Les noms de lieux sont dessinés dans les tuiles : ils tournent avec la carte.",
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Retour") }
    }
}
//pour les reglages avancés du thermometre
@Composable
private fun SensibilitySlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    help: String
) {
    Column {
        Text("$label : ${"%.1f".format(value)}")
        Slider(
            value = value,
            onValueChange = { onValueChange(Math.round(it * 10f) / 10f) },
            onValueChangeFinished = onValueChangeFinished,
            valueRange = 0f..10f,
            steps = 99                                        // pas de 0,1
        )
        Text(help, style = MaterialTheme.typography.bodySmall)
    }
}

// ---------------------------------------------------------------
// Unités : vitesse verticale
// ---------------------------------------------------------------
@Composable
private fun VerticalSpeedPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var unit by remember { mutableStateOf(AppSettings.verticalSpeedUnit) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Unités", style = MaterialTheme.typography.titleMedium)
        Text("Vitesse verticale")

        VerticalSpeedUnit.entries.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = unit == option,
                        onClick = {
                            unit = option
                            AppSettings.verticalSpeedUnit = option
                            AppSettings.save(context)
                        },
                        role = Role.RadioButton
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = unit == option, onClick = null)
                Text(option.label, modifier = Modifier.padding(start = 8.dp))
            }
        }

        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Retour") }
    }
}

// ---------------------------------------------------------------
// Page de saisie d'un texte (nom d'utilisateur, numéro de série)
// ---------------------------------------------------------------
@Composable
private fun TextSettingPage(
    title: String,
    help: String,
    initialValue: String,
    sanitize: (String) -> String,         // nettoie ce que l'utilisateur tape
    isValid: (String) -> Boolean,         // le bouton Enregistrer n'est actif que si c'est valide
    onSave: (String) -> Unit,
    onBack: () -> Unit,
    suffix: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    var text by remember { mutableStateOf(initialValue) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)

        OutlinedTextField(
            value = text,
            onValueChange = { text = sanitize(it) },
            singleLine = true,
            suffix = if (suffix != null) { { Text(suffix) } } else null,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier.fillMaxWidth()
        )
        Text(help, style = MaterialTheme.typography.bodySmall)

        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("Retour") }
            Button(
                onClick = {
                    onSave(text)
                    onBack()
                },
                enabled = isValid(text),
                modifier = Modifier.weight(1f)
            ) { Text("Enregistrer") }
        }
    }
}

@Composable
private fun UserNamePage(onBack: () -> Unit) {
    val context = LocalContext.current
    TextSettingPage(
        title = "Nom d'utilisateur",
        help = "Un prénom ou un pseudo (${AppSettings.MAX_USER_NAME_LENGTH} caractères au maximum) qui vous est associé lors d'un partage de position.\n\n" +
                "Pour des raisons de résilience, aucun nom d'utilisateur n'est stocké sur serveur. Plusieurs utilisateurs peuvent donc porter le même nom, " +
                "n'étant alors distinguables que par le numéro de série lors d'un partage de position",
        initialValue = AppSettings.userName,
        sanitize = { input -> input.filter { it != '\n' && it != '\r' }.take(AppSettings.MAX_USER_NAME_LENGTH) },
        isValid = { true },
        onSave = {
            AppSettings.userName = it.trim()
            AppSettings.save(context)
        },
        onBack = onBack
    )
}

@Composable
private fun SerialNumberPage(onBack: () -> Unit) {
    val context = LocalContext.current
    TextSettingPage(
        title = "Numéro de série",
        help = "Numéro de série du Garmin Edge 1030 Plus écrit dans le fichier .fit " +
                "(inférieur à 4 294 967 295). " +
                "Lors d'un partage de position, peut servir à différencier deux utilisateurs ayant le même identifiant",
        initialValue = AppSettings.serialNumber.toString(),
        sanitize = { input -> input.filter { it in '0'..'9' }.take(10) },
        isValid = { text -> text.toLongOrNull()?.let { it in 1L..AppSettings.MAX_SERIAL_NUMBER } == true },
        keyboardType = KeyboardType.Number,
        onSave = { text ->
            text.toLongOrNull()?.let {
                AppSettings.serialNumber = it
                AppSettings.save(context)
            }
        },
        onBack = onBack
    )
}

// ---------------------------------------------------------------
// partage de position
// ---------------------------------------------------------------
@Composable
private fun SharePositionPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(AppSettings.isPositionSharingEnabled) }
    var sendIntervalSeconds by remember {
        mutableFloatStateOf(AppSettings.positionSendIntervalSeconds.coerceIn(5, 60).toFloat())
    }
    var radius by remember { mutableStateOf(AppSettings.sharedDotRadius) }
    var textSize by remember { mutableStateOf(AppSettings.sharedTextSize) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Partage de la position", style = MaterialTheme.typography.titleMedium)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Partager ma position")
                    Text(
                        if (enabled) "Activé : ta position peut être partagée."
                        else "Désactivé : aucune position n'est partagée.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        AppSettings.isPositionSharingEnabled = it
                        AppSettings.save(context)
                    }
                )
            }

            Text(
                "Ce réglage devient actif immédiatement, sans que l'application ait besoin d'être relancée.",
                style = MaterialTheme.typography.bodySmall
            )

            Text("Envoyer ma position toutes les ${sendIntervalSeconds.roundToInt()} s")
            Slider(
                value = sendIntervalSeconds,
                onValueChange = { sendIntervalSeconds = it.roundToInt().toFloat() },
                onValueChangeFinished = {
                    AppSettings.positionSendIntervalSeconds = sendIntervalSeconds.roundToInt().coerceIn(5, 60)
                    AppSettings.save(context)
                },
                valueRange = 5f..60f,
                steps = 54
            )
            Text(
                "Fréquence d'envoi de ta position partagée (de 5 à 60 secondes).",
                style = MaterialTheme.typography.bodySmall
            )

            HorizontalDivider()

            Text("Affichage des autres utilisateurs", style = MaterialTheme.typography.titleMedium)

            // Aperçu
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size((radius * 2).dp)
                        .background(Color(0xFFFF8C00), CircleShape)
                )
                Text(
                    "  Nom",
                    fontSize = with(LocalDensity.current) { textSize.dp.toSp() }
                )
            }

            Text("Rayon du point : ${"%.1f".format(radius)}")
            Slider(
                value = radius,
                onValueChange = { radius = Math.round(it * 2f) / 2f },
                onValueChangeFinished = {
                    AppSettings.sharedDotRadius = radius
                    AppSettings.save(context)
                },
                valueRange = 2f..30f,
                steps = 55                                        // pas de 0,5
            )

            Text("Taille du nom : ${"%.0f".format(textSize)}")
            Slider(
                value = textSize,
                onValueChange = { textSize = Math.round(it).toFloat() },
                onValueChangeFinished = {
                    AppSettings.sharedTextSize = textSize
                    AppSettings.save(context)
                },
                valueRange = 6f..30f,
                steps = 23                                        // pas de 1
            )
        }

        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Retour") }
    }
}