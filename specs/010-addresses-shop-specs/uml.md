# UML 010 — Direcciones de cuenta y configuración de tienda (`shop_specs`)

Diagramas del diseño descrito en `plan.md` y `tasks.md` para `account-api`. La organización es **Layered** (`controller/`, `service/`, `repository/`, `model/`, `model/dto/`, `config/`, `exception/`) con las extensiones ya existentes `validation/` y `constants/`. Los nombres de clases corresponden a `com.friendlyeshop.account`. Todos los controladores se publican bajo el prefijo `/accounts` de `ApiPathConfig`; la sesión usa la cookie `fes_session` existente y `SecurityConfig` deja público solo `GET /accounts/shop-specs/by-account/**` (además de los públicos ya existentes de tienda y sesión). La persistencia vive en la base `accounts` y la nueva migración es `V10__addresses_shop_specs_and_drop_phone.sql`.

## Flujo principal: tienda con `shop_specs`, direcciones y lectura interna

El vendedor crea su tienda con el contrato existente de `PUT /accounts/shop` (multipart, cookie `fes_session`); al crearse una tienda nueva, `ShopService` crea en la misma transacción su única fila `shop_specs` con `contactEmail` del dueño, `contactMethod` `email` y `whatsappPhone` nulo. Después consulta y actualiza el objeto único `{whatsappPhone, contactEmail, contactMethod}`, donde solo se actualizan esos tres valores validando WhatsApp (vacío/nulo o E.164 con `+` y 8–15 dígitos), `contactEmail` y `contactMethod` (`email`/`whatsapp`). `fes-notifications-api` consulta el mismo objeto único por `accountId` sin sesión. En paralelo, la persona autenticada gestiona sus direcciones; editar y borrar una dirección inexistente o ajena responde 404 `ADDRESS_NOT_FOUND`.

