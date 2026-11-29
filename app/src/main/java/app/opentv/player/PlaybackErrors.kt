/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.player

import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale

/**
 * Turns a [PlaybackException] into a clear, localized message a person can act on.
 */
@OptIn(UnstableApi::class)
object PlaybackErrors {

    private val isSpanish: Boolean
        get() = Locale.getDefault().language.equals("es", ignoreCase = true)

    fun describe(error: PlaybackException): String {
        (error.cause as? HttpDataSource.InvalidResponseCodeException)?.let {
            return describeHttpStatus(it.responseCode)
        }
        if (error.cause is UnknownHostException) {
            return if (isSpanish) {
                "No se puede conectar con el servidor. Verifica tu conexión a internet y la URL."
            } else {
                "Can't reach the server. Check this device is online and the address is right."
            }
        }
        if (error.cause is SocketTimeoutException) {
            return if (isSpanish) {
                "El servidor dejó de responder. Puede estar saturado — inténtalo en un momento."
            } else {
                "The server stopped responding. It may be overloaded — try again in a moment."
            }
        }

        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                if (isSpanish) "Se perdió la conexión con el servidor."
                else "Lost connection to the server."

            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE ->
                if (isSpanish) "El servidor no envió una transmisión válida. El enlace pudo haber expirado."
                else "The server sent a web page instead of a stream. The link may have expired."

            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ->
                if (isSpanish) "Esta transmisión está dañada o no se puede reproducir."
                else "This stream is malformed and can't be played."

            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ->
                if (isSpanish) "Este dispositivo no tiene decodificador para ese formato."
                else "This device has no decoder for that format."

            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
                if (isSpanish) "Este dispositivo no puede reproducir ese formato de video. Prueba otra calidad."
                else "This device can't decode that video format. A different quality may work."

            PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW ->
                if (isSpanish) "La transmisión se retrasó demasiado respecto al directo. Recargando."
                else "Playback fell too far behind the live edge. Reloading."

            else ->
                if (isSpanish) "No se pudo reproducir este canal."
                else "Playback failed (${error.errorCodeName})."
        }
    }

    fun describeHttpStatus(code: Int): String = if (isSpanish) {
        when (code) {
            401 -> "El servidor rechazó las credenciales. Verifica tu usuario y contraseña."
            403 -> "El servidor rechazó esta transmisión (403). Puede que la cuenta esté en uso en otro dispositivo o bloqueada temporalmente."
            404 -> "Este canal ya no está disponible en el servidor. Actualiza la lista de canales."
            405 -> "El servidor rechazó la solicitud (405). Revisa el formato de transmisión del proveedor."
            429 -> "Demasiadas solicitudes. El proveedor está limitando temporalmente este dispositivo."
            451 -> "Contenido bloqueado por restricciones regionales."
            in 500..599 -> "El servidor del proveedor tiene problemas en este momento ($code)."
            else -> "No se pudo abrir el canal (error $code)."
        }
    } else {
        when (code) {
            401 -> "The server rejected these credentials. Check the username and password."
            403 -> "The server refused this stream (403). Often this means the account is already " +
                "streaming on another device, or the provider is blocking this app's User-Agent — " +
                "you can change it in the source's advanced settings."
            404 -> "That channel no longer exists on the server. Refresh the channel list."
            405 -> "The server rejected the request (405). The stream address looks wrong for this " +
                "provider — try switching the source between Xtream and playlist mode."
            429 -> "Too many requests. The provider is rate-limiting this device."
            451 -> "Blocked for legal reasons in this region."
            in 500..599 -> "The provider's server is having problems ($code)."
            else -> "The server returned HTTP $code."
        }
    }
}
