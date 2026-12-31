# Plan 010 — Direcciones de cuenta y configuración de tienda (`shop_specs`)

Desglose técnico de `spec.md` para `account-api`. Este plan define el diseño a implementar; está en español y respeta la arquitectura **Layered** de `AGENTS.md`, usando `/spring-boot-project-creator` (opción Layered) y `/spring-boot-layered-template` como complemento para `controller/`, `service/`, `repository/`, `model/`, `model/dto/`, `validation/`, `constants/`, `config/` y `exception/`. La implementación terminará con `/clean-code-guard` y `./mvnw verify`.

La spec final no tiene dudas abiertas ni marcadores pendientes: todas las decisiones de direcciones, configuración de tienda, lectura interna y eliminación del teléfono de la cuenta están resueltas e incorporadas. Este plan las implementa sin agregar comportamiento fuera de `spec.md`.

## Objetivo técnico

Agregar a `account-api` el CRUD de direcciones propias de la cuenta autenticada y la configuración de tienda modelada como UNA sola fila `shop_specs` por tienda. Cada tienda nace con una fila `shop_specs` (`contact_email` del dueño, `contact_method` `email` y `whatsapp_phone` `null`) y la migración siembra esa fila para las tiendas existentes. El vendedor consulta y actualiza solo los tres valores (`whatsappPhone`, `contactEmail`, `contactMethod`), sin alterar `id` ni `shopId`, con validaciones de email, método de contacto y WhatsApp. Se expone una lectura interna por cuenta dueña sin sesión para `fes-notifications-api`. Además, se elimina por completo `account.phone`: del registro manual, del modelo, del DTO, del validador, de la persistencia y de la base de datos; el WhatsApp ya no se precarga desde el teléfono de la cuenta.

`account-api` sigue siendo dueño de cuentas, direcciones, tienda y `shop_specs`; no envía mensajes de WhatsApp ni crea pedidos.

## Alineación con skills y reglas del proyecto

- **Layered + `spring-boot-layered-template`**: se conservan `controller/`, `service/`, `repository/`, `model/`, `model/dto/`, `config/` y `exception/`; se usan las extensiones ya existentes `validation/` (validadores reutilizables de direcciones, configuración de tienda y email), `constants/` (valores por defecto y contratados de `shop_specs`) y `model/dto/in`, `model/dto/request`, `model/dto/out`. No se crean paquetes nuevos ni un paquete por capacidad.
- **Dependency direction**: los controladores solo llaman a servicios y construyen respuestas HTTP; los servicios coordinan repositorios, validadores y entidades. `repository/` no se inyecta en controladores ni hay acceso a JPA desde el controlador.
- **Model Folder Rule**: las entidades JPA (`Address`, `ShopSpec`) viven directamente en `model/`; los DTOs HTTP en `model/dto/request/`, `model/dto/in/` y `model/dto/out/`; los enums, si hicieran falta, en `model/enums/`.
- **Nombres de DTO**: los requests terminan en `Request`, los comandos internos en `Details` y las respuestas en `Response`; los `*Details` y `*Response` exponen fábrica estática `from(...)` y se usan en los sitios de construcción.
- **Boilerplate**: Lombok `@Getter` en entidades; sin setters manuales; las mutaciones de dominio se expresan con métodos de la entidad.
- **`AGENTS.md`**: Java 25 / Spring Boot 4.1, paquete `com.friendlyeshop.account`, identificadores y documentación técnica en inglés, mensajes visibles en español, Checkstyle (4 espacios, 120 columnas, imports explícitos), `/accounts` conservado, RabbitMQ conservado (sin Kafka), sin secretos ni manifiestos.
- **`clean-code-guard`** al finalizar y `./mvnw verify` (Checkstyle + tests + JaCoCo ≥ 80 %).
- **Migraciones**: nueva migración Flyway `V10__addresses_shop_specs_and_drop_phone.sql`; no se editan `V1` a `V9`. Hibernate sigue con `ddl-auto: validate`.

## Estado actual relevante

