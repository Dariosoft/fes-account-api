# Plan 003 — Personalización y logo de la tienda

Desglose técnico de `spec.md` para `account-api`. Este plan define el diseño a implementar; no incluye código ni tests. Está en español y respeta la arquitectura **Layered** de `AGENTS.md`, usando `/spring-boot-project-creator` (opción Layered) y `/spring-boot-layered-template` como complemento para `client/`, `config/`, `exception/` y las extensiones necesarias. La implementación terminará con `/clean-code-guard` y `./mvnw verify`.

Este plan parte de la spec final: no quedan dudas abiertas ni marcadores pendientes. Las dos decisiones que antes estaban abiertas (tamaño máximo del logo y combinación de archivo con `removeLogo=true`) ya están resueltas en `spec.md` y se implementan aquí como validaciones que rechazan el guardado sin efectos.

## Objetivo técnico

Extender el dominio **Shop** ya existente (spec 002) para que la tienda propiedad de la cuenta incluya cinco colores de tema, una descripción (ya existente), un logo opcional almacenado en el almacén de imágenes dedicado y una URL absoluta de logo en los contratos de tienda propia y pública. El vendedor autenticado guarda todo en un único `PUT /accounts/shop` con `multipart/form-data`; la tienda propia y la pública devuelven exactamente los mismos campos visuales; cualquier visitante anónimo puede leer la tienda y descargar la imagen del logo.

La tienda sigue siendo una sola por cuenta (relación 1:1, `UNIQUE(account_id)` ya existente) y el servicio sigue siendo el único dueño de los datos de tienda. No se aplican temas ni se calculan contrastes: solo se persisten y exponen los cinco colores de tema.

Dos reglas nuevas acotan el guardado del logo:

- El tamaño máximo del archivo de logo es de 2 MB (2 097 152 bytes). Un archivo mayor se rechaza, no se guarda ningún cambio y se informa el rechazo (RF-27).
- Un guardado que incluye a la vez un archivo de logo y `removeLogo=true` se rechaza sin alterar la tienda ni el logo vigente (RF-28).

## Alineación con skills y reglas del proyecto

- **Layered**: `controller/`, `service/`, `repository/`, `model/`, `model/dto/`, `config/`, `exception/`. Se usan además `client/storage/` (integración con MinIO/S3) y `util/` para unir la URL pública. No se crean paquetes por capacidad ni un paquete `shop/`.
- **`spring-boot-layered-template`**: el acceso a MinIO vive en `client/storage/` (no en `service/` ni `controller/`); los DTOs de entrada/salida viven en `model/dto/`; los controladores no acceden a repositorios ni a clientes de almacenamiento.
- **`AGENTS.md`**: Java 25 / Spring Boot 4.1, paquete `com.friendlyeshop.account`, Java y documentación técnica en inglés, mensajes al usuario en español, Checkstyle (4 espacios, 120 columnas, imports explícitos), `/accounts` conservado, RabbitMQ conservado, sin Kafka, secretos y manifiestos fuera del repo.
- **`clean-code-guard`** al terminar y `./mvnw verify` (Checkstyle + tests + JaCoCo ≥ 80 %).

## Estado actual relevante

- Dominio tienda ya implementado por la spec 002: `model/Shop` (`shops`), `repository/ShopRepository.findByAccountId`, `service/ShopService` (upsert y lecturas), `controller/ShopController` (`GET`/`PUT /shop`), `controller/PublicShopController` (`GET /shops/{accountId}`), DTOs `ShopRequest`, `ShopDetails`, `ShopResponse`, y excepciones `ShopNotFoundException`, `NotAuthenticatedException`, `GlobalExceptionHandler`.
- Migraciones existentes: `V1__create_accounts.sql`, `V2__google_accounts_and_sessions.sql`, `V3__create_shops.sql`. Hibernate `ddl-auto: validate`; no se editan migraciones aplicadas.
- `ApiPathConfig` prefija con `/accounts` todo controlador del paquete `controller/`.
- `CorsConfig` permite `GET`, `POST`, `OPTIONS` sobre `/accounts/**`; no se modifica (el `PUT` lo consume `panel-api` servidor-a-servidor, no el navegador del panel).
- `SessionService.read(UUID)` resuelve la cuenta autenticada; `SessionCookieWriter.COOKIE_NAME = "fes_session"`.
- `AuthProperties.publicApiBaseUrl` ya está cableado con `PUBLIC_API_BASE_URL`; sirve como base de la URL absoluta del logo.
- Infraestructura ya define (spec 007 de `infra`) el bucket `shop-images`, la política de mínimo privilegio y las variables `S3_ENDPOINT`, `S3_BUCKET=shop-images`, `S3_ACCESS_KEY`, `S3_SECRET_KEY` para `account-api`.
- `catalog-api` ya usa el SDK `io.minio:minio` 8.6.0 y las variables `S3_*`; se replica el mismo patrón de `client/storage` para no introducir una integración distinta.
- Tests existentes: JUnit 5, Mockito, MockMvc, `@SpringBootTest` y Testcontainers PostgreSQL. Cobertura mínima 80 %.

