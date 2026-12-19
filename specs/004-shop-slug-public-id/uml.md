# UML 004 — Slug y public_id de tienda

Diagramas del diseño descrito en `plan.md` / `tasks.md` para `account-api`. La organización es **Layered** (`controller/`, `service/`, `repository/`, `model/`, `model/dto/`, `config/`, `exception/`) con la extensión `validation/` para las reglas reutilizables de `slug`. El dominio Shop se identifica por nombres de clase (`Shop*`) sin crear paquetes por capacidad ni un paquete `shop/`. La entidad `Shop` es la única tabla afectada (`shops`); no se escriben tablas de otros dominios ni se añaden capas o tipos fuera del plan.

## Flujo principal: guardar tienda propia y resolver tienda pública

El vendedor guarda su tienda con `PUT /accounts/shop` enviando la cookie `fes_session` y un cuerpo `multipart/form-data` con `name`, `description`, los cinco colores del tema, `logo`/`removeLogo` opcionales y `slug` y `publicId` opcionales. La cuenta se resuelve solo desde la sesión. Al crear se genera un `publicId` base62 de 4 caracteres con reintento y se ignora el `publicId` recibido; al actualizar se conserva el `publicId` vigente y se rechaza si difiere. El `slug` provisto se valida (formato, longitud, guiones y reservados) o se autogenera desde el nombre con fallback `shop-<publicId en minúsculas>`. Un visitante anónimo resuelve la tienda por los últimos 4 caracteres de `GET /accounts/shops/{shopSlug}`, por `GET /accounts/shops/by-account/{sellerAccountId}` o descarga la imagen con `GET /accounts/shops/{sellerAccountId}/image`.

