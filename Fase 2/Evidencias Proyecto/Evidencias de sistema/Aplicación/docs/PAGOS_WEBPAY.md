# Pagos con Webpay Plus

## Cómo funciona el dinero

1. El **apoderado** entra a **Mis contratos** y presiona **Pagar <mes>**. Paga el valor mensual completo del contrato con Webpay (tarjeta de crédito, débito o prepago).
2. El dinero entra **entero a la cuenta de FurgonApp** (el comercio registrado en Transbank). Transbank deposita en esa cuenta descontando su propia comisión.
3. Al aprobarse el pago, FurgonApp separa automáticamente:
   - **Comisión de la plataforma** = valor × `PLATFORM_COMMISSION_PERCENTAGE` / 100, redondeado al peso.
   - **Monto para el furgonista** = valor − comisión. Queda en estado **Por transferir**.
4. El **furgonista** ve en **Mis pagos** lo cobrado, la comisión y lo que le corresponde, y registra la cuenta bancaria donde quiere recibirlo.
5. El **administrador** entra a **Pagos y liquidaciones**, ve cuánto se le debe a cada furgonista y su cuenta, hace la transferencia desde el banco de FurgonApp y presiona **Registrar transferencia** con el número de la operación. Los pagos pasan a **Transferido** y el furgonista recibe una notificación.

Ejemplo con 10 %: el apoderado paga $75.000, FurgonApp retiene $7.500 y transfiere $67.500 al furgonista.

Cada pago aprobado cubre un mes: el primero es el mes en que empezó el contrato y los siguientes van en orden. Un mismo mes no puede quedar pagado dos veces (lo garantiza un índice único en la base de datos). Los pagos rechazados o cancelados quedan en el historial, pero no cubren ningún mes ni generan deuda con el furgonista.

## Qué se agregó

| Parte | Archivos |
|---|---|
| Base de datos | `backend/src/main/resources/db/migration/V5__webpay_payments.sql` (tabla `payment` y columnas de cuenta bancaria en `driver_profile`) |
| Cliente Webpay (API REST v1.2) | `backend/src/main/java/cl/furgonapp/payments/TransbankWebpayClient.java`, `WebpayClient.java` |
| Lógica de pagos, comisión y liquidación | `backend/src/main/java/cl/furgonapp/payments/PaymentService.java`, `PaymentController.java`, `Payment.java` |
| Pantallas | `frontend/src/features/payments/payments.tsx`, botón **Pagar** en `features/quotes/quotes.tsx`, `lib/webpay.ts` |
| Pruebas | `backend/src/test/java/cl/furgonapp/PaymentIntegrationTest.java`, `TransbankWebpayClientTest.java` |

## Prueba rápida

`.\probar-pago.ps1` arranca todo con las cuentas de presentación y un contrato activo de $78.000 ya creado, en una base aparte (`backend/data/furgonapp-pago-prueba.mv.db`). Solo hay que ingresar como `apoderado@test.com` / `123` y pagar desde **Mis contratos**.

## Probar en el computador (ambiente de pruebas de Transbank)

No hay que configurar nada: si no existen las variables, el backend usa el ambiente de integración de Transbank con sus credenciales públicas de prueba (código de comercio `597055555532`). No se cobra dinero real.

1. Abre PowerShell en la carpeta del proyecto (la que tiene `start.ps1`).
2. Ejecuta `.\start.ps1 -Presentation` (o `.\start.ps1` si ya tienes cuentas propias). La primera vez compila todo y corre las pruebas.
3. Abre http://127.0.0.1:3000 e ingresa como **apoderado** con un contrato activo (con `-Presentation`, acepta primero una oferta como indica `docs/PRESENTACION.md`).
4. Ve a **Mis contratos** → **Pagar <mes>**. Se abre el formulario de Webpay de pruebas.
5. Usa una tarjeta de prueba:

