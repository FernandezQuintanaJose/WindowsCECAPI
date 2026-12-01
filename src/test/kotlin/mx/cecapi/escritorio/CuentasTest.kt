package mx.cecapi.escritorio

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.time.Duration
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** Las cuentas y la sesión contra un servidor local que imita las respuestas del de Render. */
class CuentasTest {
    private data class Peticion(val metodo: String, val ruta: String, val cuerpo: String, val autorizacion: String?, val clave: String?)

    private lateinit var servidor: HttpServer
    private val recibidas = mutableListOf<Peticion>()
    private var codigo = 200
    private var respuesta = """{"token":"tk-1","usuario":"ana"}"""

    @BeforeTest
    fun arrancar() {
        servidor = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        servidor.createContext("/") { i ->
            recibidas += Peticion(i.requestMethod, i.requestURI.path, i.requestBody.readBytes().toString(Charsets.UTF_8),
                i.requestHeaders.getFirst("Authorization"), i.requestHeaders.getFirst("X-Clave-App"))
            val bytes = respuesta.toByteArray()
            i.sendResponseHeaders(codigo, bytes.size.toLong())
            i.responseBody.use { it.write(bytes) }
        }
        servidor.start()
    }

    @AfterTest
    fun detener() = servidor.stop(0)

    private val url get() = "http://127.0.0.1:${servidor.address.port}"
    private fun cuentas() = ClienteCuentas(url, Duration.ofSeconds(5))
    private fun asistente() = ClienteAsistente(url, "", Duration.ofSeconds(5), pausaReintento = 10)

    @Test
    fun `entrar manda usuario y contrasena y recibe el token`() = runBlocking {
        val r = cuentas().acceder("  ana ", "una frase larga y facil")
        assertEquals(RespuestaCuenta.Bien("tk-1", "ana"), r)
        assertEquals("POST /cuenta/acceso", "${recibidas[0].metodo} ${recibidas[0].ruta}")
        assertTrue("\"identificador\":\"ana\"" in recibidas[0].cuerpo)
        assertNull(recibidas[0].clave, "las cuentas no usan la clave de la app")
    }

    @Test
    fun `usa las mismas rutas y campos que la web`() = runBlocking {
        val c = cuentas()
        respuesta = """{"requiereCodigo":true}"""
        assertEquals(RespuestaCuenta.Bien(requiereCodigo = true), c.registrar("ana", "ana@correo.com", "una frase larga y facil", "v1"))
        assertTrue("\"mayorDeEdad\":true" in recibidas[0].cuerpo && "\"version\":\"v1\"" in recibidas[0].cuerpo)
        respuesta = "{}"
        c.recuperar("ana@correo.com")
        c.restablecer("ana@correo.com", "123456", "otra frase larga y facil")
        c.registrarAceptacion("tk-1", "v1", "2026-11-30T00:00:00Z")
        c.borrarChats("tk-1")
        c.eliminarCuenta("tk-1", "una frase larga y facil")
        c.salir("tk-1")
        assertEquals(
            listOf("POST registro", "POST recuperar", "POST restablecer", "POST aceptacion", "DELETE borrarChats", "DELETE eliminarCuenta", "POST salir"),
            recibidas.map { "${it.metodo} ${it.ruta.removePrefix("/cuenta/")}" },
        )
        assertTrue(recibidas.drop(3).all { it.autorizacion == "Bearer tk-1" })
        assertTrue("contrasena" in recibidas[5].cuerpo, "eliminar la cuenta pide la contraseña")
    }

    @Test
    fun `muestra lo que explica el servidor y no entra sin token`() = runBlocking {
        codigo = 401; respuesta = """{"detail":"Usuario, correo o contraseña incorrectos."}"""
        assertEquals(RespuestaCuenta.Falla("Usuario, correo o contraseña incorrectos.", 401), cuentas().acceder("ana", "x"))
        codigo = 422; respuesta = """{"detail":[{"msg":"x"}]}"""
        assertTrue(cuentas().acceder("ana", "x") is RespuestaCuenta.Falla)
        codigo = 200; respuesta = """{"usuario":"ana"}"""
        assertTrue(cuentas().acceder("ana", "x") is RespuestaCuenta.Falla)
        codigo = 200; respuesta = "<html>"
        assertTrue(cuentas().recuperar("ana@correo.com") is RespuestaCuenta.Falla)
        assertTrue(ClienteCuentas("").acceder("a", "b") is RespuestaCuenta.Falla)
    }

    @Test
    fun `con sesion pregunta con el token y sin la clave`() = runBlocking {
        val a = asistente()
        val sesion = SesionAlia(cuentas(), a)
        sesion.abrir("tk-9", "ana")
        respuesta = """{"respuesta":"Hola.","conversacionId":"c-1"}"""
        assertTrue(a.preguntar("hola", emptyList()) is Resultado.Respuesta)
        assertEquals("Bearer tk-9", recibidas.last().autorizacion)
        assertNull(recibidas.last().clave)

        codigo = 429; respuesta = """{"detail":"Ya usaste tus consultas de hoy. Vuelve a intentarlo mañana."}"""
        assertEquals(Resultado.Falla("Ya usaste tus consultas de hoy. Vuelve a intentarlo mañana."), a.preguntar("otra", emptyList()))
    }

