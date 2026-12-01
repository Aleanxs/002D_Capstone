# FurgonApp con pagos Webpay: cómo abrirlo y probarlo

**Publicar en internet desde el PC (gratis, sin tarjeta):** `powershell -ExecutionPolicy Bypass -File .\publicar.ps1`. Guía: `docs/HOSTING_PC.md`.

**Publicar en un servidor (Oracle, Google Maps y Webpay):** ver `docs/HOSTING_ORACLE.md`.

**Cuentas de prueba** (contraseña `123`): admin@test.com, apoderado@test.com, furgonista@test.com, colegio@test.com.

Esta carpeta es el proyecto https://github.com/Juampicito/furgonapp completo, con el pago por Webpay agregado. **No se subió nada a GitHub.**

## Prueba rápida: solo hacer el pago

1. Descomprime `furgonapp-webpay.zip` en `C:\FurgonApp-webpay`.
2. En Visual Studio: **Archivo → Abrir → Carpeta** → `C:\FurgonApp-webpay`, luego **Ver → Terminal** y pega:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\probar-pago.ps1
   ```
3. Espera a que se abra el navegador (la primera vez tarda 5 a 10 minutos en compilar).
4. Ingresa con **apoderado@test.com** / **123**.
5. Ve a **Mis contratos** → **Pagar noviembre 2026** (ya hay un contrato de $78.000 creado).
6. En Webpay: tarjeta **4051 8856 0044 6623**, CVV **123**, cualquier vencimiento futuro. Si pide RUT y clave: **11.111.111-1** / **123**.

Esta prueba usa una base de datos aparte (`backend\data\furgonapp-pago-prueba.mv.db`): no toca las cuentas reales. Para empezar de cero, borra ese archivo con el programa detenido.

## Opción A: usar la carpeta completa con el flujo normal

1. Descomprime `furgonapp-webpay.zip` en una carpeta de tu PC, por ejemplo `C:\FurgonApp-webpay`.
2. Abre Visual Studio → **Archivo → Abrir → Carpeta** → elige `C:\FurgonApp-webpay`.
3. Abre la terminal (**Ver → Terminal**) y ejecuta:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\start.ps1 -Presentation
   ```
   Requisitos: Java 17 o superior y Node.js 20.9 o superior. La primera vez tarda varios minutos (descarga dependencias, compila y corre 29 pruebas).
4. Abre http://127.0.0.1:3000 y sigue la guía `docs/PAGOS_WEBPAY.md`, sección "Probar en el computador".
5. Para detenerlo: `Stop-Process -Id <ID_BACKEND>,<ID_FRONTEND>` (los números aparecen al iniciar y en `.tools\processes.json`).

No hay que configurar credenciales: usa el ambiente de pruebas de Transbank. Tarjeta aprobada: **4051 8856 0044 6623**, CVV **123**, cualquier vencimiento futuro; si pide RUT y clave: **11.111.111-1** / **123**.

## Opción B: aplicar solo los cambios a tu copia del repositorio

- Con Git: `git apply furgonapp-webpay.patch` desde la raíz del repositorio.
- A mano: copia los archivos de la lista de abajo a las mismas rutas y **borra** `backend/src/main/java/cl/furgonapp/payments/Subscription.java`.

Cuando lo prueben y funcione, el equipo hace el commit y el push con GitHub Desktop.

## Archivos nuevos
- `probar-pago.ps1`
- `backend/src/main/java/cl/furgonapp/shared/PaymentDemoData.java`
- `backend/src/main/java/cl/furgonapp/payments/PaymentController.java`
- `backend/src/main/java/cl/furgonapp/payments/PaymentRepository.java`
- `backend/src/main/java/cl/furgonapp/payments/PaymentService.java`
- `backend/src/main/java/cl/furgonapp/payments/PayoutStatus.java`
- `backend/src/main/java/cl/furgonapp/payments/TransbankWebpayClient.java`
- `backend/src/main/java/cl/furgonapp/payments/WebpayClient.java`
- `backend/src/main/resources/db/migration/V5__webpay_payments.sql`
- `backend/src/test/java/cl/furgonapp/PaymentIntegrationTest.java`
- `backend/src/test/java/cl/furgonapp/TransbankWebpayClientTest.java`
- `docs/PAGOS_WEBPAY.md`
- `frontend/src/features/payments/`
- `frontend/src/lib/webpay.ts`

## Archivos modificados
- `start.ps1` (opción `-PagoPrueba`)
- `backend/src/main/java/cl/furgonapp/shared/PresentationData.java` (orden de arranque)
- `.env.example`
- `README.md`
- `backend/src/main/java/cl/furgonapp/auth/SecurityConfig.java`
- `backend/src/main/java/cl/furgonapp/contracts/ContractRepository.java`
- `backend/src/main/java/cl/furgonapp/drivers/DriverProfile.java`
- `backend/src/main/java/cl/furgonapp/payments/Payment.java`
- `backend/src/main/java/cl/furgonapp/payments/PaymentStatus.java`
- `backend/src/main/java/cl/furgonapp/quotes/QuoteService.java`
- `backend/src/main/java/cl/furgonapp/shared/Requests.java`
- `backend/src/main/java/cl/furgonapp/shared/WorkspaceService.java`
- `backend/src/main/resources/application.yml`
- `docker-compose.yml`
- `docs/API.md`
- `docs/ARCHITECTURE.md`
- `frontend/src/app/globals.css`
- `frontend/src/components/dashboard.tsx`
- `frontend/src/components/ui.tsx`
- `frontend/src/features/admin/admin-panel.tsx`
- `frontend/src/features/quotes/quotes.tsx`
- `frontend/src/lib/format.ts`
- `frontend/src/lib/types.ts`

## Archivo eliminado
- `backend/src/main/java/cl/furgonapp/payments/Subscription.java` (era un modelo de ejemplo sin uso)
