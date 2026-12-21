# Plan 004 — Slug y public_id de tienda

Desglose técnico de `spec.md` para `account-api`. Este plan define el diseño a implementar; no incluye código ni tests. Está en español y respeta la arquitectura **Layered** de `AGENTS.md`, usando `/spring-boot-project-creator` (opción Layered) y `/spring-boot-layered-template` como complemento para `validation/`, `repository/`, `service/`, `controller/` y `model/dto/`. La implementación terminará con `/clean-code-guard` y `./mvnw verify`.

La spec no tiene dudas abiertas: todas las reglas de `slug`, `publicId`, resolución pública y backfill están definidas en `spec.md` y se implementan aquí sin marcadores pendientes.

## Objetivo técnico

Agregar a la tienda una identidad pública compuesta por un `publicId` opaco de 4 caracteres base62 único e inmutable y un `slug` legible, autogenerado desde el nombre o provisto por el vendedor, editable y no único. La tienda pública se resolverá por el `publicId` contenido en los últimos 4 caracteres del segmento `{shopSlug}` de `GET /accounts/shops/{shopSlug}`, ignorando el slug recibido y devolviendo el slug vigente. Se agrega también `GET /accounts/shops/by-account/{sellerAccountId}` para el storefront global, se amplían los contratos de tienda propia y pública y se mantiene intacto `GET /accounts/shops/{sellerAccountId}/image`.

La migración `V6` incorpora ambas columnas a `shops`, hace backfill de las tiendas existentes y deja `public_id` único y no nulo. Los enlaces basados en UUID de la tienda dejan de resolver y responden 404.

## Alineación con skills y reglas del proyecto

- **Layered + `spring-boot-layered-template`**: se conservan `controller/`, `service/`, `repository/`, `model/`, `model/dto/`, `config/` y `exception/`; se agrega `validation/` para reglas reutilizables de slug. No se crean paquetes por capacidad ni un paquete `shop/`.
- **Dependency direction**: los controladores solo llaman a `service/`; el servicio accede a `repository/` y a las reglas de slug/publicId. `model/` contiene solo entidades JPA; los requests, comandos y responses viven en `model/dto/request/`, `model/dto/in/` y `model/dto/out/`.
- **DTOs**: los records de `model/dto/in` terminan en `Details`, los de `out` en `Response` y los de `request` en `Request`; cada `*Response` y `*Details` tiene fábrica estática `from(...)`.
- **`AGENTS.md`**: Java 25 y Spring Boot 4.1, paquete `com.friendlyeshop.account`, identificadores y documentación técnica en inglés, mensajes visibles en español, Checkstyle (4 espacios, 120 columnas, imports explícitos), `/accounts` conservado, RabbitMQ conservado, sin Kafka, sin secretos ni manifiestos.
- **`clean-code-guard`** al finalizar y `./mvnw verify` (Checkstyle + tests + JaCoCo ≥ 80 %).

## Estado actual relevante

- `model/Shop` (`shops`) ya tiene `id`, `accountId`, `name`, `description`, `logoObjectKey`, fechas y relación 1:1 con `ShopTheme`.
- `ShopResponse` actual expone `name`, `description`, `theme` y `logoUrl`, compartido por tienda propia y pública.
- `ShopController` expone `GET /shop` y `PUT /shop` multipart; `PublicShopController` expone `GET /shops/{accountId}` y `GET /shops/{accountId}/image` con UUID.
- `ShopService` resuelve sesión, upsert de tienda, logo, tienda pública por cuenta e imagen. `ShopRepository` solo tiene `findByAccountId`.
- Migraciones existentes: `V1` a `V5`, con `shops` creada en `V3`, descripción expandida en `V4`, temas normalizados y `logo_object_key` agregado en `V5`. Hibernate usa `ddl-auto: validate`; no se editan migraciones aplicadas.
- `ApiPathConfig` prefija con `/accounts` los controladores de `controller/`. `SessionService.read(UUID)` resuelve la cuenta autenticada.
- `ShopRequest` ya valida nombre, descripción, cinco colores y logo; `InvalidShopRequestException` e `InvalidShopImageException` se mapean a `400 VALIDATION_ERROR`.
- Existen tests JUnit 5, Mockito, MockMvc, `@SpringBootTest` y Testcontainers PostgreSQL.

## Tabla de decisiones

