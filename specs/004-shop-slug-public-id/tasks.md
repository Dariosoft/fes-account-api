# Tasks 004 — Slug y public_id de tienda

Implementación paso a paso de `spec.md` / `plan.md` para `account-api`. Cada tarea está pensada para 20–30 minutos y se ordena por dependencias: persistencia → dominio/DTOs → validación y generación → servicio → controladores → pruebas y cierre. Se respeta la arquitectura **Layered** (`controller/`, `service/`, `repository/`, `model/`, `model/dto/`, `config/`, `exception/` + `validation/`). No se editan `V1`–`V5`, no se agrega índice único sobre `slug` y no se tocan `CorsConfig`, `ApiPathConfig`, sesión, login/logout ni el contrato de `GET /accounts/shops/{sellerAccountId}/image`.

## Persistencia y dominio

- [x] **T1. Migración Flyway `V6` con backfill de `public_id` y `slug`**
  Cubre: **RF-1**, **RF-15**, **RF-30**, **RF-31**.
  Crear `src/main/resources/db/migration/V6__add_shop_slug_and_public_id.sql`: agregar `public_id VARCHAR(4)` y `slug VARCHAR(80)` nullable; backfill de `public_id` con PL/pgSQL generando 4 caracteres base62 al azar y reintentando si ya existen en el lote; backfill de `slug` desde `name` con `translate` de acentos, minúsculas, reemplazo de secuencias no `[a-z0-9]` por `-`, recorte de guiones extremos, límite 80 quitando guion final y fallback `'shop-' || lower(public_id)` si queda vacío o es reservado; luego `SET NOT NULL` en ambas columnas y `CREATE UNIQUE INDEX shops_public_id_uidx ON shops (public_id)` sin índice único sobre `slug`. No editar `V1`–`V5`.
  **Done when:** Testcontainers aplica `V1`–`V6` con `ddl-auto: validate`, las columnas quedan `NOT NULL`, `shops_public_id_uidx` existe y `slug` admite valores duplicados.

- [x] **T2. Entidad `Shop`: `slug`, `publicId` inmutable y constantes**
  Cubre: **RF-1**, **RF-4**, **RF-5**, **RF-7**, **RF-9**, **RF-15**.
  En `model/Shop` agregar `publicId` (`length = 4, nullable = false, unique = true`) y `slug` (`length = 80, nullable = false`), constantes `PUBLIC_ID_LENGTH = 4` y `SLUG_MAX_LENGTH = 80`; cambiar `open(UUID accountId, ShopDetails details, ShopIdentityDetails identity, Instant now)` para fijar `publicId` y `slug`, y `updateDetails(ShopDetails details, String resolvedSlug, Instant now)` para actualizar el `slug` sin tocar `publicId`. No exponer setter ni método que mute `publicId`.
  **Done when:** `ShopTest` confirma que `open` fija ambos campos, `updateDetails` cambia `slug` y conserva `publicId`, y no existe operación pública para modificar `publicId`.

- [x] **T3. `ShopRepository`: búsqueda y existencia por `publicId`**
  Cubre: **RF-2**, **RF-20**.
  En `repository/ShopRepository` agregar `Optional<Shop> findByPublicId(String publicId)` y `boolean existsByPublicId(String publicId)`; conservar `findByAccountId(UUID accountId)`.
  **Done when:** `ShopRepositoryTest` compila y cubre `findByPublicId`, `existsByPublicId` y `findByAccountId` contra PostgreSQL de Testcontainers.

## DTOs y contratos

- [x] **T4. `ShopIdentityDetails` y ampliación de `ShopDetails`**
  Cubre: **RF-17**.
  Crear `model/dto/in/ShopIdentityDetails` con `record ShopIdentityDetails(String slug, String publicId)` y fábrica `from(String slug, String publicId)`; en `model/dto/in/ShopDetails` agregar `slug` y `publicId` recibidos desde `ShopRequest`, manteniendo `from(ShopRequest)`.
  **Done when:** test unitario confirma que `ShopDetails.from(request)` transporta `slug` y `publicId` y que `ShopIdentityDetails.from(...)` devuelve ambos valores.

