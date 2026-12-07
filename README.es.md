<p align="center"><img src="assets/revolutionmote-icon.png" width="112" alt="RevolutionMote+"></p>

<h1 align="center">RevolutionMote+</h1>
<p align="center"><b>Tu móvil Android, convertido en el mando que necesites.</b><br>
Mando de Wii, GamePad de Wii U, Pro Controller, mando de Xbox, touchpad, teclado y ratón: todo desde una sola app.</p>

<p align="center"><b><a href="README.md">English</a></b> · <a href="https://github.com/daniel27bc/RevolutionMote-Plus/releases/latest">Descargas</a></p>

## Qué es

RevolutionMote+ es una **expansión de [PepoMote](https://github.com/pepitolas13/PepoMote)**, el proyecto creado por **PepoTech**. Todo el núcleo es suyo: el protocolo, el receptor de PC, el puntero con movimiento real, los modos de Wii, Wii U, Switch y RetroArch y el servidor Android.

Sobre esa base, RevolutionMote+ añade **versatilidad, funciones y personalización**, con un objetivo: ser **la herramienta más completa para usar un Android como dispositivo de entrada**, sea para emular consolas, para jugar a juegos de PC o para manejar el escritorio.

## Lo que añade RevolutionMote+

**Mando universal (Xbox y Bluetooth) a tu medida**
- **Por receptor o por Bluetooth**: con el receptor de PC funciona como mando de Xbox con vibración; por **Bluetooth**, como mando estándar sin instalar nada en el equipo.
- Editor de diseño completo: arrastra y pellizca cada control, con imán, deshacer y espejo para zurdos.
- Un ⚙ por control: tamaño, zona muerta, anti-zona muerta, sensibilidad, stick o trackpad, función, **Shift** (segunda función), **macros** y turbo.
- Perfiles con nombre, que puedes exportar, importar y **compartir por QR** de móvil a móvil. Para empezar hay plantillas Xbox, Nintendo, PlayStation y Touchpad.
- **Sticks flotantes y base dinámica**: el stick aparece donde apoyas el pulgar y la base sigue el dedo con margen de maniobrabilidad para no perder control al desplazarte.
- **Cámara en el espacio libre**, al estilo de CoD Mobile, con inercia opcional.
- **Giroscopio** para apuntar:
  - activación siempre, al mantener o alternando (con un botón o con LT/ZL);
  - sensibilidad distinta en vertical y en horizontal;
  - suavizado e intercambio de ejes.
- **Gestos**: inclinar el móvil como **volante** y **agitar** para pulsar un botón.
- Botones de **precisión** y **recentrar**.
- **Mando físico o telescópico** (Kishi, Backbone, GameSir…) reenviado al PC.

**Switch y Switch 2 (Eden, Lichii, Eglantine, Eden-NX2)**
- **Selector de layout en la cabecera**: cambia al instante entre **Pro Controller**, **2 Joy-Con** (azul y rojo neón) y **Joy-Con único en vertical** (izquierdo o derecho) sin salir de la partida.
- Tarjeta **Joy-Con** dedicada en Inicio para jugar con una sola mano a juegos de movimiento; varios móviles a la vez como jugadores independientes (`J1`, `J2`…).

**Teclado, ratón y herramientas de escritorio**
- **Pantalla de teclado y ratón** con cinco pestañas (**Touchpad**, **Atajos** configurables, **Medios**, **Núm.** y **Presentar** con los botones de volumen), y selector de entrada de teclado **en directo** (cada tecla al instante) o **al enviar**.
- Funciona de tres formas: con el receptor de RevolutionMote+, por **Bluetooth** sin instalar nada, o con el receptor original de PepoTech en modo puntero.
- **Modo ratón** en el mando universal: A y B hacen clic, y si los mantienes y deslizas, arrastran. Los huecos libres funcionan como touchpad.
- **Touchpad completo**, como el de un portátil: toque, doble toque, doble toque mantenido para arrastrar, clic derecho y rueda con dos dedos, pellizcar para zoom y gestos de tres dedos.
- **Micrófono del móvil** como entrada de audio en Windows (con instalador de VB-CABLE integrado en el receptor).
- **Portapapeles compartido** con Windows, **Encender el PC por la red** (Wake-on-LAN), **conexión por cable USB** y modo **DSU directo** sin receptor.

**Puntero de Wii mejorado**
- Tres formas de mover el cursor: apuntando con el móvil, con el dedo como trackpad, o las dos a la vez.
- Ajustes del puntero dentro del propio mando y selector de modos plegable.

**Comodidad**
- **Inicio con barra de navegación** (Inicio, Conexión y Ajustes): «Continuar», favoritos fijables manteniendo pulsada una tarjeta y gestión de equipos vinculados.
- **Vibración** con aspecto de botón real: niveles Suave, Media y Fuerte, o **personalizada** (fuerza, tipo de golpe, duración y qué controles vibran).
- **Ajustes** organizados por secciones con buscador, tema claro, oscuro u OLED, color de acento y **pantalla de diagnóstico** en directo.
- Candado de orientación, lado del mando apaisado configurable, pistas la primera vez y descripciones para TalkBack.

## Lo que hereda de PepoMote

- **Puntero**: apuntas con el móvil y el cursor del PC va justo ahí.
- **Dolphin**: el móvil hace de Wiimote con movimiento completo; también Nunchuk.
- **Wii U (Cemu)**: GamePad con giroscopio, pantalla táctil y doble pantalla.
- **Switch (Eden)**: Pro Controller y ahora también Switch 2 y Joy-Con.
- **RetroArch**: el mando de cada consola, el RetroPad o una pistola de luz.
- **Servidor Android**: otro Android ejecuta Dolphin, Eden o RetroArch y este hace de mando.

Guías detalladas: [Switch y Switch 2](docs/SETUP-SWITCH.md) · [RetroArch](docs/SETUP-RETROARCH.md) · [Servidor Android](docs/ANDROID-SERVER.md) · [Linux](docs/LINUX.md) · [macOS](docs/MACOS.md).

## Descargas

| Pieza | Plataforma | Dónde |
|---|---|---|
| App | Android 8.0 o superior | `RevolutionMote-Plus.apk` en [Releases](https://github.com/daniel27bc/RevolutionMote-Plus/releases/latest) (se actualiza sola desde la app) |
| App (iOS) | iPhone / iPad | `RevolutionMote-Plus-iOS-vX.ipa` sin firmar (AltStore / Sideloadly) en [Releases](https://github.com/daniel27bc/RevolutionMote-Plus/releases/latest) |
| Receptor | Windows 10/11, macOS, Linux | `.exe`, `.dmg`, `.AppImage` y `.tar.gz` en [Releases](https://github.com/daniel27bc/RevolutionMote-Plus/releases/latest) |
| Receptor original | Windows, Linux, macOS | [PepoMote](https://github.com/pepitolas13/PepoMote/releases): compatible, salvo teclas sueltas, multimedia, portapapeles, micrófono y Switch 2 |

## Instalar

1. **PC:** abre el receptor (`.exe` en Windows, `.dmg` en macOS o `.AppImage`/`.tar.gz` en Linux). En Windows no necesita instalación; si el firewall pregunta, permite el acceso en *redes privadas*.
2. **Móvil:** instala el APK (permite «orígenes desconocidos»). Abre la app, entra en **Conexión** y escanea el QR del PC (o conecta por cable USB compartiendo conexión).
3. **Sin receptor en el PC:** **Teclado y ratón** y **Mando universal por Bluetooth** funcionan con cualquier equipo que tenga Bluetooth; **DSU directo** conecta con emuladores en la misma red.

RevolutionMote+ se instala como app aparte (`dev.daniel27bc.revolutionmote`) y puede convivir con la PepoMote oficial.

## Créditos y licencia

- Proyecto original: **[PepoMote](https://github.com/pepitolas13/PepoMote)**, de **PepoTech**. Gracias por crearlo y publicarlo como software libre.
- RevolutionMote+: **daniel27bc**.
- Iconos de la interfaz: Material Symbols (Apache 2.0); ver `assets/licenses`.
- Licencia **GPLv3**, la misma que el original.
- Dolphin, RetroArch, Nintendo, Wii, Wii U, Switch, Xbox y PlayStation son marcas de sus respectivos dueños. Sus nombres y logotipos se usan solo para identificar con qué funciona cada modo. Este proyecto no está afiliado a ninguno de ellos.