## Tabla de decisiones

| Decisión | Motivo | RF |
|---|---|---|
| Extender la entidad y tabla `shops` existentes en lugar de crear una entidad nueva. | La tienda ya es única por cuenta; se agregan atributos visuales al mismo agregado. | RF-1, RF-7 |
| Un único `ShopResponse` compartido por tienda propia y pública con los mismos campos visuales. | La spec exige los mismos campos en ambos contratos y el consumidor no debe manejar dos formas. | RF-1, RF-26 |
| `GET /accounts/shop` y `PUT /accounts/shop` exigen sesión; `GET /accounts/shops/{accountId}` y `GET /accounts/shops/{accountId}/image` son públicas. | La tienda propia pertenece a la cuenta autenticada; la tienda y el logo son datos públicos. | RF-2, RF-3, RF-17, RF-19 |
| Colores persistidos en columnas nullable; si están en `NULL`, la respuesta resuelve los cinco valores por defecto. | Permite leer tiendas creadas antes de este corte sin migración de datos y cumple el valor por defecto. | RF-4 |
| La ausencia de logo se representa con `logoUrl: null` en ambos contratos. | La spec pide devolver el logo como ausente mientras no exista. | RF-5, RF-21 |
| `PUT /accounts/shop` pasa a `multipart/form-data` con `name`, `description`, cinco colores, `logo` opcional y `removeLogo` opcional. | Es el formato que permiten los archivos y el que usa el panel para la subida. | RF-6 |
| Upsert existente: crea si no hay tienda, actualiza si existe, sin crear una segunda. | La spec mantiene una sola tienda por cuenta. | RF-7 |
| El logo se delega a `client/storage/ImageStorage` (MinIO/S3) con clave determinista por tienda. | Separa el almacén de imágenes de la base de la cuenta y garantiza un solo objeto vigente por tienda. | RF-8, RF-11 |
| Tipos de logo admitidos: `image/png`, `image/jpeg`, `image/webp` (se tolera `image/jpg` como alias de JPEG). | Cumple los formatos exigidos. | RF-16 |
| Tamaño máximo de logo: 2 MB (2 097 152 bytes), aplicado por `spring.servlet.multipart.max-file-size` y por una validación explícita del servicio antes de persistir. | Cumple el límite acordado y garantiza que un archivo mayor no deje cambios parciales. | RF-27 |
| Un archivo de logo no vacío junto con `removeLogo=true` se rechaza antes de tocar la tienda o el almacén. | Evita un resultado ambiguo y cumple la decisión de rechazo sin efectos. | RF-28 |
| La identidad del dueño se toma solo de la sesión, nunca del body ni de la ruta, en las escrituras. | Hace estructuralmente imposible modificar la tienda de otra cuenta. | RF-17, RF-18 |
| Validación de nombre y descripción sobre texto recortado (`strip()`), reutilizando los límites existentes (`80` y `1000`). | Cumple las reglas de longitud medidas después de recortar. | RF-12, RF-13, RF-14 |
| Validación de colores con patrón `^#[0-9a-fA-F]{6}$`; se persisten y devuelven en ese formato. | Cumple la notación hexadecimal de seis dígitos con `#`. | RF-15, RF-22 |
| Solo se almacenan y exponen los cinco colores de tema; no se crean columnas ni campos de texto/contraste. | La spec lo excluye explícitamente. | RF-22 |
| `logoUrl` es absoluta: `{publicApiBaseUrl}/accounts/shops/{accountId}/image` cuando hay logo. | La spec pide una URL absoluta que apunte a la consulta de la imagen. | RF-21 |
| Cuenta sin tienda se informa explícitamente con `404` y mensaje propio, sin tratarse como error de sistema. | Cumple la distinción entre ausencia de tienda y error. | RF-23, RF-24 |
| Identificador de cuenta inexistente responde `404 ACCOUNT_NOT_FOUND`; tienda sin logo responde `404 LOGO_NOT_FOUND`. | Distingue cuenta inexistente, tienda inexistente y logo ausente. | RF-20, RF-25 |
| La respuesta pública no incluye correo ni credenciales. | Solo se publican datos públicos de la tienda. | RF-26 |
| La imagen se sirve con su `Content-Type` y sin transformaciones. | La spec prohíbe redimensionar, optimizar o transformar. | RF-19 |
| Se reutiliza `PUBLIC_API_BASE_URL` ya cableado en `AuthProperties`; no se agrega otra variable de entorno. | Evita duplicar configuración pública existente. | RF-21 |
| No se cambia `CorsConfig`: el `PUT` es servidor-a-servidor vía `panel-api`. | El navegador del panel no llama a `account-api`; el storefront solo lee. | RF-2, RF-3 |
| Migración aditiva `V4`; no se editan `V1`–`V3`. | Compatibilidad con `ddl-auto: validate` y despliegues existentes. | RF-1, RF-4 |

