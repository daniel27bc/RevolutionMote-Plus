# RELEASE — cómo publicar una versión

## Una sola vez: preparar GitHub

1. Crear el repo y subir:
   ```
   gh auth login
   gh repo create daniel27bc/RevolutionMote-Plus --public --source . --push
   ```
2. Secrets del repo (Settings → Secrets and variables → Actions):
   - `KEYSTORE_B64`: el keystore de Android en base64 →
     `[Convert]::ToBase64String([IO.File]::ReadAllBytes("android\release.jks")) | Set-Clipboard`
   - `KEYSTORE_PASSWORD`, `KEY_PASSWORD`: la contraseña del keystore
   - `KEY_ALIAS`: el alias configurado en tu keystore
   - `MACOS_SIGN_P12_B64`, `MACOS_SIGN_P12_PASSWORD`: el certificado con el
     que se firma el receptor de macOS (abajo). Sin ellos la CI firma ad hoc
     y los usuarios tendrían que volver a dar los permisos en cada versión.
   - Opcionales, solo con una cuenta Developer ID de pago:
     `APPLE_NOTARY_KEY_B64` (clave `.p8` de App Store Connect en base64),
     `APPLE_NOTARY_KEY_ID`, `APPLE_NOTARY_ISSUER`. Con ellos la release
     notariza el DMG y macOS lo abre a la primera, sin «Abrir igualmente».

## El certificado de macOS

Un certificado autofirmado de firma de código, válido diez años. Lo que
importa es que sea **siempre el mismo**: macOS ata los permisos de
Accesibilidad y Grabación de pantalla a la identidad de firma, así que
cambiarlo obliga a los usuarios a volver a darlos (avisar en las notas de la
release si pasa). Se genera en Windows con el OpenSSL de Git Bash
(`MSYS2_ARG_CONV_EXCL='*'` evita que MSYS convierta `/CN=` en una ruta):

```bash
export MSYS2_ARG_CONV_EXCL='*'
openssl req -x509 -newkey rsa:2048 -nodes -days 3650 -subj "/CN=RevolutionMote+/O=daniel27bc" \
  -addext "extendedKeyUsage=codeSigning" -addext "keyUsage=digitalSignature" -addext "basicConstraints=CA:FALSE" \
  -keyout revolutionmote-sign.key -out revolutionmote-sign.crt
# -legacy: el `security import` de macOS no traga el PBES2 por defecto de OpenSSL 3
openssl pkcs12 -export -legacy -inkey revolutionmote-sign.key -in revolutionmote-sign.crt -name "RevolutionMote+" \
  -out revolutionmote-sign.p12 -passout "pass:LA_CONTRASEÑA"
base64 -w0 revolutionmote-sign.p12 | gh secret set MACOS_SIGN_P12_B64
gh secret set MACOS_SIGN_P12_PASSWORD --body "LA_CONTRASEÑA"
```

Los archivos viven **fuera del repo** y `.gitignore` excluye `*.p12`, `*.key`,
`*.crt`, `*.pem`. **Guarda el .p12 y la contraseña en el gestor de
contraseñas**: si se pierden, el siguiente certificado hará que todos los
usuarios de Mac tengan que volver a dar los permisos.

## Cada versión

1. Subir `versionCode`/`versionName` (android/app/build.gradle.kts),
   `MARKETING_VERSION`/`CURRENT_PROJECT_VERSION` (ios/project.yml) y
   `version` (desktop/Cargo.toml, mobile-linux/Cargo.toml, pmp/Cargo.toml,
   y sus Cargo.lock). Commit. El `Info.plist` de macOS toma la versión de
   desktop/Cargo.toml al empaquetar.
   Las versiones del receptor y de todas las apps deben coincidir con el tag.
   La versión del `.deb` también tiene que ser estrictamente mayor que la
   del último publicado para que apt y «Software» ofrezcan la actualización.
   Comprueba también el `versionCode` de Android y el
   `CURRENT_PROJECT_VERSION` de iOS: ambos deben subir respecto a la
   versión publicada. Consulta el tag estable actual en GitHub, no un
   plan antiguo. La fuente de AltStore toma las novedades del JSON de
   cada versión.
2. Guarda las notas completas en `docs/releases/vX.Y.Z.md` y las novedades breves en `docs/releases/vX.Y.Z.json` (listas `es` y `en`, 1–8 frases de hasta 280 caracteres; ver [UPDATES.md](UPDATES.md)). El borrador de la próxima entrega está en `docs/releases/unreleased.json`: revisa y copia su contenido con el número definitivo. Sube los cambios a `main` y comprueba que los workflows de las plataformas y `update-contract` pasan. Después crea y sube únicamente el tag de esta versión:
   ```
   git tag v1.4.0
   git push origin v1.4.0
   ```
3. GitHub Actions construye `RevolutionMote-Plus-Receptor-Windows-vX.Y.Z.exe`,
   `RevolutionMote-Plus-Receptor-Linux-x86_64-vX.Y.Z.AppImage`,
   `RevolutionMote-Plus-Receptor-Linux-x86_64-vX.Y.Z.tar.gz`,
   `RevolutionMote-Plus-Receptor-macOS-vX.Y.Z.dmg`,
   `RevolutionMote-Plus-vX.Y.Z.apk` firmado, `RevolutionMote-Plus-vX.Y.Z.ipa`
   con su `altstore.json`, `update.json` con notas, tamaños y huellas reales,
   y `SHA256SUMS.txt`.
   Antes de compilar, el flujo comprueba que Android, iOS, los paquetes Rust
   y sus archivos de bloqueo coinciden con el tag y que existen las notas.
   Los trabajos ejecutan las pruebas del protocolo y de las apps, las pruebas
   de todos los mandos en Windows y RetroArch en Linux, lint y firma/alineación de Android y los
   tests de iOS en simulador. Los paquetes Rust usan `--locked` para conservar
   las dependencias revisadas. Esto valida las compilaciones y las pruebas
   automatizadas; no sustituye jugar en dispositivos reales.
4. Revisa el borrador y descarga los paquetes para verificar sus huellas,
   versiones y firma de Android. Cuando todos estén correctos, publícalo con
   `gh release edit vX.Y.Z --draft=false --latest --title "RevolutionMote+ X.Y.Z — título"`.
   Las notas explican qué cambia y qué archivo corresponde a cada plataforma.
   El receptor de macOS va como **beta** mientras no se pruebe en un Mac
   real: decirlo en las notas y en la tabla de descargas.
5. El actualizador consulta `releases/latest/download/update.json`, por lo que
   el manifiesto y todos sus paquetes deben estar en la misma release antes de
   publicarla como última versión estable. Los clientes antiguos continúan
   consultando la redirección de `releases/latest` y necesitan instalar una vez
   la versión que incorpora el nuevo sistema. No sustituyas archivos de una
   release publicada. Prueba la actualización desde la versión anterior en
   cada plataforma: el borrador y las compilaciones no validan por sí solos la
   instalación en los dispositivos.

## El keystore

El archivo `.jks` y `android/keystore.properties` viven siempre fuera de git.
**Si se pierde el keystore o su contraseña, no se pueden publicar
actualizaciones del APK que instalen encima de la anterior.** Guarda copia
del `.jks` y la contraseña en un sitio seguro (gestor de contraseñas).

## Checklist legal antes de publicar (docs/LEGAL.md)

- Cero assets/marcas/sonidos de Nintendo; "Wii" solo nominativo.
- Capturas del README: solo UI propia.
