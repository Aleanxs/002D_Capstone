# Publicar FurgonApp (versión con Webpay) en internet

Esta guía deja la versión completa de FurgonApp publicada en internet, gratis y rápida, con Google Maps y Webpay funcionando. Tiene tres partes:

- **Parte A. Servidor en Oracle Cloud** (gratis, en Santiago, siempre encendido). Aproximadamente 1 hora.
- **Parte B. Google Maps** con una clave de producción. Unos 20 minutos.
- **Parte C. Webpay.** En el servidor funciona de inmediato con tarjetas de prueba, sin configurar nada; esa es la opción para la presentación. Al final se explica cómo pasar a dinero real.

> **Cuentas de prueba** (todas con contraseña `123`): `admin@test.com`, `apoderado@test.com`, `furgonista@test.com` y `colegio@test.com`. Vienen con el Colegio Los Aromos y un furgonista aprobado (Carlos Prueba, 16 cupos), así que se puede mostrar todo el recorrido: cotizar, ofertar, aceptar y pagar.
> ⚠️ Cualquiera que sepa estas cuentas puede entrar. Úsalas solo con datos de prueba.

---

## Por qué Oracle Cloud

| | Oracle Cloud Always Free | Render Free |
|---|---|---|
| Precio | Gratis | Gratis |
| ¿Se apaga sin visitas? | **No**, abre al instante | Sí: la primera visita tarda ~1 minuto |
| Ubicación | **Santiago de Chile** | EE. UU. |
| Recursos | 2 núcleos ARM y 12 GB de RAM | 0,1 núcleo y 512 MB |

Oracle pide una tarjeta de crédito para verificar identidad. No cobra mientras uses solo recursos "Always Free". Debes entrar a la consola al menos una vez al mes para que la cuenta no se considere abandonada.

Todo corre en el mismo servidor con Docker:

| Pieza | Qué hace | ¿Visible desde internet? |
|---|---|---|
| Caddy | HTTPS automático (candado) | Sí, puertos 80 y 443 |
| frontend (Next.js) | La página; reenvía `/api` al backend | No |
| backend (Spring Boot) | API, pagos, reglas | No |
| postgres (PostgreSQL 18) | Base de datos | No |

Los archivos del servidor están en `deploy/oracle/`. Los secretos quedan solo en el servidor, en `/opt/furgonapp/furgonapp.env`.

---

# Parte A. Servidor en Oracle Cloud

## A1. Crear la cuenta

1. Entra a https://signup.cloud.oracle.com
2. Completa los datos. En **Home Region** elige **Chile Central (Santiago)**. ⚠️ No se puede cambiar después.
3. Ingresa la tarjeta. Solo se usa para verificar; Oracle puede hacer una retención temporal que luego libera. No sirven tarjetas prepago.
4. Espera el correo de confirmación y entra a https://cloud.oracle.com

## A2. Crear el servidor

1. Menú ☰ → **Compute** → **Instances** → **Create instance**.
2. **Name:** `furgonapp`
3. **Image and shape** → **Edit**:
   - **Change image** → **Canonical Ubuntu** → **24.04** (no la "Minimal") → **Select image**.
   - **Change shape** → **Ampere** → **VM.Standard.A1.Flex** → **OCPUs: 2**, **Memory (GB): 12** → **Select shape**. Debe decir "Always Free-eligible".
4. **Networking:** deja "Create new virtual cloud network" y "Create new public subnet". Marca **Assign a public IPv4 address**.
5. **Add SSH keys:** elige **Generate a key pair for me** → **Download private key**. Guarda el archivo como `C:\Users\<tu usuario>\.ssh\furgonapp.key` (crea la carpeta `.ssh` si no existe).
6. Presiona **Create**. En 1 o 2 minutos el estado pasa a **Running**. Copia la **Public IP address** (ejemplo: `140.84.10.20`).

**Si aparece "Out of capacity":** Oracle no tiene servidores ARM libres en ese momento. Prueba de nuevo más tarde; suele funcionar de noche o temprano.

## A3. Abrir los puertos 80 y 443