## Estructura objetivo (Layered)

```
com.friendlyeshop.account
  controller/
    ShopController                 (modificado: PUT multipart, respuesta extendida)
    PublicShopController           (modificado: GET imagen del logo)
  service/
    ShopService                    (modificado: colores, logo, URL y lectura de imagen)
  repository/
    ShopRepository                 (sin cambios: findByAccountId)
    AccountRepository              (reutilizado: existsById)
  client/storage/
    ImageStorage                   (nuevo: store/load/delete)
    MinioImageStorage              (nuevo: implementación MinIO/S3)
    StoredImage                    (nuevo: objectKey + contentType)
  model/
    Shop                           (modificado: colores, logoObjectKey, defaults)
    dto/
      request/
        ShopRequest                (modificado: multipart + colores + logo + removeLogo)
      in/
        ShopDetails                (modificado: theme + logo + removeLogo)
        ShopThemeDetails           (nuevo: cinco colores del comando)
        ShopImageContentDetails    (nuevo: resource + contentType al servir)
      out/
        ShopResponse               (modificado: colores + logoUrl)
        ErrorResponse              (sin cambios)
  config/
    StorageProperties              (nuevo: fes.storage)
    StorageConfig                  (nuevo: MinioClient)
    AuthProperties                 (reutilizado: publicApiBaseUrl)
    ApiPathConfig, CorsConfig      (sin cambios)
  exception/
    ShopNotFoundException          (modificado: LOGO_NOT_FOUND)
    InvalidShopImageException      (nuevo: tipo o tamaño de logo inválido → 400)
    InvalidShopRequestException    (nuevo: logo + removeLogo a la vez → 400)
    StorageUnavailableException    (nuevo: fallo del almacén → 503)
    GlobalExceptionHandler         (modificado: nuevos handlers)
  util/
    UrlUtils                       (nuevo: unir base y ruta sin dobles barras)
```

No se crean paquetes por capacidad ni un paquete `shop/`; todo se identifica por prefijo `Shop*` en las capas Layered existentes.

## Contrato HTTP y JSON

Prefijo aplicado automáticamente por `ApiPathConfig`: `/accounts`.

| Método | Ruta | Sesión | Entrada | Éxito | Errores | RF |
|---|---|---|---|---|---|---|
| `GET` | `/accounts/shop` | `fes_session` obligatoria | — | `200` tienda propia | `401` sin sesión; `404` cuenta sin tienda | RF-2, RF-23 |
| `PUT` | `/accounts/shop` | `fes_session` obligatoria | `multipart/form-data`: `name`, `description`, `headerBackground`, `headerBorder`, `primary`, `accent`, `componentBorder`, `logo` (archivo opcional), `removeLogo` (opcional) | `200` tienda actualizada | `400` validación (incluye tipo, tamaño y combinación de logo); `401` sin sesión; `503` almacén no disponible | RF-6, RF-7, RF-8, RF-9, RF-10, RF-11, RF-12, RF-13, RF-14, RF-15, RF-16, RF-17, RF-18, RF-27, RF-28 |
| `GET` | `/accounts/shops/{accountId}` | pública | — | `200` tienda pública | `404` cuenta inexistente o cuenta sin tienda | RF-1, RF-3, RF-5, RF-24, RF-25, RF-26 |
| `GET` | `/accounts/shops/{accountId}/image` | pública | — | `200` bytes + `Content-Type` | `404` cuenta inexistente, tienda inexistente o logo ausente | RF-19, RF-20, RF-25 |

Cuerpo JSON de éxito (tienda propia y pública, mismos campos):

```json
{
  "name": "Tienda de Ada",
  "description": "Cosas bonitas",
  "headerBackground": "#f8f6f3",
  "headerBorder": "#3f3a35",
  "primary": "#5b544e",
  "accent": "#bd7228",
  "componentBorder": "#d9d3cd",
  "logoUrl": "https://api.example.test/accounts/shops/11111111-1111-1111-1111-111111111111/image"
}
```

Sin logo:

```json
{
  "name": "Tienda de Ada",
  "description": null,
  "headerBackground": "#f8f6f3",
  "headerBorder": "#3f3a35",
  "primary": "#5b544e",
  "accent": "#bd7228",
  "componentBorder": "#d9d3cd",
  "logoUrl": null
}
```

Cuerpos JSON de error (`ErrorResponse = { "error": "<código>", "message": "<mensaje en español>" }`):

