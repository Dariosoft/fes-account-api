# Plan 008 — Cuentas manuales, verificación de email y recuperación de contraseña

Desglose técnico de `spec.md` para `account-api`. Este plan define el diseño a implementar; está en español y respeta la arquitectura **Layered** de `AGENTS.md`, usando `/spring-boot-project-creator` (opción Layered) y `/spring-boot-layered-template` como complemento para `validation/`, `auth/`, `messaging/`, `config/`, `service/`, `controller/`, `repository/`, `model/`, `model/dto/` y `exception/`. La implementación terminará con `/clean-code-guard` y `./mvnw verify`.

La spec final no tiene dudas abiertas ni marcadores pendientes: todas las decisiones de contraseña, datos, reenvío, recuperación, tokens, Google y envío asíncrono por RabbitMQ con outbox están resueltas e incorporadas. Este plan las implementa sin agregar comportamiento fuera de `spec.md`.

## Objetivo técnico

Agregar a `account-api` la cuenta manual con email y contraseña, el login manual, la verificación de email, el reenvío de verificación, la recuperación y el restablecimiento de contraseña, y el vínculo entre cuentas manuales y Google. La cuenta manual nace no verificada; el login manual y la verificación/restablecimiento usan la misma sesión compartida (`fes_session`) de la spec 001.

Los correos de verificación y recuperación dejan de ser llamadas HTTP síncronas a `notifications-api`: `account-api` persiste la solicitud en un outbox dentro de la misma transacción que crea la cuenta o el token, y un relay la publica en RabbitMQ (`exchange accounts`, routing key `account.email`, cola `account.email`). Un fallo de SMTP o de `notifications-api` no revierte la cuenta ni la respuesta; un fallo al persistir el outbox revierte la transacción y responde `503`. Se elimina cualquier uso de `POST /notifications/emails` y de la variable `NOTIFICATIONS_API_BASE_URL`.

## Alineación con skills y reglas del proyecto

- **Layered + `spring-boot-layered-template`**: se conservan `controller/`, `service/`, `repository/`, `model/`, `model/dto/`, `config/` y `exception/`; se usan extensiones concretas `validation/` (reglas reutilizables de email, datos y `return_to`), `auth/` (política y hash de contraseña, códec de tokens) y `messaging/` (contrato RabbitMQ, publisher y relay del outbox). No se crean paquetes por capacidad ni un paquete `account/` o `auth/` de alto nivel con controladores.
- **Dependency direction**: los controladores solo llaman a `service/` y construyen respuestas HTTP; los servicios coordinan repositorios, validadores, tokens, outbox y sesión. `repository/` no se inyecta en controladores.
- **Model Folder Rule**: las entidades JPA (`Account`, `Session`, `AccountToken`, `EmailOutbox`) viven directamente en `model/`; los payloads de RabbitMQ viven en `messaging/rabbit/model/dto/`; los enums en `model/enums/`; los DTOs HTTP en `model/dto/request/`, `model/dto/in/` y `model/dto/out/`.
- **DTOs**: los requests terminan en `Request`, los comandos internos en `Details`, los responses en `Response`; los `*Response` y `*Details` tienen fábrica estática `from(...)` o semántica.
- **`AGENTS.md`**: Java 25 / Spring Boot 4.1, paquete `com.friendlyeshop.account`, identificadores y documentación técnica en inglés, mensajes visibles en español, Checkstyle (4 espacios, 120 columnas, imports explícitos), `/accounts` conservado, RabbitMQ conservado (sin Kafka), sin secretos ni manifiestos.
- **`clean-code-guard`** al finalizar y `./mvnw verify` (Checkstyle + tests + JaCoCo ≥ 80 %).
- **Migraciones**: nueva migración Flyway `V8__manual_accounts_and_tokens.sql`; no se editan `V1` a `V7`. Hibernate sigue con `ddl-auto: validate`.

## Estado actual relevante