1. En la página de la instancia, en **Primary VNIC**, haz clic en la **Subnet**.
2. Pestaña **Security** → abre **Default Security List for vcn-...**.
3. **Add Ingress Rules** y crea dos reglas:
   - **Source CIDR:** `0.0.0.0/0` · **IP Protocol:** `TCP` · **Destination Port Range:** `80`
   - Lo mismo con el puerto `443`.

## A4. Subir el proyecto al servidor

En **PowerShell** en tu PC. Cambia la IP por la tuya y la ruta por donde tengas el zip:

```powershell
$key = "$env:USERPROFILE\.ssh\furgonapp.key"
$ip  = "140.84.10.20"
icacls $key /inheritance:r /grant:r "$($env:USERNAME):(R)"
scp -i $key "$env:USERPROFILE\Downloads\furgonapp-webpay.zip" "ubuntu@${ip}:~/"
ssh -i $key "ubuntu@$ip"
```

La primera vez pregunta `Are you sure you want to continue connecting?`: escribe `yes`. Quedas dentro del servidor cuando aparece `ubuntu@furgonapp:~$`.

⚠️ Sube el zip tal como lo descargaste, sin descomprimirlo ni volver a comprimirlo en Windows.

## A5. Instalar Docker y la protección básica

Dentro del servidor, pega línea por línea:

```bash
sudo apt-get update && sudo apt-get install -y unzip
sudo mkdir -p /opt/furgonapp/app && sudo chown -R ubuntu:ubuntu /opt/furgonapp
unzip -q ~/furgonapp-webpay.zip -d /opt/furgonapp/app
cd /opt/furgonapp/app/deploy/oracle
sudo bash instalar-servidor.sh
exit
```

Esto instala Docker, abre 80 y 443 en el firewall de Ubuntu, deja el acceso SSH solo con llave, bloquea intentos de fuerza bruta, activa las actualizaciones de seguridad y fija la hora de Chile. Tarda de 3 a 5 minutos.

El `exit` es necesario. Vuelve a entrar con `ssh -i $key "ubuntu@$ip"`.

## A6. Crear la configuración

```bash
cd /opt/furgonapp/app/deploy/oracle
bash crear-configuracion.sh
```

Crea `/opt/furgonapp/furgonapp.env` con contraseñas aleatorias y muestra:

- la **dirección de la página**, por ejemplo `https://140-84-10-20.sslip.io`. Es un nombre gratis que apunta a tu IP y permite tener HTTPS;
- la **clave privada de respaldos** (`AGE-SECRET-KEY-...`). ⚠️ Cópiala ahora en un gestor de contraseñas o un pendrive. No se vuelve a mostrar y sin ella no se pueden abrir los respaldos.

Si ya compraste un dominio propio (ver "Dominio propio" más abajo), úsalo así: `bash crear-configuracion.sh furgonapp.cl`

## A7. Arrancar

```bash
bash actualizar.sh
```

La **primera vez tarda de 10 a 15 minutos** porque construye todo en el servidor. Las siguientes son más rápidas. Al final muestra los cuatro servicios (`postgres`, `backend`, `frontend` y `caddy`) en estado `Up` o `running`, y la dirección de la página.

## A8. Probar

1. Abre la dirección en el navegador. Debe abrir con candado (HTTPS). Si la primera vez sale un error de certificado, espera 1 minuto y recarga: Caddy está pidiendo el certificado.
2. Entra con `admin@test.com` / `123`.
3. Haz el recorrido completo con las otras cuentas. El pago funciona de inmediato con la tarjeta de prueba `4051 8856 0044 6623`, CVV `123` (ver Parte C). La búsqueda de direcciones necesita la Parte B.

**Antes de la presentación:** abre la página unos minutos antes. No se apaga, pero así confirmas que todo está arriba.

## A9. Respaldos automáticos (recomendado)

### A9.1 Bucket en Object Storage

