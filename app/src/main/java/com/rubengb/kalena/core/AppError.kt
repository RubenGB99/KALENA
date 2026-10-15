package com.rubengb.kalena.core

import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * User-facing error categories. Every technical exception is mapped to one of these so the UI
 * never shows a raw stack trace or exception message.
 */
sealed class AppError(val message: String) {
    data object NoNetwork : AppError("No hay conexión a Internet ni a la red local.")
    data object ServerUnreachable : AppError("No se puede contactar con tu servidor Jellyfin. Comprueba que esté encendido y que la dirección sea correcta.")
    data object Timeout : AppError("El servidor tarda demasiado en responder. Inténtalo de nuevo.")
    data object InvalidCredentials : AppError("Usuario o contraseña incorrectos.")
    data object SessionExpired : AppError("Tu sesión ha caducado. Vuelve a iniciar sesión.")
    data object Forbidden : AppError("Tu usuario de Jellyfin no tiene permiso para hacer esto.")
    data object NotFound : AppError("El elemento ya no existe en Jellyfin.")
    data object NotJellyfin : AppError("La dirección responde, pero no parece un servidor Jellyfin.")
    data object WrongServer : AppError("Esa dirección pertenece a otro servidor Jellyfin distinto al configurado.")
    data object Tls : AppError("No se pudo establecer una conexión segura (HTTPS). Revisa el certificado del servidor.")
    data object InvalidUrl : AppError("La dirección del servidor no es válida. Ejemplo: http://192.168.1.100:8096")
    data class Server(val code: Int) : AppError("El servidor devolvió un error ($code). Inténtalo más tarde.")
    data object Unknown : AppError("Ha ocurrido un error inesperado.")
    /** A problem with its own words for the person. */
    data class Message(val text: String) : AppError(text)

    companion object {
        fun from(t: Throwable): AppError = when (t) {
            is AppException -> t.error
            is HttpException -> when (t.code()) {
                401 -> SessionExpired
                403 -> Forbidden
                404 -> NotFound
                else -> Server(t.code())
            }
            is SocketTimeoutException -> Timeout
            is SSLException -> Tls
            is UnknownHostException, is ConnectException, is NoRouteToHostException -> ServerUnreachable
            is IOException -> ServerUnreachable
            is SerializationException -> NotJellyfin
            is IllegalArgumentException -> InvalidUrl
            else -> Unknown
        }
    }
}

/** Exception carrying an already-classified [AppError]. */
class AppException(val error: AppError) : IOException(error.message)

/** Minimal result type for repository calls consumed by ViewModels. */
sealed interface Outcome<out T> {
    data class Success<T>(val value: T) : Outcome<T>
    data class Failure(val error: AppError) : Outcome<Nothing>
}

suspend fun <T> outcome(block: suspend () -> T): Outcome<T> = try {
    Outcome.Success(block())
} catch (c: kotlinx.coroutines.CancellationException) {
    throw c
} catch (t: Throwable) {
    Outcome.Failure(AppError.from(t))
}