- Spring Boot 4.1.3 / Java 25; dependencias Web, JPA, Validation, Flyway, Testcontainers y `spring-boot-starter-amqp` ya presentes en `pom.xml`. La configuración de RabbitMQ ya existe en `application.yaml` (`RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD`, `RABBITMQ_VIRTUAL_HOST`), pero todavía no hay clases de mensajería.
- Entidades actuales: `model/Account` (`accounts`: `id`, `google_sub NOT NULL UNIQUE`, `email UNIQUE`, `display_name NOT NULL`, `password_hash` nullable, `role`, timestamps) y `model/Session` (`sessions`: id, account_id, created_at, expires_at, revoked_at; `DEFAULT_TTL_DAYS = 30`).
- Migraciones existentes: `V1` a `V7`. La última es `V7__rename_shop_theme_colors.sql`. La próxima es `V8`.
- Auth/sesión actuales: `GoogleLoginController` (`GET /accounts/login/google` y callback), `SessionController` (`GET /accounts/session`, `POST /accounts/logout`), `GoogleLoginService`, `SessionService`, `SessionCookieWriter` (`fes_session`), `AuthProperties` (`GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `SESSION_COOKIE_DOMAIN`, `BROWSER_ORIGINS`, `SESSION_COOKIE_SECURE`, `PUBLIC_API_BASE_URL`), `CorsConfig`, `ApiPathConfig` (prefijo `/accounts` a todo `controller/`).
- `GoogleLoginService` valida `return_to` contra `BROWSER_ORIGINS` con lógica privada `isAllowedOrigin`/`originOf`, crea o reutiliza cuenta por `googleSub` actualizando email/nombre, y abre sesión con `SessionRepository`. `SessionService` expone `read` y `logout`; hoy `read` devuelve `displayName`.
- `GlobalExceptionHandler` mapea `NotAuthenticatedException` 401, `ShopNotFoundException` 404, validaciones 400 `VALIDATION_ERROR`, `StorageUnavailableException` 503. `ErrorResponse = { "error", "message" }`.
- No existe todavía `NOTIFICATIONS_API_BASE_URL` ni cliente de notificaciones en el código; este corte debe evitar introducirlos y no debe crear llamada HTTP síncrona.
- Tests existentes: JUnit 5, Mockito, MockMvc, `@SpringBootTest` y Testcontainers PostgreSQL; cobertura mínima 80 %. `SharedGoogleSessionAcceptanceTest` y tests de `GoogleLoginService`/`Account` reflejan el comportamiento anterior de `display_name` y actualización de email/nombre en reuso de Google; deberán actualizarse a este corte.

## Tabla de decisiones

| Decisión | Motivo | RF |
|---|---|---|
| Agregar columnas `first_name`, `last_name`, `phone`, `email_verified` a `accounts` y hacer `google_sub` nullable; migrar `display_name` a `first_name` y quitar `display_name`. | Permite cuentas manuales sin Google y conserva el nombre visible de cuentas existentes. | RF-51, RF-58, RF-61, RF-67, RF-68, RF-69 |
| El email se normaliza (recorte y minúsculas) en registro, login, reenvío, recuperación y Google; se persiste normalizado y la unicidad aplica sobre ese valor. | Cumple una sola cuenta por email sin distinguir mayúsculas ni espacios exteriores. | RF-7, RF-51, RF-63 |
| Contraseña de 8 a 128 caracteres sin requisitos de complejidad, validada por `PasswordPolicy` en registro y restablecimiento; hash seguro con BCrypt mediante `spring-security-crypto`. | Cumple la política acordada y nunca persiste ni expone contraseñas en claro. | RF-8, RF-49, RF-66 |
| Nombre y apellido recortados de 1 a 80 caracteres en registro manual; teléfono opcional recortado de hasta 30 caracteres con solo dígitos, espacios, `+`, `-` y paréntesis. | Cumple los límites y formatos confirmados con rechazo 400 sin efectos. | RF-8, RF-61, RF-64, RF-65 |
| Tabla `account_tokens` con `type` (`EMAIL_VERIFICATION` / `PASSWORD_RESET`), `token_hash` único, `return_to`, `expires_at`, `used_at`, `invalidated_at`. | Unifica tokens de verificación y recuperación, permite un solo uso, vencimiento de 15 minutos e invalidación de anteriores por tipo y cuenta. | RF-4, RF-17, RF-21, RF-22, RF-23, RF-26, RF-27, RF-33, RF-34, RF-43, RF-47, RF-48 |
| Token crudo aleatorio de 32 bytes con `SecureRandom`, codificado URL-safe, y hash SHA-256 persistido; nunca se guarda el token crudo en `account_tokens`. | Cumple tokens impredecibles, de un solo uso y no almacenados en claro en la tabla de tokens. | RF-4, RF-17, RF-43, NFR tokens |
| Consumo de token con bloqueo pesimista (`SELECT ... FOR UPDATE` por `token_hash`) y marca `used_at` en la misma transacción. | Garantiza que dos solicitudes simultáneas solo acepten una. | RF-23, RF-50 |
| Emitir un token nuevo del mismo tipo invalida los tokens anteriores activos de esa cuenta y tipo (`invalidated_at`). | Cumple la invalidación de tokens anteriores en reenvío y recuperación. | RF-27, RF-34 |
| Reenvío `POST /accounts/verify-email/resend` recibe `email` y `return_to`; inválidos → 400; correo desconocido o cuenta verificada → 202 neutro; cuenta no verificada → token nuevo, invalidación de anteriores y correo en outbox. | Cumple el contrato neutral acordado y evita revelar existencia en reenvío. | RF-24, RF-25, RF-26, RF-27, RF-28, RF-29 |
| Recuperación `POST /accounts/password/forgot` recibe `email` y `return_to`; inválidos → 400; correo inexistente → 404 explícito; existente manual o Google → token nuevo, invalidación de anteriores, correo en outbox y 202. | Cumple el contrato explícito acordado para recuperación. | RF-30, RF-31, RF-32, RF-33, RF-34, RF-35, RF-36 |
| Verificación y restablecimiento verifican el email, consumen el token, abren sesión compartida con `fes_session` y devuelven el `return_to` del token. | Cumple el flujo de retorno y la sesión compartida. | RF-16, RF-17, RF-18, RF-19, RF-20, RF-39, RF-42, RF-43, RF-44, RF-45, RF-46 |
| Google con `google_sub` existente reutiliza esa cuenta conservando su email actual y sin modificar la cuenta dueña del email devuelto; no actualiza email ni nombre de la cuenta reutilizada. | Cumple la decisión de no duplicar ni chocar con la unicidad de email. | RF-53, RF-54, RF-55 |
| Google con `google_sub` inexistente y email de una cuenta existente vincula el `google_sub` a esa cuenta y la marca verificada; cuenta Google nueva guarda el nombre completo en `first_name`, deja `last_name` nulo y `email_verified=true`. | Cumple el vínculo por email y los datos de una cuenta Google nueva. | RF-52, RF-56, RF-57, RF-58, RF-59 |
| Email enviado solo por RabbitMQ con outbox transaccional; exchange `accounts` topic durable, routing key `account.email`, cola `account.email`; payload `messageId`, `template`, `to`, `variables` (`actionUrl`, `expiresInMinutes`, `recipientName`). | Cumple el contrato de mensajería y desacopla el envío. | RF-5, RF-28, RF-35, RF-72, RF-73, RF-74 |
| Un fallo SMTP/notifications no revierte la cuenta ni falla la respuesta; un fallo al persistir el outbox revierte la transacción y responde 503. Se elimina la llamada HTTP `POST /notifications/emails` y `NOTIFICATIONS_API_BASE_URL`. | Cumple la semántica de fallos acordada y evita el acoplamiento síncrono. | RF-77, RF-78, RF-79 |
| `return_to` se valida contra `BROWSER_ORIGINS` mediante un validador compartido; todos los `actionUrl` se construyen sobre el origen del `return_to` permitido. | Evita duplicar la validación existente y garantiza enlaces al origen del flujo. | RF-6, RF-9, RF-25, RF-31, RF-37, RF-76 |
| Paneles/plantillas, consumo de la cola, reintentos 30 s / 5 intentos / DLQ 14 días y binding con DLX quedan fuera de `account-api` (infra/notifications); `account-api` declara el exchange durable `accounts` y publica con routing key `account.email`. | Respeta la responsabilidad de cada servicio y evita conflictos de argumentos de cola. | RF-72, NFR mensajería |
| `SessionService` abre la sesión compartida reutilizable por login manual, verificación, restablecimiento y Google, y compone el `name` como `first_name` + `last_name` sin espacios sobrantes. | Una única lógica de sesión y nombre compuesto en todos los flujos. | RF-12, RF-18, RF-44, RF-67, RF-68, RF-70, RF-71 |

## Estructura objetivo (Layered)

```
com.friendlyeshop.account
  controller/
    RegistrationController             (POST /register)
    ManualLoginController              (POST /login)
    EmailVerificationController        (POST /verify-email, POST /verify-email/resend)
    PasswordResetController            (POST /password/forgot, POST /password/reset)
    GoogleLoginController              (sin cambios de ruta; se conserva)
    SessionController                  (sin cambios de ruta; se conserva)
  service/
    RegistrationService                (registro manual)
    ManualLoginService                 (login manual)
    EmailVerificationService           (verificación y reenvío)
    PasswordResetService               (recuperación y restablecimiento)
    AccountTokenService                (emisión, invalidación y consumo de tokens)
    EmailLinkBuilder                   (actionUrl sobre origen de return_to)
    SessionService                     (modificado: open + name compuesto)
    GoogleLoginService                 (modificado: vínculo por email y reuso)
    ShopService, ShopSlugService, ShopPublicIdGenerator (sin cambios)
  validation/
    EmailNormalizer                    (trim + minúsculas)
    AccountDataValidator               (email, nombre, apellido, teléfono)
    ReturnToValidator                  (origen permitido en BROWSER_ORIGINS)
  auth/password/
    PasswordPolicy                     (8..128 sin complejidad)
  auth/token/
    AccountTokenCodec                  (generación aleatoria y hash SHA-256)
  model/
    Account                            (modificado: first/last name, phone, emailVerified, googleSub nullable)
    Session                            (sin cambios)
    AccountToken                       (nueva entidad)
    EmailOutbox                        (nueva entidad)
    enums/
      AccountTokenType                 (EMAIL_VERIFICATION, PASSWORD_RESET)
      EmailTemplate                    (ACCOUNT_VERIFICATION, PASSWORD_RESET)
    dto/
      request/
        RegisterRequest
        LoginRequest
        VerifyEmailRequest
        ResendVerificationRequest
        ForgotPasswordRequest
        ResetPasswordRequest
      out/
        ReturnToResponse
        SessionResponse                (sin cambios)
        ErrorResponse                  (sin cambios)
  repository/
    AccountRepository                  (modificado: findByEmail, existsByEmail)
    SessionRepository                  (sin cambios)
    AccountTokenRepository             (nuevo)
    EmailOutboxRepository              (nuevo)
  messaging/
    rabbit/
      model/dto/
        AccountEmailMessage            (record: messageId, template, to, variables)
        AccountEmailVariables          (record: actionUrl, expiresInMinutes, recipientName)
      publisher/
        AccountEmailPublisher          (RabbitTemplate → exchange accounts / routing key account.email)
    outbox/
      EmailOutboxWriter                (persiste la solicitud en el outbox)
      OutboxRelay                      (publica pendientes y marca enviados)
  config/
    PasswordConfig                     (bean PasswordEncoder BCrypt)
    RabbitEmailConfig                  (TopicExchange durable accounts, converter JSON, scheduling)
    ApiPathConfig, AuthProperties, AuthConfig, CorsConfig, StorageConfig, StorageProperties (sin cambios)
  exception/
    EmailAlreadyExistsException
    InvalidAccountRequestException
    InvalidCredentialsException
    EmailNotVerifiedException
    InvalidTokenException
    ExpiredTokenException
    AccountNotFoundException
    OutboxUnavailableException
    GlobalExceptionHandler             (modificado: nuevos mapeos)
  constants/
    EmailMessaging                     (exchange y routing key; TTL de 15 minutos si aplica)
```

No se crean interfaces de publisher ni adaptadores especulativos: `AccountEmailPublisher` es concreto y tiene un solo consumidor (`OutboxRelay`). Las conversiones simples se resuelven con fábricas estáticas de DTOs; no se agrega `mapper/`.

## Contrato HTTP y JSON

Prefijo automático de `ApiPathConfig`: `/accounts`. Todos los cuerpos usan JSON (`application/json`) y los mensajes de error viven en `ErrorResponse = { "error": "<código>", "message": "<mensaje en español>" }`. El campo de retorno en JSON se serializa como `return_to` (mapeado a `returnTo` en Java con `@JsonProperty("return_to")`) para respetar el contrato de la spec; los nombres usan `firstName` y `lastName`.

| Método | Ruta | Sesión | Entrada | Éxito | Errores | RF |
|---|---|---|---|---|---|---|
| `POST` | `/accounts/register` | pública | `{ "email", "password", "firstName", "lastName", "phone"?, "return_to" }` | `201` `{ "return_to": "..." }`, sin cookie de sesión | `400 VALIDATION_ERROR`; `409 EMAIL_ALREADY_EXISTS`; `503 OUTBOX_UNAVAILABLE` | RF-1–RF-10, RF-61–RF-66, RF-79 |
| `POST` | `/accounts/login` | pública | `{ "email", "password" }` | `200` `SessionResponse` autenticado + `Set-Cookie fes_session` | `401 INVALID_CREDENTIALS`; `403 EMAIL_NOT_VERIFIED` | RF-11–RF-14, RF-70, RF-71 |
| `POST` | `/accounts/verify-email` | pública | `{ "token" }` | `200` `{ "return_to": "..." }` + `Set-Cookie fes_session` | `400 INVALID_TOKEN`; `400 EXPIRED_TOKEN` | RF-15–RF-23, RF-67, RF-68, RF-70 |
| `POST` | `/accounts/verify-email/resend` | pública | `{ "email", "return_to" }` | `202` sin cuerpo (cuenta no verificada, o correo desconocido/cuenta verificada de forma neutra) | `400 VALIDATION_ERROR`; `503 OUTBOX_UNAVAILABLE` | RF-24–RF-29, RF-79 |
| `POST` | `/accounts/password/forgot` | pública | `{ "email", "return_to" }` | `202` sin cuerpo | `400 VALIDATION_ERROR`; `404 ACCOUNT_NOT_FOUND`; `503 OUTBOX_UNAVAILABLE` | RF-30–RF-37, RF-79 |
| `POST` | `/accounts/password/reset` | pública | `{ "token", "password" }` | `200` `{ "return_to": "..." }` + `Set-Cookie fes_session` | `400 VALIDATION_ERROR`; `400 INVALID_TOKEN`; `400 EXPIRED_TOKEN` | RF-38–RF-50, RF-67, RF-68, RF-70 |
| `GET` | `/accounts/session` | `fes_session` opcional | — | `200` `SessionResponse` (contrato spec 001, `name` compuesto) | — | RF-67, RF-68, RF-71 |
| `POST` | `/accounts/logout` | `fes_session` opcional | — | `204` + cookie borrada (sin cambios) | — | RF-60, RF-71 |
| `GET` | `/accounts/login/google` y callback | pública | `return_to`, `code`, `state` | Contrato spec 001 con vínculo por email actualizado | `400` en inicio inválido; callback redirige según spec 001 | RF-53–RF-60 |

Códigos de error nuevos/reutilizados y mensajes en español:

| Situación | HTTP | `error` | `message` |
|---|---|---|---|
| Validación de registro, reenvío, recuperación, restablecimiento o `return_to` | 400 | `VALIDATION_ERROR` | Mensaje específico en español (email, contraseña de 8 a 128, nombre/apellido de 1 a 80, teléfono de hasta 30 con caracteres permitidos, `return_to` inválido) |
| Email ya registrado (manual o Google) | 409 | `EMAIL_ALREADY_EXISTS` | "Ya existe una cuenta con ese email." |
| Credenciales inválidas o cuenta sin contraseña | 401 | `INVALID_CREDENTIALS` | "El email o la contraseña no son correctos." |
| Login con cuenta no verificada | 403 | `EMAIL_NOT_VERIFIED` | "Debés verificar tu email antes de iniciar sesión." |
| Token desconocido, alterado, invalidado o usado | 400 | `INVALID_TOKEN` | "El enlace no es válido o ya fue usado." |
| Token expirado | 400 | `EXPIRED_TOKEN` | "El enlace expiró. Solicitá uno nuevo." |
| Recuperación para correo inexistente | 404 | `ACCOUNT_NOT_FOUND` | "No existe una cuenta con ese email." |
| No se pudo persistir la solicitud de correo en outbox | 503 | `OUTBOX_UNAVAILABLE` | "No se pudo registrar la solicitud de correo. Intentá nuevamente." |

`ReturnToResponse` se comparte para registro, verificación y restablecimiento: es un record con `return_to` y fábrica estática `from(String returnTo)`. El login y la consulta de sesión usan `SessionResponse` existente. Reenvío y recuperación exitosos responden 202 vacío; no revelan si el correo existe en reenvío.

## Reglas de validación y datos

- **Email**: `EmailNormalizer.normalize(String)` recorta espacios exteriores y pasa a minúsculas con `Locale.ROOT`; si queda vacío o no cumple formato de email, se rechaza con `InvalidAccountRequestException` (400 `VALIDATION_ERROR`). Se usa en registro, login, reenvío, recuperación y normalización del perfil de Google antes de buscar/crear cuenta (RF-7, RF-63).
- **Nombre y apellido**: `AccountDataValidator` recorta espacios exteriores y exige entre 1 y 80 caracteres en el registro manual; ambos son obligatorios en registro manual (RF-8, RF-61, RF-64).
- **Teléfono**: opcional; si se envía, se recorta; vacío se trata como ausente; si tiene valor, exige máximo 30 caracteres y solo `[0-9 +()-]`; cualquier otro formato o longitud se rechaza 400 (RF-8, RF-61, RF-65).
- **Contraseña**: `auth/password/PasswordPolicy.validate(String)` exige no nula y longitud entre 8 y 128 caracteres, sin reglas de complejidad; se aplica en registro y restablecimiento y produce `InvalidAccountRequestException` 400 (RF-8, RF-49, RF-66). La contraseña nunca se incluye en respuestas ni logs.
- **`return_to`**: `ReturnToValidator` extrae el origen con las mismas reglas actuales de `GoogleLoginService` (esquema + host + puerto opcional) y exige que coincida con un origen de `BROWSER_ORIGINS`; ausente o no permitido → `InvalidAccountRequestException` 400. Se usa en registro, reenvío, recuperación y en el inicio de Google (se reemplaza la lógica privada de `GoogleLoginService` por este validador compartido) (RF-6, RF-9, RF-25, RF-31, RF-37, RF-76).
- **`actionUrl`**: `EmailLinkBuilder` toma el origen del `return_to` permitido y construye `/auth/verify-email?token=<token>` (registro y reenvío) o `/auth/reset-password?token=<token>` (recuperación) con `UriComponentsBuilder`, codificando el token (RF-6, RF-37, RF-76).
- **Nombre visible**: `Account.composeName()` devuelve `firstName` más `lastName` separados por un único espacio, recortado; si `lastName` es nulo o blank devuelve solo `firstName`. `SessionService.read` y `SessionResponse` usan ese valor (RF-67, RF-68, RF-69).

## Modelo de datos y migración V8

Nueva migración `V8__manual_accounts_and_tokens.sql`; no se editan `V1` a `V7`.

### Tabla `accounts` (modificada)

- `ALTER TABLE accounts ALTER COLUMN google_sub DROP NOT NULL;` El índice único existente `accounts_google_sub_uidx` se conserva; PostgreSQL permite múltiples `NULL` en un índice único, por lo que las cuentas manuales no necesitan `google_sub` (RF-51, RF-61).
- Agregar `first_name VARCHAR(320)`, `last_name VARCHAR(80)`, `phone VARCHAR(30)`, `email_verified BOOLEAN NOT NULL DEFAULT FALSE`.
- Backfill de cuentas existentes: `first_name = btrim(display_name)`, `last_name = NULL`, `phone = NULL`, `email_verified = (google_sub IS NOT NULL)`. Las cuentas existentes eran de Google y quedan verificadas; su nombre visible se preserva (RF-52, RF-69).
- Normalizar emails existentes: `UPDATE accounts SET email = lower(btrim(email));` antes de exponer la unicidad normalizada. Riesgo: si existieran dos cuentas previas que solo difieren en mayúsculas/espacios, la actualización violaría la restricción única; se documenta como riesgo operativo y se valida en la prueba de migración con datos normales (RF-63).
- `ALTER TABLE accounts ALTER COLUMN first_name SET NOT NULL;` y `ALTER TABLE accounts DROP COLUMN display_name;`.
- `Account` cambia `displayName` por `firstName` (`length = 320, nullable = false`), `lastName` (`length = 80`), `phone` (`length = 30`), `emailVerified` (`nullable = false`), y `googleSub` (`nullable = true, unique = true`). Métodos de dominio: `openManual(email, passwordHash, firstName, lastName, phone, now)` (no verificado, sin googleSub), `openGoogle(googleSub, email, firstName, now)` (verificado, `lastName = null`), `linkGoogle(googleSub, now)` (fija `googleSub` y `emailVerified = true`), `verifyEmail(now)`, `changePassword(passwordHash, now)`, `composeName()`. No expone `passwordHash` ni tokens en respuestas.

### Tabla `account_tokens` (nueva)

- `id UUID PRIMARY KEY`
- `account_id UUID NOT NULL REFERENCES accounts (id)`
- `type VARCHAR(40) NOT NULL` (`EMAIL_VERIFICATION` o `PASSWORD_RESET`)
- `token_hash VARCHAR(64) NOT NULL UNIQUE` (SHA-256 hexadecimal)
- `return_to VARCHAR(1000) NOT NULL`
- `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`
- `expires_at TIMESTAMPTZ NOT NULL`
- `used_at TIMESTAMPTZ NULL`
- `invalidated_at TIMESTAMPTZ NULL`
- Índice `account_tokens_account_type_idx ON account_tokens (account_id, type)` para invalidar tokens activos del mismo tipo (RF-4, RF-17, RF-26, RF-27, RF-33, RF-34, RF-43, RF-47, RF-48).

Entidad `AccountToken` en `model/`; enum `AccountTokenType` en `model/enums/`; `AccountTokenRepository` en `repository/` con `findByTokenHashForUpdate(String)` (`@Lock(PESSIMISTIC_WRITE)`), `findByAccountIdAndTypeAndUsedAtIsNullAndInvalidatedAtIsNull(UUID, AccountTokenType)` y operaciones CRUD.

### Tabla `email_outbox` (nueva)

- `id UUID PRIMARY KEY`
- `message_id UUID NOT NULL UNIQUE`
- `template VARCHAR(40) NOT NULL`
- `to_email VARCHAR(320) NOT NULL`
- `action_url VARCHAR(1000) NULL` (se limpia al publicar para no retener el token en claro)
- `expires_in_minutes INTEGER NOT NULL`
- `recipient_name VARCHAR(320) NOT NULL`
- `routing_key VARCHAR(100) NOT NULL`
- `created_at TIMESTAMPTZ NOT NULL`
- `published_at TIMESTAMPTZ NULL`
- `attempts INTEGER NOT NULL DEFAULT 0`
- `last_error VARCHAR(1000) NULL`
- `next_attempt_at TIMESTAMPTZ NOT NULL`
- Índice parcial o consulta por `published_at IS NULL AND next_attempt_at <= now()`.

Entidad `EmailOutbox` en `model/`, `EmailOutboxRepository` en `repository/` con consulta de pendientes vencidos ordenados por `created_at`. `messageId` es un UUID aleatorio por mensaje para idempotencia del consumidor (RF-5, RF-28, RF-35, RF-72, RF-73, RF-74).

Todas las entidades mapean longitudes y nulabilidad como el esquema para que `ddl-auto: validate` pase.

## Tokens y concurrencia

- **Códec (`auth/token/AccountTokenCodec`)**: genera 32 bytes con `SecureRandom`, los codifica en Base64 URL-safe sin padding (token crudo) y calcula SHA-256 hexadecimal para persistir. El token crudo solo se usa para armar el `actionUrl` del mensaje; la tabla `account_tokens` guarda exclusivamente el hash. Nota de tensión con el NFR: el `actionUrl` con el token crudo viaja en la fila del outbox hasta que el relay publica; al publicar, `OutboxRelay` marca `published_at` y limpia `action_url` para no conservarlo. Ver "Riesgos e inconsistencias detectadas".
- **Emisión (`AccountTokenService.issue`)**: en una transacción, invalida los tokens activos (`used_at IS NULL AND invalidated_at IS NULL`) de la misma cuenta y tipo, crea el token con `expires_at = now + 15 minutos` y `return_to` recibido, guarda y devuelve el token crudo para construir el enlace. Un nuevo reenvío o recuperación invalida los tokens anteriores del mismo tipo (RF-4, RF-26, RF-27, RF-33, RF-34).
- **Consumo (`AccountTokenService.consume`)**: hashea el token recibido, busca con bloqueo pesimista por `token_hash` y valida en este orden: ausencia, tipo distinto, `used_at`/`invalidated_at` no nulo → `InvalidTokenException` (`INVALID_TOKEN` 400); `expires_at <= now` → `ExpiredTokenException` (`EXPIRED_TOKEN` 400); si es válido marca `used_at = now` y lo persiste; devuelve el token con `accountId` y `returnTo`. El bloqueo serializa dos solicitudes simultáneas: la primera marca `used_at`; la segunda lee `used_at` no nulo y recibe `INVALID_TOKEN` (RF-17, RF-21, RF-22, RF-23, RF-43, RF-47, RF-48, RF-50).
- **TTL**: constante de 15 minutos compartida por tokens y variable `expiresInMinutes = 15` del correo (RF-4, RF-26, RF-33).

## Contraseñas y sesión

- Agregar la dependencia `org.springframework.security:spring-security-crypto` (versión gestionada por Spring Boot) y `config/PasswordConfig` con un bean `PasswordEncoder` BCrypt. No se agrega Spring Security web ni filtros de autorización; la sesión sigue basada en cookie `fes_session` existente.
- Registro hashea la contraseña antes de guardar; login compara con `PasswordEncoder.matches`; restablecimiento reemplaza el hash por uno nuevo; nunca se loguea ni devuelve la contraseña (RF-8, RF-13, RF-39, RF-40).
- `SessionService` agrega `open(UUID accountId)` que crea y persiste una `Session.open(accountId, now)` y devuelve la sesión con su id; el controlador escribe la cookie `fes_session` con `SessionCookieWriter.write(id, Duration.ofDays(Session.DEFAULT_TTL_DAYS))`. Se conserva `Session.DEFAULT_TTL_DAYS = 30` y las sesiones anteriores de la cuenta no se revocan (RF-12, RF-18, RF-19, RF-44, RF-45, RF-70, RF-71).
- `SessionService.read` compone `name` con `account.composeName()`; las cuentas existentes migradas tienen `first_name` con su nombre visible y `last_name` nulo, por lo que conservan su nombre (RF-67, RF-68, RF-69).

## Flujos de servicio

### Registro manual (`RegistrationService.register`)

1. Recibe `RegisterRequest`; normaliza y valida email, nombre, apellido, teléfono opcional, contraseña (8..128 sin complejidad) y `return_to` permitido; cualquier fallo → `InvalidAccountRequestException` 400 sin escribir (RF-8, RF-9, RF-64, RF-65, RF-66).
2. Dentro de `@Transactional`, comprueba `AccountRepository.existsByEmail(emailNormalizado)`; si existe (manual o Google) → `EmailAlreadyExistsException` 409 sin crear ni encolar (RF-7, RF-63).
3. Crea `Account.openManual(emailNormalizado, passwordEncoder.encode(password), firstName, lastName, phone, now)`, la guarda y emite token de verificación con `AccountTokenService.issue(accountId, EMAIL_VERIFICATION, returnTo, now)` (RF-2, RF-4, RF-10, RF-61, RF-62).
4. Construye `actionUrl` con `EmailLinkBuilder.verifyEmail(returnTo, rawToken)` y llama a `EmailOutboxWriter.enqueue` con template `ACCOUNT_VERIFICATION`, `to = emailNormalizado`, `expiresInMinutes = 15`, `recipientName = account.composeName()`; si la persistencia del outbox falla, `OutboxUnavailableException` revierte la transacción y el handler responde 503 (RF-5, RF-6, RF-79).
5. Devuelve `ReturnToResponse.from(returnTo)`; no abre sesión ni escribe cookie (RF-3, RF-10).

### Inicio de sesión manual (`ManualLoginService.login`)

1. Normaliza el email; busca por `AccountRepository.findByEmail(normalized)`.
2. Si no existe, o `passwordHash` es nulo, o `passwordEncoder.matches(password, hash)` es falso → `InvalidCredentialsException` 401 `INVALID_CREDENTIALS` sin sesión (RF-13).
3. Si `account.emailVerified` es falso → `EmailNotVerifiedException` 403 `EMAIL_NOT_VERIFIED` sin sesión (RF-14).
4. Abre sesión con `SessionService.open(account.getId())` dentro de `@Transactional` y devuelve `SessionResponse.authenticated(account.getId(), account.getEmail(), account.composeName())` junto con el id de sesión para la cookie `fes_session` (RF-11, RF-12, RF-70; conserva sesiones previas por diseño).

### Verificación y reenvío (`EmailVerificationService`)

- **`verify(String rawToken)`** (`@Transactional`): consume token de tipo `EMAIL_VERIFICATION` con `AccountTokenService.consume`; si falla propaga `INVALID_TOKEN` o `EXPIRED_TOKEN` sin cambios (RF-21, RF-22). Busca la cuenta, la marca `verifyEmail(now)` (RF-16), abre sesión con `SessionService.open` conservando las anteriores (RF-18, RF-19), y devuelve `returnTo` del token + id de sesión (RF-17, RF-20, RF-23). El controlador escribe `fes_session` y responde 200 `{ "return_to": ... }`.
- **`resend(String rawEmail, String returnTo)`**: normaliza y valida email y `return_to`; inválidos → 400 sin token ni correo (RF-25). Busca cuenta por email; si no existe o está verificada → responde 202 neutro sin escribir (RF-29). Si existe no verificada, en `@Transactional` emite token nuevo con invalidación de anteriores (RF-26, RF-27), encola `ACCOUNT_VERIFICATION` con `actionUrl` sobre el `return_to` recibido, `expiresInMinutes = 15` y `recipientName` compuesto (RF-28), y responde 202. El controlador responde `ResponseEntity.accepted().build()` sin distinguir ramas.

### Recuperación y restablecimiento (`PasswordResetService`)

- **`forgot(String rawEmail, String returnTo)`**: normaliza y valida email y `return_to`; inválidos → 400 sin token ni correo (RF-31). Busca cuenta por email; si no existe → `AccountNotFoundException` 404 `ACCOUNT_NOT_FOUND` sin escribir (RF-32). Si existe (manual o Google, verificada o no), en `@Transactional` emite token `PASSWORD_RESET` invalidando los anteriores de recuperación (RF-33, RF-34), encola `PASSWORD_RESET` con `actionUrl` sobre `return_to`, `expiresInMinutes = 15` y `recipientName` compuesto (RF-35, RF-37), y responde 202 (RF-36). El controlador responde 202 sin cuerpo.
- **`reset(String rawToken, String newPassword)`** (`@Transactional`): valida la política de contraseña (8..128 sin complejidad) → si falla `InvalidAccountRequestException` 400 sin cambios (RF-49, RF-66). Consume token `PASSWORD_RESET` (RF-39, RF-47, RF-48); busca la cuenta; reemplaza el hash con `changePassword(passwordEncoder.encode(newPassword), now)` de modo que la anterior deja de servir (RF-39, RF-40); marca email verificado (RF-42); conserva `googleSub` para cuentas Google (RF-41, RF-59); abre sesión con `SessionService.open` conservando anteriores (RF-44, RF-45); consume el token (RF-43) y devuelve `return_to` + id de sesión (RF-46, RF-50). El controlador escribe `fes_session` y responde 200 `{ "return_to": ... }`.

### Google (`GoogleLoginService.complete` actualizado)

1. Se conserva `start` (validación de `return_to` ahora con `ReturnToValidator`) y el manejo actual de state inválido, fallo o cancelación de Google (RF-60, RF-71).
2. Tras obtener `GoogleProfileDetails`, normaliza el email devuelto por Google (RF-63).
3. Busca `AccountRepository.findByGoogleSub(profile.subject())`:
   - Si existe: reutiliza esa cuenta sin crear otra, conserva su email actual y no modifica la cuenta dueña del email devuelto; no actualiza email ni nombre de la cuenta reutilizada (RF-53, RF-54, RF-55).
   - Si no existe: busca `AccountRepository.findByEmail(emailNormalizado)`.
     - Si existe una cuenta con `googleSub` nulo: `account.linkGoogle(profile.subject(), now)` y `verifyEmail(now)`; conserva email, contraseña si la tenía y nombre (RF-56, RF-57).
     - Si existe una cuenta que ya tiene un `google_sub` distinto: no se sobrescribe ni se duplica; se trata como fallo de login con `CompletedLogin.failed(withLoginError(returnTo))` y sin sesión (caso de borde documentado en riesgos).
     - Si no existe: `Account.openGoogle(profile.subject(), emailNormalizado, profile.name(), now)` guarda el nombre completo en `first_name`, deja `last_name` nulo y `email_verified = true`; la guarda y abre sesión (RF-52, RF-58).
4. Abre sesión con `SessionService.open` y devuelve `CompletedLoginResponse.opened(returnTo, sessionId)`; el controlador existente escribe `fes_session` y redirige al `return_to` (RF-60, RF-71). `Account.updateProfile` deja de usarse en reuso para no modificar email/nombre.

## Integración asíncrona RabbitMQ + outbox

- **Contrato**: exchange `accounts` tipo `topic` durable; routing key `account.email`; cola `account.email` (nombre y política de retry de 30 s, máximo 5 intentos y DLQ de 14 días a cargo de `infra`/`notifications-api`). `account-api` declara el exchange durable `accounts` en `config/RabbitEmailConfig` y publica con routing key `account.email`; no declara la cola con argumentos de DLX para evitar conflictos de argumentos con el consumidor. La cola y su binding al exchange son responsabilidad de `infra`/`notifications-api` (RF-72, NFR mensajería).
- **Payload**: `AccountEmailMessage` record con `messageId` (UUID), `template` (`EmailTemplate`: `ACCOUNT_VERIFICATION` o `PASSWORD_RESET`), `to` (email destinatario) y `variables` (`AccountEmailVariables`: `actionUrl`, `expiresInMinutes`, `recipientName`). El campo `template` se serializa por nombre (`ACCOUNT_VERIFICATION`/`PASSWORD_RESET`); `variables` es un objeto anidado. `Jackson2JsonMessageConverter` configurado en `RabbitEmailConfig` serializa el mensaje a JSON (RF-73, RF-75).
- **Productor** (`messaging/rabbit/publisher/AccountEmailPublisher`): inyecta `RabbitTemplate` y envía `AccountEmailMessage` a `exchange = accounts`, `routingKey = account.email`. No espera respuesta síncrona de `notifications-api`; un fallo de RabbitMQ o del envío SMTP posterior no afecta la transacción de la cuenta ni la respuesta HTTP (RF-72, RF-78). `EmailMessaging` en `constants/` centraliza `EXCHANGE = "accounts"` y `ROUTING_KEY = "account.email"`.
- **Outbox** (`messaging/outbox/EmailOutboxWriter`): recibe el template, destinatario, variables y `now`; genera `messageId = UUID.randomUUID()` y crea `EmailOutbox` con `routingKey = account.email`, `nextAttemptAt = now`; persiste con `saveAndFlush` dentro de la transacción del servicio. Si la persistencia falla (por ejemplo `DataAccessException`), lanza `OutboxUnavailableException` para que la transacción se revierta y `GlobalExceptionHandler` responda `503 OUTBOX_UNAVAILABLE` (RF-74, RF-79).
- **Relay** (`messaging/outbox/OutboxRelay`): método programado con `@Scheduled(fixedDelay = 2000)` (habilitado por `@EnableScheduling` en `RabbitEmailConfig`) que toma pendientes con `EmailOutboxRepository.findDue(now, limit)`, reconstruye `AccountEmailMessage` y llama a `AccountEmailPublisher.publish`. En éxito marca `publishedAt = now` y limpia `actionUrl` (para no retener el token) y persiste. En fallo incrementa `attempts`, guarda `lastError` y posterga `nextAttemptAt` con backoff simple (por ejemplo 5 s creciente con tope), dejando la fila pendiente para el siguiente intento. La publicación es al menos una vez; `messageId` permite idempotencia en el consumidor. El relay no borra la cuenta, el token ni la solicitud ante fallo de RabbitMQ (RF-74, RF-78).
- **Sin HTTP síncrono**: no se crea cliente hacia `POST /notifications/emails` y no se agrega ni usa `NOTIFICATIONS_API_BASE_URL` en `application.yaml`, `AuthProperties` ni ningún componente (RF-77). La configuración existente `spring.rabbitmq.*` se conserva.

## Controladores y manejo de errores

- **`RegistrationController`** (`@RequestMapping("/register")`): `POST` con `@Valid @RequestBody RegisterRequest`, delega en `RegistrationService`, responde `201` con `ReturnToResponse`, sin cookie ni sesión.
- **`ManualLoginController`** (`@RequestMapping("/login")`): `POST` con `@Valid @RequestBody LoginRequest`, delega en `ManualLoginService`, escribe cookie `fes_session` con `SessionCookieWriter` y responde `200` con `SessionResponse` autenticado.
- **`EmailVerificationController`** (`@RequestMapping("/verify-email")`): `POST` con `@Valid @RequestBody VerifyEmailRequest`, delega en `EmailVerificationService.verify`, escribe cookie y responde `200` `ReturnToResponse`; `POST /resend` con `@Valid @RequestBody ResendVerificationRequest`, delega y responde `202` vacío.
- **`PasswordResetController`** (`@RequestMapping("/password")`): `POST /forgot` con `@Valid @RequestBody ForgotPasswordRequest`, delega y responde `202` vacío; `POST /reset` con `@Valid @RequestBody ResetPasswordRequest`, delega, escribe cookie y responde `200` `ReturnToResponse`.
- Todos los controladores quedan delgados: solo binding, delegación, armado de `ResponseEntity` y cookie; no acceden a repositorios ni clientes.
- `ApiPathConfig` ya prefija `/accounts` a todo `controller/`; no se modifica. `CorsConfig` ya permite `GET`, `POST`, `OPTIONS` con credenciales para `BROWSER_ORIGINS`; no requiere cambios (RF-71, NFR CORS).
- `GlobalExceptionHandler` agrega:
  - `EmailAlreadyExistsException` → `409 EMAIL_ALREADY_EXISTS`
  - `InvalidAccountRequestException` → `400 VALIDATION_ERROR`
  - `InvalidCredentialsException` → `401 INVALID_CREDENTIALS`
  - `EmailNotVerifiedException` → `403 EMAIL_NOT_VERIFIED`
  - `InvalidTokenException` → `400 INVALID_TOKEN`
  - `ExpiredTokenException` → `400 EXPIRED_TOKEN`
  - `AccountNotFoundException` → `404 ACCOUNT_NOT_FOUND`
  - `OutboxUnavailableException` → `503 OUTBOX_UNAVAILABLE`
  - Se conservan los mapeos existentes (incluido `MethodArgumentNotValidException`/`BindException` → 400 `VALIDATION_ERROR`).

## Configuración

- `pom.xml`: agregar `org.springframework.security:spring-security-crypto` (versión gestionada por Spring Boot) para BCrypt. No se agrega Spring Security web, Kafka ni cliente HTTP de notificaciones. `spring-boot-starter-amqp` ya existe.
- `config/PasswordConfig`: `PasswordEncoder` BCrypt.
- `config/RabbitEmailConfig`: `TopicExchange` durable `accounts`, `Jackson2JsonMessageConverter`, `@EnableScheduling`. Usa `spring.rabbitmq.*` existente; no agrega variables de entorno nuevas.
- `application.yaml` y `AuthProperties`: sin cambios funcionales; no se agrega `NOTIFICATIONS_API_BASE_URL`. Se conservan `BROWSER_ORIGINS`, `SESSION_COOKIE_DOMAIN`, `SESSION_COOKIE_SECURE`, `PUBLIC_API_BASE_URL`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` y `spring.rabbitmq.*`.
- `docs/` y manifiestos de `infra`: no se editan en este repositorio; el contrato RabbitMQ y la cola con retry/DLQ se coordinan con `infra`/`notifications-api` (fuera de alcance de este corte).

## Pruebas

Se mantiene Testcontainers PostgreSQL y Mockito/MockMvc; el publisher se prueba con `RabbitTemplate` mockeado para no depender de un broker real en CI. Todas las pruebas nuevas y existentes deben quedar en verde con `./mvnw verify` y JaCoCo ≥ 80 %.

- **Unitarias de validación**: `EmailNormalizer` (recorte/minúsculas), `AccountDataValidator` (nombre/apellido 1 y 80 aceptados, 0/81 rechazados; teléfono opcional vacío, 30 permitidos, 31 y caracteres inválidos rechazados; email formatos inválidos), `PasswordPolicy` (8 y 128 aceptados sin complejidad; 7/129 rechazados), `ReturnToValidator` (orígenes permitidos y rechazados) (RF-8, RF-9, RF-25, RF-31, RF-63, RF-64, RF-65, RF-66).
- **Unitarias de tokens y dominio**: `AccountTokenCodec` (token aleatorio URL-safe, hash SHA-256, no guarda crudo); `AccountTokenService` (emisión con TTL 15 minutos, invalidación de anteriores por tipo/cuenta, consumo válido, tipo incorrecto, invalidado, usado, expirado, concurrencia con lock simulado); `Account` (`openManual` no verificado, `openGoogle` verificado con `lastName` nulo, `linkGoogle`, `verifyEmail`, `changePassword`, `composeName` con y sin apellido); `AccountToken`/`EmailOutbox` (RF-4, RF-16, RF-17, RF-21–RF-23, RF-26, RF-27, RF-33, RF-34, RF-43, RF-47, RF-48, RF-50, RF-52, RF-58, RF-61, RF-67–RF-69).
- **Unitarias de servicios con Mockito**:
  - `RegistrationServiceTest`: registro válido crea cuenta no verificada, token y outbox `ACCOUNT_VERIFICATION`; devuelve `return_to`; email duplicado manual/Google → 409 sin save ni outbox; datos/password/return_to inválidos → 400 sin efectos; fallo de outbox → `OutboxUnavailableException` 503 (RF-1–RF-10).
  - `ManualLoginServiceTest`: credenciales válidas y verificadas abren sesión; email desconocido, contraseña incorrecta, cuenta Google sin contraseña → 401; cuenta no verificada → 403 (RF-11–RF-14).
  - `EmailVerificationServiceTest`: verificación válida marca email, consume, abre sesión conservando anteriores y devuelve `return_to`; token inválido/expirado; reenvío con email/return_to inválidos → 400; desconocido/verificado → 202 neutro sin token ni outbox; no verificada → nuevo token, invalida anteriores, outbox `ACCOUNT_VERIFICATION` con variables y `return_to`; fallo outbox → 503 (RF-15–RF-29).
  - `PasswordResetServiceTest`: forgot inválido → 400; desconocido → 404; existente manual/Google → token, invalida anteriores, outbox `PASSWORD_RESET`, 202; reset válido reemplaza hash, verifica email, conserva googleSub, consume token, abre sesión conservando anteriores y devuelve `return_to`; contraseña fuera de política → 400; token inválido/expirado → `INVALID_TOKEN`/`EXPIRED_TOKEN` sin cambios; concurrencia solo un éxito (RF-30–RF-50, RF-59).
  - `GoogleLoginServiceTest`: `google_sub` existente reutiliza cuenta conservando email actual y sin modificar la cuenta dueña del email; `google_sub` nuevo con email de cuenta existente la vincula y verifica; cuenta nueva guarda nombre completo en `first_name`, `last_name` nulo, verificada; caso de cuenta con otro `google_sub` no se sobrescribe ni duplica (RF-52–RF-60).
  - `SessionServiceTest`: `open` crea sesión de 30 días; `read` devuelve `name` compuesto y solo nombre sin apellido; `logout` sin cambios (RF-67, RF-68, RF-70, RF-71).
- **Unitarias de mensajería y outbox**: `AccountEmailPublisherTest` con `RabbitTemplate` mock verifica exchange `accounts`, routing key `account.email` y serialización/estructura del payload (`messageId`, `template`, `to`, `variables.actionUrl`, `expiresInMinutes`, `recipientName`); `EmailOutboxWriterTest` verifica `saveAndFlush`, `messageId` único y traducción a `OutboxUnavailableException`; `OutboxRelayTest` verifica publicación de pendientes, marca `publishedAt`, limpia `actionUrl`, reintento con backoff ante fallo y no borrado (RF-72–RF-79).
- **Web MockMvc**: `RegistrationControllerTest`, `ManualLoginControllerTest`, `EmailVerificationControllerTest`, `PasswordResetControllerTest` prueban rutas, JSON `return_to`, códigos 201/200/202/400/401/403/404/409/503, `ErrorResponse` con mensajes en español, cookie `fes_session` en login/verificación/restablecimiento y ausencia de cookie en registro/reenvío/recuperación (RF-1–RF-50).
- **Repositorio y migración**: `AccountRepositoryTest` ampliado (`findByEmail`, `existsByEmail`, `google_sub` nullable y único para no nulos), `AccountTokenRepositoryTest` (hash único, búsqueda con lock, filtros por cuenta/tipo), `EmailOutboxRepositoryTest` (pendientes vencidos ordenados), `ManualAccountMigrationTest` nuevo que aplica `V1`–`V8` sobre PostgreSQL Testcontainers, inserta cuentas previas con `display_name`, verifica backfill `first_name`, `last_name` nulo, `email_verified`, email normalizado, `display_name` eliminado, `google_sub` nullable y `ddl-auto: validate` (RF-51, RF-52, RF-61, RF-63, RF-69).
- **Aceptación**: nuevo `ManualAccountAcceptanceTest` con flujo completo registro → outbox/publisher verificado con mock → verificación → sesión y `return_to` → logout → login manual → nombre compuesto; reenvío con invalidación del token anterior; recuperación manual y de cuenta Google; 202 neutro en reenvío desconocido/verificado; 404 explícito en recuperación desconocida; Google vinculando cuenta manual y reutilizando `google_sub`; fallo de outbox → 503 con rollback; no regresión de `SharedGoogleSessionAcceptanceTest` y `AccountShopAcceptanceTest` actualizados al nuevo nombre/Google (RF-1–RF-79).
- **Cierre**: aplicar `/clean-code-guard` y ejecutar `./mvnw verify` (Checkstyle + tests + JaCoCo ≥ 80 %).

## Riesgos e inconsistencias detectadas

- **Token crudo en el outbox hasta publicar**: el NFR exige que los tokens no se almacenen en claro; la tabla `account_tokens` guarda solo el hash, pero el payload/`actionUrl` del outbox contiene el token crudo necesario para el correo hasta que el relay publica. Mitigación del plan: `OutboxRelay` limpia `action_url` al marcar `published_at`; el token crudo no se persiste en `account_tokens`. Queda la ventana entre la transacción y la publicación. Si se requiere cero texto plano en outbox, habría que cifrar el payload o firmar/derivar tokens, decisión fuera de las confirmadas.
- **Conflicto con spec 001 RF-21**: la spec 001 indica que al reutilizar una cuenta en un nuevo login con Google se actualizan nombre y correo si cambian; la decisión confirmada de la spec 008 dispone conservar el email actual de la cuenta con `google_sub` existente y no modificar la cuenta dueña del email devuelto. El plan aplica la decisión nueva (no actualiza email ni nombre en reuso) y actualizará las pruebas existentes; conviene alinear la spec 001 o su implementación en un corte posterior.
- **Cuenta existente con email que ya tiene otro `google_sub`**: la decisión dice que si `google_sub` no existe y el email pertenece a una cuenta existente se vincula; si esa cuenta ya tiene un `google_sub` distinto, vincular sobrescribiría una identidad Google. El plan evita la sobrescritura y trata el caso como fallo de login con `login_error=1` sin crear ni duplicar cuenta. Es un caso de borde no definido literalmente en las decisiones confirmadas.
- **Backfill de emails existentes**: normalizar `email` a minúsculas/recorte puede violar la restricción única si existen cuentas previas que difieren solo en mayúsculas/espacios. La migración lo asume como precondición; si ocurriera en un entorno real, requeriría resolución manual fuera de este corte.
- **Colisiones de contrato de cola**: `account-api` declara el exchange `accounts` pero no la cola `account.email` con argumentos de DLX, para no incurrir en `PRECONDITION_FAILED` con la definición de `infra`/`notifications-api`. El binding y los argumentos de retry/DLQ deben existir en el entorno antes de publicar en producción.
- **Status de `INVALID_TOKEN`/`EXPIRED_TOKEN`**: la spec fija los códigos de error sin status HTTP; el plan los mapea a `400` por ser validación del token de entrada. Si los consumidores esperan otro status, debe acordarse antes de implementar.
- **Cobertura y Checkstyle**: las nuevas clases y ramas de error deben cubrirse para mantener JaCoCo ≥ 80 %; respetar 4 espacios, 120 columnas, imports explícitos y mensajes visibles en español.

## Orden de implementación

1. Dependencia `spring-security-crypto`, `PasswordConfig`, validador de `return_to`, normalizador de email, validador de datos y política de contraseña (RF-8, RF-9, RF-25, RF-31, RF-63–RF-66).
2. Migración `V8`, entidades `Account`/`AccountToken`/`EmailOutbox`/enums y repositorios ampliados/nuevos (RF-4, RF-17, RF-27, RF-34, RF-51, RF-61, RF-63, RF-67–RF-69, RF-72–RF-74).
3. Códec y servicio de tokens, `SessionService.open` y nombre compuesto (RF-4, RF-16–RF-23, RF-26, RF-27, RF-33, RF-34, RF-43–RF-50, RF-67, RF-68, RF-70).
4. Contrato RabbitMQ, publisher, `EmailOutboxWriter`, `OutboxRelay`, `EmailLinkBuilder` y `RabbitEmailConfig` (RF-5, RF-6, RF-28, RF-35, RF-37, RF-72–RF-79).
5. `RegistrationService` + `RegistrationController` (RF-1–RF-10).
6. `ManualLoginService` + `ManualLoginController` (RF-11–RF-14).
7. `EmailVerificationService` + `EmailVerificationController` (RF-15–RF-29).
8. `PasswordResetService` + `PasswordResetController` (RF-30–RF-50).
9. `GoogleLoginService` actualizado y compatibilidad con sesión/Google (RF-52–RF-60, RF-71).
10. Excepciones y `GlobalExceptionHandler` (RF-7, RF-13, RF-14, RF-21, RF-22, RF-32, RF-47–RF-49, RF-79).
11. Pruebas unitarias, MockMvc, repositorio/migración, aceptación y actualización de tests existentes; `/clean-code-guard` y `./mvnw verify` (RF-1–RF-79).

## Mapa RF → plan/pruebas

| RF | Cubierto en | Prueba prevista |
|---|---|---|
| RF-1 | `RegistrationController` `POST /register` | `RegistrationControllerTest` |
| RF-2 | `RegistrationService.register`, `Account.openManual` | `RegistrationServiceTest`, aceptación |
| RF-3 | `ReturnToResponse` en registro | `RegistrationControllerTest` |
| RF-4 | `AccountTokenService.issue`, `AccountToken` | `AccountTokenServiceTest` |
| RF-5 | `EmailOutboxWriter` en registro | `RegistrationServiceTest`, `EmailOutboxWriterTest` |
| RF-6 | `EmailLinkBuilder.verifyEmail` | `EmailLinkBuilderTest`, `RegistrationServiceTest` |
| RF-7 | `RegistrationService` `existsByEmail` | `RegistrationServiceTest` |
| RF-8 | Validadores de datos/política | `AccountDataValidatorTest`, `PasswordPolicyTest`, `RegistrationServiceTest` |
| RF-9 | `ReturnToValidator` en registro | `ReturnToValidatorTest`, `RegistrationServiceTest` |
| RF-10 | `RegistrationService` sin `SessionService.open` | `RegistrationServiceTest`, MockMvc sin cookie |
| RF-11 | `ManualLoginController` `POST /login` | `ManualLoginControllerTest` |
| RF-12 | `ManualLoginService.login` + `SessionService.open` | `ManualLoginServiceTest` |
| RF-13 | `ManualLoginService` credenciales/hash | `ManualLoginServiceTest` |
| RF-14 | `ManualLoginService` `emailVerified` | `ManualLoginServiceTest` |
| RF-15 | `EmailVerificationController` `POST /verify-email` | `EmailVerificationControllerTest` |
| RF-16 | `EmailVerificationService.verify` `verifyEmail` | `EmailVerificationServiceTest` |
| RF-17 | `AccountTokenService.consume` `used_at` | `AccountTokenServiceTest` |
| RF-18 | `EmailVerificationService` `SessionService.open` | `EmailVerificationServiceTest` |
| RF-19 | `SessionService.open` no revoca anteriores | `EmailVerificationServiceTest` |
| RF-20 | `AccountToken.returnTo` | `EmailVerificationServiceTest` |
| RF-21 | `AccountTokenService.consume` inválido/invalidado/usado | `AccountTokenServiceTest` |
| RF-22 | `AccountTokenService.consume` expirado | `AccountTokenServiceTest` |
| RF-23 | Lock pesimista + `used_at` | `AccountTokenRepositoryTest`, `AccountTokenServiceTest` |
| RF-24 | `EmailVerificationController` `POST /resend` | `EmailVerificationControllerTest` |
| RF-25 | Validación email/`return_to` en reenvío | `EmailVerificationServiceTest` |
| RF-26 | `AccountTokenService.issue` en reenvío | `EmailVerificationServiceTest` |
| RF-27 | Invalidación de tokens anteriores de verificación | `AccountTokenServiceTest`, `EmailVerificationServiceTest` |
| RF-28 | `EmailOutboxWriter` `ACCOUNT_VERIFICATION` en reenvío | `EmailVerificationServiceTest` |
| RF-29 | Rama 202 neutra de reenvío | `EmailVerificationServiceTest`, MockMvc |
| RF-30 | `PasswordResetController` `POST /password/forgot` | `PasswordResetControllerTest` |
| RF-31 | Validación email/`return_to` en recuperación | `PasswordResetServiceTest` |
| RF-32 | `AccountNotFoundException` 404 en recuperación | `PasswordResetServiceTest`, MockMvc |
| RF-33 | `AccountTokenService.issue` `PASSWORD_RESET` | `PasswordResetServiceTest` |
| RF-34 | Invalidación de tokens anteriores de recuperación | `AccountTokenServiceTest`, `PasswordResetServiceTest` |
| RF-35 | `EmailOutboxWriter` `PASSWORD_RESET` | `PasswordResetServiceTest` |
| RF-36 | Respuesta 202 de recuperación | `PasswordResetServiceTest`, MockMvc |
| RF-37 | `EmailLinkBuilder.resetPassword` | `EmailLinkBuilderTest`, `PasswordResetServiceTest` |
| RF-38 | `PasswordResetController` `POST /password/reset` | `PasswordResetControllerTest` |
| RF-39 | `PasswordResetService.reset` `changePassword` | `PasswordResetServiceTest` |
| RF-40 | Login con contraseña anterior → `INVALID_CREDENTIALS` | `PasswordResetServiceTest`, aceptación |
| RF-41 | `reset` conserva `googleSub` | `PasswordResetServiceTest` |
| RF-42 | `reset` marca `emailVerified` | `PasswordResetServiceTest` |
| RF-43 | `AccountTokenService.consume` en reset | `PasswordResetServiceTest` |
| RF-44 | `SessionService.open` en reset | `PasswordResetServiceTest` |
| RF-45 | `SessionService.open` conserva sesiones anteriores en reset | `PasswordResetServiceTest` |
| RF-46 | `return_to` devuelto por reset | `PasswordResetServiceTest`, MockMvc |
| RF-47 | Token de recuperación inválido/invalidado/usado | `AccountTokenServiceTest`, `PasswordResetServiceTest` |
| RF-48 | Token de recuperación expirado | `AccountTokenServiceTest`, `PasswordResetServiceTest` |
| RF-49 | `PasswordPolicy` en reset | `PasswordPolicyTest`, `PasswordResetServiceTest` |
| RF-50 | Concurrencia de consumo de token de recuperación | `AccountTokenRepositoryTest`, `AccountTokenServiceTest` |

| RF-51 | Una cuenta por email; migración `V8` y `AccountRepository.findByEmail` | `ManualAccountMigrationTest`, `RegistrationServiceTest` |
| RF-52 | `Account.openGoogle` y backfill `email_verified` | `GoogleLoginServiceTest`, `ManualAccountMigrationTest` |
| RF-53 | `GoogleLoginService.complete` reutiliza por `google_sub` | `GoogleLoginServiceTest` |
| RF-54 | Reuso conserva email actual | `GoogleLoginServiceTest` |
| RF-55 | Reuso no modifica la cuenta dueña del email devuelto | `GoogleLoginServiceTest` |
| RF-56 | `linkGoogle` sobre cuenta existente | `GoogleLoginServiceTest`, aceptación |
| RF-57 | `linkGoogle` marca verificada | `GoogleLoginServiceTest` |
| RF-58 | `openGoogle` nombre completo en `first_name`, `last_name` nulo | `GoogleLoginServiceTest`, `AccountTest` |
| RF-59 | Cuenta Google con contraseña tras recuperación | `PasswordResetServiceTest`, aceptación |
| RF-60 | Google login/callback/sesión/logout sin regresiones | `SharedGoogleSessionAcceptanceTest` actualizado |
| RF-61 | `Account`/`openManual` y validaciones de campos obligatorios | `AccountTest`, `RegistrationServiceTest` |
| RF-62 | Cuenta manual con `googleSub` nulo | `RegistrationServiceTest`, `ManualAccountMigrationTest` |
| RF-63 | `EmailNormalizer` en todos los flujos y migración | `EmailNormalizerTest`, `RegistrationServiceTest`, `ManualLoginServiceTest`, `ManualAccountMigrationTest` |
| RF-64 | Validación nombre/apellido 1..80 | `AccountDataValidatorTest`, `RegistrationServiceTest` |
| RF-65 | Validación teléfono opcional 30 y caracteres permitidos | `AccountDataValidatorTest`, `RegistrationServiceTest` |
| RF-66 | `PasswordPolicy` 8..128 sin complejidad en registro y reset | `PasswordPolicyTest`, `RegistrationServiceTest`, `PasswordResetServiceTest` |
| RF-67 | `Account.composeName` y `SessionService.read` | `AccountTest`, `SessionServiceTest`, MockMvc |
| RF-68 | `composeName` sin apellido | `AccountTest`, `SessionServiceTest` |
| RF-69 | Backfill `first_name` desde `display_name` | `ManualAccountMigrationTest` |
| RF-70 | `fes_session` 30 días en login/verificación/restablecimiento | `ManualLoginControllerTest`, `EmailVerificationControllerTest`, `PasswordResetControllerTest` |
| RF-71 | Contrato spec 001 conservado | `SharedGoogleSessionAcceptanceTest`, MockMvc |
| RF-72 | `RabbitEmailConfig` y `AccountEmailPublisher` exchange/routing | `AccountEmailPublisherTest` |
| RF-73 | `AccountEmailMessage`/`AccountEmailVariables` | `AccountEmailPublisherTest`, serialización JSON |
| RF-74 | `EmailOutboxWriter` + `OutboxRelay` | `EmailOutboxWriterTest`, `OutboxRelayTest`, `EmailOutboxRepositoryTest` |
| RF-75 | Plantillas `ACCOUNT_VERIFICATION`/`PASSWORD_RESET` neutrales | `RegistrationServiceTest`, `EmailVerificationServiceTest`, `PasswordResetServiceTest` |
| RF-76 | `EmailLinkBuilder` sobre origen del `return_to` | `EmailLinkBuilderTest`, `ReturnToValidatorTest` |
| RF-77 | Sin `POST /notifications/emails` ni `NOTIFICATIONS_API_BASE_URL` | Revisión de configuración/código y pruebas de publisher |
| RF-78 | Fallo SMTP/RabbitMQ no revierte ni falla la respuesta | `OutboxRelayTest`, `RegistrationServiceTest`, aceptación |
| RF-79 | Fallo de outbox → rollback y 503 | `EmailOutboxWriterTest`, `RegistrationServiceTest`, MockMvc |

## Cobertura de requisitos

Los 79 RF de `spec.md` quedan cubiertos por este plan: registro manual y política de datos/contraseña, login manual, verificación y reenvío con token de 15 minutos y single-use, recuperación y restablecimiento, invalidación de tokens anteriores, sesión compartida y nombre compuesto, vínculo y datos de Google, y envío asíncrono por RabbitMQ con outbox transaccional, contrato del mensaje, semántica de fallos y eliminación de la llamada HTTP síncrona. No quedan marcadores pendientes ni comportamiento fuera de la spec. Las inconsistencias y tensiones detectadas están listadas en "Riesgos e inconsistencias detectadas".

