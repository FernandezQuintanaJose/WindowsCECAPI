package mx.cecapi.escritorio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private enum class Modo(val titulo: String) {
    ACCESO("Iniciar sesión"),
    REGISTRO("Crear cuenta"),
    CODIGO("Confirma tu correo"),
    RECUPERAR("Recuperar tu contraseña"),
    RESTABLECER("Elige una contraseña nueva"),
}

/** Campo de una línea: Tab y Mayúsculas + Tab cambian de control, y Enter envía el formulario. */
@Composable
private fun Campo(
    etiqueta: String,
    valor: String,
    alCambiar: (String) -> Unit,
    alEnviar: () -> Unit,
    modifier: Modifier = Modifier,
    ayuda: String? = null,
    oculto: Boolean = false,
) {
    val foco = LocalFocusManager.current
    OutlinedTextField(
        value = valor,
        onValueChange = { alCambiar(it.replace("\n", "").replace("\t", "").take(300)) },
        label = { Text(etiqueta) },
        supportingText = ayuda?.let { { Text(it, style = MaterialTheme.typography.bodyMedium) } },
        singleLine = true,
        visualTransformation = if (oculto) PasswordVisualTransformation() else VisualTransformation.None,
        textStyle = MaterialTheme.typography.bodyLarge,
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Colores.Acento, unfocusedBorderColor = Colores.Borde),
        // El lector de pantalla dice el nombre del campo (si no, solo dice "edición").
        modifier = modifier.fillMaxWidth().semantics { contentDescription = if (ayuda != null) "$etiqueta. $ayuda" else etiqueta }.onPreviewKeyEvent { evento ->
            when {
                evento.type != KeyEventType.KeyDown -> false
                evento.key == Key.Tab -> {
                    foco.moveFocus(if (evento.isShiftPressed) FocusDirection.Previous else FocusDirection.Next); true
                }
                evento.key == Key.Enter || evento.key == Key.NumPadEnter -> { alEnviar(); true }
                else -> false
            }
        },
    )
}

@Composable
private fun Casilla(texto: String, marcada: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(
        Modifier.toggleable(value = marcada, role = Role.Checkbox, onValueChange = alCambiar).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = marcada, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = Colores.Acento, uncheckedColor = Colores.TextoTenue))
        Text(texto, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
    }
}

/**
 * Entrar o crear la cuenta, igual que en la página de ALIA: usuario o correo y contraseña, código por
 * correo para confirmar el registro y para recuperar la contraseña. La voz nunca lee lo que se escribe.
 */