1. Menú ☰ → **Storage** → **Buckets** → **Create Bucket**. Nombre: `furgonapp-respaldos`. **Create**.
2. Abre el bucket → **Retention rules** → **Create rule**: nombre `30-dias`, **Time-Bound**, **30 days**. Así un respaldo no se puede borrar durante 30 días.
3. Anota el **Namespace** que aparece en la página del bucket (ejemplo: `axq1b2c3d4e5`).

### A9.2 Claves de acceso

1. Ícono de perfil (arriba a la derecha) → **My profile** → **Customer secret keys** → **Generate secret key**. Nombre: `furgonapp-respaldos`.
2. Copia el **Secret** (solo se muestra una vez) y la **Access key** de la lista.

### A9.3 Configurar y programar

```bash
nano /opt/furgonapp/furgonapp.env
```

Completa estas líneas (cambia `NAMESPACE` por el tuyo). Guarda con Ctrl+O, Enter y Ctrl+X:

```
OCI_S3_ENDPOINT=https://NAMESPACE.compat.objectstorage.sa-santiago-1.oraclecloud.com
OCI_ACCESS_KEY=<Access key>
OCI_SECRET_KEY=<Secret>
```

Luego:

```bash
cd /opt/furgonapp/app/deploy/oracle
bash respaldo.sh && tail -5 /opt/furgonapp/logs/respaldo.log
bash programar-tareas.sh
```

El log debe terminar en `Respaldo terminado`. Desde ahora el respaldo corre todos los días a las 03:30, cifrado: 7 días en el servidor, 35 días en Object Storage y un respaldo mensual guardado 12 meses.

Para probar que un respaldo se puede restaurar (no toca la página):

```bash
bash restaurar.sh --prueba /opt/furgonapp/respaldos/<archivo más reciente>.dump.age
```

## Dominio propio (opcional)

`sslip.io` es gratis y basta para la presentación. Para un nombre como `furgonapp.cl`:

1. Cómpralo en https://www.nic.cl (dominios `.cl`; tiene costo anual).
2. En la configuración DNS del dominio, crea un registro **A** con nombre `@` apuntando a la IP del servidor.
3. En el servidor: `nano /opt/furgonapp/furgonapp.env`, cambia `DOMINIO=furgonapp.cl`, guarda y ejecuta `bash actualizar.sh`. Caddy saca el certificado solo.
4. Agrega `https://furgonapp.cl/*` a las restricciones de la clave de Google Maps (Parte B, paso B4).

## Día a día

| Para… | Comando (en `/opt/furgonapp/app/deploy/oracle`) |
|---|---|
| Aplicar un cambio de `furgonapp.env` | `bash actualizar.sh` |
| Ver errores del backend | `. comun.sh; dc logs --tail 100 backend` |
| Reiniciar todo | `. comun.sh; dc restart` |
| Ver el estado | `. comun.sh; dc ps` |

**Publicar una versión nueva del código:** sube el zip nuevo con `scp` (paso A4) y en el servidor:

```bash
unzip -oq ~/furgonapp-webpay.zip -d /opt/furgonapp/app
cd /opt/furgonapp/app/deploy/oracle && bash actualizar.sh
```

Los datos se mantienen: viven en `/opt/furgonapp/datos`, fuera de la carpeta del código.

---

# Parte B. Google Maps (clave de producción)

La app usa **Maps JavaScript API** (mapa y marcadores) y **Places API (New)** (autocompletar direcciones). Sin clave, la página funciona, pero no se pueden buscar direcciones.

**Costo (tarifas de Google revisadas en noviembre de 2026):** Google exige una cuenta de facturación con tarjeta, pero cada servicio trae un uso gratis al mes. Para una presentación no se acerca a esos límites:

| Uso | Gratis al mes | Después |
|---|---|---|
| Cargas de mapa (Dynamic Maps) | 10.000 | US$ 7 por cada 1.000 |
| Autocompletar (Autocomplete Requests) | 10.000 | US$ 2,83 por cada 1.000 |
| Detalle del lugar elegido (Place Details) | 5.000 a 10.000, según los datos | desde US$ 5 por cada 1.000 |

Los clientes nuevos además reciben un crédito de prueba de US$ 300.

## B1. Proyecto y facturación