- Spring Boot 4.1.3 / Java 25; dependencias Web, JPA, Validation, Flyway, Testcontainers, Spring Security, Session y RabbitMQ ya presentes en `pom.xml`. No se requieren dependencias nuevas.
- Entidades actuales: `model/Account` (`accounts`: `id`, `google_sub` nullable único, `email` único, `first_name`, `last_name`, `phone`, `email_verified`, `password_hash`, `role`, timestamps), `model/AccountToken`, `model/EmailOutbox`, `model/Shop` (`shops`: `id`, `account_id` único, `public_id`, `slug`, `name`, `description`, `logo_object_key`, timestamps) y `model/ShopTheme`.
- Migraciones existentes: `V1` a `V9`. La última es `V9__spring_session.sql`. La próxima es `V10`.
- `Account.phone` existe desde `V8__manual_accounts_and_tokens.sql` y se usa en `Account`, `AccountDataValidator`, `RegisterRequest`, `RegistrationService` y tests (`AccountTest`, `AccountDataValidatorTest`, `RegistrationServiceTest`, `RegistrationControllerTest`, `ManualAccountAcceptanceTest`, `ManualAccountMigrationTest`). No aparece en `AccountUserDetails`, `SessionResponse` ni `SessionController`, pero las pruebas deben confirmar que la sesión y las respuestas no lo exponen.
- `ShopService.saveOwnShop` crea la tienda con `Shop.open` cuando la cuenta no tiene y la actualiza si existe; `Shop.open` genera el `id` antes de guardar y `Shop.accountId` es único. `ShopRepository.findByAccountId` y `AccountRepository.findById` ya existen. La creación de tienda es el punto donde debe crearse la fila `shop_specs`.
- `ApiPathConfig` prefija todo `controller/` con `/accounts`. `SecurityConfig` exige autenticación para `/accounts/**` salvo una lista de `permitAll`; `GET /accounts/shops/**` ya es público y debe añadirse `GET /accounts/shop-specs/by-account/**`.
- `GlobalExceptionHandler` devuelve `ErrorResponse = { "error", "message" }` en español. `ShopNotFoundException` ya mapea 404 con códigos `SHOP_NOT_FOUND`, `ACCOUNT_NOT_FOUND` y `LOGO_NOT_FOUND`. Existen `InvalidAccountRequestException`, `InvalidShopRequestException` y `NotAuthenticatedException`.
- Tests existentes: JUnit 5, Mockito, MockMvc, `@SpringBootTest` y Testcontainers PostgreSQL; `ShopMigrationTest` y `ManualAccountMigrationTest` son el patrón para probar migraciones desde versiones anteriores.

## Tabla de decisiones

