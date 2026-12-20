package com.example.rideboard.server

import android.content.Context
import java.security.SecureRandom
import androidx.core.content.edit
import com.example.rideboard.config.AppConfig

fun getUserId(context: Context): Long {

    val preferences = context.getSharedPreferences(
        "RideBoard",
        Context.MODE_PRIVATE
    )

    val key = "userId"

    val existingId = preferences.getLong(key, 0L)

    if (existingId != 0L) {
        return existingId
    }

    var newId: Long

    do {
        newId = SecureRandom().nextLong() and Long.MAX_VALUE
    } while (newId == 0L)

    preferences.edit {
        putLong(key, newId)
    }
    return newId
}