| Decisión | Motivo | RF |
|---|---|---|
| Agregar `slug` y `publicId` a la entidad y tabla `shops` existentes. | La tienda ya es única por cuenta y la identidad pública pertenece al mismo agregado. | RF-1, RF-16, RF-17 |
| `publicId` de 4 caracteres base62, `VARCHAR(4)` no nulo y único global. | Cumple el formato, longitud y unicidad exigidos. | RF-1, RF-30 |
| Generación de `publicId` con `SecureRandom` en el servicio, consultando `existsByPublicId` y reintentando ante colisión; restricción única en base como garantía final. | Cumple el reintento ante colisión y evita duplicados concurrentes. | RF-1, RF-2 |
| El `publicId` solo se asigna al crear; la entidad no expone mutación de `publicId`. | Hace estructuralmente inmutable el identificador. | RF-3, RF-4 |
| En creación se ignora cualquier `publicId` recibido del cliente; en actualización se conserva el vigente si se omite o coincide, y se rechaza `400` si difiere. | Cumple la inmutabilidad y el contrato de aceptar el campo en el guardado. | RF-3, RF-5, RF-6 |
| `slug` `VARCHAR(80)` no nulo y sin restricción única. | El `publicId` diferencia tiendas y dos tiendas pueden compartir slug. | RF-10, RF-15, RF-31 |
| Normalización del slug desde el nombre con eliminación de acentos, minúsculas ASCII, reemplazo de secuencias no válidas por guion simple, recorte de guiones extremos y límite de 80 con recorte de guion final. | Cumple la generación legible y determinista. | RF-7, RF-14 |
| Validación de slug provisto con `^[a-z0-9]+(-[a-z0-9]+)*$` y longitud 1..80. | Rechaza mayúsculas, acentos, espacios, guiones extremos y guiones consecutivos. | RF-8, RF-10, RF-11 |
| Lista de reservados centralizada en `validation/ShopSlugValidator`; rechazo con `400`. | El servicio es dueño de la validación y de la lista de reservados. | RF-12 |
| Si el slug autogenerado queda vacío o es reservado, se usa `shop-<publicId en minúsculas>`. | Garantiza un slug válido y no reservado incluso con nombres sin caracteres útiles. | RF-13 |
| Al guardar sin `slug`, se autogenera desde el nombre tanto en creación como en actualización. | Cumple el contrato literal de `PUT /accounts/shop`. | RF-7, RF-9 |
| `GET /accounts/shops/{shopSlug}` recibe el segmento como texto, rechaza formato UUID y resuelve por los últimos 4 caracteres cuando son base62. | Ignora el slug, resiste cambios de slug y hace fallar los enlaces UUID con 404. | RF-20, RF-21, RF-22, RF-23, RF-32 |
| `GET /accounts/shops/by-account/{sellerAccountId}` reutiliza la búsqueda pública por cuenta con UUID y distingue cuenta inexistente de cuenta sin tienda. | Mantiene el acceso del storefront global y los mensajes explícitos existentes. | RF-24, RF-25, RF-26 |
| Un único `ShopResponse` compartido por tienda propia y pública con `sellerAccountId`, `slug`, `publicId`, `name`, `description`, `theme` y `logoUrl`. | Evita dos contratos divergentes y expone los mismos datos públicos; no incluye correo ni credenciales. | RF-16, RF-17, RF-27, RF-28 |
| `GET /accounts/shops/{sellerAccountId}/image` permanece con la misma ruta, UUID y contrato. | La spec exige no cambiar la consulta de imagen. | RF-29 |
| Migración aditiva `V6` con backfill de `public_id` y `slug`, luego `NOT NULL` y único. | Mantiene compatibilidad con `ddl-auto: validate` y tiendas existentes. | RF-30, RF-31 |
| No se modifica `CorsConfig`, `ApiPathConfig`, sesión, login/logout ni configuración de almacenamiento. | No hay cambios de rutas base ni de almacén en este corte. | RF-18, RF-19, RF-29, RF-33 |

## Estructura objetivo (Layered)

```
com.friendlyeshop.account
  controller/
    ShopController                     (modificado: request/response con slug y publicId)
    PublicShopController               (modificado: /shops/{shopSlug} y /shops/by-account/{sellerAccountId})
  service/
    ShopService                        (modificado: identidad, resolución por publicId y por cuenta)
    ShopPublicIdGenerator              (nuevo: base62 de 4 caracteres con reintento)
    ShopSlugService                    (nuevo: resolución de slug provisto o autogenerado y fallback)
  validation/
    ShopSlugValidator                  (nuevo: formato, longitud y reservados)
  repository/
    ShopRepository                     (modificado: findByPublicId, existsByPublicId)
    AccountRepository                  (reutilizado: existsById)
  model/
    Shop                               (modificado: slug, publicId inmutable)
    dto/
      request/
        ShopRequest                    (modificado: slug y publicId opcionales)
      in/
        ShopDetails                    (modificado: slug y publicId recibidos)
        ShopIdentityDetails            (nuevo: slug y publicId resueltos para abrir/actualizar)
      out/
        ShopResponse                   (modificado: sellerAccountId, slug, publicId)
        ErrorResponse                  (sin cambios)
  config/
    ApiPathConfig, AuthProperties, CorsConfig, StorageConfig, StorageProperties (sin cambios)
  exception/
    ShopNotFoundException              (modificado: tienda no encontrada por enlace)
    InvalidShopRequestException        (reutilizado: slug inválido/reservado y publicId inmutable)
    GlobalExceptionHandler             (sin cambios: ya mapea 400 y 404)
```

