# Publicar FurgonApp desde el PC

FurgonApp corre en el PC del equipo y un **túnel gratuito de Cloudflare** le da una dirección pública con HTTPS, por ejemplo `https://palabras-al-azar.trycloudflare.com`. Cualquiera con esa dirección la abre desde su celular o computador.

- **Costo:** gratis. No pide tarjeta ni cuenta en Cloudflare.
- **Velocidad:** rápida. Cloudflare tiene servidores en Santiago y la app corre en el PC, sin "despertar" como en Render.
- **Webpay:** funciona igual que en local (ambiente de pruebas de Transbank).
- **Límites:** la página está en internet solo mientras el PC esté encendido y la ventana del script abierta. La dirección **cambia cada vez** que se publica, así que se comparte el mismo día de la presentación.

## 1. Requisitos (una sola vez)

Los mismos que ya usan para `start.ps1`: Java y Node instalados. Nada más: el script descarga solo el programa del túnel (`cloudflared`, de Cloudflare) en `.tools\`.

## 2. Publicar

1. En Visual Studio abre la carpeta del proyecto (la que tiene `start.ps1`) y abre la terminal (**Ver → Terminal**).
2. Pega:

   ```powershell
   powershell -ExecutionPolicy Bypass -File .\publicar.ps1
   ```

   La primera vez compila y corre las pruebas (unos minutos). Las siguientes veces arranca en menos de un minuto. Si cambian código, agreguen ` -Compilar` al final del comando.
3. Al terminar, aparece un recuadro verde con la dirección. Ya queda **copiada**: pégala en WhatsApp, en la presentación, donde quieran. También se guarda en `.tools\direccion-publica.txt` y se abre en el navegador.
4. **Deja esa ventana abierta.** Mientras esté abierta, el PC no se suspende.

Cuentas (contraseña `123`): `admin@test.com`, `apoderado@test.com`, `furgonista@test.com`, `colegio@test.com`.

## 3. Cerrar

- En la ventana del script, presiona **Enter**. Se cierra FurgonApp y la dirección deja de funcionar.
- Si cerraste la terminal sin presionar Enter, pega:

  ```powershell
  powershell -ExecutionPolicy Bypass -File .\detener.ps1
  ```

Los datos quedan guardados en el PC (`backend\data\`) y vuelven a aparecer la próxima vez.

## 4. Google Maps con la dirección pública

Sin clave, la página funciona, pero no se pueden buscar direcciones. Para activarlo, sigue los pasos **B1 a B5** de [HOSTING_ORACLE.md](HOSTING_ORACLE.md) con este cambio en el **B4**, en **Sitios web**, agrega estas tres líneas:

```
https://*.trycloudflare.com/*
http://127.0.0.1:3000/*
http://localhost:3000/*
```

La primera sirve para cualquier dirección que entregue el túnel, aunque cambie. Después crea (o edita) el archivo `frontend\.env.local` con:

```
GOOGLE_MAPS_BROWSER_KEY=AIza...tu clave...
```

y vuelve a publicar (Enter en la ventana del script y luego el comando del paso 2). Hagan el **B5** (tope diario) sí o sí, porque `*.trycloudflare.com` también incluye túneles de otras personas.

## 5. Webpay

No hay que hacer nada. El script le avisa al backend su dirección pública (`FRONTEND_URL`) y Webpay vuelve a esa dirección después de pagar. Tarjeta de prueba: `4051 8856 0044 6623`, CVV `123`, RUT `11.111.111-1`, clave `123`. El recorrido completo para presentar está en [HOSTING_ORACLE.md](HOSTING_ORACLE.md), parte C1.

## 6. Para que la presentación salga bien

- **Prueben la publicación uno o dos días antes**, desde un celular con datos móviles (no el wifi del PC), y hagan un pago de prueba.
- El día de la presentación, publiquen **15 minutos antes** y abran la dirección en el celular para confirmar.
- PC **enchufado** y, si es notebook, **sin cerrar la tapa** (cerrar la tapa lo suspende aunque el script esté abierto).
- Mejor internet por cable o un wifi estable. Si el wifi de la sala bloquea el túnel, compartan internet desde un celular.
- Plan B: si internet falla, la misma app sigue funcionando en el PC en `http://127.0.0.1:3000`.
- Cualquiera con la dirección puede entrar con las cuentas de prueba. Al terminar, presionen Enter para cerrarla.

## Si algo falla

| Mensaje | Qué hacer |
|---|---|
| `El puerto 8080 está ocupado` o `3000` | FurgonApp ya estaba abierta. Ciérrala con el comando de `detener.ps1` (sección 3) y vuelve a publicar. |
| `No se pudo abrir la dirección pública` | Revisa internet. Algunas redes (universidades, empresas) bloquean el túnel: prueba compartiendo internet desde el celular. |
| La dirección muestra error 502 o 1033 | La app todavía está iniciando o se cerró. Espera un minuto; si sigue, cierra con Enter y vuelve a publicar. |
| Otro error | Envíen el texto rojo y los últimos renglones de `.tools\logs\tunel.log` y `.tools\logs\backend-error.log`. |

## Dirección fija (opcional, más adelante)

Si quieren la misma dirección siempre (por ejemplo `furgonapp.cl`), se necesita un dominio propio agregado a una cuenta gratis de Cloudflare y un "túnel con nombre". Cuesta solo el dominio (unos $10.000 al año en NIC Chile). Para la presentación no hace falta.
