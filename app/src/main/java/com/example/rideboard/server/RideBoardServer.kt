package com.example.rideboard.server

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val SERVER_URL = "http://77.134.xxx.xxx:8000" //ici l'adresse du serveur
const val DEFAULT_SHARED_COLOR = 0xFF8C00

// Position reçue depuis le serveur
data class SharedPosition(
    val publicId: String,
    val serialNb: Long,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long
)

/** Un utilisateur partagé, avec sa personnalisation. [id] (renvoyé par le serveur) l'identifie. */
data class SharedUserEntry(
    val id: String,
    val serial: String,
    val name: String,
    val colorRgb: Int = DEFAULT_SHARED_COLOR,
    val nickname: String = ""
) {
    val key: String get() = id
    val label: String get() = nickname.ifBlank { name }       // ce qu'affiche la carte
    val argb: Int get() = 0xFF000000.toInt() or colorRgb

    /** Format stocké : id|série|nom|couleur|surnom */
    fun encode(): String = "$id|$serial|$name|${"%06X".format(colorRgb)}|$nickname"

    companion object {
        /** Retourne null pour une entrée de l'ancien format (série|nom|...) : elle est ignorée. */
        fun parse(s: String): SharedUserEntry? {
            val p = s.split("|", limit = 5)
            if (p.size < 5 || p[0].length != 16) return null
            return SharedUserEntry(
                id = p[0],
                serial = p[1],
                name = p[2],
                colorRgb = (p[3].toIntOrNull(16) ?: DEFAULT_SHARED_COLOR) and 0xFFFFFF,
                nickname = p[4]
            )
        }
    }
}

fun SharedPosition.toEntry() = SharedUserEntry(publicId, serialNb.toString(), name.replace('|', '¦'))
fun SharedPosition.userKey(): String = publicId
object RideBoardServer {

    // --------------------------------------------------
    // POST : envoyer sa position
    // --------------------------------------------------

    suspend fun sendPosition(
        userId: Long,
        serialNb: Long,
        name: String,
        latitude: Double,
        longitude: Double,
        timestamp: Long
    ) = withContext(Dispatchers.IO) {

        val url = URL("$SERVER_URL/position")
        val connection = url.openConnection() as HttpURLConnection

        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.doOutput = true

            connection.setRequestProperty(
                "Content-Type",
                "application/json; charset=utf-8"
            )

            val json = JSONObject().apply {
                put("userId", userId)
                put("serialNb", serialNb)
                put("name", name)
                put("latitude", latitude)
                put("longitude", longitude)
                put("timestamp", timestamp)
            }

            connection.outputStream.use {
                it.write(json.toString().toByteArray(Charsets.UTF_8))
            }

            val code = connection.responseCode

            if (code !in 200..299) {
                val erreur = connection.errorStream
                    ?.bufferedReader()
                    ?.use { it.readText() }

                throw Exception("Erreur serveur HTTP $code : $erreur")
            }

        } finally {
            connection.disconnect()
        }
    }


    // --------------------------------------------------
    // GET : récupérer les positions des autres
    // --------------------------------------------------

    suspend fun getPositions(): List<SharedPosition> =
        withContext(Dispatchers.IO) {

            val url = URL("$SERVER_URL/positions")
            val connection = url.openConnection() as HttpURLConnection

            try {
                connection.requestMethod = "GET"
                connection.connectTimeout = 5000
                connection.readTimeout = 5000

                val code = connection.responseCode

                if (code !in 200..299) {
                    throw Exception("Erreur serveur HTTP $code")
                }

                val reponse = connection.inputStream
                    .bufferedReader()
                    .use { it.readText() }

                val tableau = JSONArray(reponse)

                List(tableau.length()) { index ->

                    val json = tableau.getJSONObject(index)

                    SharedPosition(
                        publicId = json.getString("publicId"),
                        serialNb = json.getLong("serialNb"),
                        name = json.getString("name"),
                        latitude = json.getDouble("latitude"),
                        longitude = json.getDouble("longitude"),
                        timestamp = json.getLong("timestamp")
                    )
                }

            } finally {
                connection.disconnect()
            }
        }


    // --------------------------------------------------
    // DELETE : supprimer sa position du serveur
    // --------------------------------------------------

    suspend fun deletePosition(userId: Long) =
        withContext(Dispatchers.IO) {

            val url = URL("$SERVER_URL/position?userId=$userId")
            val connection = url.openConnection() as HttpURLConnection

            try {
                connection.requestMethod = "DELETE"
                connection.connectTimeout = 5000
                connection.readTimeout = 5000

                val code = connection.responseCode

                if (code !in 200..299) {
                    throw Exception("Erreur serveur HTTP $code")
                }

            } finally {
                connection.disconnect()
            }
        }
}