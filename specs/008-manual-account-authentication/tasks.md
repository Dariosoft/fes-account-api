# Tasks 008 — Cuentas manuales, verificación de email y recuperación de contraseña

Implementación paso a paso de `spec.md` / `plan.md` para `account-api`. Cada tarea está pensada para 20–30 minutos y se ordena por dependencias: validaciones y configuración → migración/entidades/repositorios → tokens y sesión → mensajería/outbox → servicios y controladores → Google → pruebas de aceptación y cierre. Se respeta la arquitectura **Layered** (`controller/`, `service/`, `repository/`, `model/`, `model/dto/`, `config/`, `exception/` + extensiones `validation/`, `auth/`, `messaging/`, `constants/`). No se editan `V1`–`V7`, no se crea cliente HTTP hacia `notifications-api`, no se agrega `NOTIFICATIONS_API_BASE_URL` y no se añade Kafka.

## Base: validaciones, contraseña y enlaces

- [x] **T1. Dependencia `spring-security-crypto`, `PasswordConfig` y `PasswordPolicy`**
  Cubre: **RF-8**, **RF-49**, **RF-66**.
  Agregar `org.springframework.security:spring-security-crypto` en `pom.xml` (versión gestionada por Spring Boot); crear `config/PasswordConfig` con bean `PasswordEncoder` BCrypt, `exception/InvalidAccountRequestException` y `auth/password/PasswordPolicy` con `validate(String)` que exige entre 8 y 128 caracteres sin requisitos de complejidad y lanza `InvalidAccountRequestException` con mensaje en español.
  **Done when:** `PasswordPolicyTest` acepta 8 y 128 caracteres sin complejidad y rechaza 7 y 129; el contexto de Spring expone el bean `PasswordEncoder` BCrypt sin agregar Spring Security web.

- [x] **T2. `EmailNormalizer` y `AccountDataValidator`**
  Cubre: **RF-7**, **RF-8**, **RF-61**, **RF-63**, **RF-64**, **RF-65**.
  Crear `validation/EmailNormalizer` (recorte de espacios exteriores y minúsculas con `Locale.ROOT`) y `validation/AccountDataValidator` para email con formato válido, nombre y apellido recortados de 1 a 80 caracteres y teléfono opcional recortado de hasta 30 caracteres con solo dígitos, espacios, `+`, `-` y paréntesis (vacío se trata como ausente); lanzar `InvalidAccountRequestException` con mensajes en español.
  **Done when:** `EmailNormalizerTest` y `AccountDataValidatorTest` cubren normalización de email, límites 1/80 y casos inválidos de nombre/apellido, teléfono vacío, 30 permitido, 31 rechazado y caracteres no permitidos rechazados.

- [x] **T3. `ReturnToValidator` compartido y refactor de `GoogleLoginService.start`**
  Cubre: **RF-6**, **RF-9**, **RF-25**, **RF-31**, **RF-37**, **RF-60**, **RF-71**, **RF-76**.
  Extraer la validación de origen de `GoogleLoginService` a `validation/ReturnToValidator` usando `AuthProperties.browserOrigins`; exponer `isAllowed(String)` y `requireAllowed(String)` con `InvalidAccountRequestException` 400 para `return_to` ausente o no permitido; refactorizar `GoogleLoginService.start` para usarlo conservando la respuesta 400 actual ante inicio inválido.
  **Done when:** `ReturnToValidatorTest` cubre orígenes exactos permitidos y rechazados (esquema, host y puerto), y los tests existentes de inicio de login con Google siguen en verde sin cambiar el contrato.

- [x] **T4. `EmailLinkBuilder` para `actionUrl`**
  Cubre: **RF-6**, **RF-37**, **RF-76**.
  Crear `service/EmailLinkBuilder` que toma el origen de un `return_to` permitido (con `ReturnToValidator`) y construye con `UriComponentsBuilder` `{origin}/auth/verify-email?token=<token>` y `{origin}/auth/reset-password?token=<token>`, codificando el token.
  **Done when:** `EmailLinkBuilderTest` confirma que ambos enlaces usan solo el origen del `return_to`, conservan la ruta correcta y escapan/encodean el token correctamente.

## Persistencia y dominio

