package dev.ressoa.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LogLine(val at: Long, val text: String) {
    fun time(): String = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(at))
}

/**
 * Log em memoria, em anel, para a tela de diagnostico. Nunca guarda texto de mensagem.
 */
class RingLog(private val capacity: Int = 200) {
    private val _lines = MutableStateFlow<List<LogLine>>(emptyList())
    val lines: StateFlow<List<LogLine>> = _lines.asStateFlow()

    fun add(text: String) {
        val line = LogLine(System.currentTimeMillis(), text)
        _lines.value = (listOf(line) + _lines.value).take(capacity)
    }
}
