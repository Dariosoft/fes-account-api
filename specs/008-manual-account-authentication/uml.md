# UML 008 — Cuentas manuales, verificación de email y recuperación de contraseña

Diagramas del diseño descrito en `plan.md` / `tasks.md` para `account-api`. La organización es **Layered** (`controller/`, `service/`, `repository/`, `model/`, `model/dto/`, `config/`, `exception/`) con extensiones `validation/`, `auth/` y `messaging/`. No se crean paquetes por capacidad ni un paquete `account/`; los nombres de clases son los planificados para `com.friendlyeshop.account`. El contrato de correo usa RabbitMQ + outbox transaccional; el consumo de la cola `account.email`, sus reintentos y su DLQ pertenecen a `infra`/`notifications-api`.

## Flujo principal: cuenta manual, correo asíncrono, verificación, login y recuperación

La persona opera contra `account-api` por HTTP JSON bajo el prefijo `/accounts` (aplicado por `ApiPathConfig`). El registro y el reenvío/recuperación escriben la cuenta o el token y la solicitud de correo en el outbox dentro de la misma transacción; el relay publica después en RabbitMQ. La cookie de sesión es `fes_session` (HttpOnly, SameSite=Lax, Path=/, Domain=`SESSION_COOKIE_DOMAIN`, Secure=`SESSION_COOKIE_SECURE`). Los correos salen con `actionUrl` construido sobre el origen de `return_to` validado contra `BROWSER_ORIGINS`.

