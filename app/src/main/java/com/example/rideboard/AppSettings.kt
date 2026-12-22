package com.example.rideboard


import android.content.Context
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/**
 * Unité d'affichage de la vitesse verticale.
 * `label` est aussi la valeur écrite dans settings.txt ; `factor` convertit des m/s dans l'unité choisie.
 */
enum class VerticalSpeedUnit(val label: String, val factor: Double) {
    METERS_PER_SECOND("m/s", 1.0),
    METERS_PER_HOUR("m/h", 3600.0);                 // 1 m/s = 3600 m/h

    companion object {
        fun fromLabel(label: String): VerticalSpeedUnit? = entries.firstOrNull { it.label == label }
    }
}

object AppSettings {

    // --- Zones de puissance (W) et de fréquence cardiaque (bpm)
    var powerZone2 = 120
    var powerZone3 = 230
    var powerZone4 = 380
    var powerZone5 = 500
    var hrZone2 = 112
    var hrZone3 = 138
    var hrZone4 = 155
    var hrZone5 = 163

    // --- Préférences
    var isRinging = false                                       // bip à l'arrêt et au redémarrage
    var mapHeadingUp = false                                    // true : la carte tourne, la flèche pointe vers le haut
    var verticalSpeedUnit = VerticalSpeedUnit.METERS_PER_SECOND

    // --- Identité
    var userName = "X"                                           // prénom ou pseudo (utilisé plus tard)
    var serialNumber = DEFAULT_SERIAL_NUMBER                    // numéro de série du Garmin Edge 1030 Plus : un Long

    // --- Capteur de température
    @Volatile var envRescanSeconds = 30                         // pause entre deux lectures du thermomètre (s)
    @Volatile var tempCorrection = 0f                           // correction ajoutée à la température d'ambiance (°C)
    @Volatile var tempRadiationSensibility = 0f                 // 0 = sonde parfaitement protégée du rayonnement
    @Volatile var tempWindSensibility = 0f                      // 0 = le vent n'influence pas la mesure
    @Volatile var tempTimeConstant = 60                         // constante de temps de la sonde, en secondes (entier > 0)
    @Volatile var isPositionSharingEnabled = false
    @Volatile var positionSendIntervalSeconds = 10          // intervalle d'envoi de la position partagée (s)
    @Volatile var selectedSharedUsers: Set<String> = emptySet()
    @Volatile var sharedDotRadius = 6f        // rayon du point des utilisateurs partagés (dp)
    @Volatile var sharedTextSize = 12f        // taille du nom affiché à côté (dp)
    @Volatile var gpsUncertaintyFactor1 = 1f
    @Volatile var gpsUncertaintyFactor2 = 1f
    @Volatile var gpsUncertaintyDistance = 1f   // seuil en mètres

    const val DEFAULT_SERIAL_NUMBER = 12345L
    const val MAX_SERIAL_NUMBER = 4_294_967_295L
    const val MAX_USER_NAME_LENGTH = 30

    private const val FILE_NAME = "settings.txt"


    // ---------------------------------------------------------------
    // Lecture
    // ---------------------------------------------------------------

    fun load(context: Context) {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return                              // premier lancement : valeurs par défaut

        file.forEachLine { line ->
            // limit = 2 : une valeur peut elle-même contenir un "="
            val parts = line.split("=", limit = 2)
            if (parts.size == 2) applySetting(parts[0].trim(), parts[1].trim())
        }
    }