| Tarjeta | Número | CVV | Resultado |
|---|---|---|---|
| VISA crédito | 4051 8856 0044 6623 | 123 | Aprobada |
| AMEX crédito | 3700 0000 0002 032 | 1234 | Aprobada |
| Mastercard crédito | 5186 0595 5959 0568 | 123 | Rechazada |
| Redcompra débito | 4051 8842 3993 7763 | — | Aprobada |
| Redcompra débito | 5186 0085 4123 3829 | — | Rechazada |

   Fecha de vencimiento: cualquiera futura. Si pide autenticación del banco: RUT **11.111.111-1**, clave **123**.
6. Webpay vuelve a FurgonApp y muestra **Pago aprobado** en **Mis pagos**.
7. Entra como **furgonista** → **Mis pagos**: verás el pago, la comisión y lo que te corresponde. Completa **Cuenta para recibir tus pagos**.
8. Entra como **administrador** → **Pagos y liquidaciones** → **Registrar transferencia**.

El computador necesita internet para llegar a `webpay3gint.transbank.cl`. La página de retorno es `http://127.0.0.1:3000/api/payments/webpay/return`: funciona porque el navegador del mismo computador vuelve a esa dirección.

## Variables de entorno

| Variable | Por defecto | Para qué sirve |
|---|---|---|
| `PLATFORM_COMMISSION_PERCENTAGE` | `10` | Porcentaje que retiene FurgonApp (0 a 100, admite decimales como `12.5`). Cada pago guarda el porcentaje con que se calculó. |
| `WEBPAY_BASE_URL` | `https://webpay3gint.transbank.cl` | Ambiente. Producción: `https://webpay3g.transbank.cl`. |
| `WEBPAY_COMMERCE_CODE` | `597055555532` | Código de comercio (el de pruebas, o el que entrega Transbank). |
| `WEBPAY_API_KEY` | llave pública de pruebas | Llave secreta. En producción la entrega Transbank: **no subirla a GitHub**. |
| `WEBPAY_RETURN_BASE_URL` | vacío | Dirección pública del frontend (por ejemplo `https://furgonapp.onrender.com`). Vacío = se usa el origen desde el que se pagó, si es `FRONTEND_URL`, `http://127.0.0.1:3000` o `http://localhost:3000`. |

En Render (servicio del backend) basta con agregar `PLATFORM_COMMISSION_PERCENTAGE` y, cuando se publique, `WEBPAY_RETURN_BASE_URL=https://furgonapp.onrender.com`. Las otras tres se dejan vacías mientras se use el ambiente de pruebas.

## Para cobrar dinero real (más adelante)

Pasos detallados, incluida la publicación en internet: [HOSTING_ORACLE.md](HOSTING_ORACLE.md), parte C.


1. FurgonApp debe tener RUT de empresa o persona con inicio de actividades y una cuenta bancaria a su nombre.
2. Contratar **Webpay Plus** en Transbank (transbank.cl). Entregan un código de comercio de producción.
3. Hacer el proceso de validación de Transbank (pruebas en integración con evidencias). Al aprobarlo entregan la llave secreta.
4. Cambiar `WEBPAY_BASE_URL`, `WEBPAY_COMMERCE_CODE` y `WEBPAY_API_KEY`. La página debe estar publicada con HTTPS.
5. Revisar con un contador: FurgonApp recibe dinero de los apoderados por cuenta de los furgonistas. La comisión es su ingreso y normalmente se emite boleta o factura por ella.

Alternativa futura si se quiere que el dinero llegue directo a cada furgonista: **Webpay Plus Mall**, donde cada furgonista es una "tienda" del comercio de FurgonApp. Exige registrar cada furgonista en Transbank, por eso por ahora se usa el pago a la plataforma y la liquidación interna.

## Pendiente (fuera de este alcance)

- Devoluciones (la API de Transbank tiene `refunds`, no está conectada).
- Pagos automáticos cada mes (requiere Oneclick).
- Exportar liquidaciones a Excel o generar comprobantes PDF.