```mermaid
sequenceDiagram
    actor Persona as Persona (navegador)
    participant RegController as RegistrationController
    participant RegService as RegistrationService
    participant Validators as Validadores/PasswordPolicy
    participant AccountRepo as AccountRepository
    participant Account as Account
    participant TokenService as AccountTokenService
    participant TokenCodec as AccountTokenCodec
    participant TokenRepo as AccountTokenRepository
    participant LinkBuilder as EmailLinkBuilder
    participant OutboxWriter as EmailOutboxWriter
    participant OutboxRepo as EmailOutboxRepository
    participant Relay as OutboxRelay
    participant Publisher as AccountEmailPublisher
    participant Rabbit as RabbitMQ (exchange accounts)
    participant VerifyController as EmailVerificationController
    participant VerifyService as EmailVerificationService
    participant LoginController as ManualLoginController
    participant LoginService as ManualLoginService
    participant ResetController as PasswordResetController
    participant ResetService as PasswordResetService
    participant TokenServiceReset as AccountTokenService
    participant SessionService as SessionService
    participant CookieWriter as SessionCookieWriter
    participant GoogleController as GoogleLoginController
    participant GoogleService as GoogleLoginService

    Persona->>RegController: POST /accounts/register\n{"email","password","firstName","lastName","phone"?,"return_to"}
    RegController->>RegService: register(RegisterRequest)
    RegService->>Validators: normalizar email; validar email, nombre/apellido (1..80),\nteléfono (<=30 y caracteres), contraseña (8..128), return_to
    alt dato inválido o return_to no permitido
        Validators-->>RegService: InvalidAccountRequestException
        RegService-->>RegController: 400 VALIDATION_ERROR
        RegController-->>Persona: 400 {"error":"VALIDATION_ERROR","message":"..."} (sin escrituras)
    else datos válidos
        RegService->>AccountRepo: existsByEmail(email normalizado)
        alt email ya existe (manual o Google)
            RegService-->>RegController: EmailAlreadyExistsException
            RegController-->>Persona: 409 EMAIL_ALREADY_EXISTS (sin cuenta ni outbox)
        else email libre
            RegService->>Account: openManual(email, hashBCrypt, firstName, lastName, phone, now)
            RegService->>AccountRepo: save(account)
            RegService->>TokenService: issue(accountId, EMAIL_VERIFICATION, returnTo, now)
            TokenService->>TokenRepo: invalidar activos (accountId, tipo) + guardar hash\n(expires_at = now + 15m)
            TokenService->>TokenCodec: generar token crudo + hash SHA-256
            TokenCodec-->>TokenService: token crudo / hash
            TokenService-->>RegService: rawToken
            RegService->>LinkBuilder: verifyEmail(returnTo, rawToken)
            LinkBuilder-->>RegService: actionUrl = {origen}/auth/verify-email?token=...
            RegService->>OutboxWriter: enqueue(ACCOUNT_VERIFICATION, to, actionUrl, 15, recipientName)
            OutboxWriter->>OutboxRepo: saveAndFlush(EmailOutbox, messageId)
            alt fallo al persistir outbox
                OutboxWriter-->>RegService: OutboxUnavailableException
                Note over RegService,OutboxRepo: rollback de cuenta y token
                RegController-->>Persona: 503 OUTBOX_UNAVAILABLE
            else outbox persistido
                RegController-->>Persona: 201 {"return_to":"..."} (sin Set-Cookie)
            end
        end
    end

    Note over OutboxRepo,Rabbit: Relay asíncrono (@Scheduled)
    Relay->>OutboxRepo: findDue(now, limit)
    Relay->>Publisher: publish(AccountEmailMessage(messageId, template, to, variables))
    Publisher->>Rabbit: basicPublish(exchange="accounts", routingKey="account.email", JSON)
    alt publicación exitosa
        Relay->>OutboxRepo: mark publishedAt = now y limpiar action_url
    else fallo de RabbitMQ
        Relay->>OutboxRepo: attempts++, last_error, next_attempt_at (backoff)
        Note over Relay,Rabbit: la cuenta/token y la respuesta HTTP no se revierten;\nla cola account.email (retry 30s, 5 intentos, DLQ 14d) es de infra/notifications
    end

    Persona->>VerifyController: POST /accounts/verify-email\n{"token"}
    VerifyController->>VerifyService: verify(token)
    VerifyService->>TokenService: consume(token, EMAIL_VERIFICATION, now)
    TokenService->>TokenRepo: findByTokenHashForUpdate(hash)
    alt token desconocido, alterado, invalidado, usado o tipo incorrecto
        TokenService-->>VerifyService: InvalidTokenException
        VerifyController-->>Persona: 400 INVALID_TOKEN (sin sesión)
    else token expirado
        TokenService-->>VerifyService: ExpiredTokenException
        VerifyController-->>Persona: 400 EXPIRED_TOKEN (sin sesión)
    else token válido
        TokenService->>TokenRepo: used_at = now
        TokenService-->>VerifyService: AccountToken(accountId, returnTo)
        VerifyService->>AccountRepo: findById(accountId)
        VerifyService->>Account: verifyEmail(now)
        VerifyService->>AccountRepo: save(account)
        VerifyService->>SessionService: open(accountId)
        SessionService->>SessionService: Session.open(accountId, now) (30 días)
        SessionService-->>VerifyService: sessionId
        VerifyService-->>VerifyController: returnTo + sessionId
        VerifyController->>CookieWriter: write(sessionId, 30d)
        VerifyController-->>Persona: 200 {"return_to":"..."} + Set-Cookie fes_session
    end

    Persona->>LoginController: POST /accounts/login\n{"email","password"}
    LoginController->>LoginService: login(email, password)
    LoginService->>AccountRepo: findByEmail(email normalizado)
    alt cuenta inexistente, sin password_hash o contraseña incorrecta
        LoginService-->>LoginController: InvalidCredentialsException
        LoginController-->>Persona: 401 INVALID_CREDENTIALS (sin sesión)
    else contraseña válida y cuenta no verificada
        LoginService-->>LoginController: EmailNotVerifiedException
        LoginController-->>Persona: 403 EMAIL_NOT_VERIFIED (sin sesión)
    else cuenta verificada con contraseña
        LoginService->>SessionService: open(accountId)
        SessionService-->>LoginService: sessionId
        LoginService-->>LoginController: SessionResponse autenticado + sessionId
        LoginController->>CookieWriter: write(sessionId, 30d)
        LoginController-->>Persona: 200 {"authenticated":true,"id","email","name"} + Set-Cookie fes_session
    end

    Persona->>VerifyController: POST /accounts/verify-email/resend\n{"email","return_to"}
    VerifyController->>VerifyService: resend(email, return_to)
    VerifyService->>Validators: normalizar/validar email y return_to
    alt email o return_to inválidos
        VerifyController-->>Persona: 400 VALIDATION_ERROR
    else válidos
        VerifyService->>AccountRepo: findByEmail(email normalizado)
        alt correo desconocido o cuenta ya verificada
            VerifyController-->>Persona: 202 vacío (neutro, sin token ni outbox)
        else cuenta existe no verificada
            VerifyService->>TokenService: issue(accountId, EMAIL_VERIFICATION, returnTo, now)
            TokenService->>TokenRepo: invalidar tokens de verificación anteriores + guardar nuevo hash
            VerifyService->>LinkBuilder: verifyEmail(returnTo, rawToken)
            VerifyService->>OutboxWriter: enqueue(ACCOUNT_VERIFICATION, to, actionUrl, 15, recipientName)
            OutboxWriter->>OutboxRepo: saveAndFlush(EmailOutbox)
            VerifyController-->>Persona: 202 vacío
        end
    end

    Persona->>ResetController: POST /accounts/password/forgot\n{"email","return_to"}
    ResetController->>ResetService: forgot(email, return_to)
    ResetService->>Validators: normalizar/validar email y return_to
    alt email o return_to inválidos
        ResetController-->>Persona: 400 VALIDATION_ERROR
    else válidos
        ResetService->>AccountRepo: findByEmail(email normalizado)
        alt correo sin cuenta
            ResetService-->>ResetController: AccountNotFoundException
            ResetController-->>Persona: 404 ACCOUNT_NOT_FOUND (sin token ni outbox)
        else cuenta existente manual o Google
            ResetService->>TokenServiceReset: issue(accountId, PASSWORD_RESET, returnTo, now)
            TokenServiceReset->>TokenRepo: invalidar tokens de recuperación anteriores + guardar nuevo hash
            ResetService->>LinkBuilder: resetPassword(returnTo, rawToken)
            ResetService->>OutboxWriter: enqueue(PASSWORD_RESET, to, actionUrl, 15, recipientName)
            OutboxWriter->>OutboxRepo: saveAndFlush(EmailOutbox)
            ResetController-->>Persona: 202 vacío
        end
    end

    Persona->>ResetController: POST /accounts/password/reset\n{"token","password"}
    ResetController->>ResetService: reset(token, password)
    ResetService->>Validators: validar PasswordPolicy (8..128 sin complejidad)
    alt contraseña fuera de política
        ResetController-->>Persona: 400 VALIDATION_ERROR (sin cambios)
    else contraseña válida
        ResetService->>TokenServiceReset: consume(token, PASSWORD_RESET, now)
        alt token inválido, usado, invalidado o expirado
            ResetController-->>Persona: 400 INVALID_TOKEN / EXPIRED_TOKEN (sin cambios)
        else token válido
            TokenServiceReset->>TokenRepo: used_at = now
            ResetService->>AccountRepo: findById(accountId)
            ResetService->>Account: changePassword(hashBCrypt, now); verifyEmail(now)
            Note over Account: conserva googleSub si la cuenta es de Google
            ResetService->>AccountRepo: save(account)
            ResetService->>SessionService: open(accountId)
            SessionService-->>ResetService: sessionId
            ResetService-->>ResetController: returnTo + sessionId
            ResetController->>CookieWriter: write(sessionId, 30d)
            ResetController-->>Persona: 200 {"return_to":"..."} + Set-Cookie fes_session
        end
    end

    Persona->>GoogleController: GET /accounts/login/google/callback?code&state
    GoogleController->>GoogleService: complete(code, state)
    GoogleService->>Validators: validar return_to (start) / normalizar email de Google
    alt google_sub existente
        GoogleService->>AccountRepo: findByGoogleSub(sub)
        Note over GoogleService,AccountRepo: reutiliza cuenta, conserva email actual,\nno modifica la cuenta dueña del email devuelto
    else google_sub nuevo y email de cuenta existente sin google_sub
        GoogleService->>AccountRepo: findByEmail(email normalizado)
        GoogleService->>Account: linkGoogle(sub, now); verifyEmail(now)
    else google_sub nuevo y email libre
        GoogleService->>Account: openGoogle(sub, email, nombre completo, now)
        Note over Account: firstName = nombre completo, lastName = null, emailVerified = true
    end
    GoogleService->>SessionService: open(accountId)
    SessionService-->>GoogleService: sessionId
    GoogleController->>CookieWriter: write(sessionId, 30d)
    GoogleController-->>Persona: 302 return_to + Set-Cookie fes_session
```

