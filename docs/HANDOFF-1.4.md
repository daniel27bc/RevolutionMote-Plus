# Traspaso de la serie 1.4

Estado tras la publicación de la serie **1.4.0 – 1.4.8**.

## Publicado en 1.4.0 – 1.4.8

- **1.4.0**: barra de navegación (Inicio, Conexión, Ajustes), «Continuar», favoritos fijables, equipos vinculados, Wake-on-LAN, conexión por cable USB, mando universal por Bluetooth, macros, capa Shift, gestos (volante y agitar), perfiles por QR, DSU directo, 5 pestañas en Teclado y ratón, portapapeles compartido y micrófono.
- **1.4.1**: micrófono en Otras herramientas con VB-CABLE integrado en el receptor de Windows; diálogo automático al detectar conexión por cable USB; correcciones de modo ratón, apaisado y giroscopio.
- **1.4.2**: corrección de teclado, ratón y mando universal con otro Android.
- **1.4.3**: firma fija del APK (actualizaciones encima desde la propia app); nombre Bluetooth «RevolutionMote+ Mando» / «RevolutionMote+ Teclado» y conexión automática al terminar de emparejar.
- **1.4.4**: tarjeta **Joy-Con** en Inicio con pantalla vertical bloqueada para jugar con una mano en Switch y Switch 2 (Eden, Lichii, Eglantine, Eden-NX2), con selector rápido Izquierdo/Derecho y multijugador independiente.
- **1.4.5**: selector de layout en la cabecera del mando de Switch y Switch 2 (**Pro**, **2 Joy-Con** con interfaz azul/rojo neón, **Joy-Con I** y **Joy-Con D** en vertical).
- **1.4.6**:
  - **Sticks con margen de maniobrabilidad** (`StickFollow`) en todos los modos: la base acompaña ligeramente al pulgar al superar el borde y vuelve al centro al soltar.
  - **Teclado y ratón — modo Directo / Al enviar** (`KbmLiveInput`): escritura en tiempo real tecla a tecla o al pulsar Enviar, compatible con receptor y Bluetooth HID.
  - **Corrección de Joy-Con vertical**: cambio inmediato a 1 Joy-Con izquierdo/derecho en receptores nuevos, antiguos y servidor Android (`PadPreference.resolveSwitchPad`, `ReceiverCore`).
  - **Pulido de interfaz y textos**: desbordamientos/truncados corregidos en pantallas compactas y apaisado, paridad y limpieza de `strings.xml` (es/en) y documentación actualizada.
- **1.4.7**:
  - **Receptor de PC**: despertar instantáneo loopback para KBM y teclado directo (eliminando esperas de hasta 100 ms), bandera atómica para evitar bloqueos de mutex a 250 Hz, paquetes DSU en pila sin reservas de heap, `FitScaler` sin clonación para la pantalla de Wii U y prioridad de hilo elevada en Windows.
  - **Android**: ruta UDP a 250 Hz sin asignaciones (`PmpCodec.encodeInputInto`, `DatagramPacket` reutilizable), prioridad `THREAD_PRIORITY_URGENT_DISPLAY` en sensores y red, envío inmediato y atómico de clics/teclas/atajos en `Kbm`, y `AnalogStick` movido en capa GPU (`graphicsLayer`) sin recomposiciones al arrastrar.
  - **Comunidad y documentación**: actualizados código de conducta, soporte, seguridad y plantillas para RevolutionMote+ manteniendo la atribución en tercera persona a PepoMote.
- **1.4.8**:

- **Gestos multitáctiles mejorados en el Touchpad** (`TouchpadGestures.kt`, `MouseGestures.kt`, `PadExtras.kt`, `KbmScreen.kt`):
  - Bloqueo limpio entre pellizco (zoom) y desplazamiento con 2 dedos (rueda) mediante `TwoFingerTracker`, sin solapamientos ni clics derechos accidentales.
  - Deslizamiento horizontal con 3 dedos configurable entre **Ventanas (`Alt+Tab`)** y **Escritorios virtuales (`Win+Ctrl+←/→`)**, más **4 dedos** siempre para escritorios virtuales.
  - Aviso visual breve sobre el touchpad al dispararse cada gesto y pista compacta de gestos en la pestaña Touchpad.