No se crean paquetes por capacidad; las conversiones son simples y se resuelven con las fábricas estáticas de los DTOs, sin introducir `mapper/`.

## Contrato HTTP y JSON

Prefijo aplicado automáticamente por `ApiPathConfig`: `/accounts`.

| Método | Ruta | Sesión | Entrada | Éxito | Errores | RF |
|---|---|---|---|---|---|---|
| `GET` | `/accounts/shop` | `fes_session` obligatoria | — | `200` tienda propia con `sellerAccountId`, `slug`, `publicId` y campos existentes | `401` sin sesión; `404` cuenta sin tienda | RF-16, RF-18, RF-27 |
| `PUT` | `/accounts/shop` | `fes_session` obligatoria | `multipart/form-data`: campos existentes + `slug` (opcional) + `publicId` (opcional) | `200` tienda actualizada con `slug` y `publicId` | `400` validación (slug, publicId inmutable, nombre, descripción, tema, logo); `401` sin sesión; `503` almacén | RF-3, RF-5, RF-6, RF-7, RF-8, RF-9, RF-10, RF-11, RF-12, RF-13, RF-14, RF-17, RF-18, RF-19, RF-33 |
| `GET` | `/accounts/shops/{shopSlug}` | pública | `{shopSlug}` texto | `200` tienda pública con `sellerAccountId`, `slug` actual, `publicId`, `name`, `description`, `theme`, `logoUrl` | `404` UUID, identificador inválido o `publicId` inexistente | RF-20, RF-21, RF-22, RF-23, RF-27, RF-28, RF-32 |
| `GET` | `/accounts/shops/by-account/{sellerAccountId}` | pública | UUID de cuenta | `200` tienda pública con los mismos campos | `404` cuenta inexistente o cuenta sin tienda | RF-24, RF-25, RF-26, RF-27, RF-28 |
| `GET` | `/accounts/shops/{sellerAccountId}/image` | pública | UUID de cuenta | `200` bytes + `Content-Type` sin cambios | `404` cuenta inexistente, tienda inexistente o logo ausente | RF-29 |

Cuerpo JSON de éxito compartido:

```json
{
  "sellerAccountId": "11111111-1111-1111-1111-111111111111",
  "slug": "tienda-de-ada",
  "publicId": "aB3x",
  "name": "Tienda de Ada",
  "description": "Cosas bonitas",
  "theme": {
    "headerBackground": "#f8f6f3",
    "headerBorder": "#3f3a35",
    "primary": "#5b544e",
    "accent": "#bd7228",
    "componentBorder": "#d9d3cd"
  },
  "logoUrl": "https://api.example.test/accounts/shops/11111111-1111-1111-1111-111111111111/image"
}
```

Errores nuevos o reutilizados (`ErrorResponse = { "error": "<código>", "message": "<mensaje en español>" }`):

| Situación | HTTP | `error` | `message` |
|---|---|---|---|
| Slug con formato o longitud inválidos | 400 | `VALIDATION_ERROR` | "El slug solo puede tener minúsculas, números y guiones simples de hasta 80 caracteres." |
| Slug reservado | 400 | `VALIDATION_ERROR` | "Ese slug está reservado. Elegí otro." |
| `publicId` distinto al vigente en actualización | 400 | `VALIDATION_ERROR` | "El identificador público de la tienda no se puede cambiar." |
| Tienda no encontrada por enlace público | 404 | `SHOP_NOT_FOUND` | "La tienda indicada no existe." |
| Cuenta inexistente en `by-account` | 404 | `ACCOUNT_NOT_FOUND` | "La cuenta indicada no existe." |
| Cuenta sin tienda en `by-account` | 404 | `SHOP_NOT_FOUND` | "Ese vendedor todavía no tiene tienda." |
| Sin sesión en tienda propia | 401 | `AUTH_REQUIRED` | "Necesitás iniciar sesión para administrar tu tienda." |

## Reglas de slug

