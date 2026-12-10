# UML 003 — Personalización y logo de la tienda

Diagramas del diseño descrito en `plan.md` / `tasks.md` para `account-api`, en la rama `003/feat-shop-customization-logo`. La organización es **Layered** (`controller` / `service` / `repository` / `model` (+ `model/dto`) / `config` / `exception`) con las extensiones `client/storage` para MinIO/S3 y `util/UrlUtils` para la URL pública. El dominio Shop se identifica por nombres de clase (`Shop*`) sin crear paquetes por capacidad.

## Flujo: guardar la tienda y servir el logo

El vendedor guarda con `PUT /accounts/shop` enviando la cookie `fes_session` y un cuerpo `multipart/form-data` con `name`, `description`, `headerBackground`, `headerBorder`, `primary`, `accent`, `componentBorder`, `logo` opcional y `removeLogo` opcional. El servicio valida primero la combinación archivo + `removeLogo=true` y el tipo/tamaño del logo (máximo 2 MB = 2 097 152 bytes); solo si todo es válido toca la tienda o el almacén. Un visitante anónimo consulta `GET /accounts/shops/{accountId}` y descarga `GET /accounts/shops/{accountId}/image` sin cookie.

```mermaid
sequenceDiagram
    actor Seller as Vendedor (panel)
    actor Visitor as Visitante anónimo
    participant Controller as ShopController
    participant ShopService
    participant SessionService
    participant ShopRepo as ShopRepository
    participant AccountRepo as AccountRepository
    participant Storage as ImageStorage

    Seller->>Controller: PUT /accounts/shop (Cookie fes_session)\nmultipart: name, description, 5 colores, logo?, removeLogo?
    Controller->>Controller: valida ShopRequest (@Valid, trim, hex)
    alt request inválido (nombre/descripción/color)
        Controller-->>Seller: 400 VALIDATION_ERROR (mensaje en español)
    else request válido
        Controller->>ShopService: saveOwnShop(sessionId, details)
        ShopService->>SessionService: read(sessionId)
        alt sin sesión válida
            ShopService-->>Controller: NotAuthenticatedException
            Controller-->>Seller: 401 AUTH_REQUIRED (sin efectos)
        else autenticado
            alt logo no vacío y removeLogo=true
                ShopService-->>Controller: InvalidShopRequestException
                Controller-->>Seller: 400 "No puedes subir un logo y quitarlo en la misma operación."
            else logo no vacío con tipo no admitido o tamaño > 2 MB
                ShopService-->>Controller: InvalidShopImageException
                Controller-->>Seller: 400 "El logo debe ser PNG, JPG o WebP." / "El logo no puede superar los 2 MB."
            else validación de logo correcta
                ShopService->>ShopRepo: findByAccountId(accountId)
                alt no existe tienda
                    ShopService->>ShopService: Shop.open(...) con colores
                else tienda existente
                    ShopService->>ShopService: updateDetails(...) con colores
                end
                alt archivo de logo válido
                    ShopService->>Storage: store(shopId, file) clave shops/{shopId}/logo
                    Storage-->>ShopService: StoredImage(objectKey, contentType)
                    ShopService->>ShopService: assignLogo(objectKey)
                else removeLogo=true sin archivo
                    ShopService->>Storage: delete(logoObjectKey) best-effort
                    ShopService->>ShopService: clearLogo()
                else sin archivo y sin removeLogo
                    ShopService->>ShopService: conserva logoObjectKey
                end
                alt fallo del almacén al guardar
                    Storage-->>ShopService: StorageUnavailableException
                    ShopService-->>Controller: StorageUnavailableException
                    Controller-->>Seller: 503 STORAGE_UNAVAILABLE (sin cambios de tienda)
                else guardado correcto
                    ShopService->>ShopRepo: save(shop)
                    ShopService-->>Controller: ShopResponse(colores, logoUrl)
                    Controller-->>Seller: 200 {name, description, 5 colores, logoUrl}
                end
            end
        end
    end

    Seller->>Controller: GET /accounts/shop (Cookie fes_session)
    Controller->>ShopService: readOwnShop(sessionId)
    ShopService->>SessionService: read(sessionId)
    alt sin sesión
        ShopService-->>Controller: NotAuthenticatedException
        Controller-->>Seller: 401 AUTH_REQUIRED
    else sin tienda
        ShopService-->>Controller: ShopNotFoundException.ownShopMissing()
        Controller-->>Seller: 404 SHOP_NOT_FOUND "Todavía no configuraste tu tienda."
    else con tienda
        ShopService-->>Controller: ShopResponse(colores, logoUrl)
        Controller-->>Seller: 200 {name, description, 5 colores, logoUrl}
    end

    Visitor->>Controller: GET /accounts/shops/{accountId} (público, sin cookie)
    Controller->>ShopService: readPublicShop(accountId)
    ShopService->>AccountRepo: existsById(accountId)
    alt cuenta inexistente
        ShopService-->>Controller: ShopNotFoundException.accountMissing()
        Controller-->>Visitor: 404 ACCOUNT_NOT_FOUND "La cuenta indicada no existe."
    else cuenta existe, sin tienda
        ShopService-->>Controller: ShopNotFoundException.publicShopMissing()
        Controller-->>Visitor: 404 SHOP_NOT_FOUND "Ese vendedor todavía no tiene tienda."
    else cuenta con tienda
        ShopService-->>Controller: ShopResponse(colores, logoUrl)
        Controller-->>Visitor: 200 {name, description, 5 colores, logoUrl} (sin email)
    end

    Visitor->>Controller: GET /accounts/shops/{accountId}/image (público, sin cookie)
    Controller->>ShopService: readShopImage(accountId)
    ShopService->>AccountRepo: existsById(accountId)
    alt cuenta inexistente
        ShopService-->>Controller: ShopNotFoundException.accountMissing()
        Controller-->>Visitor: 404 ACCOUNT_NOT_FOUND
    else tienda sin logo
        ShopService-->>Controller: ShopNotFoundException.logoMissing()
        Controller-->>Visitor: 404 LOGO_NOT_FOUND "Ese vendedor todavía no tiene logo."
    else tienda con logo
        ShopService->>Storage: load(logoObjectKey)
        Storage-->>ShopService: ShopImageContentDetails(resource, contentType)
        ShopService-->>Controller: ShopImageContentDetails
        Controller-->>Visitor: 200 bytes + Content-Type (sin transformar)
    end
```

