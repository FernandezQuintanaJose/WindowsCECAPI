package mx.cecapi.escritorio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.text.Normalizer
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.future.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** Reglas de la cuenta: las mismas de la web y del servidor, para avisar antes de enviar. */
object ReglasDeCuenta {
    private val usuarioValido = Regex("^[A-Za-z0-9._-]{3,30}$")
    private val correoValido = Regex("^[^\\s@]{1,64}@[^\\s@]+\\.[^\\s@]{2,}$")
    const val CONTRASENA_MINIMA = 15

    fun errorUsuario(usuario: String): String? =
        if (usuarioValido.matches(usuario.trim())) null
        else "El nombre de usuario debe tener entre 3 y 30 caracteres: letras sin acento, números, punto, guion o guion bajo."

    fun errorCorreo(correo: String): String? {
        val limpio = correo.trim()
        return if (limpio.length <= 254 && correoValido.matches(limpio) && ".." !in limpio) null
        else "Escribe un correo válido, por ejemplo nombre@correo.com."
    }

    /** Como en el servidor: no cuentan los espacios ni los acentos. */
    fun errorContrasena(contrasena: String): String? {
        val util = Normalizer.normalize(contrasena, Normalizer.Form.NFC)
            .replace(Regex("\\s+"), "")
        return if (util.codePointCount(0, util.length) >= CONTRASENA_MINIMA) null
        else "La contraseña debe tener al menos 15 caracteres. Puede ser una frase; los espacios no cuentan."
    }
}

sealed interface RespuestaCuenta {
    data class Bien(val token: String? = null, val usuario: String? = null, val requiereCodigo: Boolean = false) : RespuestaCuenta
    data class Falla(val mensaje: String, val codigo: Int = 0) : RespuestaCuenta
}

/**
 * Rutas `/cuenta/...` del servidor (las mismas que usa la web). No reintenta: repetir un registro o un
 * código a ciegas podría mandar dos correos o gastar intentos. Nunca guarda ni registra contraseñas.
 */
class ClienteCuentas(
    servidor: String,
    private val espera: Duration = Duration.ofSeconds(75),
    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build(),
) {
    private val base = servidor.trim().trimEnd('/').removeSuffix("/preguntar")

    suspend fun registrar(usuario: String, correo: String, contrasena: String, version: String) = pedir("POST", "registro") {
        put("usuario", usuario.trim()); put("correo", correo.trim()); put("contrasena", contrasena)
        put("mayorDeEdad", true); put("version", version)
    }

    suspend fun verificar(correo: String, codigo: String) =
        conSesion(pedir("POST", "verificar") { put("correo", correo.trim()); put("codigo", codigo.trim()) })

    suspend fun acceder(identificador: String, contrasena: String) =
        conSesion(pedir("POST", "acceso") { put("identificador", identificador.trim()); put("contrasena", contrasena) })

    suspend fun recuperar(correo: String) = pedir("POST", "recuperar") { put("correo", correo.trim()) }

    suspend fun restablecer(correo: String, codigo: String, contrasena: String) = pedir("POST", "restablecer") {
        put("correo", correo.trim()); put("codigo", codigo.trim()); put("contrasena", contrasena)
    }

    suspend fun registrarAceptacion(token: String, version: String, fecha: String) = pedir("POST", "aceptacion", token) {
        put("version", version); put("fecha", fecha); put("mayorDeEdad", true)
    }

    suspend fun borrarChats(token: String) = pedir("DELETE", "borrarChats", token)

    suspend fun eliminarCuenta(token: String, contrasena: String) =
        pedir("DELETE", "eliminarCuenta", token) { put("contrasena", contrasena) }

    suspend fun salir(token: String) = pedir("POST", "salir", token)

    /** Entrar solo cuenta si el servidor entregó el token. */
    private fun conSesion(r: RespuestaCuenta): RespuestaCuenta =
        if (r is RespuestaCuenta.Bien && r.token.isNullOrBlank()) RespuestaCuenta.Falla(Mensajes.NO_DISPONIBLE) else r

    private suspend fun pedir(
        metodo: String,
        ruta: String,
        token: String? = null,
        cuerpo: (kotlinx.serialization.json.JsonObjectBuilder.() -> Unit)? = null,
    ): RespuestaCuenta = withContext(Dispatchers.IO) {
        if (!base.startsWith("http")) return@withContext RespuestaCuenta.Falla(Mensajes.SIN_SERVIDOR)
        try {
            val publicar = if (cuerpo == null) HttpRequest.BodyPublishers.noBody()
            else HttpRequest.BodyPublishers.ofString(buildJsonObject(cuerpo).toString())
            val peticion = HttpRequest.newBuilder(URI.create("$base/cuenta/$ruta"))
                .timeout(espera)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json; charset=utf-8")
                .apply { if (token != null) header("Authorization", "Bearer $token") }
                .method(metodo, publicar)
                .build()
            val respuesta = http.sendAsync(peticion, HttpResponse.BodyHandlers.ofString()).await()
            interpretar(respuesta.statusCode(), respuesta.body())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            RespuestaCuenta.Falla(Mensajes.SIN_CONEXION)
        }
    }

    private fun interpretar(codigo: Int, cuerpo: String): RespuestaCuenta {
        val datos: JsonObject? = runCatching { Json.parseToJsonElement(cuerpo).jsonObject }.getOrNull()
        fun texto(campo: String) = (datos?.get(campo) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
        if (codigo in 200..299) {
            if (datos == null) return RespuestaCuenta.Falla(Mensajes.NO_DISPONIBLE)
            return RespuestaCuenta.Bien(
                token = texto("token"),
                usuario = texto("usuario"),
                requiereCodigo = (datos["requiereCodigo"] as? JsonPrimitive)?.booleanOrNull == true,
            )
        }
        // El servidor explica en `detail` qué falta (contraseña corta, usuario ocupado, código vencido...).
        val detalle = texto("detail")?.takeIf { it.isNotBlank() }
        return RespuestaCuenta.Falla(
            when (codigo) {
                400, 401, 403, 409, 429 -> detalle ?: Mensajes.RECHAZADA
                422 -> "Revisa los datos: alguno no es válido."
                503 -> Mensajes.NO_DISPONIBLE
                else -> Mensajes.SIN_CONEXION
            },
            codigo,
        )
    }
}

/**
 * La sesión abierta. El token vive solo en la memoria, como en la web: al cerrar la app hay que volver a
 * entrar, y no queda nada de la cuenta guardado en la computadora.
 */
class SesionAlia(val cuentas: ClienteCuentas, private val asistente: ClienteAsistente) {
    var usuario by mutableStateOf<String?>(null)
        private set

    /** Mensaje que se muestra en la pantalla de la cuenta (por ejemplo, que la sesión venció). */
    var aviso by mutableStateOf<String?>(null)

    var token: String? = null
        private set

    val abierta: Boolean get() = usuario != null

    init {
        asistente.alVencerSesion = { cerrar(Mensajes.SESION) }
    }

    fun abrir(nuevoToken: String, nombre: String) {
        token = nuevoToken
        asistente.token = nuevoToken
        aviso = null
        usuario = nombre.ifBlank { "tu cuenta" }
    }

    fun cerrar(motivo: String? = null) {
        token = null
        asistente.token = null
        asistente.nuevaConversacion()
        aviso = motivo
        usuario = null
    }
}