```mermaid
sequenceDiagram
    actor Seller as Vendedor (panel)
    actor Visitor as Visitante anónimo
    participant Controller as ShopController
    participant ShopService
    participant SessionService
    participant SlugService as ShopSlugService
    participant Validator as ShopSlugValidator
    participant IdGen as ShopPublicIdGenerator
    participant ShopRepo as ShopRepository
    participant AccountRepo as AccountRepository
    participant Shop as Shop

    Seller->>Controller: PUT /accounts/shop (Cookie fes_session)\nmultipart: name, description, tema, logo?, removeLogo?, slug?, publicId?
    Controller->>Controller: valida ShopRequest (@Valid, trim de slug y campos)
    alt request inválido (validaciones existentes RF-33)
        Controller-->>Seller: 400 VALIDATION_ERROR (mensaje en español)
    else request válido
        Controller->>ShopService: saveOwnShop(sessionId, ShopDetails.from(request))
        ShopService->>SessionService: read(sessionId)
        alt sin sesión válida
            ShopService-->>Controller: NotAuthenticatedException
            Controller-->>Seller: 401 AUTH_REQUIRED "Necesitás iniciar sesión para administrar tu tienda." (sin efectos)
        else autenticado (accountId tomado solo de la sesión)
            ShopService->>ShopService: validateLogo(details) (reglas existentes)
            ShopService->>ShopRepo: findByAccountId(accountId)
            alt tienda existente (actualización)
                alt publicId recibido no nulo y distinto del vigente
                    ShopService-->>Controller: InvalidShopRequestException
                    Controller-->>Seller: 400 VALIDATION_ERROR "El identificador público de la tienda no se puede cambiar." (sin guardar)
                else publicId nulo o igual al vigente
                    ShopService->>SlugService: resolveSlug(details.slug(), details.name(), shop.publicId)
                    alt slug provisto inválido o reservado
                        SlugService->>Validator: validate(slug)
                        Validator-->>SlugService: InvalidShopRequestException
                        SlugService-->>ShopService: InvalidShopRequestException
                        ShopService-->>Controller: InvalidShopRequestException
                        Controller-->>Seller: 400 VALIDATION_ERROR (mensaje en español, sin guardar)
                    else slug válido o autogenerado con fallback
                        SlugService-->>ShopService: resolvedSlug
                        ShopService->>Shop: updateDetails(details, resolvedSlug, now)
                        Note over Shop: conserva publicId vigente (inmutable)
                    end
                end
            else sin tienda (creación)
                ShopService->>IdGen: generate()
                loop hasta obtener un publicId libre
                    IdGen->>ShopRepo: existsByPublicId(candidate)
                    ShopRepo-->>IdGen: boolean
                end
                IdGen-->>ShopService: publicId (4 chars base62, ignora el recibido)
                ShopService->>SlugService: resolveSlug(details.slug(), details.name(), publicId)
                alt slug provisto inválido o reservado
                    SlugService->>Validator: validate(slug)
                    Validator-->>SlugService: InvalidShopRequestException
                    SlugService-->>ShopService: InvalidShopRequestException
                    ShopService-->>Controller: InvalidShopRequestException
                    Controller-->>Seller: 400 VALIDATION_ERROR (sin guardar)
                else slug válido o autogenerado con fallback shop-<publicId>
                    SlugService-->>ShopService: resolvedSlug
                    ShopService->>Shop: open(accountId, details, ShopIdentityDetails.from(resolvedSlug, publicId), now)
                end
            end
            alt rechazo previo (slug inválido/reservado o publicId distinto)
                Note over ShopService: no se persiste ni se modifica la tienda
            else guardado procede
                ShopService->>ShopService: applyLogo(shop, details) (store/assignLogo o delete/clearLogo)
                ShopService->>ShopRepo: save(shop)
                ShopRepo-->>ShopService: Shop persistida
                ShopService->>ShopService: ShopResponse.from(shop, logoUrl)
                ShopService-->>Controller: ShopResponse(sellerAccountId, slug, publicId, name, description, theme, logoUrl)
                Controller-->>Seller: 200 JSON {sellerAccountId, slug, publicId, name, description, theme, logoUrl}
            end
        end
    end

    Visitor->>Controller: GET /accounts/shops/{shopSlug} (público, sin cookie)
    Controller->>ShopService: readPublicShopBySlug(shopSlug)
    alt identificador con formato UUID, < 4 chars o últimos 4 no ^[A-Za-z0-9]{4}$
        ShopService-->>Controller: ShopNotFoundException.shopLinkMissing()
        Controller-->>Visitor: 404 SHOP_NOT_FOUND "La tienda indicada no existe."
    else últimos 4 caracteres base62 válidos
        ShopService->>ShopRepo: findByPublicId(ultimos4)
        alt publicId inexistente
            ShopService-->>Controller: ShopNotFoundException.shopLinkMissing()
            Controller-->>Visitor: 404 SHOP_NOT_FOUND "La tienda indicada no existe."
        else tienda encontrada
            ShopService-->>Controller: ShopResponse.from(shop, logoUrl) con el slug actual
            Controller-->>Visitor: 200 JSON {sellerAccountId, slug, publicId, name, description, theme, logoUrl} (sin email ni credenciales)
        end
    end

    Visitor->>Controller: GET /accounts/shops/by-account/{sellerAccountId} (público, sin cookie)
    Controller->>ShopService: readPublicShop(sellerAccountId)
    ShopService->>AccountRepo: existsById(sellerAccountId)
    alt cuenta inexistente
        ShopService-->>Controller: ShopNotFoundException.accountMissing()
        Controller-->>Visitor: 404 ACCOUNT_NOT_FOUND "La cuenta indicada no existe."
    else cuenta existente
        ShopService->>ShopRepo: findByAccountId(sellerAccountId)
        alt cuenta sin tienda
            ShopService-->>Controller: ShopNotFoundException.publicShopMissing()
            Controller-->>Visitor: 404 SHOP_NOT_FOUND "Ese vendedor todavía no tiene tienda."
        else tienda existe
            ShopService-->>Controller: ShopResponse.from(shop, logoUrl)
            Controller-->>Visitor: 200 JSON (mismos campos públicos, sin email ni credenciales)
        end
    end

    Visitor->>Controller: GET /accounts/shops/{sellerAccountId}/image (público, sin cookie)
    Controller->>ShopService: readShopImage(sellerAccountId)
    ShopService->>AccountRepo: existsById(sellerAccountId)
    alt sin cuenta, sin tienda o sin logo
        ShopService-->>Controller: ShopNotFoundException (accountMissing / logoMissing)
        Controller-->>Visitor: 404 (contrato existente sin cambios)
    else con logo
        ShopService-->>Controller: ShopImageContentDetails(resource, contentType)
        Controller-->>Visitor: 200 bytes + Content-Type (sin transformar)
    end
```