- **Alfabeto y formato**: minúsculas ASCII (`a-z`), dígitos (`0-9`) y guion simple (`-`), longitud 1..80, patrón `^[a-z0-9]+(-[a-z0-9]+)*$` (RF-10, RF-11).
- **Normalización desde el nombre**: descomponer con `Normalizer` NFD y eliminar marcas diacríticas, pasar a minúsculas con `Locale.ROOT`, reemplazar cualquier secuencia ajena a `[a-z0-9]` por un guion simple, recortar guiones extremos y colapsar guiones consecutivos (RF-7).
- **Límite**: si la normalización supera 80 caracteres, recortar a 80 y quitar un guion final si quedara (RF-14).
- **Reservados**: `admin`, `api`, `accounts`, `account`, `session`, `login`, `logout`, `shop`, `shops`, `by-account`, `image`, `panel`, `storefront`, `seller`, `catalog`, `products`, `orders`, `cart`, `checkout`, `search` (RF-12).
- **Fallback**: si el slug autogenerado queda vacío o es reservado, usar `shop-<publicId en minúsculas>` (RF-13).
- **Slug provisto**: si llega no nulo en `PUT /accounts/shop`, se recortan espacios exteriores y se valida formato, longitud y reservados; si falla, se rechaza sin guardar cambios. Un `slug` nulo dispara autogeneración desde el nombre (RF-8, RF-10, RF-11, RF-12).
- **No unicidad**: la base no tiene índice único sobre `slug`; dos tiendas con el mismo slug se permiten y se resuelven por su `publicId` (RF-15).

## Reglas de publicId y resolución pública

- **Generación**: `ShopPublicIdGenerator` elige 4 caracteres al azar del alfabeto base62 con `SecureRandom`; antes de devolverlo consulta `ShopRepository.existsByPublicId` y repite mientras colisione (RF-1, RF-2).
- **Inmutabilidad**: `Shop` no expone setter ni método para cambiar `publicId`; solo se fija en `Shop.open(...)` (RF-3, RF-4).
- **Guardado**: en creación se ignora el `publicId` recibido y se genera uno; en actualización, si viene nulo o igual al vigente se conserva y si viene distinto se rechaza `400` antes de modificar la tienda (RF-3, RF-5, RF-6).
- **Resolución por enlace**: `GET /accounts/shops/{shopSlug}` primero rechaza un identificador con formato UUID (RF-21, RF-32); luego exige al menos 4 caracteres y que los últimos 4 sean `[A-Za-z0-9]{4}` (RF-22); busca `findByPublicId(ultimos4)` sin mirar el resto del segmento y devuelve la tienda con su `slug` actual (RF-20, RF-23). Si no existe, `404` con `ShopNotFoundException.shopLinkMissing()` (RF-22).
- **Resolución por cuenta**: `GET /accounts/shops/by-account/{sellerAccountId}` usa `AccountRepository.existsById` y `ShopRepository.findByAccountId`; cuenta inexistente → `ACCOUNT_NOT_FOUND`; cuenta sin tienda → `SHOP_NOT_FOUND`; caso contrario devuelve la misma respuesta pública (RF-24, RF-25, RF-26, RF-27, RF-28).

## Migración y backfill (`V6`)
- **`V6__add_shop_slug_and_public_id.sql` (nueva)**, aditiva sobre `shops`:
  - Agregar `public_id VARCHAR(4)` y `slug VARCHAR(80)` como columnas nullable.
  - Backfill de `public_id` para cada tienda existente con un bloque PL/pgSQL: generar 4 caracteres base62 al azar y repetir si el valor ya está tomado por otra fila del mismo lote (RF-30).
  - Backfill de `slug` desde `name` con las mismas reglas SQL: quitar acentos/diacríticos habituales con `translate`, pasar a minúsculas, reemplazar secuencias no `[a-z0-9]` por `-`, recortar guiones extremos, limitar a 80 y quitar guion final; si queda vacío o coincide con los reservados, usar `'shop-' || lower(public_id)` (RF-31).
  - Fijar `ALTER TABLE shops ALTER COLUMN public_id SET NOT NULL` y `ALTER TABLE shops ALTER COLUMN slug SET NOT NULL`.
  - Crear `CREATE UNIQUE INDEX shops_public_id_uidx ON shops (public_id)`; no se crea índice único sobre `slug` (RF-1, RF-15, RF-30).
- La entidad `Shop` mapea `public_id` como `length = 4, nullable = false, unique = true` y `slug` como `length = 80, nullable = false`, coincidiendo con el esquema para `ddl-auto: validate`.
- No se editan `V1` a `V5`.