- [x] **T5. `ShopRequest`: `slug` y `publicId` opcionales**
  Cubre: **RF-17**, **RF-33**.
  En `model/dto/request/ShopRequest` agregar `String slug` y `String publicId` opcionales; en el constructor compacto recortar espacios exteriores de `slug`; conservar sin cambios las validaciones de nombre, descripción, cinco colores y logo.
  **Done when:** `ShopDtoTest` confirma que `slug`/`publicId` pueden omitirse, que `slug` se recorta y que las validaciones existentes de nombre, descripción, colores y logo siguen activas.

- [x] **T6. `ShopResponse` público compartido con `sellerAccountId`, `slug` y `publicId`**
  Cubre: **RF-16**, **RF-17**, **RF-27**, **RF-28**.
  En `model/dto/out/ShopResponse` agregar `sellerAccountId`, `slug` y `publicId` a los campos existentes; actualizar `from(Shop shop, String logoUrl)` para mapearlos y mantener `logoUrl` nulo cuando no hay logo. No incluir correo ni credenciales.
  **Done when:** `ShopDtoTest` confirma el JSON con `sellerAccountId`, `slug`, `publicId`, `name`, `description`, `theme` y `logoUrl`, y la ausencia de `email` y credenciales.

## Validación y generación

- [x] **T7. `ShopSlugValidator`: formato, longitud, guiones y reservados**
  Cubre: **RF-10**, **RF-11**, **RF-12**.
  Crear `validation/ShopSlugValidator` con `validate(String slug)` que verifica longitud 1..80, patrón `^[a-z0-9]+(-[a-z0-9]+)*$`, ausencia de guiones extremos o consecutivos y lista de reservados (`admin`, `api`, `accounts`, `account`, `session`, `login`, `logout`, `shop`, `shops`, `by-account`, `image`, `panel`, `storefront`, `seller`, `catalog`, `products`, `orders`, `cart`, `checkout`, `search`); lanzar `InvalidShopRequestException` con los mensajes en español del plan.
  **Done when:** `ShopSlugValidatorTest` acepta 1 y 80 caracteres válidos y rechaza vacío, 81, mayúsculas, acentos, espacios, guiones extremos, guiones consecutivos y cada slug reservado con `InvalidShopRequestException`.

- [x] **T8. `ShopSlugService`: normalización, límite, fallback y resolución**
  Cubre: **RF-7**, **RF-8**, **RF-13**, **RF-14**, **RF-15**.
  Crear `service/ShopSlugService`: `normalizeFromName(String name)` con `Normalizer` NFD, eliminación de marcas diacríticas, minúsculas con `Locale.ROOT`, reemplazo de secuencias ajenas a `[a-z0-9]` por guion simple, recorte de guiones extremos y límite de 80 quitando guion final si queda; `resolveSlug(String requestedSlug, String name, String publicId)` que valida el slug provisto con `ShopSlugValidator` o autogenera desde el nombre y aplica fallback `shop-<publicId en minúsculas>` si queda vacío o reservado. No validar unicidad de `slug`.
  **Done when:** `ShopSlugServiceTest` cubre `Café & Pan` → `cafe-pan`, nombre solo con símbolos → `shop-<publicId>`, nombre con slug normalizado reservado → fallback, recorte a 80 sin guion final, aceptación de slug provisto válido y rechazo de inválido, y dos tiendas con el mismo slug sin error.

- [x] **T9. `ShopPublicIdGenerator`: base62 de 4 caracteres con reintento**
  Cubre: **RF-1**, **RF-2**.
  Crear `service/ShopPublicIdGenerator` que genere 4 caracteres del alfabeto base62 (`A-Z`, `a-z`, `0-9`) con `SecureRandom`, consulte `ShopRepository.existsByPublicId` antes de devolver y repita mientras colisione.
  **Done when:** `ShopPublicIdGeneratorTest` confirma 4 caracteres base62, reintento cuando `existsByPublicId` devuelve `true` y devolución del siguiente valor libre.

## Errores y servicio

