# Traspaso de la versión 1.4

Estado tras la publicación de la serie 1.4.0–1.4.5 y el pulido de `feat/v1.4.6-polish`.

## Publicado en 1.4.0 – 1.4.5

- **1.4.0**: barra de navegación (Inicio, Conexión, Ajustes), «Continuar», favoritos fijables, equipos vinculados, Wake-on-LAN, conexión por cable USB, mando universal por Bluetooth, macros, capa Shift, gestos (volante y agitar), perfiles por QR, DSU directo, 5 pestañas en Teclado y ratón, portapapeles compartido y micrófono.
- **1.4.1**: micrófono en Otras herramientas con VB-CABLE integrado en el receptor de Windows; diálogo automático al detectar conexión por cable USB; correcciones de modo ratón, apaisado y giroscopio.
- **1.4.2**: corrección de teclado, ratón y mando universal con otro Android.
- **1.4.3**: firma fija del APK (actualizaciones encima desde la app); nombre Bluetooth «RevolutionMote+ Mando» / «RevolutionMote+ Teclado» y conexión automática al terminar de emparejar.
- **1.4.4**: tarjeta **Joy-Con** en Inicio con pantalla vertical bloqueada para jugar con una mano en Switch y Switch 2 (Eden, Lichii, Eglantine, Eden-NX2), con selector rápido Izquierdo/Derecho y multijugador independiente.
- **1.4.5**: selector de layout en la cabecera del mando de Switch y Switch 2 (**Pro**, **2 Joy-Con** con interfaz azul/rojo neón, **Joy-Con I** y **Joy-Con D** en vertical).

## Pulido de 1.4.6 (`feat/v1.4.6-polish`)

- **Sticks con seguimiento dinámico**: los sticks en todos los modos acompañan el desplazamiento del pulgar con margen de maniobrabilidad seguro y vuelven al centro al soltar.
- **Teclado y ratón**: selector de modo de entrada del teclado (**Directo** en tiempo real tecla a tecla vs **Al enviar**).
- **Auditoría de interfaz y textos**: corrección de desbordamientos/truncados en pantallas compactas y apaisado (`JoyConScreen`, `ControllerLandscapeScreen`, `ControllerScreen`, `SettingsScreen`, etc.), paridad y limpieza de `strings.xml` (es/en) y documentación actualizada.

## Cosas del mando Bluetooth que conviene saber

- En Windows aparece como mando genérico (DirectInput), no como mando de Xbox. Los juegos que solo aceptan XInput necesitan Steam Input u otro traductor.
- Los gatillos son botones, no ejes analógicos.
- Si cambia el descriptor HID, hay que olvidar y volver a emparejar el móvil con cada equipo.

## Por probar en hardware real

- Sticks con base dinámica en todos los modos (Universal, Switch, Joy-Con, Wii U, Nunchuk, RetroArch).
- Entrada de teclado **Directo** en tiempo real con distintos teclados Android (Gboard, acentos, retroceso, pegado) tanto con receptor como por Bluetooth.
- Instalación silenciosa de VB-CABLE y reconexión automática por cable USB.
- Mando Bluetooth y pestañas multimedia/numérico en distintos equipos.

## Ideas comentadas y aún sin decidir

1. Widget de escritorio con «Continuar».
2. Perfiles por juego automáticos (el receptor avisa de qué juego está en primer plano).
3. Inicio que se adapta a lo que hay abierto en el PC.
4. Segundo móvil como complemento del mismo jugador.
5. Cámara del móvil como webcam (se recomendó dejarla fuera).

## Antes de publicar

- Notas de versión en `docs/releases/v1.4.6.md` y `docs/releases/v1.4.6.notes.json` (borrador en `docs/releases/unreleased.json`).
- Pasar a `main` solo cuando Daniel lo pida.