| Decisión | Motivo | RF |
|---|---|---|
| Migración `V10`: crear `addresses`, crear `shop_specs` con una columna por valor configurable y `UNIQUE (shop_id)`, sembrar una fila por tienda existente y eliminar `accounts.phone`. | Añade persistencia nueva, preserva datos existentes y elimina el teléfono de la cuenta sin editar migraciones aplicadas. | RF-1, RF-41, RF-68, RF-69, RF-70 |
| `addresses` con `id`, `account_id` FK, `label` nullable, `street`, `number`, `locality`, `postal_code`, `province`, `created_at`, `updated_at` e índice por `account_id` y `created_at DESC`. | Soporta direcciones propias, orden por creación descendente y validaciones de longitud. | RF-5 a RF-25, RF-68 |
| `Address` con fábricas `open(accountId, details, now)` y `replace(details, now)`; nunca cambia `accountId`. | Garantiza dueño inmutable y reemplazo completo en edición. | RF-11, RF-18, RF-19, RF-21, RF-22 |
| `AddressRepository.findByAccountIdOrderByCreatedAtDesc(accountId)` y `findByIdAndAccountId(id, accountId)`. | Lista solo propias ordenadas y busca direcciones propias sin filtrar datos ajenos. | RF-6, RF-7, RF-25, RF-27, RF-29 |
| Dirección inexistente o ajena en `PUT`/`DELETE` lanza `AddressNotFoundException` mapeada a 404 `ADDRESS_NOT_FOUND` en ambos casos. | Contrato determinístico sin revelar si la dirección existe en otra cuenta. | RF-27 |
| `AddressDataValidator` recorta espacios exteriores y valida: `label` opcional máx 80 (vacío → `null`), `street` obligatorio máx 120, `number` obligatorio máx 20, `locality` obligatorio máx 120, `postalCode` obligatorio 3–10, `province` obligatorio máx 120; inválido → 400. | Aplica exactamente las reglas acordadas antes de guardar o editar. | RF-10, RF-12 a RF-17, RF-23, RF-28 |
| Entidad `ShopSpec` con exactamente los campos `id`, `shopId`, `whatsappPhone` (nullable), `contactEmail` (no nulo) y `contactMethod` (no nulo, default `email`, enum `email`/`whatsapp`); sin `label`, `value`, `type`, `description`, `extras` ni metadatos ni timestamps. | Cumple la fila única horizontal por tienda; etiquetas, inputs, ayudas y opciones viven en el frontend. | RF-30 a RF-35, RF-60 |
| `ShopSpecSeeder` crea una sola fila al crear tienda con `contactEmail` = email del dueño, `contactMethod` = `email`, `whatsappPhone` = `null`. Se invoca solo en creación dentro de la transacción de `ShopService.saveOwnShop`. | Garantiza la fila por defecto en tiendas nuevas y datos atómicos. | RF-37, RF-38, RF-40 |
| Migración `V10` inserta una fila `shop_specs` por cada tienda existente usando `accounts.email` de la cuenta dueña vía `shops.account_id`, con `contact_method='email'` y `whatsapp_phone=NULL`. | Las tiendas previas quedan configuradas sin acción manual. | RF-41, RF-70 |
| `GET /accounts/shop-specs` y `PUT /accounts/shop-specs` resuelven tienda por `accountId` autenticado; sin tienda → 404 `SHOP_NOT_FOUND` (`ShopNotFoundException.ownShopMissing()`). | Define el contrato sin tienda y evita exponer datos ajenos. | RF-42, RF-43, RF-44, RF-51 |
| `GET /accounts/shop-specs` devuelve un único `ShopSpecResponse` `{id, shopId, whatsappPhone, contactEmail, contactMethod}`; `PUT` recibe un `ShopSpecUpdateRequest` `{whatsappPhone, contactEmail, contactMethod}`, actualiza solo esos tres valores de la fila propia y devuelve el mismo objeto actualizado. | Contrato de objeto único y solo edición de los tres valores. | RF-43, RF-46, RF-47, RF-49, RF-50 |
| `PUT /accounts/shop-specs` valida todo antes de mutar: `contactEmail` obligatorio con formato de email; `contactMethod` obligatorio `email` o `whatsapp`; `whatsappPhone` `null`/vacío o E.164 `^\+[1-9][0-9]{7,14}$`; inválido → 400 sin cambios. | Validación atómica y determinística del objeto único. | RF-52 a RF-58 |
| `GET /accounts/shop-specs/by-account/{accountId}` es público en `SecurityConfig`, no abre sesión y no modifica datos; cuenta inexistente → 404 `ACCOUNT_NOT_FOUND`; cuenta sin tienda o tienda sin fila → 404 `SHOP_NOT_FOUND`. | Lectura interna para `fes-notifications-api` con respuestas 404 claras. | RF-62 a RF-67 |
| Eliminar `Account.phone` de modelo, `AccountDataValidator`, `RegisterRequest`, `RegistrationService`, DTOs/sesión/respuestas y base vía `V10`; actualizar tests que lo referencian. | Deja de existir el teléfono de cuenta en todos sus usos y el WhatsApp no se precarga desde él. | RF-1 a RF-4, RF-69, RF-71 |
| Nuevas excepciones `AddressNotFoundException`, `InvalidAddressRequestException`, `InvalidShopSpecRequestException`; nueva fábrica `ShopNotFoundException.shopSpecsMissing()`; mapeos en `GlobalExceptionHandler`. | Mantiene `ErrorResponse` y códigos del proyecto coherentes con 400/404. | RF-27, RF-28, RF-44, RF-51, RF-53, RF-55, RF-57, RF-65, RF-66 |
| `constants/ShopSpecDefaults` centraliza valores de dominio `email`/`whatsapp`, default `email` y patrón E.164; la migración replica los mismos literales. | Evita divergencia entre seeder Java y siembra SQL. | RF-33, RF-38, RF-41, RF-52 a RF-58 |
| `ShopSpecDataValidator` reutiliza el criterio de formato de email de `EmailNormalizer` sin normalizar el valor; WhatsApp y método de contacto validan valores exactos. | Comparte regla de email sin alterar el valor guardado del vendedor. | RF-52 a RF-58 |
| No se crean `mapper/` ni interfaces de repositorio propias; las conversiones simples usan fábricas estáticas de DTOs. | Mantiene el mínimo cambio y la simplicidad. | Todos |

