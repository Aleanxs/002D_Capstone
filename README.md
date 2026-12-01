# FurgonApp · Seguridad y transporte al alcance del bolsillo

Proyecto APT · Asignatura CAPSTONE · Ingeniería en Informática · Duoc UC, sede San Joaquín · 2026

## Descripción

FurgonApp es una plataforma web (pensada primero para el celular) que conecta a **apoderados**, **furgonistas** de transporte escolar y **colegios**.

- **Qué problema resuelve:** hoy los apoderados buscan furgón por recomendaciones o redes sociales, sin saber si el conductor tiene sus documentos al día ni si le quedan cupos. Los furgonistas tampoco tienen un canal ordenado para ofrecer su servicio ni cobrar.
- **Qué hace:** el apoderado busca furgonistas que pasen por su colegio y su dirección, pide una cotización, acepta la oferta, reserva el cupo y paga la mensualidad con Webpay. El furgonista arma su perfil, sube sus documentos, dibuja en el mapa la zona que cubre y recibe sus pagos. El administrador revisa los documentos antes de habilitar a cada furgonista. El colegio publica su ficha y ve qué furgonistas lo atienden.
- **A quién va dirigido:** apoderados, furgonistas y colegios de Santiago.

## Tecnologías

| Capa | Tecnología |
|---|---|
| Frontend | Next.js 16, React 19, TypeScript (diseño responsive) |
| Backend | Java 17+, Spring Boot 3.5, Spring Security con JWT |
| Base de datos | PostgreSQL 17 (servidor) y H2 (local), migraciones Flyway |
| Integraciones | Google Maps (Places, mapas y territorios), Transbank Webpay Plus |
| Despliegue | Docker y Docker Compose; guías para Oracle Cloud y publicación desde PC |
| Pruebas | JUnit y Spring Boot Test, Playwright (navegador) |

## Cómo ejecutarlo localmente

Requisitos: Java 17 o superior y Node.js 20.9 o superior. El código está en [`Fase 2/Evidencias Proyecto/Evidencias de sistema/Aplicación`](Fase%202/Evidencias%20Proyecto/Evidencias%20de%20sistema/Aplicación/).

```powershell
cd "Fase 2\Evidencias Proyecto\Evidencias de sistema\Aplicación"
.\start.ps1 -Presentation
```

Abre http://127.0.0.1:3000. Cuentas de prueba: `admin@test.com`, `apoderado@test.com`, `furgonista@test.com` y `colegio@test.com`, todas con contraseña `123`.

Con Docker:

```powershell
cd "Fase 2\Evidencias Proyecto\Evidencias de sistema\Aplicación"
copy .env.example .env   # completar contraseña de la base y JWT_SECRET
docker compose up --build
```

Más detalle en el [README de la aplicación](Fase%202/Evidencias%20Proyecto/Evidencias%20de%20sistema/Aplicación/README.md).

## Integrantes y roles

| Integrante | Rol |
|---|---|
| Juan Pablo Fuentes Valenzuela | Frontend y diseño UI/UX |
| Sebastián Méndez | Backend, base de datos e integraciones |

## Metodología

Scrum adaptado a un equipo de dos integrantes, con sprints semanales durante las 18 semanas del semestre: planificación semanal, revisión de avances y retrospectiva. Los artefactos (Product Vision, Product Backlog, Sprint Backlog, Definition of Done, retrospectivas y plan de pruebas) están en [Evidencias de documentación](Fase%202/Evidencias%20Proyecto/Evidencias%20de%20documentación/).

## Arquitectura

```mermaid
flowchart LR
    U["Navegador o celular"] -->|"HTTPS"| F["Frontend Next.js"]
    F -->|"/api REST + JWT"| B["Backend Spring Boot"]
    B -->|"JPA / Flyway"| D[("PostgreSQL")]
    F -->|"Mapas y lugares"| G["Google Maps"]
    B -->|"Crear y confirmar pago"| W["Transbank Webpay Plus"]
```

Arquitectura por capas: el frontend Next.js atiende al usuario y reenvía las llamadas `/api` al backend. El backend Spring Boot (controladores, servicios y repositorios) aplica permisos por rol, reglas de cupos, cotizaciones, contratos y pagos, y guarda todo en PostgreSQL. Cada servicio tiene su propio Dockerfile y se levantan juntos con Docker Compose. El modelo de datos está en [Base de datos](Fase%202/Evidencias%20Proyecto/Evidencias%20de%20sistema/Base%20de%20datos/).

## Estructura del repositorio

```
Fase 1/
  Evidencias Individuales/   1.1, 1.2 y 1.3 de cada integrante
  Evidencias Grupales/       Presentación idea de proyecto, 1.4 y 1.5
Fase 2/
  Evidencias Individuales/   2.1 de cada integrante
  Evidencias Grupales/       2.4, planilla de avance y 2.6
  Evidencias Proyecto/
    Presentación Proyecto.pptx
    Evidencias de documentación/
    Evidencias de sistema/
      Aplicación/            código fuente (frontend + backend)
      Base de datos/         migraciones, esquema y modelo ER
Fase 3/
  Evidencias Individuales/   3.1 de cada integrante
  Evidencias Grupales/       Presentación final del proyecto
```