    /** Une ligne mal formée ou une valeur invalide est ignorée : le réglage garde sa valeur actuelle. */
    private fun applySetting(key: String, text: String) {
        val number = text.replace(',', '.')                     // virgule décimale tolérée pour les nombres
        val intValue = number.toIntOrNull()
        val floatValue = number.toFloatOrNull()

        when (key) {
            "powerZone2" -> intValue?.let { powerZone2 = it }
            "powerZone3" -> intValue?.let { powerZone3 = it }
            "powerZone4" -> intValue?.let { powerZone4 = it }
            "powerZone5" -> intValue?.let { powerZone5 = it }
            "hrZone2" -> intValue?.let { hrZone2 = it }
            "hrZone3" -> intValue?.let { hrZone3 = it }
            "hrZone4" -> intValue?.let { hrZone4 = it }
            "hrZone5" -> intValue?.let { hrZone5 = it }

            "isRinging" -> intValue?.let { isRinging = (it == 1) }
            "mapHeadingUp" -> intValue?.let { mapHeadingUp = (it == 1) }
            "verticalSpeedUnit" -> VerticalSpeedUnit.fromLabel(text)?.let { verticalSpeedUnit = it }

            "userName" -> userName = text.take(MAX_USER_NAME_LENGTH)       // texte brut : pas de remplacement de virgule
            "serialNumber" -> text.removeSuffix("L").toLongOrNull()
                ?.takeIf { it in 1L..MAX_SERIAL_NUMBER }
                ?.let { serialNumber = it }

            "envRescanSeconds" -> intValue?.let { envRescanSeconds = it.coerceIn(5, 600) }
            "tempCorrection" -> floatValue?.let { tempCorrection = it.coerceIn(-20f, 20f) }
            "tempRadiationSensibility" -> floatValue?.let { tempRadiationSensibility = it.coerceIn(0f, 100f) }
            "tempWindSensibility" -> floatValue?.let { tempWindSensibility = it.coerceIn(0f, 100f) }
            "tempTimeConstant" -> intValue?.let { tempTimeConstant = it.coerceIn(1, 3600) }
            "isPositionSharingEnabled" -> intValue?.let {isPositionSharingEnabled = (it == 1)}
            "selectedSharedUsers" -> selectedSharedUsers = text.split(',')
                .filter { it.isNotEmpty() }
                .map { URLDecoder.decode(it, "UTF-8") }
                .toSet()
            "sharedDotRadius" -> floatValue?.let { sharedDotRadius = it.coerceIn(2f, 40f) }
            "sharedTextSize" -> floatValue?.let { sharedTextSize = it.coerceIn(6f, 40f) }
            "positionSendIntervalSeconds" -> intValue?.let { positionSendIntervalSeconds = it.coerceIn(5, 60) }
            "gpsUncertaintyFactor1" -> floatValue?.takeIf { it.isFinite() && it > 0f }?.let { gpsUncertaintyFactor1 = it }
            "gpsUncertaintyFactor2" -> floatValue?.takeIf { it.isFinite() && it > 0f }?.let { gpsUncertaintyFactor2 = it }
            "gpsUncertaintyDistance" -> floatValue?.takeIf { it.isFinite() && it > 0f }?.let { gpsUncertaintyDistance = it }
        }
    }

    // ---------------------------------------------------------------
    // Écriture
    // ---------------------------------------------------------------

    fun save(context: Context) {
        val file = File(context.filesDir, FILE_NAME)
        val content = buildString {
            appendLine("powerZone2=$powerZone2")
            appendLine("powerZone3=$powerZone3")
            appendLine("powerZone4=$powerZone4")
            appendLine("powerZone5=$powerZone5")
            appendLine("hrZone2=$hrZone2")
            appendLine("hrZone3=$hrZone3")
            appendLine("hrZone4=$hrZone4")
            appendLine("hrZone5=$hrZone5")
            appendLine("isRinging=${if (isRinging) 1 else 0}")
            appendLine("mapHeadingUp=${if (mapHeadingUp) 1 else 0}")
            appendLine("verticalSpeedUnit=${verticalSpeedUnit.label}")
            appendLine("userName=${userName.replace('\n', ' ').replace('\r', ' ')}")     // une seule ligne dans le fichier
            appendLine("serialNumber=$serialNumber")
            appendLine("envRescanSeconds=$envRescanSeconds")
            appendLine("tempCorrection=${String.format(Locale.US, "%.1f", tempCorrection)}")
            appendLine("tempRadiationSensibility=${String.format(Locale.US, "%.1f", tempRadiationSensibility)}")
            appendLine("tempWindSensibility=${String.format(Locale.US, "%.1f", tempWindSensibility)}")
            appendLine("tempTimeConstant=$tempTimeConstant")
            appendLine("isPositionSharingEnabled=${if (isPositionSharingEnabled) 1 else 0}")
            appendLine("selectedSharedUsers=" + selectedSharedUsers.joinToString(",") { URLEncoder.encode(it, "UTF-8") })
            appendLine("sharedDotRadius=${String.format(Locale.US, "%.1f", sharedDotRadius)}")
            appendLine("sharedTextSize=${String.format(Locale.US, "%.1f", sharedTextSize)}")
            appendLine("positionSendIntervalSeconds=$positionSendIntervalSeconds")
            appendLine("gpsUncertaintyFactor1=${String.format(Locale.US, "%.3f", gpsUncertaintyFactor1)}")
            appendLine("gpsUncertaintyFactor2=${String.format(Locale.US, "%.3f", gpsUncertaintyFactor2)}")
            appendLine("gpsUncertaintyDistance=${String.format(Locale.US, "%.3f", gpsUncertaintyDistance)}")
        }
        file.writeText(content)
    }
}