```mermaid
sequenceDiagram
    actor Vendedor as Vendedor (navegador, cookie fes_session)
    participant ShopController
    participant ShopService
    participant ShopSpecSeeder
    participant ShopSpecController
    participant ShopSpecService
    participant ShopSpecDataValidator
    participant ShopSpecRepository
    participant ShopRepository
    participant AccountRepository
    participant AddressController
    participant AddressService
    participant AddressDataValidator
    participant AddressRepository
    participant Handler as GlobalExceptionHandler
    participant Notifications as fes-notifications-api
    participant DB as PostgreSQL accounts

    Note over Vendedor,DB: Fase 1: creación de tienda y creación de su fila shop_specs
    Vendedor->>ShopController: PUT /accounts/shop (multipart existente)
    ShopController->>ShopService: saveOwnShop(accountId, details)
    alt tienda nueva
        ShopService->>ShopRepository: save(shop)
        ShopService->>AccountRepository: findById(accountId)
        AccountRepository-->>ShopService: email de la cuenta dueña
        ShopService->>ShopSpecSeeder: seedForShop(shopId, ownerEmail)
        ShopSpecSeeder->>ShopSpecRepository: save 1 ShopSpec (email dueño, method email, whatsapp null)
    else tienda existente
        ShopService->>ShopRepository: actualizar tienda sin resembrar
    end

    Note over Vendedor,DB: Fase 2: consulta y actualización de shop_specs propios
    Vendedor->>ShopSpecController: GET /accounts/shop-specs (fes_session)
    ShopSpecController->>ShopSpecService: getOwn(accountId)
    ShopSpecService->>ShopRepository: findByAccountId(accountId)
    alt cuenta sin tienda
        ShopSpecService-->>Handler: ShopNotFoundException.ownShopMissing()
        Handler-->>Vendedor: 404 SHOP_NOT_FOUND
    else cuenta con tienda
        ShopSpecService->>ShopSpecRepository: findByShopId(shopId)
        ShopSpecRepository-->>ShopSpecService: ShopSpec única
        ShopSpecService-->>ShopSpecController: ShopSpecResponse
        ShopSpecController-->>Vendedor: 200 {id, shopId, whatsappPhone, contactEmail, contactMethod}
    end

    Vendedor->>ShopSpecController: PUT /accounts/shop-specs {whatsappPhone, contactEmail, contactMethod}
    ShopSpecController->>ShopSpecService: saveOwn(accountId, ShopSpecDetails)
    ShopSpecService->>ShopRepository: findByAccountId(accountId)
    alt cuenta sin tienda
        ShopSpecService-->>Handler: ShopNotFoundException.ownShopMissing()
        Handler-->>Vendedor: 404 SHOP_NOT_FOUND sin cambios
    else cuenta con tienda
        ShopSpecService->>ShopSpecRepository: findByShopId(shopId)
        ShopSpecService->>ShopSpecDataValidator: validar whatsappPhone, contactEmail y contactMethod
        alt valores inválidos
            ShopSpecService-->>Handler: InvalidShopSpecRequestException
            Handler-->>Vendedor: 400 VALIDATION_ERROR sin modificar fila
        else valores válidos
            ShopSpecService->>ShopSpecRepository: updateValues y save
            ShopSpecService-->>ShopSpecController: ShopSpecResponse actualizada
            ShopSpecController-->>Vendedor: 200 {id, shopId, whatsappPhone, contactEmail, contactMethod}
        end
    end

    Note over Notifications,DB: Fase 3: lectura interna sin sesión
    Notifications->>ShopSpecController: GET /accounts/shop-specs/by-account/{accountId}
    ShopSpecController->>ShopSpecService: getByAccount(accountId)
    ShopSpecService->>AccountRepository: existsById(accountId)
    alt cuenta inexistente
        ShopSpecService-->>Handler: ShopNotFoundException.accountMissing()
        Handler-->>Notifications: 404 ACCOUNT_NOT_FOUND
    else cuenta existe
        ShopSpecService->>ShopRepository: findByAccountId(accountId)
        ShopSpecService->>ShopSpecRepository: findByShopId(shopId)
        alt sin tienda o sin shop_specs
            ShopSpecService-->>Handler: ShopNotFoundException.shopSpecsMissing()
            Handler-->>Notifications: 404 SHOP_NOT_FOUND
        else tienda con fila
            ShopSpecService-->>ShopSpecController: ShopSpecResponse
            ShopSpecController-->>Notifications: 200 objeto único, sin abrir sesión ni modificar datos
        end
    end

    Note over Vendedor,DB: Fase 4: direcciones propias
    Vendedor->>AddressController: POST /accounts/addresses {label?, street, number, locality, postalCode, province}
    AddressController->>AddressService: create(accountId, AddressDetails)
    AddressService->>AddressDataValidator: recortar y validar longitudes/obligatorios
    alt dirección inválida
        AddressService-->>Handler: InvalidAddressRequestException
        Handler-->>Vendedor: 400 VALIDATION_ERROR sin crear
    else dirección válida
        AddressService->>AddressRepository: save(Address.open(accountId, detalles, now))
        AddressRepository->>DB: INSERT addresses (account_id, ...)
        AddressService-->>AddressController: AddressResponse
        AddressController-->>Vendedor: 201 AddressResponse
    end

    Vendedor->>AddressController: GET /accounts/addresses (fes_session)
    AddressController->>AddressService: listOwn(accountId)
    AddressService->>AddressRepository: findByAccountIdOrderByCreatedAtDesc(accountId)
    AddressRepository-->>AddressService: direcciones propias ordenadas
    AddressService-->>AddressController: List AddressResponse
    AddressController-->>Vendedor: 200 lista propia (sin límite máximo)

    Vendedor->>AddressController: PUT /accounts/addresses/{addressId} (reemplazo completo)
    AddressController->>AddressService: update(accountId, addressId, AddressDetails)
    AddressService->>AddressRepository: findByIdAndAccountId(addressId, accountId)
    alt dirección inexistente o de otra cuenta
        AddressService-->>Handler: AddressNotFoundException
        Handler-->>Vendedor: 404 ADDRESS_NOT_FOUND
    else dirección propia y datos válidos
        AddressService->>AddressRepository: save(Address.replace(detalles, now))
        AddressService-->>AddressController: AddressResponse
        AddressController-->>Vendedor: 200 AddressResponse (label omitido/null => null)
    end

    Vendedor->>AddressController: DELETE /accounts/addresses/{addressId} (fes_session)
    AddressController->>AddressService: delete(accountId, addressId)
    AddressService->>AddressRepository: findByIdAndAccountId(addressId, accountId)
    alt dirección inexistente o ajena
        AddressService-->>Handler: AddressNotFoundException
        Handler-->>Vendedor: 404 ADDRESS_NOT_FOUND
    else dirección propia
        AddressService->>AddressRepository: delete(address)
        AddressController-->>Vendedor: 204 sin cuerpo
    end

    Note over Vendedor,Handler: Sin fes_session, SecurityConfig responde 401 AUTH_REQUIRED en endpoints protegidos
```