- [x] **T5. Migración `V8` para `accounts`, entidad `Account` y `AccountRepository`**
  Cubre: **RF-51**, **RF-52**, **RF-61**, **RF-63**, **RF-67**, **RF-68**, **RF-69**.
  Crear `src/main/resources/db/migration/V8__manual_accounts_and_tokens.sql` con `google_sub` nullable, columnas `first_name VARCHAR(320)`, `last_name VARCHAR(80)`, `phone VARCHAR(30)`, `email_verified BOOLEAN NOT NULL DEFAULT FALSE`, backfill desde `display_name` (`first_name = btrim(display_name)`, `last_name = NULL`, `phone = NULL`, `email_verified = (google_sub IS NOT NULL)`), normalización `email = lower(btrim(email))`, `first_name NOT NULL` y eliminación de `display_name`. Actualizar `model/Account` (`firstName`, `lastName`, `phone`, `emailVerified`, `googleSub` nullable; métodos `openManual`, `openGoogle`, `linkGoogle`, `verifyEmail`, `changePassword`, `composeName`), `model/dto/out/SessionResponse` si aplica y `repository/AccountRepository` (`findByEmail`, `existsByEmail`). No editar `V1`–`V7`.
  **Done when:** `AccountTest` valida alta manual no verificada, alta Google verificada con apellido ausente, vínculo Google, cambio de contraseña y `composeName` con y sin apellido; `AccountRepositoryTest` cubre `findByEmail`, `existsByEmail` y `google_sub` nullable/único en PostgreSQL de Testcontainers.

- [x] **T6. Tabla `account_tokens`, entidad `AccountToken`, enum y repositorio**
  Cubre: **RF-4**, **RF-17**, **RF-27**, **RF-34**, **RF-43**, **RF-47**, **RF-48**.
  Agregar a `V8` la tabla `account_tokens` (`id`, `account_id`, `type`, `token_hash UNIQUE`, `return_to`, `created_at`, `expires_at`, `used_at`, `invalidated_at` e índice por `account_id, type`), crear `model/AccountToken`, `model/enums/AccountTokenType` y `repository/AccountTokenRepository` con `findByTokenHashForUpdate` (`@Lock(PESSIMISTIC_WRITE)`), búsqueda de activos por cuenta/tipo y CRUD.
  **Done when:** `AccountTokenRepositoryTest` con Testcontainers confirma `token_hash` único, búsqueda con lock, filtros de activos y persistencia de fechas/estado; `ddl-auto: validate` pasa con la tabla nueva.

- [x] **T7. Tabla `email_outbox`, entidad `EmailOutbox` y repositorio**
  Cubre: **RF-5**, **RF-28**, **RF-35**, **RF-72**, **RF-73**, **RF-74**.
  Agregar a `V8` la tabla `email_outbox` (`id`, `message_id UNIQUE`, `template`, `to_email`, `action_url` nullable, `expires_in_minutes`, `recipient_name`, `routing_key`, `created_at`, `published_at`, `attempts`, `last_error`, `next_attempt_at`), crear `model/EmailOutbox`, `model/enums/EmailTemplate` y `repository/EmailOutboxRepository` con consulta de pendientes vencidos (`published_at IS NULL AND next_attempt_at <= now()`) ordenados por `created_at`.
  **Done when:** `EmailOutboxRepositoryTest` con Testcontainers confirma `message_id` único, consulta de pendientes vencidos y persistencia de reintentos; `ddl-auto: validate` pasa con `V8` completa.

## Tokens, sesión y mensajería

- [x] **T8. `AccountTokenCodec`**
  Cubre: **RF-4**, **RF-17**, **RF-43**.
  Crear `auth/token/AccountTokenCodec`: genera 32 bytes con `SecureRandom`, devuelve token crudo Base64 URL-safe sin padding y calcula hash SHA-256 hexadecimal; no expone logs ni almacena el token crudo.
  **Done when:** `AccountTokenCodecTest` confirma longitud/alfabeto del token, que dos tokens son distintos, que el hash es SHA-256 estable y que el hash no contiene el token crudo.

- [x] **T9. `AccountTokenService`: emisión e invalidación de anteriores**
  Cubre: **RF-4**, **RF-26**, **RF-27**, **RF-33**, **RF-34**.
  Crear `service/AccountTokenService` con `issue(accountId, type, returnTo, now)` que, dentro de transacción, invalida (`invalidated_at = now`) los tokens activos de la misma cuenta y tipo, genera token con `AccountTokenCodec`, guarda solo el hash con `expires_at = now + 15 minutos` y devuelve el token crudo; exponer constante de TTL de 15 minutos.
  **Done when:** `AccountTokenServiceTest` confirma que emitir un token de verificación o recuperación invalida los anteriores del mismo tipo/cuenta, no afecta al otro tipo y fija el vencimiento a 15 minutos.