| Situación | HTTP | `error` | `message` |
|---|---|---|---|
| Sin sesión en tienda propia | 401 | `AUTH_REQUIRED` | "Necesitás iniciar sesión para administrar tu tienda." |
| Cuenta autenticada sin tienda | 404 | `SHOP_NOT_FOUND` | "Todavía no configuraste tu tienda." |
| Vendedor público sin tienda | 404 | `SHOP_NOT_FOUND` | "Ese vendedor todavía no tiene tienda." |
| Cuenta inexistente | 404 | `ACCOUNT_NOT_FOUND` | "La cuenta indicada no existe." |
| Tienda sin logo (imagen) | 404 | `LOGO_NOT_FOUND` | "Ese vendedor todavía no tiene logo." |
| Body multipart inválido | 400 | `VALIDATION_ERROR` | Mensajes en español del/los campos inválidos. |
| Logo de tipo no admitido | 400 | `VALIDATION_ERROR` | "El logo debe ser una imagen PNG, JPG o WebP." |
| Logo de más de 2 MB | 400 | `VALIDATION_ERROR` | "El logo no puede superar los 2 MB." |
| Archivo de logo y `removeLogo=true` a la vez | 400 | `VALIDATION_ERROR` | "No puedes subir un logo y quitarlo en la misma operación." |
| Almacén de imágenes no disponible | 503 | `STORAGE_UNAVAILABLE` | "No pudimos guardar o leer el logo. Intentá de nuevo." |

Reglas de validación (medidas sobre el texto recortado y sobre el archivo recibido):

- `name`: obligatorio, `1..80` caracteres tras recortar extremos (RF-12).
- `description`: opcional, `<= 1000` caracteres tras recortar extremos; vacío o solo espacios → ausente (RF-13, RF-14).
- Cada color: obligatorio en el guardado y `#` seguido de exactamente seis dígitos hexadecimales (RF-6, RF-15).
- `logo`: opcional; si viene no vacío, tipo `image/png`, `image/jpeg` o `image/webp` y tamaño `<= 2 MB (2 097 152 bytes)` (RF-16, RF-27).
- `removeLogo`: opcional; no puede combinarse con un archivo de logo no vacío (RF-28). Un `part` de archivo vacío se trata como ausencia de archivo.
- `removeLogo=true` sin archivo elimina el logo vigente (RF-9).

## Cambios por capa

### Dependencias y configuración

- **`pom.xml`**: agregar `io.minio:minio` con la misma versión fijada que `catalog-api` (`8.6.0`) para hablar con MinIO/S3. No se agregan otras dependencias.
- **`application.yaml`**:
  - `spring.servlet.multipart.max-file-size: 2MB` y `spring.servlet.multipart.max-request-size: 10MB`. El primer valor fija el máximo del archivo de logo (RF-27); el segundo deja margen para el resto de los campos del formulario.
  - `fes.storage.endpoint: ${S3_ENDPOINT}`, `bucket: ${S3_BUCKET}`, `access-key: ${S3_ACCESS_KEY}`, `secret-key: ${S3_SECRET_KEY}` conforme a la spec 007 de `infra`.
  - Se reutiliza `fes.auth.public-api-base-url: ${PUBLIC_API_BASE_URL}` ya existente para la URL absoluta del logo.
- **`config/StorageProperties` (nuevo)**: `@ConfigurationProperties(prefix = "fes.storage")` con `endpoint`, `bucket`, `accessKey`, `secretKey` validados como no vacíos.
- **`config/StorageConfig` (nuevo)**: `@EnableConfigurationProperties(StorageProperties.class)` y bean `MinioClient` construido con endpoint y credenciales.
- **`src/test/resources/application.yaml`**: agregar valores ficticios de `fes.storage.*` para que los contextos de test arranquen sin MinIO real.

### Almacén de imágenes (`client/storage`)

- **`ImageStorage` (nuevo)**: interfaz con
  - `StoredImage store(UUID shopId, MultipartFile file)`,
  - `ShopImageContentDetails load(String objectKey)`,
  - `void delete(String objectKey)`.
- **`StoredImage` (nuevo)**: record `objectKey`, `contentType`.
- **`MinioImageStorage` (nuevo)**: implementación con SDK de MinIO/S3.
  - Clave determinista `shops/{shopId}/logo`: subir un logo nuevo sobreescribe el objeto vigente y garantiza un solo logo por tienda (RF-11).
  - `store`: `PutObjectArgs` con el `contentType` validado; devuelve `objectKey` y `contentType`.
  - `load`: `statObject` para resolver el `contentType` y `getObject` para el stream; devuelve `ShopImageContentDetails` (RF-19).
  - `delete`: borra el objeto al quitar el logo (RF-9). Si el borrado falla, se registra y el guardado continúa: la tienda queda sin referencia al logo y la consulta de imagen responde 404.
  - Cualquier fallo del SDK al guardar o leer se traduce a `StorageUnavailableException` (503).
  - No se exponen credenciales S3 al consumidor; solo URLs públicas del propio servicio.

### Modelo y migración