## Estructura por capas

El diagrama muestra las relaciones arquitectónicamente relevantes: los controladores dependen solo de servicios; los servicios coordinan repositorios, validadores, entidades y el seeder; los repositorios acceden a las entidades; los DTOs son contratos de entrada/salida. Se omiten relaciones transitivas ya explicadas por el repositorio o el servicio.

```mermaid
classDiagram
    direction LR

    class AddressController {
        +listOwn(principal)
        +create(principal, AddressRequest)
        +update(principal, addressId, AddressRequest)
        +delete(principal, addressId)
    }
    class ShopSpecController {
        +getOwn(principal)
        +saveOwn(principal, ShopSpecUpdateRequest)
        +getByAccount(accountId)
    }
    class AddressService {
        +listOwn(accountId) List~AddressResponse~
        +create(accountId, AddressDetails) AddressResponse
        +update(accountId, addressId, AddressDetails) AddressResponse
        +delete(accountId, addressId)
    }
    class ShopSpecService {
        +getOwn(accountId) ShopSpecResponse
        +saveOwn(accountId, ShopSpecDetails) ShopSpecResponse
        +getByAccount(accountId) ShopSpecResponse
    }
    class ShopSpecSeeder {
        +seedForShop(shopId, ownerEmail)
    }
    class ShopService {
        +saveOwnShop(accountId, details)
    }
    class AddressDataValidator {
        +validate(AddressDetails) AddressDetails
    }
    class ShopSpecDataValidator {
        +validate(ShopSpecDetails) ShopSpecDetails
    }
    class AddressRepository {
        +findByAccountIdOrderByCreatedAtDesc(accountId)
        +findByIdAndAccountId(id, accountId)
    }
    class ShopSpecRepository {
        +findByShopId(shopId)
    }
    class ShopRepository {
        +findByAccountId(accountId)
    }
    class AccountRepository {
        +findById(accountId)
        +existsById(accountId)
    }

    class Address {
        +UUID id
        +UUID accountId
        +String label
        +String street
        +String number
        +String locality
        +String postalCode
        +String province
        +Instant createdAt
        +Instant updatedAt
        +open(accountId, details, now)
        +replace(details, now)
    }
    class ShopSpec {
        +UUID id
        +UUID shopId
        +String whatsappPhone
        +String contactEmail
        +ContactMethod contactMethod
        +updateValues(whatsappPhone, contactEmail, contactMethod)
    }
    class Account
    class Shop

    class AddressRequest {
        +String label
        +String street
        +String number
        +String locality
        +String postalCode
        +String province
    }
    class AddressDetails {
        +from(AddressRequest)
    }
    class AddressResponse {
        +from(Address)
    }
    class ShopSpecUpdateRequest {
        +String whatsappPhone
        +String contactEmail
        +String contactMethod
    }
    class ShopSpecDetails {
        +from(ShopSpecUpdateRequest)
    }
    class ShopSpecResponse {
        +UUID id
        +UUID shopId
        +String whatsappPhone
        +String contactEmail
        +String contactMethod
        +from(ShopSpec)
    }
    class RegisterRequest {
        sin phone
    }

    AddressController --> AddressService
    AddressController ..> AddressRequest
    AddressController ..> AddressResponse
    AddressService --> AddressRepository
    AddressService --> AddressDataValidator
    AddressService ..> Address
    AddressService ..> AddressDetails
    AddressRepository ..> Address
    Address --> AddressDetails

    ShopSpecController --> ShopSpecService
    ShopSpecController ..> ShopSpecUpdateRequest
    ShopSpecController ..> ShopSpecResponse
    ShopSpecService --> ShopSpecRepository
    ShopSpecService --> ShopRepository
    ShopSpecService --> AccountRepository
    ShopSpecService --> ShopSpecDataValidator
    ShopSpecService ..> ShopSpec
    ShopSpecService ..> ShopSpecDetails
    ShopSpecService ..> ShopSpecResponse
    ShopSpecRepository ..> ShopSpec

    ShopSpecSeeder --> ShopSpecRepository
    ShopSpecSeeder ..> ShopSpec
    ShopService --> ShopSpecSeeder
    ShopService --> ShopRepository
    ShopService --> AccountRepository
    ShopService ..> Shop
    Shop "1" --> "0..1" ShopSpec : shopId único
    Account "1" --> "*" Address : accountId
    Account "1" --> "1" Shop : accountId existente

    class AddressNotFoundException
    class InvalidAddressRequestException
    class InvalidShopSpecRequestException
    class ShopNotFoundException
    class GlobalExceptionHandler
    class SecurityConfig

    AddressDataValidator ..> InvalidAddressRequestException
    ShopSpecDataValidator ..> InvalidShopSpecRequestException
    AddressService ..> AddressNotFoundException
    ShopSpecService ..> ShopNotFoundException
    GlobalExceptionHandler ..> AddressNotFoundException : 404 ADDRESS_NOT_FOUND
    GlobalExceptionHandler ..> InvalidAddressRequestException : 400 VALIDATION_ERROR
    GlobalExceptionHandler ..> InvalidShopSpecRequestException : 400 VALIDATION_ERROR
    GlobalExceptionHandler ..> ShopNotFoundException : 404 SHOP_NOT_FOUND o ACCOUNT_NOT_FOUND
    SecurityConfig ..> ShopSpecController : GET /accounts/shop-specs/by-account/** sin sesión

    note for Account "Se elimina phone de modelo, DTO, contratos, sesión y base (V10)."
    note for ShopSpec "Una fila por tienda. Columnas: id, shop_id único, whatsapp_phone nullable, contact_email, contact_method."
    note for ShopSpecResponse "JSON: {id, shopId, whatsappPhone, contactEmail, contactMethod}. Sin etiquetas, tipos, descripciones ni extras."
```

## Persistencia y migración

`V10__addresses_shop_specs_and_drop_phone.sql` crea `addresses` (con `account_id` FK a `accounts` e índice por cuenta y `created_at DESC`), crea `shop_specs` con exactamente las cinco columnas contratadas (`id`, `shop_id` único FK a `shops`, `whatsapp_phone` nullable, `contact_email` no nulo, `contact_method` no nulo por defecto `email`), siembra una fila por cada tienda existente usando `accounts.email` de la cuenta dueña con `contact_method='email'` y `whatsapp_phone=NULL`, y elimina la columna `accounts.phone`. Las tiendas nuevas reciben su única fila mediante `ShopSpecSeeder` al crearse en `ShopService.saveOwnShop`. No se modifican migraciones anteriores.