## Estructura objetivo (Layered)

```
com.friendlyeshop.account
  controller/
    AddressController                  (GET/POST /addresses, PUT/DELETE /addresses/{addressId})
    ShopSpecController                 (GET/PUT /shop-specs, GET /shop-specs/by-account/{accountId})
    ShopController, PublicShopController, RegistrationController (sin cambios de ruta)
  service/
    AddressService                     (CRUD de direcciones propias, orden y 404 ADDRESS_NOT_FOUND)
    ShopSpecService                    (GET/PUT propias, lectura por cuenta, validaciones y 404)
    ShopSpecSeeder                     (fila única inicial para tienda nueva)
    ShopService                        (modificado: siembra shop_specs solo al crear tienda)
    RegistrationService                (modificado: sin teléfono de cuenta)
  repository/
    AddressRepository                  (nueva interfaz JPA)
    ShopSpecRepository                 (nueva interfaz JPA)
    ShopRepository, AccountRepository  (reutilizados)
  model/
    Address                            (nueva entidad JPA)
    ShopSpec                           (nueva entidad JPA horizontal)
    Account                            (modificado: se elimina phone)
    Shop, ShopTheme, AccountToken, EmailOutbox (sin cambios)
    dto/
      request/
        AddressRequest
        ShopSpecUpdateRequest
        RegisterRequest                (modificado: se elimina phone)
      in/
        AddressDetails
        ShopSpecDetails
      out/
        AddressResponse
        ShopSpecResponse
  validation/
    AddressDataValidator               (trim, obligatoriedad y longitudes de dirección)
    ShopSpecDataValidator              (WhatsApp, email y método de contacto)
    AccountDataValidator               (modificado: sin teléfono)
    EmailNormalizer                    (extendido con verificación de formato reutilizable)
  constants/
    ShopSpecDefaults                   (contact methods, default email, patrón E.164)
  config/
    SecurityConfig                     (modificado: GET by-account público)
  exception/
    AddressNotFoundException
    InvalidAddressRequestException
    InvalidShopSpecRequestException
    ShopNotFoundException              (modificado: nueva fábrica shopSpecsMissing)
    GlobalExceptionHandler             (modificado: nuevos mapeos 400/404)
  src/main/resources/db/migration/
    V10__addresses_shop_specs_and_drop_phone.sql
```

No se agregan paquetes nuevos. Las conversiones entre request/details/response se resuelven con fábricas estáticas `from(...)` y los métodos de dominio de las entidades.

## Migración `V10__addresses_shop_specs_and_drop_phone.sql`

Contenido y orden previstos:

```sql
CREATE TABLE addresses (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES accounts (id),
    label VARCHAR(80),
    street VARCHAR(120) NOT NULL,
    number VARCHAR(20) NOT NULL,
    locality VARCHAR(120) NOT NULL,
    postal_code VARCHAR(10) NOT NULL,
    province VARCHAR(120) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX addresses_account_created_idx ON addresses (account_id, created_at DESC);

CREATE TABLE shop_specs (
    id UUID PRIMARY KEY,
    shop_id UUID NOT NULL UNIQUE REFERENCES shops (id),
    whatsapp_phone VARCHAR(20),
    contact_email VARCHAR(320) NOT NULL,
    contact_method VARCHAR(20) NOT NULL DEFAULT 'email'
);
CREATE INDEX shop_specs_shop_id_idx ON shop_specs (shop_id);

INSERT INTO shop_specs (id, shop_id, whatsapp_phone, contact_email, contact_method)
SELECT gen_random_uuid(), s.id, NULL, a.email, 'email'
FROM shops s
JOIN accounts a ON a.id = s.account_id;

ALTER TABLE accounts DROP COLUMN phone;
```

Notas de migración:

- `shop_specs` tiene exactamente cinco columnas (`id`, `shop_id`, `whatsapp_phone`, `contact_email`, `contact_method`), una fila por tienda y ninguna columna de etiquetas, tipos, descripciones, opciones ni auditoría.
- `shop_id` es `UNIQUE` y referencia `shops (id)`; `contact_email` y `contact_method` son `NOT NULL`; `contact_method` tiene `DEFAULT 'email'` y solo admite `email` o `whatsapp` (validado en la aplicación).
- `whatsapp_phone` es nullable; vacío o `NULL` significa canal WhatsApp desactivado.
- Se usa `gen_random_uuid()` de PostgreSQL 16 (disponible en Testcontainers y producción); no se edita ninguna migración anterior.
- La siembra inserta una fila por cada tienda existente con el email de su cuenta dueña, método `email` y WhatsApp `NULL`.
- La eliminación de `accounts.phone` es intencional y definitiva; los demás datos de cuentas, sesiones y tiendas se conservan.

## Contrato HTTP y JSON

Prefijo automático de `ApiPathConfig`: `/accounts`. Los cuerpos usan JSON (`application/json`) y los errores `ErrorResponse = { "error": "<código>", "message": "<mensaje en español>" }`.

| Método | Ruta | Sesión | Entrada | Éxito | Errores | RF |
|---|---|---|---|---|---|---|
| `GET` | `/accounts/addresses` | `fes_session` | — | `200` `AddressResponse[]` ordenadas por creación descendente | `401 AUTH_REQUIRED` | RF-5 a RF-9 |
| `POST` | `/accounts/addresses` | `fes_session` | `AddressRequest` | `201` `AddressResponse` | `400 VALIDATION_ERROR`; `401 AUTH_REQUIRED` | RF-10 a RF-20, RF-26 |
| `PUT` | `/accounts/addresses/{addressId}` | `fes_session` | `AddressRequest` | `200` `AddressResponse` | `400 VALIDATION_ERROR`; `401 AUTH_REQUIRED`; `404 ADDRESS_NOT_FOUND` | RF-21 a RF-23, RF-26 a RF-29 |
| `DELETE` | `/accounts/addresses/{addressId}` | `fes_session` | — | `204` | `401 AUTH_REQUIRED`; `404 ADDRESS_NOT_FOUND` | RF-24 a RF-27, RF-29 |
| `GET` | `/accounts/shop-specs` | `fes_session` | — | `200` `ShopSpecResponse` (objeto único) | `401 AUTH_REQUIRED`; `404 SHOP_NOT_FOUND` | RF-42 a RF-45 |
| `PUT` | `/accounts/shop-specs` | `fes_session` | `ShopSpecUpdateRequest` (objeto único) | `200` `ShopSpecResponse` actualizado | `400 VALIDATION_ERROR`; `401 AUTH_REQUIRED`; `404 SHOP_NOT_FOUND` | RF-46 a RF-59 |
| `GET` | `/accounts/shop-specs/by-account/{accountId}` | pública sin sesión | — | `200` `ShopSpecResponse` (objeto único) | `404 ACCOUNT_NOT_FOUND`; `404 SHOP_NOT_FOUND` | RF-62 a RF-67 |
| `POST` | `/accounts/register` | pública | `RegisterRequest` sin `phone` | Sin cambio de contrato salvo ausencia de `phone` | Sin cambio | RF-1 a RF-4, RF-71 |