- **Mantenimiento de CI**: acciones de GitHub actualizadas a Node 24 (`checkout@v6`, `setup-java@v5`, `upload-artifact@v6`, `download-artifact@v7`, `setup-python@v6`, `setup-android@v4`).
- **Teclado y ratón por Wi-Fi a otro Android (sin Bluetooth)**:
  - El Modo Servidor en Android (`ServerForegroundService` + `ReceiverCore`) ahora anuncia `kbm` y `text_input` y acepta lotes `kbm` a alta frecuencia (`kbmRate = 260/s`) más texto Unicode real (`ñ`, tildes, emojis).
  - Servicio de Accesibilidad (`RemoteMouseAccessibilityService`) con cursor flotante (`TYPE_ACCESSIBILITY_OVERLAY`, sin leer pantalla), toques, pulsación larga, arrastre continuo, scroll táctil, pellizco para zoom y acciones globales (Atrás, Inicio, Recientes, Captura).
  - Teclado virtual remoto (`RemoteKeyboardImeService`) con barra discreta y botón de un toque para volver al teclado normal.
  - Tarjeta guiada en `ServerScreen` (`RemoteInputCard`) con acceso directo a Accesibilidad, Info de la app (ajustes restringidos de Android 13+) y selector de teclado.
- **Reparación de raíz de Bluetooth HID** (`BtHidSpec.kt`, `BtHid.kt`, `BtHidForegroundService.kt`):
  - Perfiles separados: `KBM` (teclado con informe de salida de LEDs + ratón + multimedia, sin gamepad) y `GAMEPAD` (mando completo).
  - Respuestas completas a `onGetReport`, `onSetReport` (LEDs), `onSetProtocol` (adaptación real a Boot Protocol / Report Protocol), `onInterruptData` y `onVirtualCableUnplug`.
  - Servicio en primer plano (`BtHidForegroundService`) para evitar cortes en HyperOS/MIUI, cierre limpio del proxy (`closeProfileProxy`), reintento automático de registro y doble reintento al emparejar.

- **En curso (`feat/v1.4.9-android-touchpad-polish`)**:
  - **Touchpad táctil natural + Modo «Táctil directo» para tablets/móviles Android**:
    - Deslizamiento omnidireccional con 2 dedos (`whx` + `wh`) con sentido táctil natural para hacer scroll y pasar paneles de inicio sin esfuerzo; deslizar hacia abajo desde el borde superior despliega notificaciones.
    - Conmutador **Táctil directo** en la barra rápida de Android (`KbmScreen`, `DirectTouchScroll`, `MouseGestures`): permite deslizar y hacer scroll con **un solo dedo** en la tablet (mientras toques, arrastres y gestos de 2/3/4 dedos siguen funcionando), más ajuste de **Invertir dirección del desplazamiento** para PC y Android.
    - Gestos de 3 y 4 dedos adaptados a Android (3 dedos ↑ Recientes, 3 dedos ↓ Notificaciones, 4 dedos cambiar de panel) con avisos y pista contextual para Android.
    - Barra rápida de navegación Android (Táctil directo, Atrás, Inicio, Recientes, Notificaciones y Ajustes rápidos) en la pantalla de Teclado y ratón al conectarse a un servidor Android.
  - **Portapapeles compartido y «Abrir enlace» en el Servidor Android** (`ReceiverCore`, `RemoteInputHub`, `ClipboardTransfer`, `ClipboardDialog`):
    - Enviar y traer texto entre móvil y tablet Android por Wi-Fi, y abrir enlaces `http/https` copiados directamente en el navegador del otro Android con un toque.
  - **Puente remoto Wake-on-LAN con Servidor Android y diagrama interactivo** (`WakeOnLanRelay`, `WolBridgeDiagram`, `WakeOnLanCard`, `ReceiverCore`):
    - Permite encender el PC desde fuera de casa (por ejemplo vía Tailscale/VPN) enviando una orden `wol` autenticada en una sola ida TCP a un móvil/tablet con Servidor Android encendido en el Wi-Fi de casa (sin ocupar ranura de mando), que difunde el paquete mágico en las subredes IPv4 locales.
    - Diagrama ilustrativo con iconos y animación sutil de un solo ciclo (`WolBridgeDiagram`): muestra cómo sin puente el encendido se bloquea fuera del Wi-Fi y cómo al activar el puente aparece el Android intermedio y llega al PC; se reactiva al cambiar la opción o al mantener pulsado para desplegar la guía paso a paso.
  - **Rueda horizontal real (`whx`) en el receptor de PC** (`desktop/src/input/*`, `control.rs`, `telemetry.rs`):
    - Deslizamiento lateral con 2 dedos soportado de forma nativa en Windows (`MOUSEEVENTF_HWHEEL`), macOS (`CGEvent` rueda 2), Linux uinput (`REL_HWHEEL` / `REL_HWHEEL_HI_RES`) y Wayland (`HorizontalScroll`).
  - **Limpieza de marca en servidor, ajustes y guías `docs/`**: eliminadas menciones visibles y de perfil de `PepoMote` en `ServerIdentity`, perfiles de Dolphin/Eden (migrando automáticamente `PepoMote:127.0.0.1:26760`), notificación, mosaico rápido, portapapeles, APK cacheado y guías activas de `docs/` (`UPDATES.md`, `RELEASE.md`, `ANDROID-SERVER.md`, `SETUP-*.md`, `LINUX.md`, `MOBILE-LINUX.md`, `TROUBLESHOOTING.md`), manteniendo la atribución GPL en tercera persona y compatibilidad de protocolo.
  - **Interfaz más despejada**: mayor aire y separadores visuales en paneles de ajustes (`EditorDialog`, `PadSettingsDialog`, `MouseSettingsSection`, `KbmScreen`, `SettingsScreen`) y selectores de modo dentro de los mandos (`CollapsibleHeader`, `GamePadHeaderCard`, `ModeChips`).