- [x] **T10. `AccountTokenService`: consumo, expiración y concurrencia**
  Cubre: **RF-17**, **RF-21**, **RF-22**, **RF-23**, **RF-43**, **RF-47**, **RF-48**, **RF-50**.
  Implementar `consume(rawToken, expectedType, now)` con hash del token crudo, búsqueda bloqueante por `token_hash`, y validación en orden: inexistente/tipo incorrecto/usado/invalidado → `InvalidTokenException`; `expires_at <= now` → `ExpiredTokenException`; válido → marca `used_at` y devuelve `accountId` y `returnTo`. Asegurar transacción y bloqueo pesimista para consumo único concurrente.
  **Done when:** `AccountTokenServiceTest` y `AccountTokenRepositoryTest` cubren consumo válido, token de otro tipo, usado, invalidado, expirado y dos consumos concurrentes con un único éxito.

- [x] **T11. Contrato RabbitMQ, payloads, configuración y publisher**
  Cubre: **RF-72**, **RF-73**, **RF-75**.
  Crear `constants/EmailMessaging` (`EXCHANGE = "accounts"`, `ROUTING_KEY = "account.email"`), `messaging/rabbit/model/dto/AccountEmailMessage` (`messageId`, `template`, `to`, `variables`) y `AccountEmailVariables` (`actionUrl`, `expiresInMinutes`, `recipientName`), `config/RabbitEmailConfig` con `TopicExchange` durable `accounts`, `Jackson2JsonMessageConverter` y `@EnableScheduling`, y `messaging/rabbit/publisher/AccountEmailPublisher` concreto que publica con `RabbitTemplate` en el exchange y routing key definidos. No declarar la cola con argumentos de DLX ni agregar cliente HTTP.
  **Done when:** `AccountEmailPublisherTest` con `RabbitTemplate` mockeado verifica exchange `accounts`, routing key `account.email` y JSON con `messageId`, `template`, `to` y `variables` (`actionUrl`, `expiresInMinutes`, `recipientName`), y el contexto carga `RabbitEmailConfig` sin requerir broker real.

- [x] **T12. `EmailOutboxWriter` y `OutboxUnavailableException`**
  Cubre: **RF-5**, **RF-28**, **RF-35**, **RF-74**, **RF-79**.
  Crear `messaging/outbox/EmailOutboxWriter` que genera `messageId` UUID, crea `EmailOutbox` con `routingKey = account.email`, `nextAttemptAt = now` y los datos del mensaje, y persiste con `saveAndFlush`; ante `DataAccessException` lanza `OutboxUnavailableException`. Crear la excepción en `exception/`.
  **Done when:** `EmailOutboxWriterTest` confirma los campos persistidos, `messageId` único y que un fallo de persistencia lanza `OutboxUnavailableException` para provocar rollback y 503.

- [x] **T13. `OutboxRelay` con reintentos y limpieza de `actionUrl`**
  Cubre: **RF-74**, **RF-78**.
  Crear `messaging/outbox/OutboxRelay` con método `@Scheduled(fixedDelay = 2000)` que busca pendientes vencidos, reconstruye `AccountEmailMessage`, publica con `AccountEmailPublisher`, marca `published_at` y limpia `action_url` en éxito; en fallo incrementa `attempts`, guarda `last_error` y posterga `next_attempt_at` con backoff simple sin borrar la fila.
  **Done when:** `OutboxRelayTest` cubre publicación exitosa con limpieza de `actionUrl`, fallo de RabbitMQ con fila pendiente reintentable y que no se borra la solicitud ni se toca la cuenta/token.

- [x] **T14. `SessionService.open`, nombre compuesto y actualización de sesión**
  Cubre: **RF-12**, **RF-18**, **RF-19**, **RF-44**, **RF-45**, **RF-67**, **RF-68**, **RF-69**, **RF-70**, **RF-71**.
  Agregar `SessionService.open(UUID accountId)` que crea y guarda `Session.open(accountId, now)` devolviendo la sesión; cambiar el armado de `SessionResponse` para usar `account.composeName()`; actualizar `GoogleLoginService` para abrir sesión con `SessionService.open` si aplica; actualizar tests de `Account`/`SessionService`/`SessionController` al nuevo nombre compuesto sin cambiar el contrato de `GET /accounts/session` ni `POST /accounts/logout`.
  **Done when:** `SessionServiceTest` y `AccountTest` confirman sesión de 30 días, `name` compuesto y solo nombre sin apellido; las pruebas existentes de sesión/logout/Google siguen en verde con el nuevo nombre.