    @Test
    fun `si la sesion vence se cierra y se olvida la conversacion`() = runBlocking {
        val a = asistente()
        val sesion = SesionAlia(cuentas(), a)
        sesion.abrir("tk-viejo", "ana")
        respuesta = """{"respuesta":"Hola.","conversacionId":"c-1"}"""
        a.preguntar("hola", emptyList())
        codigo = 401; respuesta = """{"detail":"Tu sesión venció."}"""
        assertEquals(Resultado.Falla(Mensajes.SESION), a.preguntar("otra", emptyList()))
        assertTrue(!sesion.abierta)
        assertNull(a.token)
        assertNull(a.conversacionId, "la siguiente cuenta no sigue la conversación anterior")
        assertEquals(Mensajes.SESION, sesion.aviso)
    }

    @Test
    fun `revisa usuario, correo y contrasena antes de enviar`() {
        assertNull(ReglasDeCuenta.errorUsuario("ana.perez_1"))
        assertNotNull(ReglasDeCuenta.errorUsuario("an"))
        assertNotNull(ReglasDeCuenta.errorUsuario("aña perez"))
        assertNull(ReglasDeCuenta.errorCorreo("ana@correo.com"))
        assertNotNull(ReglasDeCuenta.errorCorreo("ana@correo..com"))
        assertNull(ReglasDeCuenta.errorContrasena("mi frase de quince letras"))
        assertNotNull(ReglasDeCuenta.errorContrasena("a b c d e f g h i j k"), "los espacios no cuentan")
    }

    /**
     * Recorrido completo contra el servidor real corriendo en esta computadora (con el correo en consola).
     * Solo corre si se define ALIA_SERVIDOR_LOCAL y ALIA_REGISTRO_SERVIDOR (su registro, de donde se lee el código).
     */
    @Test
    fun `recorrido con el servidor real local`() = runBlocking {
        val direccion = System.getenv("ALIA_SERVIDOR_LOCAL") ?: return@runBlocking
        val registro = java.io.File(System.getenv("ALIA_REGISTRO_SERVIDOR") ?: return@runBlocking)
        fun ultimoCodigo(): String {
            Thread.sleep(800)
            return Regex("(?<![0-9])[0-9]{6}(?![0-9])").findAll(registro.readText()).last().value
        }
        val c = ClienteCuentas(direccion, Duration.ofSeconds(20))
        val a = ClienteAsistente(direccion, "", Duration.ofSeconds(20), pausaReintento = 10)
        val correo = "prueba${System.currentTimeMillis()}@ejemplo.com"
        val usuario = "prueba${System.currentTimeMillis() % 1_000_000}"
        val clave = "esta es mi frase de prueba larga"

        assertEquals(RespuestaCuenta.Bien(requiereCodigo = true), c.registrar(usuario, correo, clave, Politicas.VERSION))
        assertTrue(c.acceder(correo, clave) is RespuestaCuenta.Falla, "sin confirmar el correo no entra")
        val confirmado = c.verificar(correo, ultimoCodigo())
        assertTrue(confirmado is RespuestaCuenta.Bien, "verificar: $confirmado")
        val entrada = c.acceder(usuario, clave) as RespuestaCuenta.Bien
        val token = entrada.token!!
        assertTrue(c.registrarAceptacion(token, Politicas.VERSION, "2026-11-30T00:00:00Z") is RespuestaCuenta.Bien)

        // Con el token el servidor deja pasar a /preguntar sin clave (sin IA configurada contesta otro error, no 401).
        a.token = token
        var vencio = false
        a.alVencerSesion = { vencio = true }
        a.preguntar("hola", emptyList())
        assertTrue(!vencio, "el token fue aceptado")

        assertTrue(c.recuperar(correo) is RespuestaCuenta.Bien)
        val nueva = "mi frase nueva tambien es larga"
        val cambio = c.restablecer(correo, ultimoCodigo(), nueva)
        assertTrue(cambio is RespuestaCuenta.Bien, "restablecer: $cambio")
        a.preguntar("hola", emptyList())
        assertTrue(vencio, "al cambiar la contraseña la sesión anterior deja de servir")

        val otra = (c.acceder(correo, nueva) as RespuestaCuenta.Bien).token!!
        assertTrue(c.borrarChats(otra) is RespuestaCuenta.Bien)
        assertTrue(c.eliminarCuenta(otra, "contraseña equivocada larga") is RespuestaCuenta.Falla)
        assertTrue(c.eliminarCuenta(otra, nueva) is RespuestaCuenta.Bien)
        assertTrue(c.acceder(correo, nueva) is RespuestaCuenta.Falla, "la cuenta eliminada ya no entra")
        println("RECORRIDO COMPLETO CONTRA EL SERVIDOR REAL LOCAL: BIEN")
    }
}
