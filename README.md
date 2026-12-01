# ALIA para Windows

App de escritorio de ALIA, el asistente de voz para personas ciegas y con baja visión. Es la app de Android llevada a Windows; lo que no se puede hacer en una computadora se oculta (ver `docs/FUNCIONES.md`). Se distribuye solo como **instalador `.exe` en GitHub Releases**, sin Microsoft Store.

La ficha del proyecto está en `docs/FICHA.md` y las reglas comunes en `docs/FICHA_GLOBAL.md`.

## Qué hace (versión 1.0.0)

- **Políticas por partes**, con voz y declaración de 18 años o más, antes de usar el asistente. Parten del texto de la página web, ajustado porque Windows no tiene cuentas.
- **Asistente:** escribes una pregunta, se manda al servidor (`POST /preguntar`, el mismo de la app Android) y la respuesta se muestra y se lee en voz alta. Sigue la misma conversación (`conversacionId`) y manda las últimas 6 líneas como contexto.
- **Servidor dormido:** al abrir la app se despierta el servidor (`GET /`). Si una respuesta tarda más de 4 segundos, avisa por voz que está despertando. Espera hasta 75 segundos, como en Android.
- **Pantalla dividida** como en el teléfono: el contenido en el 58 % y el panel de acciones en el 42 % (a la derecha en ventanas anchas, abajo en angostas).
- **Teclado:** Tab se mueve entre botones y el que tiene el foco se ilumina. Enter envía la pregunta (Mayúsculas + Enter hace salto de línea). **Ctrl + R** repite la última respuesta y **Esc** calla la voz.
- **Ajustes:** tamaño del texto (100 a 200 %), voz encendida o apagada y velocidad.
- Las preferencias y la constancia de aceptación se guardan en `%APPDATA%\CECAPI\preferencias.properties`. No se guardan preguntas ni respuestas en la computadora.

## Servidor y cuentas

ALIA usa por defecto https://cecapi-asistente.onrender.com (se puede cambiar con `cecapi.servidor` en `local.properties`).

Cada persona entra con **su cuenta**, la misma de la página web: usuario o correo y contraseña, con un código por correo para confirmar el registro o recuperar la contraseña. **La app no lleva ninguna clave** y no hay que configurar archivos en cada equipo.

La sesión vive solo en memoria: al cerrar la app hay que volver a entrar. En **Ajustes** (F5) se puede cerrar sesión, borrar los chats guardados y eliminar la cuenta. El servidor limita las consultas diarias por cuenta (`CUPO_DIARIO_POR_CUENTA`).

Para probar las cuentas contra el servidor corriendo en la computadora (correo en consola), definir `ALIA_SERVIDOR_LOCAL` y `ALIA_REGISTRO_SERVIDOR` (ruta de su registro) y correr `./gradlew test`.

## Compilar y probar

Requiere JDK 21. El primer comando descarga Gradle y las dependencias.

```
./gradlew run                 # abre la app (en Windows, macOS o Linux)
./gradlew test                # pruebas: cliente del servidor, políticas y preferencias
./gradlew test -Pcapturas     # además guarda una imagen de cada pantalla en build/capturas
./gradlew packageExe          # instalador .exe (solo en Windows)
```

El instalador queda en `build/compose/binaries/main/exe/ALIA-1.0.0.exe`. Se instala por usuario, sin permisos de administrador, y crea acceso en el menú Inicio.

## Publicar una versión

1. Configurar el secreto `CECAPI_SERVIDOR` solo si se usa una dirección distinta a la predeterminada. No se necesita ninguna clave.
2. Subir la versión en `build.gradle.kts` (`version = "1.0.1"`; Windows exige que el primer número sea mayor que 0).
3. Crear y subir la etiqueta: `git tag v1.0.1 && git push origin v1.0.1`.
4. El flujo `.github/workflows/windows.yml` corre las pruebas, genera el `.exe` en un equipo Windows y lo publica en Releases con su suma SHA-256.
5. Agregar la versión en `datos/descargas.v1.json` de PaginaAsistenteCECAPI.

En cada cambio a `main` el flujo también genera el `.exe` y lo deja como artefacto descargable de la ejecución, para probarlo antes de publicar.

## Lo que falta verificar (no se pudo hacer sin Windows)

| Qué | Cómo |
|---|---|
| Que el `.exe` se genere e instale en un equipo limpio (ficha, tarea 1) | Ver la primera ejecución del flujo en GitHub e instalar el artefacto |
| Voz de Windows en español | Ajustes > Probar la voz. Si no hay voz en español, Windows usa la que tenga; se agregan en Configuración de Windows > Hora e idioma > Voz |
| Lectores de pantalla | Probar con NVDA y JAWS. Compose para escritorio usa Java Access Bridge, que se activa con `jabswitch -enable`. Es probable que Narrador no lea la app |
| Aviso de SmartScreen | Esperado mientras la app sea nueva y no tenga certificado de firma |

## Lo que sigue

Ver `docs/FUNCIONES.md`. Lo más directo: **Consultas** (`/documento`) y abrir una foto para **Entorno** (`/ver`). Las cuentas dependen de una decisión: cuentas locales en Windows o cuentas en el servidor.
