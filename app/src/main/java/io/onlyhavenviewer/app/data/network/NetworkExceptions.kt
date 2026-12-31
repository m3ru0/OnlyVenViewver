package io.onlyhavenviewer.app.data.network

import java.io.IOException

class CloudflareChallengeException(
    val url: String,
    message: String = "Verificación de Cloudflare requerida. Abre el inicio de sesión para validarla."
) : IOException(message)

class AuthRequiredException(
    val url: String,
    message: String = "Inicia sesión para sincronizar tus favoritos y acceder a este contenido."
) : IOException(message)

class HttpStatusException(
    val code: Int,
    val url: String,
    message: String = "Error HTTP $code al consultar $url"
) : IOException(message)

class SourceParseException(
    val url: String,
    message: String = "No se pudo interpretar el contenido de la fuente.",
    cause: Throwable? = null
) : IOException(message, cause)