## Cosas del mando Bluetooth que conviene saber

- En Windows aparece como mando genérico (DirectInput), no como mando de Xbox. Los juegos que solo aceptan XInput necesitan Steam Input u otro traductor.
- Los gatillos son botones, no ejes analógicos.
- Como el descriptor HID ha cambiado (perfil KBM limpio con LEDs separado del gamepad), hay que olvidar y volver a emparejar el móvil una vez con cada equipo.

## Por probar en hardware real

- Puente Wake-on-LAN remoto vía Tailscale → Servidor Android en casa → PC apagado, y sensación visual de la animación de `WolBridgeDiagram`.
- Touchpad táctil natural y modo **Táctil directo** (1 dedo) en tablet Android, portapapeles compartido y apertura remota de enlaces.
- Rueda horizontal (`whx`) en PC Windows / Linux / macOS al deslizar con 2 dedos en horizontal.
- Sensación de espaciado en los paneles de ajustes y selectores de modo dentro de los mandos.
- Sensación táctil de los sticks con base dinámica y renderizado en `graphicsLayer`.
- Latencia real de KBM y teclado **Directo** tras el despertar instantáneo del receptor y el envío atómico de atajos.
- Gestos multitáctiles del touchpad en PC (pellizco/zoom bloqueado, 2 dedos clic derecho/rueda, 3 dedos ventanas/escritorios y 4 dedos escritorios virtuales).
- Instalación silenciosa de VB-CABLE y reconexión automática por cable USB.
- Mando Bluetooth y pestañas multimedia/numérico en distintos equipos (en HyperOS/MIUI + Lenovo ZUI la pila HID del sistema sigue presentando limitaciones; el modo Wi-Fi es la vía recomendada entre dispositivos Android).

## Ideas comentadas y aún sin decidir

1. Ajuste rápido de margen de arrastre de sticks (Desactivado / Suave / Amplio).
2. Perfiles por juego automáticos (el receptor avisa de qué juego está en primer plano).
3. Calidad/FPS seleccionables en el stream de pantalla del GamePad de Wii U.
4. Widget de escritorio con «Continuar» y «Encender PC».
5. Segundo móvil como complemento del mismo jugador.
