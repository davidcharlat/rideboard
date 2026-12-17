package com.example.rideboard.server

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val SERVER_URL = "http://77.134.170.198:8000"


// Position reçue depuis le serveur
data class SharedPosition(
    val serialNb: Long,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long
)

fun SharedPosition.userKey(): String = "$serialNb|$name"

/** Retourne (numéro de série, nom) à partir d'une clé. */
fun parseUserKey(key: String): Pair<String, String> {
    val parts = key.split("|", limit = 2)
    return parts[0] to parts.getOrElse(1) { "" }
}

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