## Estructura de clases

Clases previstas del paquete `com.friendlyeshop.account` para este corte. Se muestran las relaciones arquitectónicas relevantes (colaboradores, repositorios, validación, generación y contratos públicos). Por higiene de relaciones no se duplican dependencias transitivas: `ShopService --> ShopSlugService` y `ShopSlugService --> ShopSlugValidator` explican la validación de `slug`, y `ShopService --> ShopPublicIdGenerator` y `ShopPublicIdGenerator --> ShopRepository` explican la generación de `publicId`; `ShopService` no repite el acceso a `Shop` ya descrito por `ShopRepository`, salvo la creación/mutación del agregado que es regla del servicio.

```mermaid
classDiagram
    direction TB

    class ShopController {
        -ShopService shopService
        +ownShop(sessionId) ShopResponse
        +saveOwnShop(sessionId, request) ShopResponse
    }

    class PublicShopController {
        -ShopService shopService
        +publicShopBySlug(shopSlug) ShopResponse
        +publicShopByAccount(sellerAccountId) ShopResponse
        +publicShopImage(sellerAccountId) ResponseEntity~Resource~
    }

    class ShopService {
        -ShopRepository shopRepository
        -AccountRepository accountRepository
        -SessionService sessionService
        -ImageStorage imageStorage
        -AuthProperties authProperties
        -ShopSlugService shopSlugService
        -ShopPublicIdGenerator shopPublicIdGenerator
        +readOwnShop(sessionId) ShopResponse
        +saveOwnShop(sessionId, details) ShopResponse
        +readPublicShopBySlug(shopSlug) ShopResponse
        +readPublicShop(accountId) ShopResponse
        +readShopImage(accountId) ShopImageContentDetails
        -validateLogo(details) void
        -applyLogo(shop, details) void
        -requireAccountId(sessionId) UUID
        -response(shop, accountId) ShopResponse
        -logoUrl(shop, accountId) String
    }

    class ShopSlugService {
        +normalizeFromName(name) String
        +resolveSlug(requestedSlug, name, publicId) String
    }

    class ShopSlugValidator {
        <<component>>
        +validate(slug) void
        -RESERVED : Set~String~
    }

    class ShopPublicIdGenerator {
        +generate() String
    }

    class SessionService {
        +read(sessionId) SessionResponse
    }

    class Shop {
        <<entity>>
        +PUBLIC_ID_LENGTH : int = 4
        +SLUG_MAX_LENGTH : int = 80
        +NAME_MAX_LENGTH : int = 80
        -UUID id
        -UUID accountId
        -String slug
        -String publicId
        -String name
        -String description
        -ShopTheme theme
        -String logoObjectKey
        -Instant createdAt
        -Instant updatedAt
        +open(accountId, details, identity, now)$ Shop
        +updateDetails(details, resolvedSlug, now) void
        +assignLogo(objectKey) void
        +clearLogo() void
        +hasLogo() boolean
    }

    class ShopTheme {
        <<entity>>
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
        +String slug
        +String publicId
    }

    class ShopDetails {
        <<record>>
        +String name
        +String description
        +ShopThemeDetails theme
        +MultipartFile logo
        +boolean removeLogo
        +String slug
        +String publicId
        +from(request)$ ShopDetails
    }

    class ShopThemeDetails {
        <<record>>
        +String headerBackground
        +String headerBorder
        +String primary
        +String accent
        +String componentBorder
    }

    class ShopIdentityDetails {
        <<record>>
        +String slug
        +String publicId
        +from(slug, publicId)$ ShopIdentityDetails
    }

    class ShopResponse {
        <<record>>
        +UUID sellerAccountId
        +String slug
        +String publicId
        +String name
        +String description
        +ShopThemeResponse theme
        +String logoUrl
        +from(shop, logoUrl)$ ShopResponse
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

    class SessionCookieWriter {
        <<component>>
        +COOKIE_NAME : String = "fes_session"
    }

    class AuthProperties {
        <<ConfigurationProperties>>
        +String publicApiBaseUrl
    }

    class ImageStorage {
        <<interface>>
        +store(shopId, file) StoredImage
        +load(objectKey) ShopImageContentDetails
        +delete(objectKey) void
    }

    class ShopRepository {
        <<interface>>
        +findByAccountId(accountId) Optional~Shop~
        +findByPublicId(publicId) Optional~Shop~
        +existsByPublicId(publicId) boolean
    }

    class AccountRepository {
        <<interface>>
        +existsById(accountId) boolean
    }

    class ShopNotFoundException {
        <<exception>>
        +SHOP_NOT_FOUND : String = "SHOP_NOT_FOUND"
        +ACCOUNT_NOT_FOUND : String = "ACCOUNT_NOT_FOUND"
        +LOGO_NOT_FOUND : String = "LOGO_NOT_FOUND"
        +ownShopMissing()$ ShopNotFoundException
        +publicShopMissing()$ ShopNotFoundException
        +accountMissing()$ ShopNotFoundException
        +logoMissing()$ ShopNotFoundException
        +shopLinkMissing()$ ShopNotFoundException
    }

    class InvalidShopRequestException {
        <<exception>>
    }

    class InvalidShopImageException {
        <<exception>>
    }

    class NotAuthenticatedException {
        <<exception>>
    }

    class GlobalExceptionHandler {
        <<RestControllerAdvice>>
    }

    ShopController --> ShopService
    PublicShopController --> ShopService
    ShopController ..> ShopRequest
    ShopController ..> ShopDetails : from(request)
    ShopController ..> ShopResponse
    ShopController ..> SessionCookieWriter : COOKIE_NAME
    ShopService --> ShopRepository
    ShopService --> AccountRepository
    ShopService --> SessionService
    ShopService --> ImageStorage
    ShopService --> AuthProperties
    ShopService --> ShopSlugService
    ShopService --> ShopPublicIdGenerator
    ShopService ..> Shop : open/updateDetails
    ShopService ..> ShopDetails
    ShopService ..> ShopIdentityDetails
    ShopService ..> ShopResponse : from(shop, logoUrl)
    ShopService ..> ShopNotFoundException
    ShopService ..> InvalidShopRequestException
    ShopService ..> InvalidShopImageException
    ShopService ..> NotAuthenticatedException
    ShopSlugService --> ShopSlugValidator
    ShopPublicIdGenerator --> ShopRepository
    ShopDetails ..> ShopThemeDetails
    ShopRequest ..> Shop
    ShopRepository ..> Shop
    Shop "1" *-- "1" ShopTheme
    GlobalExceptionHandler ..> ShopNotFoundException
    GlobalExceptionHandler ..> InvalidShopRequestException
    GlobalExceptionHandler ..> InvalidShopImageException
    GlobalExceptionHandler ..> NotAuthenticatedException
    GlobalExceptionHandler ..> ErrorResponse
    JpaRepository <|-- ShopRepository
    JpaRepository <|-- AccountRepository
```