- [x] **T10. `ShopNotFoundException.shopLinkMissing()`**
  Cubre: **RF-21**, **RF-22**, **RF-26**, **RF-32**.
  En `exception/ShopNotFoundException` agregar la fábrica `shopLinkMissing()` con código `SHOP_NOT_FOUND` y mensaje "La tienda indicada no existe."; conservar las fábricas existentes (`ownShopMissing`, `publicShopMissing`, `accountMissing`, `logoMissing`). No modificar `GlobalExceptionHandler`.
  **Done when:** `ShopExceptionHandlerTest` confirma `404 SHOP_NOT_FOUND` con el mensaje "La tienda indicada no existe." y los `404` existentes siguen intactos.

- [x] **T11. `ShopService`: dependencias y lecturas propias y por cuenta ampliadas**
  Cubre: **RF-16**, **RF-18**, **RF-19**, **RF-24**, **RF-25**, **RF-26**, **RF-27**, **RF-28**.
  Inyectar `ShopSlugService` y `ShopPublicIdGenerator` en `service/ShopService`. En `readOwnShop(sessionId)` conservar la resolución de sesión y devolver `ShopResponse` con `sellerAccountId`, `slug` y `publicId`. En `readPublicShop(accountId)` conservar la distinción `AccountRepository.existsById` → `accountMissing()` (`ACCOUNT_NOT_FOUND`) y `ShopRepository.findByAccountId` → `publicShopMissing()` (`SHOP_NOT_FOUND`) y devolver la respuesta pública ampliada sin correo ni credenciales.
  **Done when:** `ShopServiceTest` confirma `GET` propio con `slug`/`publicId`, `401` sin sesión, `404` de cuenta inexistente y `404` de cuenta sin tienda, y que no se exponen datos privados.

- [x] **T12. `ShopService.saveOwnShop`: rama de creación**
  Cubre: **RF-1**, **RF-2**, **RF-3**, **RF-7**, **RF-8**, **RF-9**, **RF-13**, **RF-14**, **RF-17**, **RF-18**, **RF-19**, **RF-33**.
  En `ShopService.saveOwnShop` resolver la cuenta solo desde la sesión, conservar la validación de logo existente y, si no existe tienda para la cuenta, generar `publicId` con `ShopPublicIdGenerator`, ignorar el `publicId` recibido del cliente, resolver el `slug` con `ShopSlugService.resolveSlug(details.slug(), details.name(), publicId)` y crear con `Shop.open(accountId, details, ShopIdentityDetails.from(resolvedSlug, publicId), now)`.
  **Done when:** `ShopServiceTest` confirma que crear sin slug autogenera desde el nombre, con slug válido lo conserva, con `publicId` provisto lo ignora, reintenta colisión de `publicId` y rechaza sin guardar cuando el slug provisto es inválido o reservado.

- [x] **T13. `ShopService.saveOwnShop`: rama de actualización e inmutabilidad**
  Cubre: **RF-4**, **RF-5**, **RF-6**, **RF-7**, **RF-8**, **RF-9**, **RF-10**, **RF-11**, **RF-12**, **RF-19**, **RF-33**.
  En la rama de tienda existente de `ShopService.saveOwnShop`: rechazar con `InvalidShopRequestException` ("El identificador público de la tienda no se puede cambiar.") si `details.publicId()` no es nulo y difiere del vigente, antes de modificar la tienda; conservar el `publicId` vigente si viene nulo o igual; resolver el `slug` provisto o autogenerarlo desde el nombre y actualizar con `Shop.updateDetails(details, resolvedSlug, now)` conservando el `publicId`; mantener la lógica de logo existente.
  **Done when:** `ShopServiceTest` confirma que `publicId` distinto lanza `InvalidShopRequestException` sin invocar `save`, que `publicId` nulo o igual se conserva, que cambiar el `slug` mantiene el `publicId`, y que las validaciones existentes de logo/nombre/tema siguen activas.

- [x] **T14. `ShopService.readPublicShopBySlug`: resolución por últimos 4 caracteres**
  Cubre: **RF-20**, **RF-21**, **RF-22**, **RF-23**, **RF-32**.
  Agregar `readPublicShopBySlug(String shopSlug)` en `service/ShopService`: rechazar con `ShopNotFoundException.shopLinkMissing()` si el identificador tiene formato UUID, si mide menos de 4 caracteres o si los últimos 4 no cumplen `^[A-Za-z0-9]{4}$`; buscar con `ShopRepository.findByPublicId(ultimos4)` ignorando el slug recibido; devolver `ShopResponse` con el `slug` actual de la tienda o lanzar `shopLinkMissing()` si no existe.
  **Done when:** `ShopServiceTest` confirma que `{slug-viejo}-{publicId}` devuelve el slug actual, que `{publicId}` solo resuelve por los últimos 4, y que UUID, identificador corto, terminación no base62 y `publicId` inexistente devuelven `404`.