## Cambios por capa

### Modelo y migración
- **`model/Shop` (modificado)**: columnas `publicId` y `slug`; constantes `PUBLIC_ID_LENGTH = 4`, `SLUG_MAX_LENGTH = 80`; `open(UUID accountId, ShopDetails details, ShopIdentityDetails identity, Instant now)` fija `publicId` y `slug` y aplica el resto de datos; `updateDetails(ShopDetails details, String resolvedSlug, Instant now)` actualiza nombre, descripción, tema y `slug`, sin tocar `publicId` (RF-1, RF-4, RF-5, RF-7, RF-9, RF-15).
- **`model/dto/request/ShopRequest` (modificado)**: agrega `String slug` y `String publicId` opcionales; el constructor recorta espacios exteriores de `slug`; conserva las validaciones existentes de nombre, descripción, colores y logo (RF-10, RF-17, RF-33).
- **`model/dto/in/ShopDetails` (modificado)**: agrega `slug` y `publicId` recibidos desde `ShopRequest`, manteniendo `from(ShopRequest)` (RF-17).
- **`model/dto/in/ShopIdentityDetails` (nuevo)**: record `slug`, `publicId` con fábrica `from(String slug, String publicId)` para pasar la identidad resuelta al modelo (RF-1, RF-7).
- **`model/dto/out/ShopResponse` (modificado)**: agrega `sellerAccountId`, `slug`, `publicId` a los campos existentes; `from(Shop shop, String logoUrl)` los mapea y mantiene `logoUrl` nulo cuando no hay logo (RF-16, RF-27, RF-28).
- **`model/ShopTheme`**: sin cambios (RF-33).

### Validación y generación
- **`validation/ShopSlugValidator` (nuevo)**: `validate(String slug)` verifica longitud 1..80, patrón de minúsculas/dígitos/guiones simples, ausencia de guiones extremos o consecutivos y lista de reservados; lanza `InvalidShopRequestException` con mensaje en español (RF-10, RF-11, RF-12).
- **`service/ShopSlugService` (nuevo)**: `normalizeFromName(String name)` aplica la normalización y el límite de 80; `resolveSlug(String requestedSlug, String name, String publicId)` valida el slug provisto si existe o autogenera con fallback `shop-<publicId en minúsculas>` (RF-7, RF-8, RF-13, RF-14).
- **`service/ShopPublicIdGenerator` (nuevo)**: genera 4 caracteres base62 con `SecureRandom`, consulta `existsByPublicId` y reintenta ante colisión (RF-1, RF-2).

### Repositorio
- **`repository/ShopRepository` (modificado)**: agrega `Optional<Shop> findByPublicId(String publicId)` y `boolean existsByPublicId(String publicId)`; conserva `findByAccountId` (RF-2, RF-20).
- **`repository/AccountRepository`**: sin cambios; se reutiliza `existsById` (RF-25).

### Servicio
- **`service/ShopService` (modificado)**: agrega dependencias `ShopSlugService` y `ShopPublicIdGenerator`.
  - `readOwnShop(sessionId)`: sin cambios de sesión; devuelve `ShopResponse` con `sellerAccountId`, `slug` y `publicId` (RF-16, RF-18).
  - `saveOwnShop(sessionId, details)`: resuelve la cuenta desde la sesión (RF-18, RF-19), conserva la validación de logo existente (RF-33) y distingue creación de actualización:
    - **Creación**: genera `publicId` con reintento, ignora el `publicId` recibido (RF-2, RF-3), resuelve el `slug` provisto o autogenerado con el `publicId` ya generado (RF-7, RF-8, RF-13, RF-14) y abre la tienda.
    - **Actualización**: si llega `publicId` no nulo y distinto del vigente rechaza `400` sin guardar cambios (RF-6); si viene nulo o igual conserva el vigente (RF-5); resuelve el `slug` nuevo o lo autogenera desde el nombre (RF-7, RF-9) y actualiza la tienda conservando `publicId` (RF-4).
  - `readPublicShopBySlug(String shopSlug)`: rechaza UUID (RF-21, RF-32), valida últimos 4 base62 (RF-22), busca por `publicId` y devuelve la tienda con su `slug` actual (RF-20, RF-23), o `404` si no existe (RF-22).
  - `readPublicShop(accountId)`: se mantiene como búsqueda por cuenta, ahora expuesta en `by-account` y con la respuesta pública ampliada (RF-24, RF-25, RF-26, RF-27, RF-28).
  - `readShopImage(accountId)`: sin cambios (RF-29).
  - No se expone correo ni credenciales; `ShopResponse` solo contiene datos públicos (RF-28).