Formas JSON:

```json
// AddressRequest
{ "label": "Casa", "street": "Av. Siempre Viva", "number": "742",
  "locality": "Springfield", "postalCode": "1234", "province": "Buenos Aires" }

// AddressResponse
{ "id": "uuid", "label": "Casa", "street": "Av. Siempre Viva", "number": "742",
  "locality": "Springfield", "postalCode": "1234", "province": "Buenos Aires" }

// ShopSpecUpdateRequest
{ "whatsappPhone": "+5491123456789",
  "contactEmail": "owner@example.com",
  "contactMethod": "whatsapp" }

// ShopSpecResponse
{ "id": "uuid",
  "shopId": "uuid",
  "whatsappPhone": null,
  "contactEmail": "owner@example.com",
  "contactMethod": "email" }
```

Códigos de error nuevos/reutilizados:

| Situación | HTTP | `error` | `message` |
|---|---|---|---|
| Validación de dirección o de `shop_specs` inválida | `400` | `VALIDATION_ERROR` | Mensaje en español del validador |
| Dirección inexistente o de otra cuenta en `PUT`/`DELETE` | `404` | `ADDRESS_NOT_FOUND` | `La dirección no existe.` |
| Cuenta autenticada sin tienda en `GET`/`PUT /shop-specs` | `404` | `SHOP_NOT_FOUND` | `Todavía no configuraste tu tienda.` |
| Cuenta inexistente en lectura interna | `404` | `ACCOUNT_NOT_FOUND` | `La cuenta indicada no existe.` |
| Cuenta sin tienda o tienda sin `shop_specs` en lectura interna | `404` | `SHOP_NOT_FOUND` | `La tienda indicada no tiene configuración.` |
| Sin sesión en endpoints protegidos | `401` | `AUTH_REQUIRED` | Mensaje existente del proyecto |

## Reglas de validación

### Direcciones (`AddressDataValidator`)

1. Recortar espacios exteriores (`String.strip()`) de `label`, `street`, `number`, `locality`, `postalCode` y `province` antes de validar.
2. `label`: opcional; si es `null` o queda vacío tras recortar, se guarda como `null`; si no, máximo 80 caracteres.
3. Obligatorios tras recortar: `street` (1–120), `number` (1–20), `locality` (1–120), `postalCode` (3–10), `province` (1–120). Ausente, vacío o fuera de rango → `InvalidAddressRequestException` (400 `VALIDATION_ERROR`).
4. El validador devuelve un `AddressDetails` normalizado que usan tanto `POST` como `PUT`; `PUT` es reemplazo completo y `label` ausente/`null` limpia la etiqueta.

### `shop_specs` (`ShopSpecDataValidator`)

1. Solo se validan y actualizan `whatsappPhone`, `contactEmail` y `contactMethod`; `id` se toma de la fila propia existente y `shopId` de la tienda propia, sin aceptar cambios del vendedor.
2. `contactEmail`: obligatorio con formato de email válido (misma regla de `EmailNormalizer`: hasta 320 caracteres, un `@`, dominio con punto y sin espacios), sin normalizar el valor guardado.
3. `contactMethod`: obligatorio, exactamente `email` o `whatsapp`; por defecto `email` al crear la fila.
4. `whatsappPhone`: opcional; `null` o cadena vacía se acepta y desactiva envíos; si está presente, debe cumplir E.164 `^\+[1-9][0-9]{7,14}$` (signo `+` seguido de 8 a 15 dígitos).
5. Cualquier incumplimiento lanza `InvalidShopSpecRequestException` (400 `VALIDATION_ERROR`) y la operación no persiste ningún cambio.
6. `PUT` recibe siempre el objeto único; no hay listas de filas, actualizaciones por `id` ni lotes.