- **`model/Shop` (modificado)**:
  - Nuevos campos nullable: `headerBackground`, `headerBorder`, `primaryColor`, `accentColor`, `componentBorder` (`VARCHAR(7)`) y `logoObjectKey` (`VARCHAR(255)`).
  - Constantes de dominio: patrón hex, valores por defecto (`#f8f6f3`, `#3f3a35`, `#5b544e`, `#bd7228`, `#d9d3cd`), longitudes existentes.
  - `open(...)`/`updateDetails(...)` aplican nombre, descripción y los cinco colores a partir de `ShopDetails`/`ShopThemeDetails`.
  - `assignLogo(String objectKey)`, `clearLogo()`, `hasLogo()`.
  - `ShopResponse.from(shop, logoUrl)` resuelve los valores por defecto cuando algún color está en `NULL` (RF-4).
  - No se agregan campos de contraste ni de texto derivado (RF-22).
- **`model/dto/in/ShopThemeDetails` (nuevo)**: record con los cinco colores, `from(ShopRequest)` y normalización de espacios.
- **`model/dto/in/ShopDetails` (modificado)**: `name`, `description`, `ShopThemeDetails theme`, `MultipartFile logo`, `boolean removeLogo`; `from(ShopRequest)` recorta nombre/descripción y colores.
- **`model/dto/request/ShopRequest` (modificado)**: record multipart con `name`, `description`, los cinco colores, `MultipartFile logo` y `Boolean removeLogo`. Constructor compacto que recorta (`strip()`) textos y colores antes de la validación. Anotaciones:
  - `@NotBlank` + `@Size(max = 80)` para nombre.
  - `@Size(max = 1000)` para descripción.
  - `@NotBlank` + `@Pattern(regexp = Shop.HEX_COLOR_PATTERN)` para cada color.
  - Mensajes en español.
- **`model/dto/out/ShopResponse` (modificado)**: `name`, `description`, `headerBackground`, `headerBorder`, `primary`, `accent`, `componentBorder`, `logoUrl`; `from(Shop, String logoUrl)` con defaults. Sin `@JsonInclude(NON_NULL)`, para exponer `description: null` y `logoUrl: null`.
- **`model/dto/in/ShopImageContentDetails` (nuevo)**: record `Resource resource`, `String contentType`; `from(InputStream, String)` como en el patrón de `catalog-api`.
- **`repository/ShopRepository`**: sin cambios (`findByAccountId`).
- **Migración `V4__add_shop_customization.sql` (nueva)**, aditiva:

```sql
ALTER TABLE shops
    ADD COLUMN header_background VARCHAR(7),
    ADD COLUMN header_border VARCHAR(7),
    ADD COLUMN primary_color VARCHAR(7),
    ADD COLUMN accent_color VARCHAR(7),
    ADD COLUMN component_border VARCHAR(7),
    ADD COLUMN logo_object_key VARCHAR(255);
```

  - Columnas nullable para que las tiendas existentes (V3) sigan válidas y devuelvan los colores por defecto (RF-4).
  - Tipos y longitudes deben coincidir exactamente con el mapeo JPA (`VARCHAR(7)`, `VARCHAR(255)`) para que `ddl-auto: validate` pase.

### Servicio

- **`service/ShopService` (modificado)**: dependencias `ShopRepository`, `AccountRepository`, `SessionService`, `ImageStorage`, `AuthProperties`.
  - `readOwnShop(sessionId)`: resuelve la cuenta desde la sesión; sin sesión → `NotAuthenticatedException`; sin tienda → `ShopNotFoundException.ownShopMissing()`; con tienda → `ShopResponse` con colores y `logoUrl` (RF-2, RF-5, RF-21, RF-23).
  - `saveOwnShop(sessionId, details)`: resuelve la cuenta desde la sesión (RF-17, RF-18); valida la combinación archivo + `removeLogo` (RF-28) y el tipo y tamaño del logo (RF-16, RF-27) antes de tocar la tienda o el almacén; busca o crea la tienda (RF-7); aplica nombre, descripción y colores (RF-12 a RF-15); procesa el logo y persiste; devuelve `ShopResponse`.
  - `readPublicShop(accountId)`: `AccountRepository.existsById` para distinguir cuenta inexistente (`ACCOUNT_NOT_FOUND`) de cuenta sin tienda (`SHOP_NOT_FOUND`); devuelve los mismos campos visuales y `logoUrl` (RF-1, RF-3, RF-24, RF-25, RF-26).
  - `readShopImage(accountId)`: cuenta inexistente → `ACCOUNT_NOT_FOUND`; sin tienda o sin logo → `LOGO_NOT_FOUND`; con logo → `ImageStorage.load(logoObjectKey)` y devuelve bytes + `contentType` (RF-19, RF-20, RF-25).
  - `logoUrl`: `null` si no hay logo; si hay, `{publicApiBaseUrl}/accounts/shops/{accountId}/image` normalizando barras con `UrlUtils` (RF-21).
  - No construye ni expone colores de contraste (RF-22).

### Controladores