## Excepciones y flujos HTTP

- [x] **T15. Excepciones de cuenta y mapeos en `GlobalExceptionHandler`**
  Cubre: **RF-7**, **RF-13**, **RF-14**, **RF-21**, **RF-22**, **RF-32**, **RF-47**, **RF-48**, **RF-49**, **RF-79**.
  Completar las excepciones faltantes (`EmailAlreadyExistsException`, `InvalidCredentialsException`, `EmailNotVerifiedException`, `InvalidTokenException`, `ExpiredTokenException`, `AccountNotFoundException`; reutilizar `InvalidAccountRequestException` de T1 y `OutboxUnavailableException` de T12) y mapear en `GlobalExceptionHandler`: 409 `EMAIL_ALREADY_EXISTS`, 400 `VALIDATION_ERROR`, 401 `INVALID_CREDENTIALS`, 403 `EMAIL_NOT_VERIFIED`, 400 `INVALID_TOKEN`, 400 `EXPIRED_TOKEN`, 404 `ACCOUNT_NOT_FOUND`, 503 `OUTBOX_UNAVAILABLE`, con mensajes en español del plan. Conservar los mapeos existentes.
  **Done when:** `GlobalExceptionHandlerTest` o tests MockMvc confirman cada HTTP, `ErrorResponse.error` y mensaje en español, y las excepciones existentes de tienda/sesión no cambian.

- [x] **T16. `RegistrationService` y DTOs de registro**
  Cubre: **RF-1**–**RF-10**, **RF-61**–**RF-66**, **RF-79**.
  Crear `model/dto/request/RegisterRequest`, `model/dto/out/ReturnToResponse` y `service/RegistrationService.register`: normaliza/valida email, nombre, apellido, teléfono, contraseña (8..128 sin complejidad) y `return_to`; verifica unicidad de email normalizado; crea cuenta manual no verificada con hash BCrypt; emite token de verificación; encola `ACCOUNT_VERIFICATION` en outbox con `actionUrl` sobre el origen de `return_to`, `expiresInMinutes = 15` y `recipientName`; devuelve `return_to` sin abrir sesión.
  **Done when:** `RegistrationServiceTest` cubre registro válido, duplicado manual/Google → 409 sin save/outbox, datos/password/return_to inválidos → 400 sin efectos, fallo de outbox → `OutboxUnavailableException` y ausencia de apertura de sesión.

- [x] **T17. `RegistrationController`**
  Cubre: **RF-1**, **RF-2**, **RF-3**, **RF-8**, **RF-9**, **RF-10**, **RF-79**.
  Crear `controller/RegistrationController` (`@RequestMapping("/register")`, `POST` con `@Valid @RequestBody RegisterRequest`) delgado que delega en `RegistrationService` y responde `201` con `ReturnToResponse` (JSON `return_to`) sin cookie.
  **Done when:** `RegistrationControllerTest` con MockMvc confirma `POST /accounts/register` 201 con `return_to`, 400 de validación, 409 de duplicado y 503 de outbox, sin `Set-Cookie` y con `ErrorResponse` en español.

- [x] **T18. `ManualLoginService` y DTOs de login**
  Cubre: **RF-11**, **RF-12**, **RF-13**, **RF-14**, **RF-70**.
  Crear `model/dto/request/LoginRequest` y `service/ManualLoginService.login`: normaliza email, busca cuenta por email normalizado, responde 401 `INVALID_CREDENTIALS` si no existe/no tiene hash/contraseña incorrecta, 403 `EMAIL_NOT_VERIFIED` si no está verificada, y si es válida abre sesión con `SessionService.open` devolviendo `SessionResponse` autenticado y el id de sesión.
  **Done when:** `ManualLoginServiceTest` cubre éxito con sesión nueva, email desconocido, contraseña incorrecta, cuenta Google sin contraseña y cuenta no verificada sin abrir sesión.