## Seguridad y autorización

- `SecurityConfig`: agregar `"/accounts/shop-specs/by-account/**"` al matcher `permitAll` de `GET` junto a `/accounts/shops/**`. El resto de `/accounts/**` sigue autenticado.
- Los controladores de direcciones y de `shop-specs` propios obtienen el `accountId` de `@AuthenticationPrincipal AccountUserDetails` y lanzan `NotAuthenticatedException` si falta, igual que `ShopController`.
- Toda búsqueda de dirección propia usa `id + accountId`; toda búsqueda de `shop_specs` propia parte de `shopRepository.findByAccountId(accountId)` y luego `shopSpecRepository.findByShopId(shopId)`.
- La lectura interna no lee cookies ni abre sesión; solo consulta y devuelve el objeto o 404.

## Seeder y creación de tienda

- `ShopSpecSeeder.seedForShop(UUID shopId, String ownerEmail)` crea y guarda con `ShopSpecRepository` una única `ShopSpec`:
  - `shopId` = tienda creada, `whatsappPhone` = `null`, `contactEmail` = `ownerEmail`, `contactMethod` = `email`.
- Los literales de dominio (`email`, `whatsapp`, default `email`) viven en `constants/ShopSpecDefaults` y coinciden exactamente con los de `V10`.
- `ShopService.saveOwnShop`: detectar si la cuenta ya tenía tienda; si no, crear y guardar la tienda, obtener el email de la cuenta dueña con `AccountRepository.findById(accountId)` y ejecutar `shopSpecSeeder.seedForShop(savedShop.getId(), ownerEmail)` dentro de la misma transacción; si ya existía, solo actualizar sin resembrar.
- Un fallo al sembrar revierte la creación de la tienda (transacción). No se siembra en `GET` ni en `PUT /shop-specs`.

## Eliminación del teléfono de la cuenta

Cambios concretos en código de producción:

- `model/Account`: eliminar campo `phone`, columna asociada y parámetro de `openManual`; actualizar sus usos y pruebas.
- `validation/AccountDataValidator`: eliminar regla, patrón, constante y mensaje de teléfono; `validate(email, firstName, lastName)` devuelve `AccountData(email, firstName, lastName)`.
- `model/dto/request/RegisterRequest`: eliminar `phone` del contrato de registro manual.
- `service/RegistrationService`: dejar de pasar teléfono al validador y a `Account.openManual`.
- `AccountUserDetails`, `SessionResponse`, `SessionController`: no contienen teléfono; verificar con pruebas que la sesión y las respuestas no exponen ni aceptan ese campo.
- `V10__addresses_shop_specs_and_drop_phone.sql`: `ALTER TABLE accounts DROP COLUMN phone;`.
- `ShopSpecSeeder`: nunca usa `account.phone`; el email de contacto se precarga con `account.email` y el WhatsApp nace vacío.
- Actualizar pruebas que mencionan `phone`: `AccountTest`, `AccountDataValidatorTest`, `RegistrationServiceTest`, `RegistrationControllerTest`, `ManualAccountAcceptanceTest` y `ManualAccountMigrationTest` (ahora debe verificar que la columna ya no existe tras `V10`).

## Manejo de errores

- `AddressNotFoundException` con código `ADDRESS_NOT_FOUND` y mensaje `La dirección no existe.`; `GlobalExceptionHandler` responde 404.
- `InvalidAddressRequestException` y `InvalidShopSpecRequestException`; `GlobalExceptionHandler` responde 400 con código `VALIDATION_ERROR`.
- Reutilizar `ShopNotFoundException`:
  - `ownShopMissing()` para `GET`/`PUT /accounts/shop-specs` sin tienda (404 `SHOP_NOT_FOUND`).
  - `accountMissing()` para `by-account` con cuenta inexistente (404 `ACCOUNT_NOT_FOUND`).
  - Nueva fábrica `shopSpecsMissing()` para `by-account` con cuenta sin tienda o tienda sin fila `shop_specs` (404 `SHOP_NOT_FOUND`).