### Controladores
- **`controller/ShopController` (modificado)**: conserva `GET /shop` y `PUT /shop` multipart con `@Valid @ModelAttribute ShopRequest`; los DTOs ampliados transportan `slug` y `publicId` sin lógica en el controlador (RF-16, RF-17, RF-18).
- **`controller/PublicShopController` (modificado)**:
  - `GET /shops/{shopSlug}` con `@PathVariable String shopSlug` delega en `readPublicShopBySlug` (RF-20, RF-21, RF-22, RF-23, RF-32).
  - `GET /shops/by-account/{sellerAccountId}` con `@PathVariable UUID sellerAccountId` delega en `readPublicShop` (RF-24, RF-25, RF-26).
  - `GET /shops/{sellerAccountId}/image` se conserva idéntico (RF-29).
  - El orden de rutas no requiere cambios en `ApiPathConfig`; la ruta literal `by-account` tiene prioridad sobre `{shopSlug}` y `/{sellerAccountId}/image` conserva dos segmentos con literal `image` (RF-29).

### Excepciones y manejo de errores
- **`exception/ShopNotFoundException` (modificado)**: agrega fábrica `shopLinkMissing()` con código `SHOP_NOT_FOUND` y mensaje "La tienda indicada no existe." para UUID, identificador inválido o `publicId` inexistente; conserva las fábricas existentes (RF-21, RF-22, RF-25, RF-26, RF-32).
- **`exception/InvalidShopRequestException` (reutilizado)**: se usa para slug inválido/reservado y para intento de cambiar `publicId`, con mensajes en español (RF-6, RF-10, RF-11, RF-12).
- **`exception/GlobalExceptionHandler`**: sin cambios; ya traduce `ShopNotFoundException` a `404` e `InvalidShopRequestException` a `400 VALIDATION_ERROR`.

## Orden del guardado de tienda propia

Para que todo rechazo deje la tienda sin cambios, `saveOwnShop` sigue este orden:

1. Recibe `ShopDetails` ya enlazado y con las validaciones existentes de nombre, descripción, tema y logo (RF-33).
2. Resuelve la cuenta desde la sesión; sin sesión → `401` sin efectos (RF-18); la escritura queda acotada a esa cuenta (RF-19).
3. Busca la tienda de la cuenta.
4. Si existe: valida `publicId` omitido/igual o rechaza si difiere (RF-4, RF-5, RF-6); valida o autogenera el slug (RF-7, RF-8, RF-9, RF-10, RF-11, RF-12, RF-13, RF-14) y aplica la actualización conservando `publicId`.
5. Si no existe: genera `publicId` con reintento (RF-1, RF-2), ignora el `publicId` recibido (RF-3), valida o autogenera el slug usando el `publicId` generado (RF-7 a RF-14) y crea la tienda.
6. Aplica el logo con la lógica existente y persiste; devuelve `ShopResponse` con `sellerAccountId`, `slug`, `publicId` y campos existentes (RF-16, RF-17, RF-27, RF-28).

## Pruebas

Se mantiene Testcontainers para persistencia y se mockean repositorios/servicios según la capa. Todas las pruebas nuevas y existentes deben quedar en verde con `./mvnw verify`.

- **Unitarias de generador (`ShopPublicIdGeneratorTest`)**: genera exactamente 4 caracteres base62; reintenta cuando `existsByPublicId` devuelve `true` y devuelve el siguiente libre; valores generados pertenecen al alfabeto base62 (RF-1, RF-2).
- **Unitarias de slug (`ShopSlugServiceTest` y `ShopSlugValidatorTest`)**: normalización sin acentos, minúsculas y kebab-case; nombre con símbolos; recorte a 80 y guion final; fallback `shop-<publicId en minúsculas>` para vacío o reservado; aceptación de 1 y 80 caracteres; rechazo de vacío, 81, mayúsculas, acentos, espacios, guiones extremos, guiones consecutivos y cada reservado; dos tiendas con mismo slug permitidas (RF-7, RF-8, RF-10, RF-11, RF-12, RF-13, RF-14, RF-15).
- **Unitarias de dominio (`ShopTest`)**: `open` fija `slug` y `publicId`; `updateDetails` cambia slug y conserva `publicId`; no existe operación para mutar `publicId` (RF-1, RF-4, RF-5, RF-9).
- **Unitarias de DTO (`ShopDtoTest`)**: `ShopRequest` acepta `slug`/`publicId` opcionales y recorta `slug`; `ShopResponse` expone `sellerAccountId`, `slug`, `publicId` y no expone correo ni credenciales (RF-16, RF-17, RF-27, RF-28).
- **Unitarias de servicio (`ShopServiceTest`)**:
  - creación sin slug autogenera desde nombre y asigna `publicId`; creación con slug válido lo conserva; creación con `publicId` recibido lo ignora (RF-2, RF-3, RF-7, RF-8, RF-13, RF-14);
  - actualización con `publicId` igual u omitido lo conserva; con `publicId` distinto lanza `InvalidShopRequestException` sin guardar (RF-4, RF-5, RF-6);
  - actualización de slug conserva `publicId` y el slug anterior sigue resolviendo por `publicId` devolviendo el actual (RF-9, RF-20, RF-23);
  - `readPublicShopBySlug` toma últimos 4 caracteres e ignora el slug; UUID, corto, no base62 o `publicId` inexistente → `404` (RF-20, RF-21, RF-22, RF-32);
  - `readPublicShop` por cuenta devuelve datos públicos; cuenta inexistente → `ACCOUNT_NOT_FOUND`; cuenta sin tienda → `SHOP_NOT_FOUND` (RF-24, RF-25, RF-26, RF-27, RF-28);
  - sesión ausente y escritura ajena conservan el rechazo sin efectos (RF-18, RF-19);
  - `readShopImage` sin cambios (RF-29); validaciones existentes de logo/nombre/tema se conservan (RF-33).