- **`controller/ShopController` (modificado)**: `PUT /shop` con `consumes = MediaType.MULTIPART_FORM_DATA_VALUE`, `@Valid @ModelAttribute ShopRequest` y `@CookieValue` de sesión; mapea a `ShopDetails` y delega. `GET /shop` conserva la firma y devuelve `ShopResponse`.
- **`controller/PublicShopController` (modificado)**: `GET /shops/{accountId}` devuelve `ShopResponse`; nuevo `GET /shops/{accountId}/image` devuelve `ResponseEntity<Resource>` con `Content-Type` del almacén y sin transformar los bytes.
- Los controladores no acceden a `ShopRepository` ni a `ImageStorage`; solo llaman a `ShopService`.

### Excepciones y manejo de errores

- **`exception/ShopNotFoundException` (modificado)**: nueva fábrica `logoMissing()` con código `LOGO_NOT_FOUND` y mensaje en español. Se conservan `ownShopMissing`, `publicShopMissing`, `accountMissing`.
- **`exception/InvalidShopImageException` (nuevo)**: rechazo de logo por tipo no admitido o por tamaño mayor a 2 MB; se mapea a `400 VALIDATION_ERROR` con mensaje en español (RF-16, RF-27).
- **`exception/InvalidShopRequestException` (nuevo)**: rechazo de un guardado que combina archivo de logo y `removeLogo=true`; se mapea a `400 VALIDATION_ERROR` con mensaje en español (RF-28).
- **`exception/StorageUnavailableException` (nuevo)**: fallo de MinIO/S3; se mapea a `503 STORAGE_UNAVAILABLE`.
- **`exception/GlobalExceptionHandler` (modificado)**: agrega handlers para `InvalidShopImageException` (400), `InvalidShopRequestException` (400) y `StorageUnavailableException` (503), manteniendo los existentes. Agrega además un handler para `MaxUploadSizeExceededException` (400, `VALIDATION_ERROR`, "El logo no puede superar los 2 MB.") para el caso en que el contenedor rechace el archivo antes del controlador (RF-27).

## Orden de validación y guardado

Para garantizar que todo rechazo deje la tienda y el logo vigente sin cambios, `saveOwnShop` sigue este orden:

1. Recibe el comando ya enlazado y validado por Bean Validation (nombre, descripción y colores).
2. Resuelve la cuenta desde la sesión; sin sesión → `401`, sin efectos (RF-17).
3. Si hay archivo de logo no vacío y `removeLogo=true`, rechaza con `InvalidShopRequestException` antes de leer o escribir la tienda y antes de tocar el almacén (RF-28).
4. Si hay archivo de logo no vacío, valida tipo admitido y tamaño `<= 2 MB`; si falla, rechaza con `InvalidShopImageException` antes de leer o escribir la tienda y antes de tocar el almacén (RF-16, RF-27).
5. Lee o construye en memoria la tienda y le aplica nombre, descripción y colores (RF-7, RF-12 a RF-15).
6. Ejecuta la operación de almacén que corresponda (guardar/reemplazar, eliminar o conservar) (RF-8 a RF-11).
7. Persiste la tienda y devuelve `ShopResponse` con `logoUrl` (RF-1, RF-21).

Cualquier excepción de validación en los pasos 3 o 4 ocurre antes de `save`, por lo que no se modifican datos ni el logo vigente.

## Manejo del logo (estado deseado)

El guardado de la tienda aplica exactamente una de estas ramas, en este orden:

1. **Archivo de logo no vacío y `removeLogo=true`**: se rechaza el guardado con `400 VALIDATION_ERROR` sin alterar la tienda ni el logo vigente (RF-28).
2. **Archivo de logo con tipo o tamaño inválido**: se rechaza el guardado completo sin cambios; si supera 2 MB, se informa el rechazo (RF-16, RF-27).
3. **Archivo de logo válido y sin `removeLogo=true`**: se almacena en el almacén dedicado y se asocia a la tienda; si ya había logo, el objeto se sobreescribe en la misma clave y queda un solo logo vigente (RF-8, RF-11).
4. **Sin archivo y `removeLogo=true`**: se elimina la referencia y, best-effort, el objeto; la tienda queda sin logo (RF-9) y la consulta de imagen responde `404` (RF-20).
5. **Sin archivo y sin `removeLogo=true`**: se conserva el logo vigente sin cambios (RF-10).

En todos los casos, la identidad del dueño sale solo de la sesión (RF-17, RF-18) y la tienda sigue siendo una sola por cuenta (RF-7). Si el almacén no está disponible al guardar o leer, se responde `503` y no se persiste un cambio de tienda que dependa del logo.

## Pruebas

El repositorio ya usa Testcontainers; la persistencia se prueba contra PostgreSQL real. El almacén se simula con `@MockitoBean ImageStorage` en tests web/de aceptación y con `MinioClient` mockeado en la prueba unitaria del cliente.

