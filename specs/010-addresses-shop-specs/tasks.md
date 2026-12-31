# Tasks 010 — Direcciones de cuenta y configuración de tienda (`shop_specs`)

Implementación paso a paso de `spec.md` y `plan.md` para `account-api`. Cada tarea está pensada para 20–30 minutos y se ordena por dependencias: validaciones, constantes y excepciones → eliminación del teléfono y migración/entidades/repositorios → servicios y seeder → controladores y seguridad → pruebas de aceptación y cierre. Se respeta la arquitectura **Layered** (`controller/`, `service/`, `repository/`, `model/`, `model/dto/`, `config/`, `exception/` + extensiones `validation/` y `constants/`). No se editan `V1`–`V9`, no se agregan dependencias, no se crea cliente de WhatsApp ni de pedidos y no se añade Kafka.

## Base: validaciones, constantes y excepciones

- [x] **T1. `AddressDetails` y `AddressDataValidator`**
  Cubre: **RF-10**, **RF-12**, **RF-13**, **RF-14**, **RF-15**, **RF-16**, **RF-17**, **RF-23**, **RF-28**.
  Crear `model/dto/in/AddressDetails` con fábrica `from(AddressRequest)` y `validation/AddressDataValidator` que recorta espacios exteriores de todos los campos, convierte `label` vacío en `null`, acepta `label` hasta 80, exige `street` (1–120), `number` (1–20), `locality` (1–120), `postalCode` (3–10) y `province` (1–120) y lanza `InvalidAddressRequestException` con mensaje en español.
  **Done when:** `AddressDataValidatorTest` cubre recorte de espacios, `label` nulo/vacío → `null`, límites 80/81, 120/121, 20/21, `postalCode` 2/3/10/11 y obligatorios ausentes o vacíos, y el proyecto compila con el nuevo DTO y la excepción.

- [x] **T2. `ShopSpecDefaults`, `ShopSpecDataValidator` y verificación de email**
  Cubre: **RF-31**, **RF-32**, **RF-33**, **RF-52**, **RF-53**, **RF-54**, **RF-55**, **RF-56**, **RF-57**, **RF-58**.
  Crear `constants/ShopSpecDefaults` con los valores `email`/`whatsapp`, default `email` y patrón E.164 `^\+[1-9][0-9]{7,14}$`; exponer en `EmailNormalizer` una verificación de formato reutilizable sin normalizar; crear `validation/ShopSpecDataValidator` que valide `contactEmail` obligatorio con formato de email, `contactMethod` obligatorio `email`/`whatsapp` y `whatsappPhone` (`null`/vacío o E.164), lanzando `InvalidShopSpecRequestException`.
  **Done when:** `ShopSpecDataValidatorTest` acepta WhatsApp vacío/nulo, `+` con 8 y 15 dígitos, `whatsapp`/`email` y email válido; rechaza WhatsApp con 7 o 16 dígitos o sin `+`, email inválido o ausente y método distinto; `ShopSpecDefaults` coincide con los literales del plan.

- [x] **T3. Excepciones nuevas y mapeos en `GlobalExceptionHandler`**
  Cubre: **RF-27**, **RF-28**, **RF-44**, **RF-51**, **RF-53**, **RF-55**, **RF-57**, **RF-65**, **RF-66**.
  Crear `exception/AddressNotFoundException` (código `ADDRESS_NOT_FOUND`, mensaje `La dirección no existe.`), `exception/InvalidAddressRequestException` y `exception/InvalidShopSpecRequestException`; añadir la fábrica `ShopNotFoundException.shopSpecsMissing()` (404 `SHOP_NOT_FOUND`, mensaje `La tienda indicada no tiene configuración.`); mapear 404 `ADDRESS_NOT_FOUND` y 400 `VALIDATION_ERROR` en `GlobalExceptionHandler` conservando los mapeos existentes.
  **Done when:** las pruebas de handler/MockMvc confirman 404 `ADDRESS_NOT_FOUND`, 400 `VALIDATION_ERROR` con mensaje en español, 404 `SHOP_NOT_FOUND` de tienda inexistente/configuración ausente y 404 `ACCOUNT_NOT_FOUND`, sin alterar los códigos existentes.

## Eliminación del teléfono de cuenta y persistencia

- [x] **T4. Eliminar `account.phone` de producción y actualizar pruebas existentes**
  Cubre: **RF-1**, **RF-2**, **RF-3**, **RF-4**, **RF-71**.
  Quitar `phone` de `model/Account` (campo, columna y parámetro de `openManual`), de `AccountDataValidator` (regla, patrón, mensaje, constante y `AccountData`), de `RegisterRequest` y de `RegistrationService`; verificar que `AccountUserDetails`, `SessionResponse` y `SessionController` no exponen teléfono; actualizar `AccountTest`, `AccountDataValidatorTest`, `RegistrationServiceTest`, `RegistrationControllerTest`, `ManualAccountAcceptanceTest` y `ManualAccountMigrationTest` (este último verificará la columna ausente tras `V10` cuando exista la migración).
  **Done when:** `rg "phone" src/main` no muestra referencias a teléfono de cuenta y las pruebas unitarias/aceptación de cuenta existentes compilan y pasan sin teléfono; ninguna precarga de WhatsApp usa `account.phone`.