## Estructura de clases

Clases previstas del paquete `com.friendlyeshop.account` para este corte. Se muestran las relaciones arquitectónicas relevantes (colaboradores, repositorios, almacén y contratos públicos) y se omiten dependencias transitivas ya explicadas por un colaborador principal.

```mermaid
classDiagram
    direction TB

    class ShopController {
        -ShopService shopService
        +getOwn(sessionId) ShopResponse
        +saveOwn(sessionId, request) ShopResponse
    }

    class PublicShopController {
        -ShopService shopService
        +getPublic(accountId) ShopResponse
        +getImage(accountId) ResponseEntity~Resource~
    }

    class ShopService {
        -ShopRepository shopRepository
        -AccountRepository accountRepository
        -SessionService sessionService
        -ImageStorage imageStorage
        -AuthProperties authProperties
        +readOwnShop(sessionId) ShopResponse
        +saveOwnShop(sessionId, details) ShopResponse
        +readPublicShop(accountId) ShopResponse
        +readShopImage(accountId) ShopImageContentDetails
        -resolveAccountId(sessionId) UUID
        -validateLogo(details) void
        -logoUrl(accountId, shop) String
    }

    class SessionService {
        +read(sessionId) SessionResponse
    }

    class Shop {
        <<entity>>
        +NAME_MAX_LENGTH : int = 80
        +DESCRIPTION_MAX_LENGTH : int = 1000
        +HEX_COLOR_PATTERN : String
        +DEFAULT_HEADER_BACKGROUND : String = "#f8f6f3"
        +DEFAULT_HEADER_BORDER : String = "#3f3a35"
        +DEFAULT_PRIMARY : String = "#5b544e"
        +DEFAULT_ACCENT : String = "#bd7228"
        +DEFAULT_COMPONENT_BORDER : String = "#d9d3cd"
        -UUID id
        -UUID accountId
        -String name
        -String description
        -String headerBackground
        -String headerBorder
        -String primaryColor
        -String accentColor
        -String componentBorder
        -String logoObjectKey
        -Instant createdAt
        -Instant updatedAt
        +open(accountId, details, now)$ Shop
        +updateDetails(details, now) void
        +assignLogo(objectKey) void
        +clearLogo() void
        +hasLogo() boolean
    }

    class ShopRequest {
        <<record>>
        +String name
        +String description
        +String headerBackground
        +String headerBorder
        +String primary
        +String accent
        +String componentBorder
        +MultipartFile logo
        +Boolean removeLogo
    }

    class ShopDetails {
        <<record>>
        +String name
        +String description
        +ShopThemeDetails theme
        +MultipartFile logo
        +boolean removeLogo
    }

    class ShopThemeDetails {
        <<record>>
        +String headerBackground
        +String headerBorder
        +String primary
        +String accent
        +String componentBorder
    }

    class ShopResponse {
        <<record>>
        +String name
        +String description
        +String headerBackground
        +String headerBorder
        +String primary
        +String accent
        +String componentBorder
        +String logoUrl
    }

    class ShopImageContentDetails {
        <<record>>
        +Resource resource
        +String contentType
    }

    class ErrorResponse {
        <<record>>
        +String error
        +String message
    }

    class ImageStorage {
        <<interface>>
        +store(shopId, file) StoredImage
        +load(objectKey) ShopImageContentDetails
        +delete(objectKey) void
    }

    class StoredImage {
        <<record>>
        +String objectKey
        +String contentType
    }

    class MinioClient {
        <<external>>
    }

    class MinioImageStorage {
        -MinioClient minioClient
        -StorageProperties properties
        +store(shopId, file) StoredImage
        +load(objectKey) ShopImageContentDetails
        +delete(objectKey) void
    }

    class StorageProperties {
        <<ConfigurationProperties>>
        +String endpoint
        +String bucket
        +String accessKey
        +String secretKey
    }

    class StorageConfig {
        <<Configuration>>
        +minioClient(properties) MinioClient
    }

    class AuthProperties {
        <<ConfigurationProperties>>
        +String publicApiBaseUrl
    }

    class UrlUtils {
        <<utility>>
        +join(base, path)$ String
    }

    class ShopNotFoundException {
        <<exception>>
        +String error
        +String message
        +ownShopMissing()$ ShopNotFoundException
        +publicShopMissing()$ ShopNotFoundException
        +accountMissing()$ ShopNotFoundException
        +logoMissing()$ ShopNotFoundException
    }

    class InvalidShopImageException {
        <<exception>>
    }

    class InvalidShopRequestException {
        <<exception>>
    }

    class StorageUnavailableException {
        <<exception>>
    }

    class GlobalExceptionHandler {
        <<RestControllerAdvice>>
        +handleNotFound(ex) ErrorResponse
        +handleNotAuthenticated(ex) ErrorResponse
        +handleValidation(ex) ErrorResponse
        +handleInvalidImage(ex) ErrorResponse
        +handleInvalidRequest(ex) ErrorResponse
        +handleMaxUpload(ex) ErrorResponse
        +handleStorageUnavailable(ex) ErrorResponse
    }

    class ShopRepository {
        <<interface>>
        +findByAccountId(accountId) Optional~Shop~
    }

    class AccountRepository {
        <<interface>>
        +existsById(accountId) boolean
    }

    class SessionCookieWriter {
        <<component>>
        +COOKIE_NAME : String = "fes_session"
    }

    ShopController --> ShopService
    PublicShopController --> ShopService
    ShopController ..> ShopRequest
    ShopController ..> ShopResponse
    ShopController ..> SessionCookieWriter : COOKIE_NAME
    ShopService --> ShopRepository
    ShopService --> AccountRepository
    ShopService --> SessionService
    ShopService --> ImageStorage
    ShopService --> AuthProperties
    ShopService --> UrlUtils
    ShopService ..> Shop
    ShopService ..> ShopDetails
    ShopService ..> ShopResponse
    ShopService ..> ShopImageContentDetails
    ShopService ..> ShopNotFoundException
    ShopService ..> InvalidShopImageException
    ShopService ..> InvalidShopRequestException
    ShopService ..> StorageUnavailableException
    ShopDetails ..> ShopThemeDetails
    ShopRepository ..> Shop
    ImageStorage <|.. MinioImageStorage
    MinioImageStorage --> StorageProperties
    MinioImageStorage --> MinioClient
    StorageConfig ..> StorageProperties
    StorageConfig ..> MinioClient : creates
    GlobalExceptionHandler ..> ShopNotFoundException
    GlobalExceptionHandler ..> NotAuthenticatedException
    GlobalExceptionHandler ..> InvalidShopImageException
    GlobalExceptionHandler ..> InvalidShopRequestException
    GlobalExceptionHandler ..> StorageUnavailableException
    GlobalExceptionHandler ..> ErrorResponse
    JpaRepository <|-- ShopRepository
    JpaRepository <|-- AccountRepository
```