1. Entra a https://console.cloud.google.com con una cuenta Google del equipo.
2. Arriba, selector de proyectos → **Proyecto nuevo** → nombre `FurgonApp` → **Crear**.
3. Menú ☰ → **Facturación** → **Vincular una cuenta de facturación** (o crear una nueva con la tarjeta).

## B2. Activar las dos APIs

1. Menú ☰ → **APIs y servicios** → **Biblioteca**.
2. Busca **Maps JavaScript API** → **Habilitar**.
3. Busca **Places API (New)** → **Habilitar**. Ojo: es la que dice "(New)".

## B3. Crear la clave

1. **APIs y servicios** → **Credenciales** → **Crear credenciales** → **Clave de API**.
2. Copia la clave (empieza con `AIza...`) y presiona **Editar clave de API**.

## B4. Restringir la clave (importante)

La clave queda visible para quien abra la página. Las restricciones evitan que otro sitio la use y te genere cobros.

1. **Restricciones de aplicaciones** → **Sitios web** → **Agregar**:
   - `https://140-84-10-20.sslip.io/*` (tu dirección del paso A6)
   - si tienes dominio propio, también `https://furgonapp.cl/*`
2. **Restricciones de API** → **Restringir clave** → marca solo **Maps JavaScript API** y **Places API (New)**.
3. **Guardar**. Los cambios pueden tardar hasta 5 minutos en aplicarse.

Para usar Maps en el PC (`start.ps1`), crea una **segunda clave** con los sitios `http://127.0.0.1:3000/*` y `http://localhost:3000/*`. Ponla en `frontend\.env.local` como `GOOGLE_MAPS_BROWSER_KEY=...`.

## B5. Poner un tope para no gastar (recomendado)

1. **APIs y servicios** → **Maps JavaScript API** → pestaña **Cuotas y límites del sistema** (o **Cuotas**). Edita el límite de cargas **por día** y bájalo, por ejemplo a `300`.
2. Haz lo mismo en **Places API (New)** con las solicitudes por día.
3. **Facturación** → **Presupuestos y alertas** → **Crear presupuesto**, por ejemplo de US$ 1, para recibir un correo si hay cobros. Una alerta avisa, pero no detiene el gasto: el tope real son las cuotas de los puntos 1 y 2.

Los nombres exactos de las cuotas pueden variar un poco en la consola de Google.

## B6. Map ID propio (opcional)

La app usa el Map ID de demostración de Google, que funciona. Para tener uno propio: **Google Maps Platform** → **Administración de mapas** → **Crear ID de mapa** → tipo **JavaScript** → copia el ID y ponlo en `GOOGLE_MAPS_MAP_ID` (paso B7).

## B7. Poner la clave en el servidor

```bash
nano /opt/furgonapp/furgonapp.env
```

Completa `GOOGLE_MAPS_BROWSER_KEY=AIza...` (y `GOOGLE_MAPS_MAP_ID=` si hiciste el B6). Guarda y aplica:

```bash
cd /opt/furgonapp/app/deploy/oracle && bash actualizar.sh
```

**Comprobar:** entra como `colegio@test.com`, abre **Mi institución** y escribe una dirección. Deben aparecer sugerencias de Google. Elige una y guarda: el colegio queda en el mapa. Luego entra como `apoderado@test.com`, abre el colegio, busca `Avenida Macul` y elige una sugerencia: debe aparecer Carlos Prueba.

Si sale "Google Maps no está disponible", revisa que la dirección del B4 sea exactamente la de la página (con `https://` y `/*` al final) y espera 5 minutos.

---

# Parte C. Webpay

## C1. Para la presentación: ya funciona (ambiente de pruebas)

No hay que configurar nada. El servidor usa el **ambiente de integración** de Transbank, que es el Webpay de verdad con tarjetas de prueba y sin dinero real. La comisión de FurgonApp es 10 %; se cambia con `PLATFORM_COMMISSION_PERCENTAGE` en `furgonapp.env`.

| Tarjeta | Número | CVV | Resultado |
|---|---|---|---|
| VISA | 4051 8856 0044 6623 | 123 | Aprobada |
| Mastercard | 5186 0595 5959 0568 | 123 | Rechazada |

