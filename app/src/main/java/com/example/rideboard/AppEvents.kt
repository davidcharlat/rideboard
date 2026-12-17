package com.example.rideboard

import com.example.rideboard.buffer.GpsSample
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * AppEvents est un bus global qui permet d'envoyer des événements
 * depuis le service vers le ViewModel (par ex : nouveaux points GPS)
 */
object AppEvents {
    private val _gpsSamplesFlow = MutableSharedFlow<GpsSample>(replay = 0)
    val gpsSamplesFlow = _gpsSamplesFlow.asSharedFlow()

    suspend fun emitGpsSample(sample: GpsSample) {
        _gpsSamplesFlow.emit(sample)
    }

    data class RawPosition(val latitude: Double, val longitude: Double, val timestamp: Long)

    private val _lastPosition = MutableStateFlow<RawPosition?>(null)
    val lastPosition: StateFlow<RawPosition?> = _lastPosition.asStateFlow()

    fun publishPosition(latitude: Double, longitude: Double, timestamp: Long) {
        _lastPosition.value = RawPosition(latitude, longitude, timestamp)
    }
}