- [x] **T5. Migración `V10__addresses_shop_specs_and_drop_phone.sql`**
  Cubre: **RF-1**, **RF-41**, **RF-68**, **RF-69**, **RF-70**.
  Crear la migración con la tabla `addresses` y su índice, la tabla `shop_specs` con exactamente las cinco columnas (`id`, `shop_id` único FK a `shops`, `whatsapp_phone` nullable, `contact_email` no nulo, `contact_method` no nulo por defecto `email`), la siembra de una fila por cada tienda existente con el email de la cuenta dueña, `contact_method` `email` y `whatsapp_phone` nulo, y `ALTER TABLE accounts DROP COLUMN phone`. No editar `V1`–`V9`.
  **Done when:** `V10MigrationTest` con Testcontainers migra desde `V9` con cuentas y tiendas previas, confirma una fila por tienda con email del dueño, `contact_method='email'` y `whatsapp_phone` nulo, exactamente cinco columnas en `shop_specs`, columna `phone` ausente en `accounts` y demás datos conservados; `ddl-auto: validate` no falla.

- [x] **T6. Entidad `Address` y `AddressRepository`**
  Cubre: **RF-5**, **RF-6**, **RF-7**, **RF-8**, **RF-11**, **RF-18**, **RF-19**, **RF-20**, **RF-21**, **RF-22**, **RF-24**, **RF-25**, **RF-29**, **RF-68**.
  Crear `model/Address` (`id`, `accountId`, `label`, `street`, `number`, `locality`, `postalCode`, `province`, `createdAt`, `updatedAt`) con fábricas `open(accountId, details, now)` y `replace(details, now)` sin cambiar `accountId`, y `repository/AddressRepository` con `findByAccountIdOrderByCreatedAtDesc(UUID)` y `findByIdAndAccountId(UUID, UUID)`.
  **Done when:** `AddressTest` valida apertura, reemplazo total y dueño inmutable; `AddressRepositoryTest` con Testcontainers confirma orden por creación descendente, búsqueda por id+cuenta y ausencia de resultados para dirección ajena.

- [x] **T7. Entidad `ShopSpec` y `ShopSpecRepository`**
  Cubre: **RF-30**, **RF-31**, **RF-32**, **RF-33**, **RF-34**, **RF-35**, **RF-36**, **RF-68**.
  Crear `model/ShopSpec` con exactamente los campos `id`, `shopId`, `whatsappPhone`, `contactEmail`, `contactMethod` (enum `email`/`whatsapp`, default `email`) y método `updateValues(whatsappPhone, contactEmail, contactMethod)` que nunca cambia `id` ni `shopId`; crear `repository/ShopSpecRepository` con `findByShopId(UUID)`.
  **Done when:** `ShopSpecTest` confirma que `updateValues` solo cambia los tres valores y que `id`/`shopId` son inmutables; `ShopSpecRepositoryTest` con Testcontainers confirma la unicidad de `shop_id`, la persistencia de `whatsappPhone` nulo y la consulta por tienda.

## Servicios, seeder y DTOs

- [x] **T8. `AddressService` y DTOs de direcciones**
  Cubre: **RF-5**, **RF-6**, **RF-7**, **RF-8**, **RF-9**, **RF-10**, **RF-11**, **RF-12**, **RF-13**, **RF-14**, **RF-15**, **RF-16**, **RF-17**, **RF-18**, **RF-19**, **RF-20**, **RF-21**, **RF-22**, **RF-23**, **RF-24**, **RF-25**, **RF-26**, **RF-27**, **RF-28**, **RF-29**.
  Crear `model/dto/request/AddressRequest`, `model/dto/out/AddressResponse` (fábrica `from`) y `service/AddressService` con `listOwn`, `create`, `update` y `delete`; listar solo direcciones propias ordenadas por creación descendente sin máximo; validar con `AddressDataValidator`; editar como reemplazo completo con `label` omitido/`null` → `null`; buscar por id+cuenta y lanzar `AddressNotFoundException` si no existe o es ajena.
  **Done when:** `AddressServiceTest` cubre listado propio/vacío/ordenado/sin límite, creación, edición con reemplazo y `label` nulo, borrado, 400 de validación y 404 `ADDRESS_NOT_FOUND` para inexistente y ajena sin modificar datos.