## Notas de contrato

- **Prefijo y rutas**: `ApiPathConfig` mantiene el prefijo `/accounts` para todo `controller/`; `ShopController` declara `/shop` (`GET` y `PUT` multipart) y `PublicShopController` declara `/shops`. `GET /accounts/shops/{shopSlug}` recibe el segmento como texto; `GET /accounts/shops/by-account/{sellerAccountId}` usa UUID y `GET /accounts/shops/{sellerAccountId}/image` conserva la ruta de dos segmentos con literal `image`.
- **Sesión y privacidad**: `GET /accounts/shop` y `PUT /accounts/shop` exigen la cookie `fes_session` resuelta por `SessionService.read(sessionId)`; sin sesión responden `401 AUTH_REQUIRED` ("Necesitás iniciar sesión para administrar tu tienda.") sin crear ni modificar datos. La cuenta de la escritura sale solo de la sesión, por lo que una cuenta no puede modificar la tienda de otra. La respuesta pública nunca expone `email` ni credenciales.
- **Contrato JSON de éxito** (`ShopResponse` compartido por tienda propia y pública): `{"sellerAccountId":"11111111-1111-1111-1111-111111111111","slug":"tienda-de-ada","publicId":"aB3x","name":"Tienda de Ada","description":"Cosas bonitas","theme":{"headerBackground":"#f8f6f3","headerBorder":"#3f3a35","primary":"#5b544e","accent":"#bd7228","componentBorder":"#d9d3cd"},"logoUrl":"https://api.example.test/accounts/shops/11111111-1111-1111-1111-111111111111/image"}`. `logoUrl` es `null` cuando no hay logo.
- **Guardado multipart**: `PUT /accounts/shop` acepta `name`, `description`, `headerBackground`, `headerBorder`, `primary`, `accent`, `componentBorder`, `logo`, `removeLogo`, `slug` (opcional) y `publicId` (opcional). Conserva las validaciones existentes de nombre, descripción, tema, logo y sesión (RF-33). La creación ignora el `publicId` recibido y genera uno propio; la actualización conserva el vigente si se omite o coincide y rechaza `400 VALIDATION_ERROR` ("El identificador público de la tienda no se puede cambiar.") si difiere.
- **Reglas de `slug`**: longitud 1..80, patrón `^[a-z0-9]+(-[a-z0-9]+)*$`, minúsculas ASCII, dígitos y guiones simples, sin guiones extremos ni consecutivos. Reservados: `admin`, `api`, `accounts`, `account`, `session`, `login`, `logout`, `shop`, `shops`, `by-account`, `image`, `panel`, `storefront`, `seller`, `catalog`, `products`, `orders`, `cart`, `checkout`, `search`. Errores `400 VALIDATION_ERROR`: "El slug solo puede tener minúsculas, números y guiones simples de hasta 80 caracteres." y "Ese slug está reservado. Elegí otro.". Autogenerado desde `name` (NFD sin diacríticos, minúsculas con `Locale.ROOT`, kebab-case, recorte a 80 quitando guion final) con fallback `shop-<publicId en minúsculas>` si queda vacío o reservado.
- **Reglas de `publicId` y resolución pública**: `publicId` tiene exactamente 4 caracteres base62 (`A-Z`, `a-z`, `0-9`), es único global (`shops_public_id_uidx`), se genera con `SecureRandom` y reintento ante colisión, y es inmutable tras la creación. `GET /accounts/shops/{shopSlug}` rechaza formato UUID y segmentos de menos de 4 caracteres o con últimos 4 fuera de `^[A-Za-z0-9]{4}$` con `404 SHOP_NOT_FOUND` ("La tienda indicada no existe."); luego resuelve por `findByPublicId(ultimos4)` ignorando el slug recibido y devuelve el slug actual, de modo que un enlace con slug viejo sigue funcionando. Dos tiendas pueden compartir `slug` si tienen distinto `publicId`.
- **Consulta por cuenta e imagen**: `GET /accounts/shops/by-account/{sellerAccountId}` responde `404 ACCOUNT_NOT_FOUND` ("La cuenta indicada no existe.") si la cuenta no existe y `404 SHOP_NOT_FOUND` ("Ese vendedor todavía no tiene tienda.") si existe pero no tiene tienda; en éxito devuelve el mismo `ShopResponse` público. `GET /accounts/shops/{sellerAccountId}/image` mantiene ruta, UUID de cuenta y contrato de bytes/`Content-Type` sin cambios.
- **Persistencia y migración**: `V6__add_shop_slug_and_public_id.sql` es aditiva sobre `shops`: agrega `public_id VARCHAR(4)` y `slug VARCHAR(80)`, hace backfill de las tiendas existentes con las mismas reglas de normalización/reservados y fallback `shop-<public_id en minúsculas>`, fija `NOT NULL` en ambas y crea `CREATE UNIQUE INDEX shops_public_id_uidx ON shops (public_id)` sin índice único sobre `slug`. `Shop` mapea `publicId` (`length = 4, nullable = false, unique = true`) y `slug` (`length = 80, nullable = false`) para `ddl-auto: validate`; `V1`–`V5` no se editan.
- **Configuración sin cambios**: `CorsConfig`, `ApiPathConfig`, `StorageConfig`, `StorageProperties`, `AuthProperties`, sesión, login/logout y RabbitMQ no se modifican; no se añade Kafka ni secretos/manifiestos en este repositorio. `AuthProperties.publicApiBaseUrl` y `UrlUtils` siguen construyendo `logoUrl` como `{publicApiBaseUrl}/accounts/shops/{accountId}/image`.