- **Unitarias de dominio (`ShopTest`)**: colores por defecto cuando están en `NULL`; valores guardados prevalecen; `assignLogo`/`clearLogo`/`hasLogo`; nombre 1/80 aceptados y vacío/81 rechazados; descripción 1000 aceptada, 1001 rechazada, vacía/solo espacios → `null`; `updateDetails` actualiza `updatedAt` (RF-4, RF-8, RF-9, RF-10, RF-12, RF-13, RF-14).
- **Unitarias de DTO (`ShopDtoTest`)**: `ShopRequest` recorta y valida; patrón de color acepta/rechaza; `ShopResponse` expone `logoUrl: null` y los cinco colores (RF-4, RF-5, RF-15, RF-21, RF-22).
- **Unitarias de almacén (`MinioImageStorageTest`)**: `store` sube al bucket `shop-images` con la clave `shops/{shopId}/logo` y `contentType`; `load` devuelve stream + tipo; `delete` borra; fallos → `StorageUnavailableException` (RF-8, RF-11, RF-19).
- **Unitarias de servicio (`ShopServiceTest`)** con repositorios, `SessionService` e `ImageStorage` mockeados:
  - sin sesión → `NotAuthenticatedException` sin tocar repositorios ni almacén (RF-17);
  - alta y segundo guardado actualizan la misma tienda (RF-7);
  - cuenta B no modifica la tienda de A (RF-18);
  - logo nuevo guarda y asocia; reemplazo mantiene un solo logo; `removeLogo=true` limpia y borra; sin archivo ni `removeLogo` conserva (RF-8, RF-9, RF-10, RF-11);
  - tipo inválido → `InvalidShopImageException` sin persistir ni invocar `ImageStorage.store` (RF-16);
  - archivo de exactamente 2 MB se acepta y archivo de 2 MB + 1 byte → `InvalidShopImageException` sin `save` ni `store` (RF-27);
  - archivo de logo + `removeLogo=true` → `InvalidShopRequestException` sin `save`, sin `store` y sin `delete` (RF-28);
  - consulta propia sin tienda y consulta pública sin tienda dan mensajes distintos (RF-23, RF-24);
  - cuenta inexistente → `ACCOUNT_NOT_FOUND`; imagen sin logo → `LOGO_NOT_FOUND` (RF-25, RF-20);
  - `logoUrl` absoluta y `null` cuando no hay logo (RF-21);
  - respuesta pública sin `email` (RF-26).
- **Web con MockMvc (`ShopControllerTest`)**: `GET /accounts/shop` con/sin cookie; `PUT /accounts/shop` multipart válido → 200; nombre/descripción/color inválidos → 400 sin guardar; logo de tipo inválido → 400 (RF-6, RF-12, RF-13, RF-14, RF-15, RF-16); logo de más de 2 MB → 400 con mensaje de rechazo y sin guardar (RF-27); archivo + `removeLogo=true` → 400 sin cambios (RF-28); `GET /accounts/shops/{accountId}` público; `GET /accounts/shops/{accountId}/image` 200 con `Content-Type` y 404 sin logo (RF-19, RF-20).
- **Integración con Testcontainers (`ShopRepositoryTest`)**: `findByAccountId`, unicidad por cuenta, mismo `name` en dos cuentas permitido, migraciones `V1`–`V4` con `ddl-auto: validate`, columnas nuevas nullable (RF-1, RF-4, RF-7).
- **Aceptación (`AccountShopAcceptanceTest`)**: cuenta + sesión sembradas; `PUT` multipart con colores y logo (almacén simulado) → tienda propia devuelve los cinco colores y `logoUrl`; segundo `PUT` no crea segunda tienda; `GET` público anónimo devuelve los mismos campos visuales sin `email`; `GET` imagen devuelve bytes y tipo; `removeLogo=true` deja `logoUrl: null` e imagen 404; logo de más de 2 MB → 400 y la tienda conserva sus datos y logo vigente; archivo + `removeLogo=true` → 400 sin cambios; sin cookie → 401; cuenta B no altera A (RF-1 a RF-28).
- **No regresión**: `GET /accounts/session`, `POST /accounts/logout`, `GET /accounts/shops/{accountId}` y CORS `GET` desde el origen del storefront siguen en verde.
- **Cierre**: `./mvnw verify` (Checkstyle + tests + JaCoCo ≥ 80 %).

## Riesgos

- **Límite de 2 MB**: el contenedor puede rechazar el archivo antes del controlador (`MaxUploadSizeExceededException`); se mapea a `400 VALIDATION_ERROR` con mensaje en español y no hay cambios porque el guardado no llega al servicio. La validación explícita del servicio refuerza el mismo resultado si el límite del contenedor se relajara.
- **Archivo de logo + `removeLogo=true`**: se rechaza en el paso 3 del servicio, antes de leer o escribir la tienda y antes de tocar el almacén; no deja cambios parciales.
- **CORS y `PUT`**: `CorsConfig` no permite `PUT`; el flujo previsto es `panel-web` → `panel-api` → `account-api` (servidor-a-servidor), no navegador directo. Si se requiriera `PUT` desde navegador, debe coordinarse con `infra`/CORS en otro corte.
- **Consistencia almacén/base**: el almacén de imágenes no participa de la transacción de base. Si falla la persistencia después de subir, el objeto queda sin referencia; la clave determinista lo sobreescribe en el siguiente guardado. El borrado de objetos es best-effort y no revierte el cambio de base.
- **Fallo de MinIO/S3**: se responde `503`; no se corrompen datos. La spec 007 de `infra` ya prevé indisponibilidad momentánea.
- **Tiendas existentes (V3)**: sin colores guardados devuelven los valores por defecto; no se migran datos.
- **Cobertura**: el código nuevo debe quedar cubierto para no bajar del 80 % exigido por JaCoCo.
- **Checkstyle**: líneas ≤ 120, sin tabs, imports explícitos; los mensajes visibles en español y los identificadores en inglés.