- **Web con MockMvc (`ShopControllerTest`)**: `GET /accounts/shop` devuelve `slug` y `publicId`; `PUT /accounts/shop` multipart con `slug`/`publicId`; slug inválido o reservado → `400`; `publicId` cambiado → `400`; `GET /accounts/shops/{slug}-{publicId}` público devuelve la tienda y el slug actual; UUID → `404`; `GET /accounts/shops/by-account/{sellerAccountId}` → `200`/`404`; `GET /accounts/shops/{sellerAccountId}/image` conserva `200`/`404` (RF-16 a RF-33).
- **Repositorio y migración (`ShopRepositoryTest` / `ShopMigrationTest`)**: `findByPublicId`, `existsByPublicId`, restricción única de `public_id`, slug duplicado permitido, `ddl-auto: validate` con `V6`; prueba de backfill partiendo de `V5`, insertando tiendas con nombres acentuados y símbolos, y migrando a `V6` para verificar `publicId` único de 4 base62 y `slug` normalizado/fallback (RF-1, RF-15, RF-30, RF-31).
- **Aceptación (`AccountShopAcceptanceTest`)**: flujo completo de creación, consulta pública por enlace y por `by-account`, cambio de slug con enlace anterior vigente, enlace UUID con `404`, consulta de imagen sin cambios, tienda pública sin correo ni credenciales, y no regresión de sesión/logout/CORS/Actuator (RF-1 a RF-33).
- **Cierre**: `./mvnw verify` (Checkstyle + tests + JaCoCo ≥ 80 %).

## Riesgos

- **Colisión concurrente de `publicId`**: la consulta `existsByPublicId` más el reintento cubre colisiones visibles, y el índice único de `V6` impide duplicados ante carreras; cualquier violación de unicidad debe tratarse como colisión y no como error de negocio.
- **Backfill en SQL**: la normalización de acentos en SQL debe replicar la normalización Java para los nombres existentes; las pruebas de migración con nombres acentuados y símbolos detectan divergencias. El bloque PL/pgSQL debe ejecutarse antes de fijar `NOT NULL`.
- **Enlaces UUID existentes**: dejan de funcionar por diseño (`GET /accounts/shops/{uuid}` responde 404); `panel-web`, `client-web` y `panel-api` deben desplegar el nuevo contrato en coordinación, fuera de este repo.
- **Resolución por últimos 4 caracteres**: cualquier segmento cuya terminación coincida con un `publicId` válido resuelve esa tienda; es el comportamiento acordado y el formato UUID se rechaza explícitamente antes de buscar.
- **Slug no único**: no debe agregarse índice único sobre `slug`; cualquier ambigüedad se resuelve por `publicId`.
- **Contrato de imagen**: mantener la ruta y el UUID de `/{sellerAccountId}/image` sin tocar controlador ni almacén para no romper consumidores existentes.
- **Cobertura y Checkstyle**: el código nuevo debe cubrirse para mantener JaCoCo ≥ 80 %; líneas ≤ 120, 4 espacios, imports explícitos y mensajes visibles en español.

## Trazabilidad RF → plan/pruebas