## Estructura de clases

Clases previstas del paquete `com.friendlyeshop.account` para este corte. Se muestran las relaciones arquitectónicas relevantes (colaboradores, repositorios, validadores, tokens, outbox y contratos públicos). Por higiene de relaciones no se duplican dependencias transitivas: `AccountTokenService --> AccountTokenCodec` y `AccountTokenService --> AccountTokenRepository` explican la emisión/consumo, y `RegistrationService --> AccountTokenService` explica el acceso a tokens sin repetir el repositorio; `RegistrationService --> EmailOutboxWriter` y `EmailOutboxWriter --> EmailOutboxRepository` explican la persistencia del outbox sin repetir el repositorio; `OutboxRelay --> AccountEmailPublisher` y `AccountEmailPublisher --> RabbitTemplate` explican la publicación sin duplicar el broker.

```mermaid
classDiagram
    direction TB

    class RegistrationController {
        -RegistrationService registrationService
        +register(request) ResponseEntity~ReturnToResponse~
    }

    class ManualLoginController {
        -ManualLoginService manualLoginService
        -SessionCookieWriter sessionCookieWriter
        +login(request) ResponseEntity~SessionResponse~
    }

    class EmailVerificationController {
        -EmailVerificationService emailVerificationService
        -SessionCookieWriter sessionCookieWriter
        +verify(request) ResponseEntity~ReturnToResponse~
        +resend(request) ResponseEntity~Void~
    }

    class PasswordResetController {
        -PasswordResetService passwordResetService
        -SessionCookieWriter sessionCookieWriter
        +forgot(request) ResponseEntity~Void~
        +reset(request) ResponseEntity~ReturnToResponse~
    }

    class GoogleLoginController {
        -GoogleLoginService googleLoginService
        -SessionCookieWriter sessionCookieWriter
        +start(returnTo) ResponseEntity~Void~
        +callback(code, state) ResponseEntity~Void~
    }

    class RegistrationService {
        -AccountRepository accountRepository
        -PasswordEncoder passwordEncoder
        -AccountTokenService accountTokenService
        -EmailLinkBuilder emailLinkBuilder
        -EmailOutboxWriter emailOutboxWriter
        -AccountDataValidator accountDataValidator
        -PasswordPolicy passwordPolicy
        -ReturnToValidator returnToValidator
        +register(request) ReturnToResponse
    }

    class ManualLoginService {
        -AccountRepository accountRepository
        -PasswordEncoder passwordEncoder
        -SessionService sessionService
        -EmailNormalizer emailNormalizer
        +login(request) LoginResult
    }

    class EmailVerificationService {
        -AccountTokenService accountTokenService
        -AccountRepository accountRepository
        -SessionService sessionService
        -EmailLinkBuilder emailLinkBuilder
        -EmailOutboxWriter emailOutboxWriter
        -EmailNormalizer emailNormalizer
        -AccountDataValidator accountDataValidator
        -ReturnToValidator returnToValidator
        +verify(rawToken) FlowResult
        +resend(rawEmail, returnTo) void
    }

    class PasswordResetService {
        -AccountTokenService accountTokenService
        -AccountRepository accountRepository
        -SessionService sessionService
        -PasswordEncoder passwordEncoder
        -PasswordPolicy passwordPolicy
        -EmailLinkBuilder emailLinkBuilder
        -EmailOutboxWriter emailOutboxWriter
        -EmailNormalizer emailNormalizer
        -ReturnToValidator returnToValidator
        +forgot(rawEmail, returnTo) void
        +reset(rawToken, newPassword) FlowResult
    }

    class AccountTokenService {
        -AccountTokenRepository accountTokenRepository
        -AccountTokenCodec accountTokenCodec
        +TOKEN_TTL_MINUTES : int = 15
        +issue(accountId, type, returnTo, now) String
        +consume(rawToken, expectedType, now) AccountToken
    }

    class EmailLinkBuilder {
        -ReturnToValidator returnToValidator
        +verifyEmail(returnTo, rawToken) String
        +resetPassword(returnTo, rawToken) String
    }

    class SessionService {
        -SessionRepository sessionRepository
        -AccountRepository accountRepository
        +open(accountId) Session
        +read(sessionId) SessionResponse
        +logout(sessionId) void
    }

    class GoogleLoginService {
        -GoogleOAuthClient googleOAuthClient
        -AccountRepository accountRepository
        -SessionService sessionService
        -ReturnToValidator returnToValidator
        -EmailNormalizer emailNormalizer
        +start(returnTo) Optional~String~
        +complete(code, state) CompletedLoginResponse
    }

    class EmailOutboxWriter {
        -EmailOutboxRepository emailOutboxRepository
        +enqueue(template, to, variables, now) void
    }

    class OutboxRelay {
        -EmailOutboxRepository emailOutboxRepository
        -AccountEmailPublisher accountEmailPublisher
        +publishPending() void
    }

    class AccountEmailPublisher {
        -RabbitTemplate rabbitTemplate
        +publish(message) void
    }

    class RabbitEmailConfig {
        <<Configuration>>
        +topicExchange() TopicExchange
        +messageConverter() Jackson2JsonMessageConverter
    }

    class EmailNormalizer {
        <<validator>>
        +normalize(email)$ String
    }

    class AccountDataValidator {
        <<validator>>
        +validate(rawEmail, rawFirstName, rawLastName, rawPhone) AccountData
    }

    class ReturnToValidator {
        <<validator>>
        +isAllowed(returnTo) boolean
        +requireAllowed(returnTo) String
    }

    class PasswordPolicy {
        <<validator>>
        +validate(rawPassword) void
    }

    class AccountTokenCodec {
        <<component>>
        +generate() String
        +hash(rawToken) String
    }

    class Account {
        <<entity>>
        -UUID id
        -String googleSub
        -String email
        -String passwordHash
        -String firstName
        -String lastName
        -String phone
        -boolean emailVerified
        -String role
        -Instant createdAt
        -Instant updatedAt
        +openManual(email, passwordHash, firstName, lastName, phone, now)$ Account
        +openGoogle(googleSub, email, firstName, now)$ Account
        +linkGoogle(googleSub, now) void
        +verifyEmail(now) void
        +changePassword(passwordHash, now) void
        +composeName() String
    }

    class Session {
        <<entity>>
        +DEFAULT_TTL_DAYS : int = 30
        -UUID id
        -UUID accountId
        -Instant createdAt
        -Instant expiresAt
        -Instant revokedAt
        +open(accountId, now)$ Session
        +revoke(now) void
        +isValid(now) boolean
    }

    class AccountToken {
        <<entity>>
        -UUID id
        -UUID accountId
        -AccountTokenType type
        -String tokenHash
        -String returnTo
        -Instant createdAt
        -Instant expiresAt
        -Instant usedAt
        -Instant invalidatedAt
        +issue(accountId, type, tokenHash, returnTo, now)$ AccountToken
        +invalidate(now) void
        +isActive(now) boolean
    }

    class EmailOutbox {
        <<entity>>
        -UUID id
        -UUID messageId
        -EmailTemplate template
        -String toEmail
        -String actionUrl
        -int expiresInMinutes
        -String recipientName
        -String routingKey
        -Instant createdAt
        -Instant publishedAt
        -int attempts
        -String lastError
        -Instant nextAttemptAt
        +pending(messageId, template, toEmail, actionUrl, expiresInMinutes, recipientName, routingKey, now)$ EmailOutbox
        +markPublished(now) void
        +registerFailure(error, nextAttemptAt) void
    }

    class AccountTokenType {
        <<enumeration>>
        EMAIL_VERIFICATION
        PASSWORD_RESET
    }

    class EmailTemplate {
        <<enumeration>>
        ACCOUNT_VERIFICATION
        PASSWORD_RESET
    }

    class AccountEmailMessage {
        <<record>>
        +UUID messageId
        +EmailTemplate template
        +String to
        +AccountEmailVariables variables
    }

    class AccountEmailVariables {
        <<record>>
        +String actionUrl
        +int expiresInMinutes
        +String recipientName
    }

    class RegisterRequest {
        <<record>>
        +String email
        +String password
        +String firstName
        +String lastName
        +String phone
        +String returnTo
    }

    class LoginRequest {
        <<record>>
        +String email
        +String password
    }

    class VerifyEmailRequest {
        <<record>>
        +String token
    }

    class ResendVerificationRequest {
        <<record>>
        +String email
        +String returnTo
    }

    class ForgotPasswordRequest {
        <<record>>
        +String email
        +String returnTo
    }

    class ResetPasswordRequest {
        <<record>>
        +String token
        +String password
    }

    class ReturnToResponse {
        <<record>>
        +String returnTo
        +from(returnTo)$ ReturnToResponse
    }

    class SessionResponse {
        <<record>>
        +boolean authenticated
        +UUID id
        +String email
        +String name
        +anonymous()$ SessionResponse
        +authenticated(id, email, name)$ SessionResponse
    }

    class AccountRepository {
        <<interface>>
        +findByGoogleSub(googleSub) Optional~Account~
        +findByEmail(email) Optional~Account~
        +existsByEmail(email) boolean
    }

    class SessionRepository {
        <<interface>>
    }

    class AccountTokenRepository {
        <<interface>>
        +findByTokenHashForUpdate(tokenHash) Optional~AccountToken~
        +findByAccountIdAndTypeAndUsedAtIsNullAndInvalidatedAtIsNull(accountId, type) List~AccountToken~
    }

    class EmailOutboxRepository {
        <<interface>>
        +findDue(now, limit) List~EmailOutbox~
    }

    class GlobalExceptionHandler {
        <<RestControllerAdvice>>
    }

    class ErrorResponse {
        <<record>>
        +String error
        +String message
    }

    RegistrationController --> RegistrationService
    ManualLoginController --> ManualLoginService
    ManualLoginController --> SessionCookieWriter
    EmailVerificationController --> EmailVerificationService
    EmailVerificationController --> SessionCookieWriter
    PasswordResetController --> PasswordResetService
    PasswordResetController --> SessionCookieWriter
    GoogleLoginController --> GoogleLoginService
    GoogleLoginController --> SessionCookieWriter

    RegistrationController ..> RegisterRequest
    RegistrationController ..> ReturnToResponse
    ManualLoginController ..> LoginRequest
    ManualLoginController ..> SessionResponse
    EmailVerificationController ..> VerifyEmailRequest
    EmailVerificationController ..> ResendVerificationRequest
    EmailVerificationController ..> ReturnToResponse
    PasswordResetController ..> ForgotPasswordRequest
    PasswordResetController ..> ResetPasswordRequest
    PasswordResetController ..> ReturnToResponse

    RegistrationService --> AccountRepository
    RegistrationService --> AccountTokenService
    RegistrationService --> EmailLinkBuilder
    RegistrationService --> EmailOutboxWriter
    RegistrationService --> AccountDataValidator
    RegistrationService --> PasswordPolicy
    RegistrationService --> ReturnToValidator
    RegistrationService ..> Account
    RegistrationService ..> RegisterRequest
    RegistrationService ..> ReturnToResponse

    ManualLoginService --> AccountRepository
    ManualLoginService --> SessionService
    ManualLoginService --> EmailNormalizer
    ManualLoginService ..> LoginRequest
    ManualLoginService ..> SessionResponse

    EmailVerificationService --> AccountTokenService
    EmailVerificationService --> AccountRepository
    EmailVerificationService --> SessionService
    EmailVerificationService --> EmailLinkBuilder
    EmailVerificationService --> EmailOutboxWriter
    EmailVerificationService --> EmailNormalizer
    EmailVerificationService --> AccountDataValidator
    EmailVerificationService --> ReturnToValidator
    EmailVerificationService ..> Account

    PasswordResetService --> AccountTokenService
    PasswordResetService --> AccountRepository
    PasswordResetService --> SessionService
    PasswordResetService --> PasswordPolicy
    PasswordResetService --> EmailLinkBuilder
    PasswordResetService --> EmailOutboxWriter
    PasswordResetService --> EmailNormalizer
    PasswordResetService --> ReturnToValidator
    PasswordResetService ..> Account

    AccountTokenService --> AccountTokenRepository
    AccountTokenService --> AccountTokenCodec
    AccountTokenRepository ..> AccountToken
    AccountToken ..> AccountTokenType
    AccountTokenCodec ..> AccountTokenType

    EmailLinkBuilder --> ReturnToValidator

    SessionService --> SessionRepository
    SessionService --> AccountRepository
    SessionService ..> Session
    SessionService ..> SessionResponse
    SessionRepository ..> Session

    GoogleLoginService --> GoogleOAuthClient
    GoogleLoginService --> AccountRepository
    GoogleLoginService --> SessionService
    GoogleLoginService --> ReturnToValidator
    GoogleLoginService --> EmailNormalizer
    GoogleLoginService ..> Account
    AccountRepository ..> Account

    EmailOutboxWriter --> EmailOutboxRepository
    EmailOutboxRepository ..> EmailOutbox
    EmailOutbox ..> EmailTemplate
    OutboxRelay --> EmailOutboxRepository
    OutboxRelay --> AccountEmailPublisher
    OutboxRelay ..> AccountEmailMessage
    AccountEmailMessage ..> EmailTemplate
    AccountEmailMessage ..> AccountEmailVariables
    AccountEmailPublisher --> RabbitTemplate
    RabbitEmailConfig ..> TopicExchange

    GlobalExceptionHandler ..> ErrorResponse
    JpaRepository <|-- AccountRepository
    JpaRepository <|-- SessionRepository
    JpaRepository <|-- AccountTokenRepository
    JpaRepository <|-- EmailOutboxRepository
```