- [x] **T15. `ShopService.readShopImage` sin cambios**
  Cubre: **RF-29**.
  Confirmar que `readShopImage(accountId)` conserva la ruta lógica, el UUID de cuenta, la búsqueda por `findByAccountId`, `logoMissing()`/`accountMissing()` y `ImageStorage.load` sin modificar su contrato.
  **Done when:** `ShopServiceTest` existente de imagen sigue en verde sin cambios de comportamiento y no se agrega resolución por `something` distinto al UUID de cuenta.

## Controladores

- [x] **T16. `ShopController`: `GET /shop` y `PUT /shop` multipart con `slug` y `publicId`**
  Cubre: **RF-16**, **RF-17**, **RF-18**, **RF-19**.
  En `controller/ShopController` conservar `GET /shop` y `PUT /shop` con `consumes = MediaType.MULTIPART_FORM_DATA_VALUE`, `@CookieValue(value = SessionCookieWriter.COOKIE_NAME, required = false) UUID sessionId` y `@Valid @ModelAttribute ShopRequest`; delegar en `ShopService` mediante `ShopDetails.from(request)` sin agregar lógica de negocio al controlador.
  **Done when:** `ShopControllerTest` confirma que `GET /accounts/shop` devuelve `slug` y `publicId` y que `PUT /accounts/shop` acepta `slug`/`publicId` opcionales, rechaza request inválido con `400` sin invocar el servicio y responde `401` sin cookie `fes_session`.

- [x] **T17. `PublicShopController`: `/shops/{shopSlug}`, `by-account` e imagen intacta**
  Cubre: **RF-20**, **RF-21**, **RF-22**, **RF-23**, **RF-24**, **RF-25**, **RF-26**, **RF-29**, **RF-32**.
  En `controller/PublicShopController`: cambiar `GET /shops/{shopSlug}` a `@PathVariable String shopSlug` delegando en `readPublicShopBySlug`; agregar `GET /shops/by-account/{sellerAccountId}` con `@PathVariable UUID sellerAccountId` delegando en `readPublicShop`; conservar sin cambios `GET /shops/{sellerAccountId}/image` con `ResponseEntity<Resource>` y `readShopImage`. No modificar `ApiPathConfig`.
  **Done when:** `ShopControllerTest` confirma `200` en `GET /accounts/shops/{slug}-{publicId}`, `404` para UUID e identificador inválido, `200`/`404` en `GET /accounts/shops/by-account/{sellerAccountId}` y el contrato `200`/`404` de `GET /accounts/shops/{sellerAccountId}/image` sin sesión.

## Pruebas y cierre

- [x] **T18. Tests unitarios de generador, slug y validador**
  Cubre: **RF-1**, **RF-2**, **RF-7**, **RF-8**, **RF-10**, **RF-11**, **RF-12**, **RF-13**, **RF-14**, **RF-15**.
  Completar `ShopPublicIdGeneratorTest`, `ShopSlugServiceTest` y `ShopSlugValidatorTest` con los casos del plan: alfabeto base62, reintento por colisión, normalización de acentos/símbolos, recorte a 80, fallback, límites 1/80/81, patrones inválidos, reservados y slugs repetidos permitidos.
  **Done when:** `./mvnw test -Dtest=ShopPublicIdGeneratorTest,ShopSlugServiceTest,ShopSlugValidatorTest` pasa y cubre todos los casos listados.

- [x] **T19. Tests unitarios de dominio y DTO**
  Cubre: **RF-1**, **RF-4**, **RF-5**, **RF-9**, **RF-16**, **RF-17**, **RF-27**, **RF-28**.
  Ampliar `ShopTest` y `ShopDtoTest`: `open` fija `slug`/`publicId`, `updateDetails` cambia `slug` y conserva `publicId`, ausencia de mutación de `publicId`, `ShopRequest` con `slug`/`publicId` opcionales y recorte de `slug`, y `ShopResponse` con todos los campos públicos sin correo ni credenciales.
  **Done when:** `./mvnw test -Dtest=ShopTest,ShopDtoTest` pasa con los casos nuevos.