- [x] **T9. `ShopSpecSeeder` y siembra al crear tienda en `ShopService`**
  Cubre: **RF-4**, **RF-37**, **RF-38**, **RF-39**, **RF-40**.
  Crear `service/ShopSpecSeeder` con `seedForShop(UUID shopId, String ownerEmail)` que guarda una única fila `ShopSpec` con `whatsappPhone` nulo, `contactEmail` igual al email del dueño y `contactMethod` `email`; modificar `ShopService.saveOwnShop` para sembrar solo cuando crea una tienda nueva, obtener el email con `AccountRepository` y hacerlo dentro de la misma transacción; no resembrar al actualizar ni usar `account.phone`.
  **Done when:** `ShopSpecSeederTest` confirma una sola fila con los valores exactos; `ShopServiceTest` confirma siembra al crear tienda, no siembra al actualizar, email del dueño correcto y revertido si falla el seeder.

- [x] **T10. `ShopSpecService` propio, DTOs y validaciones de `PUT`**
  Cubre: **RF-30**, **RF-33**, **RF-39**, **RF-42**, **RF-43**, **RF-44**, **RF-45**, **RF-46**, **RF-47**, **RF-48**, **RF-49**, **RF-50**, **RF-51**, **RF-52**, **RF-53**, **RF-54**, **RF-55**, **RF-56**, **RF-57**, **RF-58**, **RF-59**, **RF-60**, **RF-61**.
  Crear `model/dto/request/ShopSpecUpdateRequest`, `model/dto/in/ShopSpecDetails`, `model/dto/out/ShopSpecResponse` y `service/ShopSpecService` con `getOwn(accountId)` y `saveOwn(accountId, ShopSpecDetails)`; resolver la tienda por `ShopRepository.findByAccountId` y lanzar `ShopNotFoundException.ownShopMissing()` si no existe; validar `contactEmail`, `contactMethod` y `whatsappPhone` con `ShopSpecDataValidator` antes de mutar; actualizar solo esos tres valores de la fila única de la tienda propia sin cambiar `id`/`shopId`; devolver el objeto único actualizado con la misma forma que `GET`.
  **Done when:** `ShopSpecServiceTest` cubre GET/PUT propios de objeto único, 404 sin tienda, actualización solo de los tres valores, `id`/`shopId` inmutables, validaciones de WhatsApp/email/método de contacto y rechazo de entradas con lista de filas.

- [x] **T11. Lectura interna `getByAccount` y sus 404**
  Cubre: **RF-62**, **RF-63**, **RF-64**, **RF-65**, **RF-66**, **RF-67**.
  Implementar `ShopSpecService.getByAccount(UUID accountId)` que valida existencia de la cuenta con `AccountRepository` (404 `ACCOUNT_NOT_FOUND` si no existe), resuelve la tienda por `ShopRepository.findByAccountId` y la fila por `ShopSpecRepository.findByShopId` (404 `SHOP_NOT_FOUND` con `shopSpecsMissing()` si no hay tienda o no hay fila) y devuelve el `ShopSpecResponse` único sin abrir sesión ni modificar datos.
  **Done when:** `ShopSpecServiceTest` cubre lectura para cuenta con tienda y fila, cuenta inexistente → 404 `ACCOUNT_NOT_FOUND`, cuenta sin tienda o tienda sin fila → 404 `SHOP_NOT_FOUND`, y verifica que no hay `save` ni apertura de sesión.

## Controladores y seguridad

- [x] **T12. `AddressController` con sesión obligatoria**
  Cubre: **RF-5**, **RF-6**, **RF-7**, **RF-8**, **RF-9**, **RF-10**, **RF-11**, **RF-12**, **RF-13**, **RF-14**, **RF-15**, **RF-16**, **RF-17**, **RF-18**, **RF-19**, **RF-20**, **RF-21**, **RF-22**, **RF-23**, **RF-24**, **RF-25**, **RF-26**, **RF-27**, **RF-28**, **RF-29**.
  Crear `controller/AddressController` con `@RequestMapping("/addresses")` y endpoints `GET`, `POST` (201), `PUT /{addressId}` y `DELETE /{addressId}` (204); obtener `accountId` de `@AuthenticationPrincipal AccountUserDetails` y lanzar `NotAuthenticatedException` si falta; delegar todo en `AddressService` y usar `AddressRequest`/`AddressResponse`.
  **Done when:** `AddressControllerTest` con MockMvc confirma rutas y códigos 200/201/204/400/401/404 `ADDRESS_NOT_FOUND`, JSON de dirección correcto, cuerpo validador y que sin sesión no se llama al servicio.