## Notas de contrato

- **Rutas y JSON**: `ApiPathConfig` prefija `/accounts` a todo `controller/`. `RegistrationController` expone `POST /accounts/register` (`201` `{ "return_to": "..." }`, sin cookie); `ManualLoginController` expone `POST /accounts/login` (`200` `SessionResponse` + `Set-Cookie fes_session`); `EmailVerificationController` expone `POST /accounts/verify-email` (`200` `{ "return_to": "..." }` + `Set-Cookie fes_session`) y `POST /accounts/verify-email/resend` (`202` vacío); `PasswordResetController` expone `POST /accounts/password/forgot` (`202` vacío; `404 ACCOUNT_NOT_FOUND` si el correo no existe) y `POST /accounts/password/reset` (`200` `{ "return_to": "..." }` + `Set-Cookie fes_session`). Los requests usan `{ "email", "password", "firstName", "lastName", "phone"?, "return_to" }` para registro, `{ "email", "password" }` para login, `{ "token" }` para verificación, `{ "email", "return_to" }` para reenvío/recuperación y `{ "token", "password" }` para restablecimiento. El campo `return_to` se serializa con `@JsonProperty("return_to")`.
- **Cookie y sesión**: la cookie `fes_session` mantiene HttpOnly, SameSite=Lax, Path=/, Domain=`SESSION_COOKIE_DOMAIN` y Secure=`SESSION_COOKIE_SECURE`; dura 30 días (`Session.DEFAULT_TTL_DAYS`). `SessionService.open` crea una sesión nueva sin revocar las anteriores; login manual, verificación, restablecimiento y Google usan el mismo mecanismo. `GET /accounts/session` conserva `{ "authenticated": false }` o `{ "authenticated": true, "id", "email", "name" }`, con `name = firstName` o `firstName + " " + lastName` sin espacios sobrantes; `POST /accounts/logout` sigue respondiendo `204` y borrando la cookie.
- **Validación y datos**: email normalizado con recorte y minúsculas (`EmailNormalizer`) en registro, login, reenvío, recuperación y Google; nombre/apellido recortados de 1 a 80; teléfono opcional recortado de hasta 30 con solo dígitos, espacios, `+`, `-` y paréntesis; contraseña de 8 a 128 caracteres sin requisitos de complejidad validada por `PasswordPolicy` en registro y restablecimiento y hasheada con BCrypt. `return_to` se valida contra `BROWSER_ORIGINS` mediante `ReturnToValidator`. Errores con `ErrorResponse = { "error": "<código>", "message": "<mensaje en español>" }`: `400 VALIDATION_ERROR`, `400 INVALID_TOKEN`, `400 EXPIRED_TOKEN`, `401 INVALID_CREDENTIALS`, `403 EMAIL_NOT_VERIFIED`, `404 ACCOUNT_NOT_FOUND`, `409 EMAIL_ALREADY_EXISTS`, `503 OUTBOX_UNAVAILABLE`.
- **Tokens**: `AccountToken` guarda solo `token_hash` SHA-256; el token crudo se genera con `SecureRandom` (32 bytes, Base64 URL-safe), dura 15 minutos, es de un solo uso (`used_at`) y los tokens anteriores del mismo tipo/cuenta se invalidan (`invalidated_at`) al emitir uno nuevo. `AccountTokenService.consume` usa `findByTokenHashForUpdate` con `@Lock(PESSIMISTIC_WRITE)` para que dos solicitudes simultáneas solo acepten una. `INVALID_TOKEN` cubre desconocido, alterado, invalidado, usado o tipo incorrecto; `EXPIRED_TOKEN` cubre vencimiento.
- **Correo asíncrono**: `EmailOutboxWriter` persiste en `email_outbox` dentro de la misma transacción de la cuenta/token con `messageId` UUID, `template` (`ACCOUNT_VERIFICATION` o `PASSWORD_RESET`), `to`, `actionUrl`, `expiresInMinutes = 15`, `recipientName` y `routingKey = account.email`; si falla la persistencia, la transacción se revierte y responde `503 OUTBOX_UNAVAILABLE`. `OutboxRelay` (`@Scheduled`) publica pendientes mediante `AccountEmailPublisher` en RabbitMQ: exchange `accounts` (topic durable), routing key `account.email`, cola `account.email`; payload JSON `{ "messageId", "template", "to", "variables": { "actionUrl", "expiresInMinutes", "recipientName" } }`. En éxito marca `published_at` y limpia `action_url`; en fallo incrementa `attempts`, guarda `last_error` y posterga `next_attempt_at`. La cola con retry de 30 s, máximo 5 intentos y DLQ de 14 días pertenece a `infra`/`notifications-api`; un fallo SMTP/notifications no revierte la cuenta ni la respuesta.
- **Enlaces de correo**: `EmailLinkBuilder` construye `{origen del return_to}/auth/verify-email?token=<token>` y `{origen del return_to}/auth/reset-password?token=<token>`; solo usa el origen validado de `BROWSER_ORIGINS`, de modo que el frontend de la tienda o panel conserva su tema.
- **Google**: si `google_sub` existe, `GoogleLoginService.complete` reutiliza esa cuenta conservando su email actual y sin modificar la cuenta dueña del email devuelto (tampoco actualiza email/nombre en reuso); si `google_sub` no existe y el email pertenece a una cuenta existente sin `google_sub`, la vincula y la marca verificada; si pertenece a una cuenta con otro `google_sub`, no sobrescribe ni duplica y falla con `login_error=1`; si no existe, crea la cuenta con el nombre completo en `first_name`, `last_name` nulo y `email_verified = true`. Se conservan `GET /accounts/login/google`, su callback, `GET /accounts/session` y `POST /accounts/logout`.
- **Configuración y límites**: se conservan `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `SESSION_COOKIE_DOMAIN`, `BROWSER_ORIGINS`, `SESSION_COOKIE_SECURE`, `PUBLIC_API_BASE_URL` y `spring.rabbitmq.*` (`RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD`, `RABBITMQ_VIRTUAL_HOST`). No se usa ni agrega `NOTIFICATIONS_API_BASE_URL` ni `POST /notifications/emails`; no se agrega Kafka. `Account.updateProfile` deja de usarse para el reuso de Google. `V8__manual_accounts_and_tokens.sql` crea/ajusta `accounts`, `account_tokens` y `email_outbox`; `V1`–`V7` no se editan y Hibernate usa `ddl-auto: validate`.
- **Tensiones detectadas**: el `action_url` con token crudo permanece en la fila del outbox hasta la publicación (se limpia al marcar `published_at`), mientras `account_tokens` solo guarda el hash; la decisión de conservar email en reuso de `google_sub` reemplaza el comportamiento de actualización de perfil de la spec 001. Ver "Riesgos e inconsistencias detectadas" en `plan.md`.