Usa cualquier vencimiento futuro. Si pide RUT y clave: `11.111.111-1` y `123`. Esa pantalla del "banco" solo existe en el ambiente de pruebas.

**Recorrido para la presentación:**

1. `apoderado@test.com`: abre Colegio Los Aromos, busca `Avenida Macul` y pide cotización a Carlos Prueba.
2. `furgonista@test.com`: en **Cotizaciones**, envía una oferta (por ejemplo 78000).
3. `apoderado@test.com`: acepta la oferta. Luego **Mis contratos** → **Pagar <mes>** → paga con la VISA de prueba.
4. `furgonista@test.com` → **Mis pagos**: ve lo cobrado, la comisión y lo que recibirá.
5. `admin@test.com` → **Pagos y liquidaciones** → **Registrar transferencia**.

## C2. Para cobrar dinero real (después, no necesario para presentar)

⚠️ Esto cobra dinero de verdad de las tarjetas, y Transbank solo lo habilita para un comercio formal. Toma días o semanas. No se puede hacer solo con la app.

**Requisitos:** un RUT de empresa, o de persona con inicio de actividades en el SII, y una cuenta bancaria a ese nombre, donde Transbank deposita lo recaudado.

1. **Afiliarse a Transbank.** En https://publico.transbank.cl completa el formulario de afiliación ("Hazte cliente") para **Webpay Plus** con integración por **API REST** (desarrollo propio) y fírmalo digitalmente. Transbank envía el **código de comercio de producción** al correo registrado.
2. **Proceso de validación.** Transbank revisa que la integración funcione antes de habilitar producción. Se hace en línea en https://validador.transbankdevelopers.cl. Se cargan como evidencia transacciones hechas en el **ambiente de pruebas**, con número de orden de compra, fecha, hora y monto. También piden el logo del comercio en PNG o GIF de 130×59 px.
   - Haz en el servidor al menos un pago **aprobado** (VISA), uno **rechazado** (Mastercard) y uno **anulado** (en Webpay presiona "Anular compra" o "Volver al comercio").
   - El **número de orden** y la hora de cada pago aparecen en `admin@test.com` → **Pagos y liquidaciones** → "Todos los pagos". El apoderado ve también el código de autorización en **Mis pagos**.
3. **Llave secreta.** Si la validación sale bien, Transbank envía la **llave secreta (API Key Secret)** de producción. Si encuentran observaciones, se corrigen y se vuelve a enviar.
4. **Configurar el servidor.** `nano /opt/furgonapp/furgonapp.env` y cambia:
   ```
   WEBPAY_BASE_URL=https://webpay3g.transbank.cl
   WEBPAY_COMMERCE_CODE=<código de producción>
   WEBPAY_API_KEY=<llave secreta de producción>
   ```
   Guarda y ejecuta `bash actualizar.sh`. ⚠️ Esta llave nunca va en GitHub ni en el chat; solo en ese archivo del servidor.
5. **Cuentas reales.** Con dinero real, no uses las cuentas `@test.com`. En `furgonapp.env` deja `CUENTAS_PRUEBA=false`, y en una base nueva usa `BOOTSTRAP_ENABLED=true` con contraseñas largas propias en las líneas `APP_BOOTSTRAP_...`.
6. **Primera compra real.** Haz un pago real de monto bajo con una tarjeta propia; un furgonista puede ofertar, por ejemplo, $50. Revisa que aparezca en el portal de Transbank. Si quieres devolverlo, anúlalo desde el portal de Transbank: la app todavía no hace devoluciones.

**Sobre la comisión:** Transbank descuenta su propia comisión de lo que deposita a FurgonApp. Tenlo en cuenta al fijar `PLATFORM_COMMISSION_PERCENTAGE`. Lo que FurgonApp se queda es un ingreso por el que normalmente se emite boleta o factura; conviene revisarlo con un contador.

Más detalle del flujo de dinero en [PAGOS_WEBPAY.md](PAGOS_WEBPAY.md).