- [x] **T19. `ManualLoginController`**
  Cubre: **RF-11**, **RF-12**, **RF-70**, **RF-71**.
  Crear `controller/ManualLoginController` (`@RequestMapping("/login")`, `POST`) que delega en `ManualLoginService`, escribe la cookie `fes_session` con `SessionCookieWriter` y `Duration.ofDays(Session.DEFAULT_TTL_DAYS)`, y responde `200` con `SessionResponse`.
  **Done when:** `ManualLoginControllerTest` con MockMvc confirma `POST /accounts/login` 200 con `Set-Cookie fes_session` y JSON autenticado, y 401/403 con `ErrorResponse` sin cookie.

- [x] **T20. `EmailVerificationService.verify`**
  Cubre: **RF-15**, **RF-16**, **RF-17**, **RF-18**, **RF-19**, **RF-20**, **RF-21**, **RF-22**, **RF-23**, **RF-67**, **RF-70**.
  Crear `model/dto/request/VerifyEmailRequest` y `service/EmailVerificationService.verify(rawToken)`: consume token `EMAIL_VERIFICATION` (propaga `INVALID_TOKEN`/`EXPIRED_TOKEN` sin efectos), marca email verificado, abre sesión conservando anteriores y devuelve `return_to` + id de sesión; no modifica cuentas ante error.
  **Done when:** `EmailVerificationServiceTest` cubre verificación válida con sesión y `return_to`, token inválido/expirado y conservación de sesiones previas.

- [x] **T21. `EmailVerificationService.resend`**
  Cubre: **RF-24**, **RF-25**, **RF-26**, **RF-27**, **RF-28**, **RF-29**, **RF-79**.
  Crear `model/dto/request/ResendVerificationRequest` e implementar `resend(rawEmail, returnTo)`: valida email y `return_to` (400 si inválidos), responde 202 neutro sin escribir si el correo no existe o la cuenta ya está verificada; si existe no verificada, emite token nuevo invalidando los anteriores y encola `ACCOUNT_VERIFICATION` con `actionUrl` sobre el `return_to`, `expiresInMinutes = 15` y `recipientName`.
  **Done when:** `EmailVerificationServiceTest` cubre 400 por email/return_to inválido, 202 neutro para desconocido/verificado sin token ni outbox, y cuenta no verificada con token nuevo, invalidación de anteriores y outbox correcto.

- [x] **T22. `EmailVerificationController`**
  Cubre: **RF-15**, **RF-20**, **RF-24**, **RF-29**.
  Crear `controller/EmailVerificationController` (`@RequestMapping("/verify-email")`) con `POST` para verificación (escribe cookie `fes_session` y responde 200 `ReturnToResponse`) y `POST /resend` (responde 202 vacío), delegando en `EmailVerificationService`.
  **Done when:** `EmailVerificationControllerTest` con MockMvc confirma `POST /accounts/verify-email` 200 con cookie y `return_to`, 400 `INVALID_TOKEN`/`EXPIRED_TOKEN` sin cookie, y `POST /accounts/verify-email/resend` 202 vacío/400/503 según corresponda.

- [x] **T23. `PasswordResetService.forgot`**
  Cubre: **RF-30**, **RF-31**, **RF-32**, **RF-33**, **RF-34**, **RF-35**, **RF-36**, **RF-37**, **RF-79**.
  Crear `model/dto/request/ForgotPasswordRequest` e implementar `forgot(rawEmail, returnTo)`: valida email y `return_to` (400), busca cuenta por email normalizado (404 `ACCOUNT_NOT_FOUND` si no existe), y si existe manual o Google emite token `PASSWORD_RESET` invalidando anteriores, encola `PASSWORD_RESET` en outbox con `actionUrl` sobre `return_to`, `expiresInMinutes = 15` y `recipientName`, y responde 202.
  **Done when:** `PasswordResetServiceTest` cubre 400 por email/return_to inválido, 404 para correo desconocido, 202 para cuenta manual y Google con token, invalidación de anteriores y outbox `PASSWORD_RESET` correcto.