| RF | Cubierto en | Prueba prevista |
|---|---|---|
| RF-1 | `Shop.publicId`, `ShopPublicIdGenerator`, migración `V6` única | `ShopPublicIdGeneratorTest`, `ShopMigrationTest` |
| RF-2 | `ShopPublicIdGenerator` reintento + `ShopService.saveOwnShop` creación | `ShopPublicIdGeneratorTest`, `ShopServiceTest` |
| RF-3 | `ShopService.saveOwnShop` creación ignora `publicId` recibido | `ShopServiceTest` |
| RF-4 | `Shop` sin mutación de `publicId`; actualización conserva | `ShopTest`, `ShopServiceTest` |
| RF-5 | `ShopService.saveOwnShop` actualización con `publicId` nulo/igual | `ShopServiceTest` |
| RF-6 | `ShopService.saveOwnShop` rechaza `publicId` distinto | `ShopServiceTest`, `ShopControllerTest` |
| RF-7 | `ShopSlugService.normalizeFromName` y `resolveSlug` | `ShopSlugServiceTest` |
| RF-8 | `ShopSlugService.resolveSlug` valida slug provisto | `ShopSlugServiceTest`, `ShopServiceTest` |
| RF-9 | `Shop.updateDetails` y `ShopService` conservan `publicId` | `ShopTest`, `ShopServiceTest` |
| RF-10 | `ShopSlugValidator` longitud y patrón | `ShopSlugValidatorTest`, `ShopControllerTest` |
| RF-11 | `ShopSlugValidator` guiones extremos/consecutivos | `ShopSlugValidatorTest` |
| RF-12 | `ShopSlugValidator` lista de reservados | `ShopSlugValidatorTest`, `ShopControllerTest` |
| RF-13 | `ShopSlugService` fallback `shop-<publicId>` | `ShopSlugServiceTest` |
| RF-14 | `ShopSlugService` recorte a 80 y guion final | `ShopSlugServiceTest` |
| RF-15 | Migración sin índice único en `slug`; servicio no valida unicidad | `ShopMigrationTest`, `ShopSlugServiceTest` |
| RF-16 | `ShopResponse` + `ShopController.GET /shop` | `ShopDtoTest`, `ShopControllerTest` |
| RF-17 | `ShopRequest`/`ShopDetails` + `ShopController.PUT /shop` | `ShopControllerTest`, `ShopServiceTest` |
| RF-18 | `ShopService` sesión + `ShopController` | `ShopServiceTest`, aceptación |
| RF-19 | Cuenta tomada solo de la sesión | `ShopServiceTest`, aceptación |
| RF-20 | `PublicShopController` + `ShopService.readPublicShopBySlug` | `ShopControllerTest`, aceptación |
| RF-21 | `ShopService.readPublicShopBySlug` rechaza UUID | `ShopServiceTest`, `ShopControllerTest` |
| RF-22 | `ShopService.readPublicShopBySlug` valida últimos 4 y existencia | `ShopServiceTest`, `ShopControllerTest` |
| RF-23 | Resolución por `publicId` devuelve `slug` actual | `ShopServiceTest`, aceptación |
| RF-24 | `GET /shops/by-account/{sellerAccountId}` | `ShopControllerTest`, aceptación |
| RF-25 | `ShopService.readPublicShop` cuenta inexistente | `ShopServiceTest`, `ShopControllerTest` |
| RF-26 | `ShopService.readPublicShop` cuenta sin tienda | `ShopServiceTest`, `ShopControllerTest` |
| RF-27 | `ShopResponse` con `sellerAccountId`, `slug`, `publicId`, nombre, descripción, tema, logo | `ShopDtoTest`, `ShopControllerTest` |
| RF-28 | `ShopResponse` sin correo ni credenciales | `ShopDtoTest`, aceptación |
| RF-29 | `PublicShopController` y `ShopService.readShopImage` sin cambios | `ShopControllerTest`, aceptación |
| RF-30 | `V6` backfill de `public_id` | `ShopMigrationTest` |
| RF-31 | `V6` backfill de `slug` con normalización y fallback | `ShopMigrationTest` |
| RF-32 | Rechazo de UUID en `GET /shops/{shopSlug}` | `ShopServiceTest`, `ShopControllerTest`, aceptación |
| RF-33 | Validaciones existentes de `ShopRequest`/`ShopService` conservadas | Tests existentes de `ShopControllerTest`/`ShopServiceTest` |

## Cobertura de requisitos

Los 33 RF de `spec.md` están cubiertos por este plan: identidad pública (`publicId` y `slug`), reglas de normalización/validación/reservados, guardado de tienda propia, resolución pública por enlace y por cuenta, contrato de imagen sin cambios, migración con backfill y rechazo de enlaces UUID. No quedan comportamientos sin decisión ni marcadores pendientes.