@Composable
fun PantallaCuenta(sesion: SesionAlia, voz: Voz, aceptacion: () -> Aceptacion?) {
    var verPoliticas by remember { mutableStateOf(false) }
    var modo by remember { mutableStateOf(Modo.ACCESO) }
    var identificador by remember { mutableStateOf("") }
    var usuario by remember { mutableStateOf("") }
    var correo by remember { mutableStateOf("") }
    var contrasena by remember { mutableStateOf("") }
    var repetida by remember { mutableStateOf("") }
    var codigo by remember { mutableStateOf("") }
    var mostrar by remember { mutableStateOf(false) }
    var acepta by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    val alcance = rememberCoroutineScope()
    val primerCampo = remember { FocusRequester() }

    fun decirError(texto: String) { error = texto; voz.decir(texto) }

    fun cambiar(nuevo: Modo, aviso: String? = null) {
        modo = nuevo
        contrasena = ""; repetida = ""; codigo = ""; error = null; mostrar = false
        sesion.aviso = aviso
        voz.decir(aviso ?: nuevo.titulo)
    }

    LaunchedEffect(modo) { runCatching { primerCampo.requestFocus() } }
    LaunchedEffect(Unit) { voz.decir(sesion.aviso ?: "Iniciar sesión. Escribe tu correo o tu nombre de usuario. Usa Tab para pasar al siguiente campo.") }

    suspend fun entrar(r: RespuestaCuenta.Bien) {
        val token = r.token ?: return
        contrasena = ""; repetida = ""
        // Constancia de las políticas en la cuenta, como la web. Si falla, no impide entrar.
        aceptacion()?.let { sesion.cuentas.registrarAceptacion(token, it.version, it.fecha.toString()) }
        sesion.abrir(token, r.usuario.orEmpty())
    }

    fun faltante(): String? = when (modo) {
        Modo.ACCESO -> when {
            identificador.isBlank() -> "Escribe tu correo o tu nombre de usuario."
            contrasena.isEmpty() -> "Escribe tu contraseña."
            else -> null
        }
        Modo.REGISTRO -> ReglasDeCuenta.errorUsuario(usuario) ?: ReglasDeCuenta.errorCorreo(correo)
            ?: ReglasDeCuenta.errorContrasena(contrasena)
            ?: when {
                contrasena != repetida -> "Las dos contraseñas no son iguales."
                !acepta -> "Para crear la cuenta, marca que tienes 18 años o más y aceptas los términos de uso y las políticas de privacidad."
                else -> null
            }
        Modo.CODIGO -> if (codigo.isBlank()) "Escribe el código que te llegó al correo." else null
        Modo.RECUPERAR -> ReglasDeCuenta.errorCorreo(correo)
        Modo.RESTABLECER -> when {
            codigo.isBlank() -> "Escribe el código que te llegó al correo."
            else -> ReglasDeCuenta.errorContrasena(contrasena)
                ?: if (contrasena != repetida) "Las dos contraseñas no son iguales." else null
        }
    }

    fun enviar() {
        if (ocupado) return
        faltante()?.let { decirError(it); return }
        error = null
        ocupado = true
        voz.decir("Un momento.")
        val actual = modo
        alcance.launch {
            try {
                val r = when (actual) {
                    Modo.ACCESO -> sesion.cuentas.acceder(identificador, contrasena)
                    Modo.REGISTRO -> sesion.cuentas.registrar(usuario, correo, contrasena, Politicas.VERSION)
                    Modo.CODIGO -> sesion.cuentas.verificar(correo, codigo)
                    Modo.RECUPERAR -> sesion.cuentas.recuperar(correo)
                    Modo.RESTABLECER -> sesion.cuentas.restablecer(correo, codigo, contrasena)
                }
                when (r) {
                    is RespuestaCuenta.Falla -> decirError(r.mensaje)
                    is RespuestaCuenta.Bien -> when (actual) {
                        Modo.ACCESO, Modo.CODIGO -> entrar(r)
                        Modo.REGISTRO ->
                            if (r.requiereCodigo) cambiar(Modo.CODIGO, "Te enviamos un código a tu correo. Escríbelo para terminar de crear tu cuenta.")
                            else cambiar(Modo.ACCESO, "Tu cuenta se creó. Ahora inicia sesión.")
                        // La misma respuesta exista o no el correo, para no revelar quién tiene cuenta.
                        Modo.RECUPERAR -> cambiar(Modo.RESTABLECER, "Si ese correo tiene una cuenta, le enviamos un código. Escríbelo junto con tu contraseña nueva.")
                        Modo.RESTABLECER -> cambiar(Modo.ACCESO, "Tu contraseña cambió. Inicia sesión con la nueva.")
                    }
                }
            } finally {
                ocupado = false
            }
        }
    }

    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp).padding(32.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(modo.titulo, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
            sesion.aviso?.let {
                Text(it, style = MaterialTheme.typography.bodyLarge, color = Colores.Aviso, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }

            if (modo == Modo.ACCESO || modo == Modo.REGISTRO) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BotonGrande("Iniciar sesión", onClick = { cambiar(Modo.ACCESO) }, principal = modo == Modo.ACCESO, habilitado = !ocupado)
                    BotonGrande("Crear cuenta", onClick = { cambiar(Modo.REGISTRO) }, principal = modo == Modo.REGISTRO, habilitado = !ocupado)
                }
            }

            val primero = Modifier.focusRequester(primerCampo)
            when (modo) {
                Modo.ACCESO -> {
                    Campo("Correo o nombre de usuario", identificador, { identificador = it }, ::enviar, primero)
                    Campo("Contraseña", contrasena, { contrasena = it }, ::enviar, oculto = !mostrar)
                }
                Modo.REGISTRO -> {
                    Campo("Nombre de usuario", usuario, { usuario = it }, ::enviar, primero, ayuda = "De 3 a 30 caracteres: letras sin acento, números, punto o guion bajo.")
                    Campo("Correo electrónico", correo, { correo = it }, ::enviar, ayuda = "Un código de confirmación llegará a este correo.")
                    Campo("Contraseña", contrasena, { contrasena = it }, ::enviar, ayuda = "Al menos 15 caracteres. Puede ser una frase fácil de recordar.", oculto = !mostrar)
                    Campo("Repite la contraseña", repetida, { repetida = it }, ::enviar, oculto = !mostrar)
                }
                Modo.CODIGO -> Campo("Código", codigo, { codigo = it }, ::enviar, primero)
                Modo.RECUPERAR -> Campo("Correo electrónico", correo, { correo = it }, ::enviar, primero, ayuda = "Te enviaremos un código para elegir una contraseña nueva.")
                Modo.RESTABLECER -> {
                    Campo("Código", codigo, { codigo = it }, ::enviar, primero)
                    Campo("Contraseña nueva", contrasena, { contrasena = it }, ::enviar, ayuda = "Al menos 15 caracteres.", oculto = !mostrar)
                    Campo("Repite la contraseña nueva", repetida, { repetida = it }, ::enviar, oculto = !mostrar)
                }
            }
            if (modo != Modo.CODIGO && modo != Modo.RECUPERAR) Casilla("Mostrar contraseña", mostrar) { mostrar = it }
            if (modo == Modo.REGISTRO) {
                BotonGrande(
                    if (verPoliticas) "Ocultar términos y privacidad" else "Leer términos de uso y políticas de privacidad",
                    onClick = { verPoliticas = !verPoliticas },
                )
                if (verPoliticas) {
                    listOf("Términos de uso" to Politicas.terminos, "Políticas de privacidad" to Politicas.privacidad).forEach { (grupo, partes) ->
                        Text(grupo, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                        partes.forEach { parte ->
                            Text(parte.titulo, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                            parte.parrafos.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
                        }
                    }
                }
                Casilla("Tengo 18 años o más y acepto los términos de uso y las políticas de privacidad.", acepta) { acepta = it; error = null }
            }

            error?.let {
                Text(it, style = MaterialTheme.typography.bodyLarge, color = Colores.Error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
            }
            BotonGrande(
                if (ocupado) "Un momento…" else when (modo) {
                    Modo.ACCESO -> "Entrar"
                    Modo.REGISTRO -> "Crear mi cuenta"
                    Modo.CODIGO -> "Confirmar"
                    Modo.RECUPERAR -> "Enviar código"
                    Modo.RESTABLECER -> "Cambiar contraseña"
                },
                onClick = ::enviar,
                principal = true,
                color = Colores.Exito,
                habilitado = !ocupado,
            )
            when (modo) {
                Modo.ACCESO -> BotonGrande("Olvidé mi contraseña", onClick = { cambiar(Modo.RECUPERAR) }, habilitado = !ocupado)
                Modo.REGISTRO -> {}
                Modo.CODIGO -> BotonGrande("Volver", onClick = { cambiar(Modo.REGISTRO) }, habilitado = !ocupado)
                else -> BotonGrande("Volver", onClick = { cambiar(Modo.ACCESO) }, habilitado = !ocupado)
            }
            Text("Usa la misma cuenta que en la página de ALIA. La primera vez, el servidor puede tardar cerca de un minuto.", style = MaterialTheme.typography.bodyMedium, color = Colores.TextoTenue)
        }
    }
}

/** En Ajustes: cerrar sesión, borrar los chats guardados y eliminar la cuenta (pide la contraseña). */
@Composable
fun SeccionCuenta(sesion: SesionAlia, voz: Voz, alSalir: () -> Unit) {
    var confirmar by remember { mutableStateOf<String?>(null) } // "chats" o "cuenta"
    var contrasena by remember { mutableStateOf("") }
    var aviso by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    val alcance = rememberCoroutineScope()

    fun decir(texto: String) { aviso = texto; voz.decir(texto) }

    fun confirmado() {
        val token = sesion.token ?: return
        val accion = confirmar ?: return
        if (ocupado) return
        if (accion == "cuenta" && contrasena.isEmpty()) { decir("Escribe tu contraseña para eliminar la cuenta."); return }
        ocupado = true
        alcance.launch {
            try {
                val r = if (accion == "chats") sesion.cuentas.borrarChats(token) else sesion.cuentas.eliminarCuenta(token, contrasena)
                when {
                    r is RespuestaCuenta.Falla && r.codigo == 401 -> { alSalir(); sesion.cerrar(Mensajes.SESION) }
                    r is RespuestaCuenta.Falla -> decir(r.mensaje)
                    accion == "chats" -> { confirmar = null; decir("Se borraron tus chats guardados.") }
                    else -> { alSalir(); sesion.cerrar("Tu cuenta y sus datos se eliminaron.") }
                }
            } finally {
                contrasena = ""
                ocupado = false
            }
        }
    }

    Text("Mi cuenta: ${sesion.usuario.orEmpty()}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BotonGrande("Cerrar sesión", onClick = {
            val token = sesion.token
            alSalir()
            sesion.cerrar("Cerraste sesión.")
            if (token != null) alcance.launch { sesion.cuentas.salir(token) }
        })
        BotonGrande("Borrar mis chats guardados", onClick = { confirmar = "chats"; decir("¿Borrar todos tus chats guardados? Confirma o cancela.") }, habilitado = !ocupado)
        BotonGrande("Eliminar mi cuenta", onClick = { confirmar = "cuenta"; decir("Eliminar la cuenta borra todos tus datos y no se puede deshacer. Escribe tu contraseña y confirma, o cancela.") }, habilitado = !ocupado)
    }
    if (confirmar != null) {
        if (confirmar == "cuenta") Campo("Contraseña", contrasena, { contrasena = it }, ::confirmado, oculto = true)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BotonGrande(if (confirmar == "chats") "Sí, borrar mis chats" else "Sí, eliminar mi cuenta", onClick = ::confirmado, principal = true, color = Colores.Error, habilitado = !ocupado)
            BotonGrande("Cancelar", onClick = { confirmar = null; contrasena = ""; decir("Cancelado.") })
        }
    }
    aviso?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = Colores.Aviso, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
}