- Conservar sin cambios los mapeos existentes de sesión, registro, tienda y Actuator.

## Estrategia de pruebas

- **Validadores**: `AddressDataValidatorTest` (trim, `label` vacío → `null`, límites 80/81, 120/121, 20/21, `postalCode` 2/3/10/11, obligatorios faltantes); `ShopSpecDataValidatorTest` (WhatsApp `null`/vacío, `+` con 8 y 15 dígitos aceptados, 7 y 16 dígitos o sin `+` rechazados; `contactEmail` válido/inválido/ausente; `contactMethod` `whatsapp`/`email`/otro).
- **Modelos y repositorios (Testcontainers)**: `AddressTest` y `AddressRepositoryTest` (orden por creación descendente, búsqueda por `id` y `accountId`, FK de cuenta); `ShopSpecTest` y `ShopSpecRepositoryTest` (fila única por tienda con `shopId` único, valores nulos de `whatsappPhone`, búsqueda por `shopId`); `V10MigrationTest` (migrar hasta `V9`, insertar cuentas y tiendas, migrar al último: exactamente 5 columnas en `shop_specs`, una fila por tienda con email del dueño, `contact_method='email'` y `whatsapp_phone` nulo, `phone` ausente en `accounts` y demás datos conservados).
- **Servicios**: `AddressServiceTest` (lista propia ordenada sin máximo, creación, edición con reemplazo total y `label` nulo, borrado, 404 `ADDRESS_NOT_FOUND` para ajena/inexistente); `ShopSpecServiceTest` (GET/PUT propios de objeto único, 404 sin tienda, solo cambia los tres valores, `id`/`shopId` inmutables, validaciones de email/método/WhatsApp, lectura `by-account` con 404 para cuenta inexistente y sin tienda/`shop_specs`, sin mutaciones); `ShopSpecSeederTest` (una fila exacta); `ShopServiceTest` actualizado (siembra al crear tienda, no al actualizar, rollback si falla el seeder); `RegistrationServiceTest` actualizado sin teléfono.
- **Controladores (MockMvc)**: `AddressControllerTest` (201/200/204, 400, 401, 404 `ADDRESS_NOT_FOUND`); `ShopSpecControllerTest` (objeto único y guardado con forma JSON esperada, 400, 401, 404 sin tienda, `by-account` público sin sesión y 404s); `RegistrationControllerTest` actualizado sin `phone`; `SecurityIntegrationTest` actualizado para permitir solo `GET /shop-specs/by-account/**` sin sesión.
- **Aceptación**: `AddressesShopSpecsAcceptanceTest` con Testcontainers y HTTP real: flujo completo de direcciones entre dos cuentas y flujo completo de tienda nueva con fila `shop_specs` sembrada, edición de los tres valores, validaciones, lectura interna y 404s; `ManualAccountAcceptanceTest` actualizado sin teléfono.
- **Mapeos de error**: actualizar `AccountExceptionHandlerTest`/`ShopExceptionHandlerTest` o añadir caso para `AddressNotFoundException` y las validaciones nuevas.
- **Cierre**: `./mvnw verify` con Checkstyle y JaCoCo ≥ 80 %, más `/clean-code-guard`.

## Riesgos y notas de implementación

- El mapeo de `contactMethod` (`email`/`whatsapp`) debe comprobarse con `ddl-auto: validate` en Testcontainers; si Hibernate exige otro tipo de columna, ajustar sin cambiar las cinco columnas ni el contrato JSON.
- El `contactEmail` sembrado puede ser editado por el vendedor; no se re-sincroniza con `account.email` después.
- `PUT /accounts/shop-specs` siempre actualiza la única fila de la tienda propia; no existe actualización por filas ni listas.
- La eliminación de `account.phone` romperá compilación y pruebas existentes hasta actualizar todos los puntos listados; el plan las incluye para no omitir referencias.
- No se toca infraestructura, manifiestos, secretos ni migraciones ya aplicadas.