- [x] **T13. `ShopSpecController` y `GET by-account` público en `SecurityConfig`**
  Cubre: **RF-42**, **RF-43**, **RF-44**, **RF-45**, **RF-46**, **RF-47**, **RF-48**, **RF-49**, **RF-50**, **RF-51**, **RF-62**, **RF-63**, **RF-64**, **RF-65**, **RF-66**, **RF-67**, **RF-71**.
  Crear `controller/ShopSpecController` con `@RequestMapping("/shop-specs")`: `GET` y `PUT` propios con sesión y `GET /by-account/{accountId}`; añadir `"/accounts/shop-specs/by-account/**"` al matcher `permitAll` de `GET` en `SecurityConfig`; conservar el resto de `/accounts/**` autenticado y no tocar los contratos de tienda existentes.
  **Done when:** `ShopSpecControllerTest` con MockMvc confirma `GET`/`PUT` propios (200, 400, 401, 404 `SHOP_NOT_FOUND`), la forma JSON del objeto único `{id, shopId, whatsappPhone, contactEmail, contactMethod}`, `GET /accounts/shop-specs/by-account/{accountId}` accesible sin sesión (200 objeto único, 404 `ACCOUNT_NOT_FOUND`/`SHOP_NOT_FOUND`) y que los endpoints existentes de tienda/sesión siguen con su seguridad.

## Aceptación y cierre

- [x] **T14. Prueba de aceptación HTTP de direcciones**
  Cubre: **RF-5**, **RF-6**, **RF-7**, **RF-8**, **RF-9**, **RF-10**, **RF-11**, **RF-12**, **RF-13**, **RF-14**, **RF-15**, **RF-16**, **RF-17**, **RF-18**, **RF-19**, **RF-20**, **RF-21**, **RF-22**, **RF-23**, **RF-24**, **RF-25**, **RF-26**, **RF-27**, **RF-28**, **RF-29**.
  Crear `AddressesShopSpecsAcceptanceTest` (o prueba separada de direcciones con Testcontainers y HTTP real) que recorra: crear direcciones con y sin `label`, listar en orden de creación descendente, comprobar que no hay límite máximo, editar con reemplazo total y limpiar `label`, borrar, verificar 400 de validaciones y que otra cuenta no ve ni edita ni borra direcciones ajenas y recibe 404 `ADDRESS_NOT_FOUND`.
  **Done when:** la prueba de aceptación pasa con base PostgreSQL de Testcontainers y cubre la demostración manual de direcciones descrita en los criterios de finalización.

- [x] **T15. Prueba de aceptación HTTP de tienda, `shop_specs` y lectura interna**
  Cubre: **RF-30**, **RF-31**, **RF-32**, **RF-33**, **RF-34**, **RF-35**, **RF-36**, **RF-37**, **RF-38**, **RF-39**, **RF-40**, **RF-41**, **RF-42**, **RF-43**, **RF-44**, **RF-45**, **RF-46**, **RF-47**, **RF-48**, **RF-49**, **RF-50**, **RF-51**, **RF-52**, **RF-53**, **RF-54**, **RF-55**, **RF-56**, **RF-57**, **RF-58**, **RF-59**, **RF-60**, **RF-61**, **RF-62**, **RF-63**, **RF-64**, **RF-65**, **RF-66**, **RF-67**.
  Ampliar/crear la prueba de aceptación para: crear tienda y verificar la fila única `shop_specs` con email del dueño, `contactMethod` `email` y `whatsappPhone` nulo; consultar `GET /accounts/shop-specs` (objeto único); guardar con `PUT` solo los tres valores y verificar que `id`/`shopId` no cambian; probar 400 de WhatsApp/email/método; comprobar 404 sin tienda en `GET`/`PUT`; consultar `GET /accounts/shop-specs/by-account/{accountId}` sin sesión y verificar 404 de cuenta inexistente y cuenta sin tienda/`shop_specs`; verificar que la lectura interna no modifica datos.
  **Done when:** la prueba de aceptación pasa contra PostgreSQL de Testcontainers y cubre los flujos de tienda nueva, tienda existente y lectura interna sin sesión.

- [x] **T16. Verificación final, cobertura y limpieza**
  Cubre: **RF-68**, **RF-69**, **RF-70**, **RF-71**, **RF-72**, **RF-73**.
  Ejecutar `./mvnw verify` (Checkstyle + tests + JaCoCo ≥ 80 %), aplicar `/clean-code-guard`, revisar que no quede `phone` de cuenta en código/migraciones nuevas fuera de `V8`/`accounts.phone` histórico ni en contratos, y comprobar que `/accounts`, sesión, tienda, autenticación y Actuator conservan su comportamiento y que no se agregó envío de WhatsApp ni creación de pedidos.
  **Done when:** `./mvnw verify` termina en verde con cobertura ≥ 80 %, Checkstyle sin violaciones, no hay referencias obsoletas a `account.phone` en producción y los endpoints existentes y de Actuator siguen funcionando.
