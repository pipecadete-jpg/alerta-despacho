# Alerta de despacho

App para Android y iPhone que escucha la radio con el micrófono del teléfono, **también con la pantalla bloqueada**, y hace sonar una sirena fuerte cuando oye tu frase (por ejemplo «base cinco cinco»). La apagas con un botón y la vuelves a activar cuando la necesites.

> Es un apoyo y no reemplaza la radio. Con mucho ruido, sirena o interferencia puede no detectar la frase. Pruébala bien antes de confiar en ella durante un turno.

---

## 1. Compilar las apps en GitHub (una sola vez, desde el PC)

1. Crea una cuenta gratis en <https://github.com> y entra.
2. Arriba a la derecha toca **+ → New repository**. Nombre: `alerta-despacho`. Déjalo **Public** (así tú y tus compañeros pueden descargar las apps sin iniciar sesión). Toca **Create repository**.
3. En la página nueva, toca **uploading an existing file**.
4. Descomprime `alerta-despacho.zip` en tu PC. Abre la carpeta `alerta-despacho` y **arrastra todo lo que hay adentro** (las carpetas `.github`, `android`, `ios` y el archivo `README.md`) a la ventana de GitHub. Toca **Commit changes**.
   - Revisa que haya quedado la carpeta `.github`. Si Windows no la muestra, activa en el Explorador **Vista → Mostrar → Elementos ocultos**.
5. Ve a la pestaña **Actions**. Si te pide activarlas, acepta. Verás dos tareas:
   - **App Android**: tarda unos 5 minutos.
   - **App iPhone**: tarda unos 10 minutos.
6. Cuando ambas tengan un ✓ verde, ve a la página principal del repositorio y toca **Releases** (columna derecha). Ahí estarán:
   - **App Android** → `AlertaDespacho.apk`
   - **App iPhone** → `AlertaDespacho.ipa`

Si alguna tarea sale con ✗ roja, ábrela, copia el texto del error y pásaselo a Claude para corregirlo.

Enlaces directos (cambia `TU-USUARIO` por tu usuario de GitHub). Puedes compartirlos con tus compañeros:

- Android: `https://github.com/TU-USUARIO/alerta-despacho/releases/download/android/AlertaDespacho.apk`
- iPhone: `https://github.com/TU-USUARIO/alerta-despacho/releases/download/ios/AlertaDespacho.ipa`

---

## 2. Instalar en Android

1. En el teléfono, abre el enlace del APK con Chrome y descárgalo.
2. Ábrelo. Android te pedirá permitir **instalar apps de fuentes desconocidas** para Chrome: acéptalo y vuelve atrás. Toca **Instalar**.
   - Si aparece Play Protect diciendo que la app es desconocida, toca **Más detalles → Instalar de todas formas**.
3. Abre **Alerta despacho** y acepta los permisos de **micrófono** y **notificaciones**.
4. Toca los botones que aparecen en la app:
   - **Quitar ahorro de batería a esta app** → elige **Permitir** o **Sin restricciones**.
   - **Permitir alarma a pantalla completa** (Android 14 o más nuevo) → actívalo.
5. Escribe tu frase, toca **Probar alarma** y después **Activar escucha**. La primera vez tarda unos segundos en «Preparando…».
6. Ya puedes bloquear el teléfono. Mientras escucha, verás la notificación «Alerta despacho» y el punto verde del micrófono.

**Samsung:** Ajustes → Batería → Límites de uso en segundo plano → saca la app de «Aplicaciones en suspensión» y agrégala a «Nunca en suspensión».
**Xiaomi / Redmi / POCO:** Ajustes → Apps → Alerta despacho → Ahorro de batería → **Sin restricciones**, y activa **Inicio automático**.

La alarma usa el canal de **alarma**: suena al máximo aunque el teléfono esté en silencio, y al apagarla el volumen vuelve a como estaba.

Para actualizar, descarga el APK nuevo e instálalo encima. No se pierde tu configuración.

---

## 3. Instalar en iPhone (desde un PC con Windows, sin Mac)

Apple no permite instalar apps propias sin firmarlas. Con **Sideloadly** se firman con tu Apple ID gratis.

1. En el PC, instala **iTunes** e **iCloud para Windows** descargándolos desde el sitio de Apple (no desde Microsoft Store), tal como indica la página de Sideloadly. iTunes: <https://www.apple.com/itunes/download/win64>
2. Instala **Sideloadly** desde <https://sideloadly.io>.
3. Conecta el iPhone por cable al PC y toca **Confiar** en el iPhone.
4. Abre Sideloadly y arrastra `AlertaDespacho.ipa`. Escribe tu Apple ID y toca **Start**. Te pedirá tu contraseña de Apple y, si la tienes activada, el código de verificación.
5. En el iPhone:
   - **Ajustes → General → VPN y gestión de dispositivos** → toca tu Apple ID → **Confiar**.
   - **Ajustes → Privacidad y seguridad → Modo de desarrollador** → actívalo. El teléfono se reinicia.
6. Abre **Alerta despacho** y acepta los permisos de micrófono, reconocimiento de voz y notificaciones.
7. Sube el volumen del iPhone: iOS no deja que una app lo suba sola. Toca **Probar alarma** y después **Activar escucha**. Ya puedes bloquear el teléfono.

**Importante en iPhone:**
- **No cierres la app** deslizándola hacia arriba en el selector de apps: eso detiene la escucha. Bloquear la pantalla o cambiar de app sí está bien.
- Con un Apple ID gratis, **la app deja de abrir después de 7 días**. Para renovarla, vuelve a pasarla con Sideloadly. En sus opciones puedes activar la renovación automática por Wi-Fi si el PC queda encendido.
- Una llamada telefónica corta el micrófono. La app intenta retomar la escucha sola al terminar, pero revisa que diga «Escuchando».
- La sirena suena aunque el interruptor de silencio esté activado, pero con el volumen que tengas puesto.

**Para compañeros con iPhone:** cada uno necesita hacer este mismo proceso en un PC con su propio Apple ID. La alternativa es pagar la cuenta de desarrollador de Apple (USD 99 al año) y distribuir la app por TestFlight, que no vence cada 7 días.

---

## Cómo funciona

| | Android | iPhone |
|---|---|---|
| Escucha bloqueado | Servicio de micrófono en primer plano | Modo de audio en segundo plano |
| Reconocimiento de voz | Vosk, dentro del teléfono, **sin internet** | El de Apple; sin internet si el iPhone lo permite en español |
| Alarma | Canal de alarma a volumen máximo, vibración y pantalla roja sobre el bloqueo | Sirena, vibración y notificación con el botón «Apagar alarma» |

La frase se compara ignorando mayúsculas y tildes, y los números se comparan como dígitos: «base cinco cinco», «base 55» y «base cincuenta y cinco» cuentan como la misma frase. Puedes poner varias frases separadas por coma.

Consejos:
- Pon el teléfono cerca del parlante de la radio.
- Una frase de 2 o 3 palabras funciona mejor que una sola palabra, porque así no se activa con otras transmisiones.
- Mira la lista de **Detecciones** al final del turno para ver si hubo falsas alarmas.
