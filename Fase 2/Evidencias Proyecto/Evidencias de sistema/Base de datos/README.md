# Evidencia de sistema · Base de datos

FurgonApp usa **PostgreSQL** en el servidor y **H2 (modo PostgreSQL)** en el computador local. El esquema se crea solo al iniciar el backend mediante **migraciones Flyway** (V1 a V5).

| Archivo | Contenido |
|---|---|
| [migraciones/](migraciones/) | Las 5 migraciones Flyway, en el orden en que se aplican |
| [esquema-completo.sql](esquema-completo.sql) | Las 5 migraciones unidas en un solo script |
| [GUIA_BASE_DE_DATOS.md](GUIA_BASE_DE_DATOS.md) | Cómo usar PostgreSQL, migrar desde H2 y hacer respaldos |
| [modelo-er.png](modelo-er.png) | Modelo entidad-relación como imagen |

| Migración | Qué hace |
|---|---|
| V1 | Esquema inicial: 12 tablas (usuarios, furgonistas, vehículos, cobertura, colegios, documentos, cotizaciones, contratos, notificaciones) |
| V2 | Normaliza el correo y lo hace único |
| V3 | Ubicación (latitud/longitud) de los colegios |
| V4 | Territorio dibujado del furgonista y punto de recogida de la cotización |
| V5 | Pagos con Webpay Plus, comisión de la plataforma y datos bancarios del furgonista |

## Modelo entidad-relación

```mermaid
erDiagram
    app_user ||--o| driver_profile : "es furgonista"
    app_user ||--o| institution : "administra colegio"
    app_user ||--o{ guardian_institution : "apoderado sigue"
    institution ||--o{ guardian_institution : ""
    driver_profile ||--o| vehicle : "tiene"
    driver_profile ||--o{ coverage_area : "cubre comunas"
    driver_profile ||--o{ driver_territory_point : "territorio"
    driver_profile ||--o{ driver_institution : "atiende"
    institution ||--o{ driver_institution : ""
    driver_profile ||--o{ driver_document : "sube"
    app_user ||--o{ media_asset : "sube"
    app_user ||--o{ quote : "apoderado solicita"
    driver_profile ||--o{ quote : "recibe"
    institution ||--o{ quote : "destino"
    quote ||--o| transport_contract : "aceptada genera"
    vehicle ||--o{ transport_contract : "ocupa cupo"
    transport_contract ||--o{ payment : "se paga mes a mes"
    app_user ||--o{ notification : "recibe"
    quote ||--o{ notification : "origina"

    app_user {
        uuid id PK
        varchar email UK
        varchar password_hash
        varchar role "ADMIN, FURGONISTA, APODERADO, COLEGIO"
        varchar first_name
        varchar last_name
        varchar rut
        boolean active
    }
    driver_profile {
        uuid id PK
        uuid user_id FK
        varchar status "INCOMPLETO a APROBADO"
        varchar payout_bank
        varchar payout_account_number
    }
    vehicle {
        uuid id PK
        uuid driver_id FK
        varchar plate UK
        int capacity "1 a 60 cupos"
    }
    coverage_area {
        uuid id PK
        uuid driver_id FK
        varchar commune
    }
    driver_territory_point {
        uuid driver_id PK
        int point_order PK
        double latitude
        double longitude
    }
    institution {
        uuid id PK
        uuid owner_id FK
        varchar name
        varchar rbd
        varchar commune
    }
    driver_institution {
        uuid id PK
        uuid driver_id FK
        uuid institution_id FK
    }
    guardian_institution {
        uuid id PK
        uuid guardian_id FK
        uuid institution_id FK
    }
    driver_document {
        uuid id PK
        uuid driver_id FK
        varchar type "LICENCIA, ANTECEDENTES..."
        varchar status
        bytea content
    }
    media_asset {
        uuid id PK
        uuid owner_id FK
        bytea content
    }
    quote {
        uuid id PK
        uuid guardian_id FK
        uuid driver_id FK
        uuid institution_id FK
        numeric suggested_price
        numeric offered_price
        varchar status
    }
    transport_contract {
        uuid id PK
        uuid quote_id FK
        uuid vehicle_id FK
        numeric monthly_price
        varchar status "ACTIVO, CANCELADO"
    }
    payment {
        uuid id PK
        uuid contract_id FK
        varchar period "AAAA-MM"
        numeric amount
        numeric commission_amount
        numeric driver_amount
        varchar status
        varchar buy_order UK
        varchar payout_status
    }
    notification {
        uuid id PK
        uuid user_id FK
        uuid quote_id FK
        varchar title
        boolean read
    }
```

## Reglas que cuida la base de datos

- Un correo por cuenta (`email` único) y una patente por vehículo (`plate` única).
- Un contrato por cotización aceptada (`quote_id` único).
- Un mes de un contrato se paga una sola vez (índice único `contract_id + period`).
- La comisión más el monto del furgonista siempre suman el total pagado (`CHECK`).
- Roles, estados y tipos de documento solo aceptan valores válidos (`CHECK`).

No se incluyen respaldos ni datos reales: la base de demostración se crea con datos ficticios al iniciar la aplicación.