## Trazabilidad RF → plan/pruebas

| RF | Cubierto en | Prueba prevista |
|---|---|---|
| RF-1 | `ShopResponse` compartido; `ShopService` construye la misma respuesta en propia y pública | `ShopControllerTest`, aceptación |
| RF-2 | `ShopController.GET /shop` | `ShopControllerTest`, aceptación |
| RF-3 | `PublicShopController.GET /shops/{accountId}` público | `ShopControllerTest`, aceptación |
| RF-4 | `Shop` con colores nullable; `ShopResponse` resuelve defaults | `ShopTest`, `ShopControllerTest` |
| RF-5 | `ShopResponse.logoUrl = null` sin logo | `ShopDtoTest`, aceptación |
| RF-6 | `ShopController.PUT` multipart con `ShopRequest` | `ShopControllerTest` multipart |
| RF-7 | `ShopService.saveOwnShop` upsert sobre `findByAccountId` | `ShopServiceTest`, aceptación |
| RF-8 | `ImageStorage.store` + `Shop.assignLogo` | `ShopServiceTest`, `MinioImageStorageTest` |
| RF-9 | Rama `removeLogo=true`: `clearLogo` + `ImageStorage.delete` | `ShopServiceTest`, aceptación |
| RF-10 | Rama sin archivo ni `removeLogo`: conserva `logoObjectKey` | `ShopServiceTest` |
| RF-11 | Clave determinista `shops/{shopId}/logo`; un solo objeto vigente | `MinioImageStorageTest`, `ShopServiceTest` |
| RF-12 | `ShopRequest`/`Shop` validan nombre 1..80 tras recortar | `ShopTest`, `ShopControllerTest` 400 |
| RF-13 | Descripción ≤1000 tras recortar; vacía/solo espacios → ausente | `ShopTest`, `ShopControllerTest` |
| RF-14 | Descripción >1000 rechazada sin guardar | `ShopTest`, `ShopControllerTest` 400 |
| RF-15 | `@Pattern` hex `#` + 6 dígitos en cada color | `ShopDtoTest`, `ShopControllerTest` 400 |
| RF-16 | Tipo de logo distinto de PNG/JPG/WebP → 400 | `ShopServiceTest`, `ShopControllerTest` |
| RF-17 | Dueño solo desde sesión; sin sesión → 401 sin efectos | `ShopServiceTest`, aceptación |
| RF-18 | Escritura acotada a la cuenta autenticada | `ShopServiceTest`, aceptación |
| RF-19 | `GET /shops/{accountId}/image` con `Content-Type` y bytes sin transformar | `MinioImageStorageTest`, aceptación |
| RF-20 | Tienda sin logo → 404 `LOGO_NOT_FOUND` | `ShopServiceTest`, `ShopControllerTest` |
| RF-21 | `logoUrl` absoluta o `null` | `ShopServiceTest`, `ShopControllerTest` |
| RF-22 | Sin columnas ni campos de texto/contraste; solo cinco colores | `ShopDtoTest`, aceptación |
| RF-23 | Tienda propia sin tienda → 404 con mensaje propio | `ShopServiceTest`, aceptación |
| RF-24 | Tienda pública sin tienda → 404 con mensaje propio | `ShopServiceTest`, aceptación |
| RF-25 | Cuenta inexistente en tienda pública o imagen → `ACCOUNT_NOT_FOUND` | `ShopServiceTest`, `ShopControllerTest` |
| RF-26 | Respuesta pública sin correo ni credenciales | `ShopControllerTest`, aceptación |
| RF-27 | Multipart 2 MB + validación de tamaño previa a persistir; 400 sin cambios | `ShopServiceTest`, `ShopControllerTest`, aceptación |
| RF-28 | Combinación archivo + `removeLogo=true` rechazada antes de persistir; 400 sin cambios | `ShopServiceTest`, `ShopControllerTest`, aceptación |

## Cobertura de requisitos

Los 28 RF de `spec.md` están cubiertos por este plan: los 26 requisitos del corte anterior más RF-27 (límite de 2 MB) y RF-28 (rechazo de archivo + `removeLogo=true`). No quedan comportamientos sin decisión ni marcadores pendientes.