- [x] **T24. `PasswordResetService.reset`**
  Cubre: **RF-38**, **RF-39**, **RF-40**, **RF-41**, **RF-42**, **RF-43**, **RF-44**, **RF-45**, **RF-46**, **RF-47**, **RF-48**, **RF-49**, **RF-50**, **RF-59**, **RF-67**, **RF-70**.
  Crear `model/dto/request/ResetPasswordRequest` e implementar `reset(rawToken, newPassword)`: valida política de contraseña (400 sin cambios), consume token `PASSWORD_RESET` (propaga `INVALID_TOKEN`/`EXPIRED_TOKEN`), reemplaza el hash, marca email verificado, conserva `googleSub`, abre sesión conservando anteriores y devuelve `return_to` + id de sesión; la contraseña anterior deja de funcionar.
  **Done when:** `PasswordResetServiceTest` cubre restablecimiento válido en cuenta manual y Google, rechazo de contraseña anterior, token inválido/expirado, contraseña fuera de política, consumo único concurrente y conservación de sesiones/Google.

- [x] **T25. `PasswordResetController`**
  Cubre: **RF-30**, **RF-36**, **RF-38**, **RF-46**, **RF-70**.
  Crear `controller/PasswordResetController` (`@RequestMapping("/password")`) con `POST /forgot` (202 vacío; errores 400/404/503) y `POST /reset` (escribe cookie `fes_session` y responde 200 `ReturnToResponse`; errores 400 de validación o token), delegando en `PasswordResetService`.
  **Done when:** `PasswordResetControllerTest` con MockMvc confirma `POST /accounts/password/forgot` 202/400/404/503 sin cookie y `POST /accounts/password/reset` 200 con cookie y `return_to`, y errores 400 correspondientes sin cookie.

## Google, aceptación y cierre

- [x] **T26. `GoogleLoginService` con reuso por `google_sub` y vínculo por email**
  Cubre: **RF-52**–**RF-60**, **RF-63**, **RF-71**.
  Actualizar `GoogleLoginService.complete`: normalizar email de Google; si `google_sub` existe reutilizar la cuenta conservando su email actual y sin modificar la cuenta dueña del email devuelto ni actualizar email/nombre; si no existe y el email pertenece a una cuenta sin `google_sub`, vincularlo y marcarla verificada; si pertenece a una cuenta con otro `google_sub`, no sobrescribir ni duplicar y devolver fallo con `login_error=1`; si no existe, crear cuenta Google con nombre completo en `first_name`, `last_name` nulo y `email_verified=true`. Mantener state/callback/fallo de Google y abrir sesión con `SessionService.open`. Actualizar `Account.updateProfile`/tests existentes que asumían actualización de perfil.
  **Done when:** `GoogleLoginServiceTest` y `SharedGoogleSessionAcceptanceTest` actualizados confirman los cuatro casos de Google, la no modificación de la cuenta dueña del email, la sesión compartida y la no regresión de callback/logout/sesión.

- [x] **T27. `ManualAccountAcceptanceTest` y pruebas de repositorio/migración finales**
  Cubre: **RF-1**–**RF-79** (flujos principales y persistencia).
  Crear `ManualAccountAcceptanceTest` con `@SpringBootTest`/MockMvc y Testcontainers PostgreSQL, mockeando el publisher/RabbitTemplate: flujo registro → outbox y publicación → verificación → sesión y `return_to` → logout → login manual → nombre compuesto; reenvío con invalidación del token anterior; recuperación manual y de cuenta Google; reenvío desconocido/verificado 202 neutro; recuperación desconocida 404; vínculo Google de cuenta manual y reuso de `google_sub`; fallo de persistencia de outbox → rollback y 503. Completar `ManualAccountMigrationTest` con `V1`–`V8`, backfill, `display_name` eliminado, `google_sub` nullable y `ddl-auto: validate`; ampliar pruebas de repositorios y ajustar `AccountShopAcceptanceTest`/`SharedGoogleSessionAcceptanceTest` si el cambio de nombre o Google los afecta.
  **Done when:** todos los tests de aceptación, repositorio y migración pasan con Testcontainers y cubren los flujos y casos límite de la spec.

- [x] **T28. Revisión final, `clean-code-guard` y `./mvnw verify`**
  Cubre: **RF-1**–**RF-79**.
  Ejecutar `/clean-code-guard` sobre todo el código nuevo/cambiado, verificar que no existan `POST /notifications/emails` ni `NOTIFICATIONS_API_BASE_URL` ni Kafka, y ejecutar `./mvnw verify` (Checkstyle + tests + JaCoCo).
  **Done when:** `./mvnw verify` pasa completo, Checkstyle sin violaciones, cobertura de líneas ≥ 80 %, todos los RF de `spec.md` tienen prueba automatizada en verde y no se tocaron archivos fuera de `src/`, `pom.xml` o configuraciones necesarias del proyecto.
