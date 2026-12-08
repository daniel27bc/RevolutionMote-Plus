# Traspaso de la serie 1.4

Estado tras la publicación de la serie **1.4.0 – 1.4.7** y el trabajo en curso en `feat/v1.4.8-touchpad-gestures`.

## Publicado en 1.4.0 – 1.4.7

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

## En curso (`feat/v1.4.8-touchpad-gestures`)

- **Gestos multitáctiles mejorados en el Touchpad** (`TouchpadGestures.kt`, `MouseGestures.kt`, `PadExtras.kt`, `KbmScreen.kt`):
  - Bloqueo limpio entre pellizco (zoom) y desplazamiento con 2 dedos (rueda) mediante `TwoFingerTracker`, sin solapamientos ni clics derechos accidentales.
  - Deslizamiento horizontal con 3 dedos configurable entre **Ventanas (`Alt+Tab`)** y **Escritorios virtuales (`Win+Ctrl+←/→`)**, más **4 dedos** siempre para escritorios virtuales.
  - Aviso visual breve sobre el touchpad al dispararse cada gesto y pista compacta de gestos en la pestaña Touchpad.
- **Mantenimiento de CI**: acciones de GitHub actualizadas a Node 24 (`checkout@v6`, `setup-java@v5`, `upload-artifact@v6`, `download-artifact@v7`, `setup-python@v6`, `setup-android@v4`).

## Cosas del mando Bluetooth que conviene saber

- En Windows aparece como mando genérico (DirectInput), no como mando de Xbox. Los juegos que solo aceptan XInput necesitan Steam Input u otro traductor.
- Los gatillos son botones, no ejes analógicos.
- Si cambia el descriptor HID, hay que olvidar y volver a emparejar el móvil con cada equipo.

## Por probar en hardware real

- Sensación táctil de los sticks con base dinámica y renderizado en `graphicsLayer`.
- Latencia real de KBM y teclado **Directo** tras el despertar instantáneo del receptor y el envío atómico de atajos.
- Gestos multitáctiles del touchpad (pellizco/zoom bloqueado, 2 dedos clic derecho/rueda, 3 dedos ventanas/escritorios y 4 dedos escritorios virtuales).
- Instalación silenciosa de VB-CABLE y reconexión automática por cable USB.
- Mando Bluetooth y pestañas multimedia/numérico en distintos equipos.

## Ideas comentadas y aún sin decidir

1. Ajuste rápido de margen de arrastre de sticks (Desactivado / Suave / Amplio).
2. Perfiles por juego automáticos (el receptor avisa de qué juego está en primer plano).
3. Calidad/FPS seleccionables en el stream de pantalla del GamePad de Wii U.
4. Widget de escritorio con «Continuar» y «Encender PC».
5. Segundo móvil como complemento del mismo jugador.
