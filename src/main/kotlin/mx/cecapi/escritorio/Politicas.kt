package mx.cecapi.escritorio

/** Una parte de las políticas: se lee y se escucha por separado. */
data class ParteDePolitica(val titulo: String, val parrafos: List<String>) {
    val textoParaVoz: String get() = "$titulo. " + parrafos.joinToString(" ")
}

/**
 * Políticas de uso y privacidad. BORRADOR del 30 nov 2026, a revisar por un asesor legal. Parten de
 * PaginaAsistenteCECAPI/politicas.html, pero esta app no tiene cuentas: "Tu cuenta", los datos y el
 * tiempo que se guardan describen aparte a Windows. Los 90 días y no guardar textos salen de
 * render.yaml (RETENCION_DIAS y GUARDAR_TEXTOS). Si cambian, ajustar aquí y subir [VERSION]
 * (quien ya aceptó tendrá que aceptar de nuevo). Lo que va entre corchetes está pendiente de CECAPI.
 */
object Politicas {
    const val VERSION = "2026-11-30-borrador"

    val partes: List<ParteDePolitica> = listOf(
        ParteDePolitica(
            "Qué es el asistente",
            listOf(
                "ALIA responde preguntas en español usando inteligencia artificial. Funciona en la página web, en la app para Android y en esta app para Windows.",
                "Las apps se descargan solo desde la página del asistente o desde GitHub: el archivo APK para Android y el archivo .exe para Windows. No están en Google Play ni en la Microsoft Store.",
                "Es solo para personas de 18 años o más.",
            ),
        ),
        ParteDePolitica(
            "Quién es responsable de tus datos",
            listOf("Responsable: [nombre, domicilio y correo de contacto, por definir con CECAPI]."),
        ),
        ParteDePolitica(
            "Tu cuenta",
            listOf(
                "En esta app para Windows no necesitas cuenta. Aquí declaras que tienes 18 años o más al aceptar estas políticas.",
                "En la página web, para usar el asistente creas una cuenta con un nombre de usuario, un correo electrónico y una contraseña. Después puedes entrar con tu correo o con tu nombre de usuario. No se usa el acceso con Google.",
                "Al crear la cuenta confirmas que tienes 18 años o más.",
                "Te enviamos un código al correo para confirmar tu registro y para recuperar tu contraseña. El código sirve solo para eso.",
                "Tu contraseña se guarda cifrada, no tal como la escribes.",
            ),
        ),
        ParteDePolitica(
            "Qué datos usamos",
            listOf(
                "Si usas una cuenta en la página web: tu nombre de usuario, tu correo y tu contraseña cifrada.",
                "Las preguntas que escribes o dices y las respuestas que recibes.",
                "La fecha en que aceptas estas políticas y la versión que aceptaste. En esta app para Windows esa constancia se guarda solo en tu computadora.",
                "Con cuenta, cuántas preguntas haces al día, para repartir el uso entre todas las personas.",
                "Desde esta app para Windows, la dirección IP de tu conexión, para limitar cuántas preguntas se hacen por minuto.",
                "En la app para Android, si activas el servicio de accesibilidad de ALIA, la app puede leer el contenido de la pantalla y tomar una captura temporal para leer su texto o describirla en voz alta. Esa captura se analiza en el teléfono, no se guarda y no se envía al servidor.",
            ),
        ),
        ParteDePolitica(
            "Datos de salud y datos personales en tus preguntas",
            listOf(
                "No te pedimos datos de salud. No los escribas ni los dictes en tus preguntas, porque los datos sobre tu salud o una discapacidad se consideran sensibles.",
                "El asistente bloquea las preguntas que traen correo, teléfono, número de tarjeta, CURP, RFC o contraseñas, y no las manda a la inteligencia artificial. No detecta nombres, domicilios ni datos de salud: si los escribes, sí se envían.",
            ),
        ),
        ParteDePolitica(
            "Para qué los usamos",
            listOf(
                "Para tu cuenta, si la tienes; para responder tus preguntas, para limitar el uso de forma justa y para guardar constancia de que aceptaste estas políticas.",
                "No usamos tus datos para publicidad y no los vendemos.",
            ),
        ),
        ParteDePolitica(
            "Con quién se comparten",
            listOf(
                "Para generar la respuesta, tu pregunta se envía a Groq, un servicio de inteligencia artificial que puede estar fuera de México.",
                "El servidor del asistente funciona en Render y la base de datos en Neon. Estos servicios pueden estar fuera de México. [Ubicación por confirmar].",
                "Para enviarte los códigos de registro y de recuperación se usa Resend, un servicio de envío de correo. Recibe tu dirección de correo y el mensaje con el código. También puede estar fuera de México.",
                "En la app para Android, si activas la búsqueda en Wikipedia, que viene apagada, el texto de una frase que la app no entiende o de una pregunta sencilla se envía a Wikipedia o Wikidata.",
            ),
        ),
        ParteDePolitica(
            "Cuánto tiempo guardamos los datos",
            listOf(
                "Esta app para Windows no guarda tus preguntas ni las respuestas en tu computadora.",
                "Lo que preguntas desde esta app no se liga a una cuenta. El servidor está configurado para no guardar el texto de las preguntas ni de las respuestas. Sí guarda datos de uso, como la fecha y el servicio de inteligencia artificial que contestó, y los borra después de 90 días.",
                "Esta app no tiene una opción para borrar esos datos de uso. El botón Nueva conversación limpia la conversación de la pantalla.",
                "Las cuentas de la página web, y cómo borrar sus chats, se explican en las políticas de la página.",
            ),
        ),
        ParteDePolitica(
            "Tus derechos",
            listOf(
                "Puedes pedir acceso a tus datos, corregirlos, cancelarlos u oponerte a su uso. También puedes retirar tu consentimiento.",
                "Para hacerlo, escribe a [correo de contacto, por confirmar con CECAPI].",
            ),
        ),
        ParteDePolitica(
            "Límites del asistente",
            listOf(
                "Las respuestas las genera una inteligencia artificial y pueden tener errores. No sustituyen la opinión de un médico, un abogado u otro profesional.",
                "En una emergencia, llama al 911.",
            ),
        ),
        ParteDePolitica(
            "Cambios a estas políticas",
            listOf("Si estas políticas cambian, te las volveremos a mostrar y tendrás que aceptarlas de nuevo para seguir usando el asistente."),
        ),
    )