## Notas de contrato

- **Prefijo**: `ApiPathConfig` publica todo `controller/` bajo `/accounts`; `ShopController` declara `/shop` y `PublicShopController` declara `/shops`.
- **Sesión**: cookie `fes_session` (HttpOnly, SameSite=Lax, Path=/) resuelta con `SessionService.read`; no se inventa autenticación y no se modifica CORS ni `ApiPathConfig`.
- **Guardado (upsert)**: `PUT /accounts/shop` → `200 {name, description|null, headerBackground, headerBorder, primary, accent, componentBorder, logoUrl|null}`; crea si no existe y actualiza si existe; una sola fila por cuenta (`UNIQUE (account_id)`).
- **Límite de logo**: máximo 2 MB (2 097 152 bytes) por `spring.servlet.multipart.max-file-size: 2MB` y validación explícita del servicio. Un archivo mayor se rechaza con `400 VALIDATION_ERROR` y no deja cambios.
- **Conflicto de logo**: un archivo de logo no vacío junto con `removeLogo=true` se rechaza con `400 VALIDATION_ERROR` antes de leer o escribir la tienda y antes de tocar el almacén.
- **Almacén**: `ImageStorage` usa clave determinista `shops/{shopId}/logo`; un logo nuevo sobreescribe el anterior y queda un solo objeto vigente. Configuración `fes.storage.*` con `S3_ENDPOINT`, `S3_BUCKET`, `S3_ACCESS_KEY` y `S3_SECRET_KEY`; los secretos no se exponen al consumidor.
- **Consulta propia**: `GET /accounts/shop` → `200` con los campos visuales o `404` si aún no hay tienda; `401` sin sesión.
- **Consulta pública**: `GET /accounts/shops/{accountId}` sin sesión → `200` con los mismos campos visuales o `404` (cuenta inexistente vs vendedor sin tienda, con mensajes distintos); nunca `email` ni credenciales.
- **Imagen del logo**: `GET /accounts/shops/{accountId}/image` sin sesión → `200` bytes + `Content-Type` sin transformaciones, o `404` (`ACCOUNT_NOT_FOUND`/`LOGO_NOT_FOUND`).
- **URL del logo**: absoluta, `{PUBLIC_API_BASE_URL}/accounts/shops/{accountId}/image`, construida con `AuthProperties.publicApiBaseUrl` y `UrlUtils`; `null` cuando no hay logo.
- **Validación**: `name` obligatorio `1..80` tras recorte; `description` opcional `<=1000` tras recorte y vacía/solo espacios → `null`; cada color `^#[0-9a-fA-F]{6}$`; `400 VALIDATION_ERROR` con mensaje en español.
- **Persistencia**: migración `V4__add_shop_customization.sql` agrega `header_background`, `header_border`, `primary_color`, `accent_color`, `component_border` (`VARCHAR(7)`) y `logo_object_key` (`VARCHAR(255)`), nullable y compatible con `ddl-auto: validate`; las tiendas existentes devuelven los colores por defecto.