- [x] **T20. Tests unitarios de `ShopService` de guardado creando y actualizando**
  Cubre: **RF-2**, **RF-3**, **RF-4**, **RF-5**, **RF-6**, **RF-7**, **RF-8**, **RF-9**, **RF-13**, **RF-14**, **RF-16**, **RF-17**, **RF-18**, **RF-19**, **RF-33**.
  Ampliar `ShopServiceTest` para creación sin/con slug, creación ignorando `publicId`, reintento de colisión, actualización con `publicId` nulo/igual/distinto, cambio de slug conservando `publicId`, rechazos sin `save`, sesión ausente y escritura ajena sin efectos.
  **Done when:** `./mvnw test -Dtest=ShopServiceTest` pasa y cada rechazo verifica que no se llama a `ShopRepository.save`.

- [x] **T21. Tests unitarios de `ShopService` de consultas públicas e imagen**
  Cubre: **RF-20**, **RF-21**, **RF-22**, **RF-23**, **RF-24**, **RF-25**, **RF-26**, **RF-27**, **RF-28**, **RF-29**, **RF-32**.
  Ampliar `ShopServiceTest` para `readPublicShopBySlug` (últimos 4, slug ignorado, slug actual, UUID, corto, no base62, inexistente), `readPublicShop` por cuenta (datos públicos, `ACCOUNT_NOT_FOUND`, `SHOP_NOT_FOUND`) y `readShopImage` sin cambios.
  **Done when:** `./mvnw test -Dtest=ShopServiceTest` pasa y confirma los `404` diferenciados y la ausencia de datos privados.

- [x] **T22. Tests web de `ShopController` y `PublicShopController`**
  Cubre: **RF-16** a **RF-33**.
  Ampliar `ShopControllerTest` con MockMvc: `GET/PUT /accounts/shop` con `slug`/`publicId`, `slug` inválido o reservado → `400`, `publicId` cambiado → `400`, `GET /accounts/shops/{slug}-{publicId}`, `GET /accounts/shops/{uuid}` → `404`, `GET /accounts/shops/by-account/{sellerAccountId}` → `200`/`404` y `GET /accounts/shops/{sellerAccountId}/image` → `200`/`404` sin sesión.
  **Done when:** `./mvnw test -Dtest=ShopControllerTest` pasa con los códigos, `ErrorResponse` y mensajes en español esperados.

- [x] **T23. Tests de repositorio y migración `V6`**
  Cubre: **RF-1**, **RF-15**, **RF-30**, **RF-31**.
  Ampliar `ShopRepositoryTest` con `findByPublicId`, `existsByPublicId`, unicidad de `public_id` y permiso de `slug` duplicado; crear `ShopMigrationTest` que parta de `V5`, inserte tiendas con nombres acentuados y símbolos, aplique `V6` y verifique `publicId` único de 4 base62, `slug` normalizado y fallback, `NOT NULL` y `ddl-auto: validate`.
  **Done when:** `./mvnw test -Dtest=ShopRepositoryTest,ShopMigrationTest` pasa con Testcontainers y demuestra el backfill de `V5` → `V6`.

- [x] **T24. Aceptación, no regresión y verificación final**
  Cubre: **RF-1** … **RF-33**.
  Ampliar `AccountShopAcceptanceTest` con el flujo completo de creación, consulta pública por `/{slug}-{publicId}` y `by-account`, cambio de slug con enlace anterior vigente, enlace UUID `404`, imagen sin cambios, respuesta pública sin correo ni credenciales y no regresión de sesión/logout/CORS/Actuator. Aplicar `/clean-code-guard` y ejecutar `./mvnw verify` (Checkstyle + tests + JaCoCo ≥ 80 %).
  **Done when:** `./mvnw verify` pasa completo, la cobertura de líneas es ≥ 80 % y todos los RF de `spec.md` tienen prueba automatizada en verde.