    private val titulosDeTerminos = setOf("Qué es el asistente", "Tu cuenta", "Límites del asistente", "Cambios a estas políticas")

    /** Las mismas partes, separadas para leerlas con dos botones. */
    val terminos: List<ParteDePolitica> get() = partes.filter { it.titulo in titulosDeTerminos }
    val privacidad: List<ParteDePolitica> get() = partes.filterNot { it.titulo in titulosDeTerminos }
}

/**
 * Reglas de la lectura de las políticas (sin interfaz, para poder probarlas): se avanza por partes y
 * la lectura se puede saltar. Para aceptar hay que declarar 18 años o más y pulsar Aceptar.
 */
class LectorDePoliticas(private var total: Int = Politicas.partes.size) {
    var indice = 0
        private set
    var mayorDeEdad = false

    val esUltima: Boolean get() = indice == total - 1

    /** Empieza a leer otro grupo de partes desde la primera, sin tocar la casilla. */
    fun abrir(partes: Int) {
        total = partes
        indice = 0
    }

    fun siguiente(): Boolean {
        if (esUltima) return false
        indice++
        return true
    }

    fun anterior(): Boolean {
        if (indice == 0) return false
        indice--
        return true
    }

    /** null si se puede aceptar; si no, la frase que explica qué falta. */
    fun faltaParaAceptar(): String? =
        if (mayorDeEdad) null else "Para continuar, marca la casilla: tienes 18 años o más y aceptas los términos de uso y las políticas de privacidad."
}
