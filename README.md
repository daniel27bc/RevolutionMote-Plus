<p align="center"><img src="assets/revolutionmote-icon.png" width="112" alt="RevolutionMote+"></p>

<h1 align="center">RevolutionMote+</h1>
<p align="center"><b>Your Android phone, turned into whatever controller you need.</b><br>
Wii Remote, Wii U GamePad, Pro Controller, Xbox controller, touchpad, keyboard and mouse: all from one app.</p>

<p align="center"><b><a href="README.es.md">Español</a></b> · <a href="https://github.com/daniel27bc/RevolutionMote-Plus/releases/latest">Downloads</a></p>

## What it is

RevolutionMote+ is an **expansion of [PepoMote](https://github.com/pepitolas13/PepoMote)**, the project created by **PepoTech**. The whole core is theirs: the protocol, the PC receiver, the true motion pointer, the Wii, Wii U, Switch and RetroArch modes and the Android server.

On top of that base, RevolutionMote+ adds **versatility, features and customisation**, with one goal: to be **the most complete tool for using an Android phone as an input device**, whether for emulating consoles, playing PC games or driving the desktop.

## What RevolutionMote+ adds

**A universal (Xbox & Bluetooth) controller built your way**
- **With the PC receiver or over Bluetooth**: acts as an Xbox controller with rumble through the receiver, or as a standard **Bluetooth** gamepad with nothing installed on the host.
- Full layout editor: drag and pinch every control, with snapping, undo and a left-handed mirror.
- A ⚙ per control: size, deadzone, anti-deadzone, sensitivity, stick or trackpad, function, **Shift** (second layer), **macros** and turbo.
- Named profiles you can export, import and **share by QR** from phone to phone. To get started there are Xbox, Nintendo, PlayStation and Touchpad templates.
- **Floating sticks & dynamic base**: the stick appears where your thumb lands and the base follows your finger with extra manoeuvring margin so you never lose control while moving.
- **Free-space camera**, CoD Mobile style, with optional inertia.
- **Gyro aiming**:
  - activation always on, on hold or toggled (with a button or with LT/ZL);
  - separate portrait and landscape sensitivity;
  - smoothing and axis swap.
- **Motion gestures**: tilt the phone as a **steering wheel** and **shake** to press a button.
- **Precision** and **recenter** buttons.
- **Physical or telescopic controllers** (Kishi, Backbone, GameSir…) forwarded to the PC.

**Switch & Switch 2 (Eden, Lichii, Eglantine, Eden-NX2)**
- **On-the-fly layout selector**: switch right from the controller header between **Pro Controller**, **Dual Joy-Con** (neon blue & red) and **single vertical Joy-Con** (left or right) without leaving the game.
- Dedicated **Joy-Con** card on Home for one-handed motion games; connect multiple phones at once as independent players (`P1`, `P2`…).

**Keyboard, mouse & desktop tools**
- Dedicated **keyboard and mouse screen** with five tabs (**Touchpad**, customisable **Shortcuts**, **Media**, **Num** and **Present** using the volume keys), plus a **Live** (keystroke-by-keystroke) vs **On send** keyboard input selector.
- Works three ways: with the RevolutionMote+ receiver, over **Bluetooth** with nothing installed, or with PepoTech's original receiver in pointer mode.
- **Mouse mode** on the universal controller: A and B click, and if you hold them and slide, they drag. Empty space works as a touchpad.
- **Full touchpad**, like a laptop's: tap, double tap, double tap held to drag, two-finger right click and scroll, pinch to zoom and three-finger gestures.
- **Phone microphone** as a Windows audio input (with VB-CABLE installer bundled inside the receiver).
- **Shared clipboard** with Windows, **Wake-on-LAN**, **USB cable connection** and **Direct DSU** mode without a PC receiver.

**Improved Wii pointer**
- Three ways to move the cursor: pointing the phone, using your finger as a trackpad, or both at once.
- Pointer settings inside the controller itself and a foldable mode selector.

**Comfort**
- **Navigation bar Home** (Home, Connection and Settings): "Continue", pinnable favourites (press and hold a card) and linked device management.
- **Vibration** that feels like a real button: Soft, Medium and Strong levels, or **custom** vibration (strength, hit type, length and which controls vibrate).
- Sectioned **settings** with search, light, dark or OLED theme, accent colour and a live **diagnostics screen**.
- Orientation lock, configurable landscape side, first-time hints and TalkBack descriptions.

## What it inherits from PepoMote

- **Pointer**: point the phone and the PC cursor goes right there.
- **Dolphin**: the phone becomes a Wiimote with full motion; Nunchuk too.
- **Wii U (Cemu)**: GamePad with gyro, touch screen and dual screen.
- **Switch (Eden)**: Pro Controller, now expanded to Switch 2 and Joy-Con.
- **RetroArch**: each console's controller, the RetroPad or a light gun.
- **Android server**: another Android phone runs Dolphin, Eden or RetroArch and this one is the controller.

Detailed guides: [Switch & Switch 2](docs/SETUP-SWITCH.md) · [RetroArch](docs/SETUP-RETROARCH.md) · [Android server](docs/ANDROID-SERVER.md) · [Linux](docs/LINUX.md) · [macOS](docs/MACOS.md).

## Downloads

| Piece | Platform | Where |
|---|---|---|
| App | Android 8.0 or later | `RevolutionMote-Plus.apk` in [Releases](https://github.com/daniel27bc/RevolutionMote-Plus/releases/latest) (self-updates from the app) |
| App (iOS) | iPhone / iPad | Unsigned `RevolutionMote-Plus-iOS-vX.ipa` (AltStore / Sideloadly) in [Releases](https://github.com/daniel27bc/RevolutionMote-Plus/releases/latest) |
| Receiver | Windows 10/11, macOS, Linux | `.exe`, `.dmg`, `.AppImage` and `.tar.gz` in [Releases](https://github.com/daniel27bc/RevolutionMote-Plus/releases/latest) |
| Original receiver | Windows, Linux, macOS | [PepoMote](https://github.com/pepitolas13/PepoMote/releases): compatible, except for individual keys, media keys, clipboard, microphone and Switch 2 |

## Install

1. **PC:** open the receiver (`.exe` on Windows, `.dmg` on macOS or `.AppImage`/`.tar.gz` on Linux). No installation needed on Windows; if the firewall asks, allow access on *private networks*.
2. **Phone:** install the APK (allow "unknown sources"). Open the app, go to **Connection** and scan the QR code shown on the PC (or connect over USB tethering).
3. **No PC receiver:** **Keyboard and mouse** and **Universal controller over Bluetooth** work with any computer that has Bluetooth; **Direct DSU** connects straight to emulators on the same network.

RevolutionMote+ installs as a separate app (`dev.daniel27bc.revolutionmote`) and can live alongside the official PepoMote.

## Credits and licence

- Original project: **[PepoMote](https://github.com/pepitolas13/PepoMote)** by **PepoTech**. Thank you for creating it and releasing it as free software.
- RevolutionMote+: **daniel27bc**.
- UI icons: Material Symbols (Apache 2.0); see `assets/licenses`.
- Licence **GPLv3**, the same as the original.
- Dolphin, RetroArch, Nintendo, Wii, Wii U, Switch, Xbox and PlayStation are trademarks of their respective owners. Their names and logos are used only to identify what each mode works with. This project is not affiliated with any of them.
