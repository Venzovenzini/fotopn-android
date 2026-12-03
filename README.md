# FotoPN · Android

App para técnicos de campo: se escribe el **Part Number**, se toman las fotos y se guardan en OneDrive como
`PN_AAAAMMDD_001.jpg`, una carpeta por PN. El consecutivo es por PN y continúa entre días. Sin señal, las fotos
quedan en cola y se suben solas al volver la conexión.

Basada en el diseño **FotoPN** (prototipo 1a).

---

## 1. Configuración (una sola vez)

### A. Registro en Microsoft Entra ID (Azure)

En [entra.microsoft.com](https://entra.microsoft.com) → **Aplicaciones → Registros de aplicaciones → Nuevo registro**:

| Campo | Valor |
|---|---|
| Nombre | `FotoPN` |
| Tipos de cuenta | Cuentas de cualquier directorio organizativo **y** cuentas Microsoft personales |

Después:

1. Copia el **Id. de aplicación (cliente)**.
2. **Autenticación → Agregar una plataforma → Android**
   - Nombre del paquete: `com.fotopn.app`
   - Hash de firma: `yzTlyJ2H9CMO4bDzHdGvEnDsBs8=`
3. **Permisos de API → Microsoft Graph → Delegados**: `Files.ReadWrite.All`, `offline_access` (y `User.Read`, que ya viene).

Si la empresa no permite que los usuarios den consentimiento, TI debe usar **Conceder consentimiento de administrador**.

### B. Client ID en el proyecto

Cualquiera de estas dos opciones:

- **Variable de GitHub** (recomendado): *Settings → Secrets and variables → Actions → Variables → New repository variable*
  `MSAL_CLIENT_ID` = el Id. de aplicación.
- O editar `gradle.properties`: `fotopn.msalClientId=<Id. de aplicación>`.

### C. Secreto de la llave de firma

La llave `signing/fotopn-release.jks` está en el repositorio **cifrada con su contraseña**. La contraseña va como secreto:

*Settings → Secrets and variables → Actions → Secrets → New repository secret*
`FOTOPN_KEYSTORE_PASSWORD` = la contraseña de la llave (se entrega aparte, no está en el repositorio).

> **Guarda la llave y la contraseña en un lugar seguro.** Si se pierden, las versiones nuevas no se podrán instalar
> encima de las anteriores y habrá que cambiar el hash en Entra ID.

Sin el secreto, GitHub compila igual una **APK de prueba** (con firma temporal) en la que el login de Microsoft no funciona.

---

## 2. Obtener la APK

Cada `push` a `main` compila automáticamente (pestaña **Actions → Compilar APK**). Al terminar, la APK está en
**Artifacts** como `FotoPN-1.0.N`. También se puede lanzar a mano con **Run workflow**.

Para publicar una versión con descarga fija: crea una etiqueta `v1.0.N` y GitHub crea un *Release* con la APK.

## 3. Instalar en los teléfonos

1. Pasa el archivo `.apk` al teléfono (correo, Teams, OneDrive, cable).
2. Ábrelo y acepta **Permitir instalar apps de este origen**.
3. Android 8.0 o superior.

Las versiones nuevas se instalan encima de la anterior sin perder fotos ni cola (mientras se firme con la misma llave).
Para muchos equipos: distribuir por Intune o Google Play administrado.

---

## Cómo funciona

- **Nombre**: `<PN>_<AAAAMMDD de captura>_<NNN>.jpg`.
- **Consecutivo sin choques entre técnicos**: al escribir un PN (con señal) la app lee la carpeta en OneDrive y
  continúa después del número más alto. Al subir, nunca sobrescribe: si el nombre ya existe (otro técnico subió
  mientras tanto), las fotos pendientes se corren al siguiente número libre conservando el orden.
- **Carpeta compartida**: para que todo el equipo use la misma carpeta, en *Cuenta y destino* se pega el enlace de una
  carpeta de OneDrive/SharePoint compartida con permiso de edición. Si no, cada técnico guarda en su propio
  `OneDrive / FotoPN / <PN>`.
- **Sin señal**: las fotos quedan en el teléfono y WorkManager las sube cuando vuelve la red, aunque la app esté cerrada.
- **Revisión**: antes de guardar se puede eliminar (las sin guardar se renumeran) o retomar una foto (conserva el número).
- **Espacio**: los JPG ya subidos se borran del teléfono a los 7 días; el historial queda.

## Compilar en una PC (opcional)

1. Abre la carpeta en Android Studio.
2. Crea `signing/keystore.properties` con una línea `password=<contraseña de la llave>` (este archivo está en `.gitignore`).
3. **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.

## Estructura

```
app/src/main/java/com/fotopn/app/
  data/     Fotos, consecutivos, cola y destino (guardado local en JSON)
  net/      Login Microsoft (MSAL), Microsoft Graph (OneDrive), estado de red
  work/     Subida en segundo plano (WorkManager)
  ui/       Pantallas en Jetpack Compose: login, captura, cámara, revisión, historial, detalle, cuenta
```

Fuentes Barlow y Barlow Condensed incluidas bajo licencia SIL OFL (`FONTS-LICENSE-OFL.txt`).
