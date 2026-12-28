# Spec 008 — Cuentas manuales, verificación de email y recuperación de contraseña

## Contexto y objetivo
Hoy la única forma de entrar a Friendly E-Shop es con Google. Este corte agrega la cuenta manual con email y contraseña: registro, verificación de email, inicio de sesión, reenvío de verificación, recuperación y restablecimiento de contraseña. La cuenta se crea de inmediato como no verificada y el login manual queda bloqueado hasta verificarla; el email identifica una sola cuenta aunque venga de registro manual o de Google, y una cuenta de Google puede fijar contraseña desde la recuperación. La verificación y el restablecimiento abren la misma sesión compartida y devuelven a la persona al destino de retorno del flujo, de modo que la tienda de un vendedor vuelva a su URL y conserve su tema. Los correos de verificación y recuperación se solicitan de forma asíncrona a través de RabbitMQ con un registro de salida transaccional, de modo que un fallo de envío no revierta el alta ni la respuesta. Este servicio sigue siendo el dueño de identidades, credenciales, tokens y sesión; las pantallas, las plantillas y el envío de correos viven en otros servicios.

## Usuarios / actores
- Persona que crea una cuenta manual con email y contraseña desde la tienda o desde el panel.
- Persona con cuenta manual verificada que inicia sesión con email y contraseña.
- Persona con cuenta manual no verificada que pide reenviar el correo de verificación.
- Persona que olvidó su contraseña, o que tiene cuenta de Google y quiere fijar una contraseña, y pide recuperarla.
- Persona con cuenta de Google que vuelve a entrar con Google y comparte la cuenta creada por email.
- Consumidor de identidad (tienda, panel y su frontera) que consulta la sesión compartida y el nombre de la cuenta.
- Este servicio, como único dueño de cuentas, credenciales, tokens de verificación y recuperación, y sesión compartida.
- `notifications-api`, como encargado de las plantillas transaccionales y del envío de correos.
- `infra`, como responsable de la infraestructura y del consumo de la cola de correos.

## Historias de usuario
- H1: Como persona quiero crear una cuenta con email y contraseña para entrar sin usar Google.
- H2: Como persona quiero recibir un correo de verificación y verificar mi email para activar mi cuenta manual.
- H3: Como persona quiero que el login me avise si mi email aún no está verificado y poder reenviar la verificación para completar el acceso.
- H4: Como persona quiero iniciar sesión con mi email y contraseña para usar la misma sesión compartida que la tienda y el panel reconocen.
- H5: Como persona que olvidó su contraseña quiero recibir un enlace para restablecerla y volver al flujo donde estaba.
- H6: Como persona con cuenta de Google quiero fijar una contraseña desde la recuperación para poder entrar también con email y contraseña.
- H7: Como persona que regresa con Google quiero seguir usando la misma cuenta que tengo por email para no tener dos identidades.
- H8: Como persona quiero que los enlaces del correo me devuelvan a la pantalla web con token y, si empecé en la tienda de un vendedor, vuelvan a esa URL con su tema aplicado.
- H9: Como dueño del producto quiero una sola cuenta por email entre registro manual y Google, y controles de verificación y contraseña seguros y verificables.
- H10: Como dueño del producto quiero que el envío de correos no bloquee ni revierta el registro, reenvío o recuperación cuando falla el envío.

## Requisitos funcionales (criterios de aceptación en EARS)
### Registro manual
- RF-1: EL SISTEMA expondrá el registro manual en `POST /accounts/register`.
- RF-2: CUANDO se reciba un registro manual válido con email, contraseña, nombre, apellido, teléfono opcional y `return_to`, EL SISTEMA creará la cuenta en estado no verificada (salida: cuenta creada sin sesión abierta).
- RF-3: CUANDO se reciba un registro manual válido, EL SISTEMA devolverá en la respuesta el `return_to` recibido (salida: `return_to`).
- RF-4: CUANDO se cree una cuenta manual, EL SISTEMA generará un token de verificación de 15 minutos de un solo uso (salida: token vigente por 15 minutos).
- RF-5: CUANDO se cree una cuenta manual, EL SISTEMA persistirá en la misma transacción la solicitud de correo `ACCOUNT_VERIFICATION` dirigida al email registrado con las variables `actionUrl`, `expiresInMinutes` y `recipientName` (salida: solicitud de correo registrada en el outbox para envío asíncrono).
- RF-6: EL SISTEMA construirá `actionUrl` del correo de verificación sobre el origen de `return_to` con la ruta `/auth/verify-email` y el parámetro `token`.
- RF-7: SI el email del registro ya corresponde a una cuenta existente, manual o de Google, ENTONCES EL SISTEMA rechazará la solicitud con conflicto `EMAIL_ALREADY_EXISTS` (409) sin crear una cuenta ni encolar correo.
- RF-8: SI el registro tiene algún campo obligatorio vacío, un email con formato inválido, un nombre o apellido fuera de los límites admitidos, un teléfono con formato inválido o una contraseña que no cumple la política, ENTONCES EL SISTEMA rechazará la solicitud (400) sin crear cuenta ni encolar correo.
- RF-9: SI el registro no recibe `return_to` o el `return_to` no pertenece a los orígenes de navegador configurados, ENTONCES EL SISTEMA responderá 400 sin crear cuenta ni encolar correo.
- RF-10: EL SISTEMA no abrirá sesión durante el registro manual.

### Inicio de sesión manual
- RF-11: EL SISTEMA expondrá el inicio de sesión manual en `POST /accounts/login`.
- RF-12: CUANDO se reciban credenciales válidas de una cuenta verificada con contraseña, EL SISTEMA abrirá la sesión compartida dejando la cookie `fes_session` (salida: persona autenticada).
- RF-13: SI el email no corresponde a una cuenta, o la contraseña no coincide, o la cuenta no tiene contraseña, ENTONCES EL SISTEMA responderá 401 con `INVALID_CREDENTIALS` sin abrir sesión.
- RF-14: SI las credenciales son válidas pero la cuenta está pendiente de verificación, ENTONCES EL SISTEMA responderá 403 con `EMAIL_NOT_VERIFIED` sin abrir sesión.

### Verificación de email y reenvío
- RF-15: EL SISTEMA expondrá la verificación de email en `POST /accounts/verify-email`.
- RF-16: CUANDO se reciba un token de verificación válido, EL SISTEMA marcará el email de la cuenta como verificado.
- RF-17: CUANDO se verifique un token válido, EL SISTEMA consumirá el token para que no pueda reutilizarse (salida: token invalidado).
- RF-18: CUANDO se verifique un token válido, EL SISTEMA abrirá la sesión compartida dejando la cookie `fes_session` (salida: persona autenticada).
- RF-19: CUANDO se verifique un token válido, EL SISTEMA conservará las sesiones anteriores de la cuenta.
- RF-20: CUANDO se verifique un token válido, EL SISTEMA devolverá el `return_to` asociado al flujo que originó ese token (salida: `return_to`).
- RF-21: SI el token de verificación es desconocido, está alterado, fue invalidado o ya fue usado, ENTONCES EL SISTEMA responderá `INVALID_TOKEN` sin verificar la cuenta ni abrir sesión.
- RF-22: SI el token de verificación está expirado, ENTONCES EL SISTEMA responderá `EXPIRED_TOKEN` sin verificar la cuenta ni abrir sesión.
- RF-23: CUANDO dos solicitudes usen a la vez el mismo token de verificación válido, EL SISTEMA aceptará solo una (salida: un solo consumo y una sola sesión).
- RF-24: EL SISTEMA expondrá el reenvío de verificación en `POST /accounts/verify-email/resend`.
- RF-25: SI el reenvío de verificación recibe un email con formato inválido o un `return_to` faltante o fuera de los orígenes de navegador configurados, ENTONCES EL SISTEMA responderá 400 sin generar token ni encolar correo.
- RF-26: CUANDO se solicite un reenvío válido para una cuenta existente no verificada, EL SISTEMA generará un token de verificación nuevo de 15 minutos de un solo uso (salida: nuevo token vigente por 15 minutos).
- RF-27: CUANDO se solicite un reenvío válido para una cuenta existente no verificada, EL SISTEMA invalidará los tokens de verificación anteriores de esa cuenta (salida: tokens anteriores sin efecto).
- RF-28: CUANDO se solicite un reenvío válido para una cuenta existente no verificada, EL SISTEMA persistirá en la misma transacción la solicitud de correo `ACCOUNT_VERIFICATION` con la misma construcción de `actionUrl`, `expiresInMinutes` y `recipientName` del registro (salida: solicitud de correo registrada en el outbox para envío asíncrono).
- RF-29: SI el reenvío de verificación se solicita para un correo sin cuenta o para una cuenta ya verificada, ENTONCES EL SISTEMA responderá 202 neutro sin generar token ni encolar correo (salida: respuesta idéntica que no revela la existencia de la cuenta).

### Recuperación y restablecimiento de contraseña
- RF-30: EL SISTEMA expondrá la solicitud de recuperación en `POST /accounts/password/forgot`.
- RF-31: SI la recuperación recibe un email con formato inválido o un `return_to` faltante o fuera de los orígenes de navegador configurados, ENTONCES EL SISTEMA responderá 400 sin generar token ni encolar correo.
- RF-32: SI la recuperación se solicita para un correo que no corresponde a ninguna cuenta, ENTONCES EL SISTEMA responderá 404 explícito sin generar token ni encolar correo.
- RF-33: CUANDO se solicite una recuperación válida para un email de una cuenta existente, manual o de Google, EL SISTEMA generará un token de recuperación de 15 minutos de un solo uso (salida: token vigente por 15 minutos).
- RF-34: CUANDO se solicite una recuperación válida para una cuenta existente, EL SISTEMA invalidará los tokens de recuperación anteriores de esa cuenta (salida: tokens anteriores sin efecto).
- RF-35: CUANDO se solicite una recuperación válida para una cuenta existente, EL SISTEMA persistirá en la misma transacción la solicitud de correo `PASSWORD_RESET` dirigida al email de la cuenta con las variables `actionUrl`, `expiresInMinutes` y `recipientName` (salida: solicitud de correo registrada en el outbox para envío asíncrono).
- RF-36: CUANDO se solicite una recuperación válida para una cuenta existente, EL SISTEMA responderá 202.
- RF-37: EL SISTEMA construirá `actionUrl` del correo de recuperación sobre el origen de `return_to` con la ruta `/auth/reset-password` y el parámetro `token`.
- RF-38: EL SISTEMA expondrá el restablecimiento de contraseña en `POST /accounts/password/reset`.
- RF-39: CUANDO se reciba un token de recuperación válido y una contraseña que cumple la política, EL SISTEMA reemplazará la contraseña de la cuenta por la nueva (salida: nueva contraseña vigente).
- RF-40: CUANDO se restablezca la contraseña, la contraseña anterior dejará de permitir el inicio de sesión manual (salida: `INVALID_CREDENTIALS` con la anterior).
- RF-41: CUANDO se restablezca la contraseña de una cuenta creada con Google, EL SISTEMA conservará su identidad de Google y le dejará una contraseña fijada (salida: cuenta con Google y contraseña).
- RF-42: CUANDO se restablezca la contraseña de una cuenta no verificada, EL SISTEMA marcará su email como verificado (salida: cuenta verificada).
- RF-43: CUANDO se restablezca la contraseña con un token válido, EL SISTEMA consumirá el token para que no pueda reutilizarse (salida: token invalidado).
- RF-44: CUANDO se restablezca la contraseña con un token válido, EL SISTEMA abrirá la sesión compartida dejando la cookie `fes_session` (salida: persona autenticada).
- RF-45: CUANDO se restablezca la contraseña con un token válido, EL SISTEMA conservará las sesiones anteriores de la cuenta.
- RF-46: CUANDO se restablezca la contraseña con un token válido, EL SISTEMA devolverá el `return_to` asociado al flujo que originó ese token (salida: `return_to`).
- RF-47: SI el token de recuperación es desconocido, está alterado, fue invalidado o ya fue usado, ENTONCES EL SISTEMA responderá `INVALID_TOKEN` sin cambiar la contraseña ni abrir sesión.
- RF-48: SI el token de recuperación está expirado, ENTONCES EL SISTEMA responderá `EXPIRED_TOKEN` sin cambiar la contraseña ni abrir sesión.
- RF-49: SI la nueva contraseña no cumple la política, ENTONCES EL SISTEMA responderá 400 sin cambiar la contraseña ni abrir sesión.
- RF-50: CUANDO dos solicitudes usen a la vez el mismo token de recuperación válido, EL SISTEMA aceptará solo una (salida: un solo consumo, un solo cambio de contraseña y una sola sesión).

### Cuenta única y vínculo con Google
- RF-51: EL SISTEMA mantendrá una sola cuenta por email entre registro manual y cuentas de Google.
- RF-52: EL SISTEMA considerará verificadas las cuentas creadas con Google.
- RF-53: CUANDO Google valide a una persona cuyo vínculo de Google (`google_sub`) ya existe, EL SISTEMA reutilizará esa cuenta sin crear otra.
- RF-54: CUANDO Google valide a una persona cuyo vínculo de Google ya existe, EL SISTEMA conservará el email actual de esa cuenta.
- RF-55: CUANDO Google devuelva un email que pertenece a otra cuenta distinta de la cuenta vinculada al `google_sub`, EL SISTEMA no modificará la cuenta dueña de ese email.
- RF-56: CUANDO Google valide a una persona cuyo `google_sub` no existe y cuyo email pertenece a una cuenta existente, EL SISTEMA vinculará la identidad de Google a esa misma cuenta sin crear otra (salida: una sola cuenta con email, contraseña si la tenía y vínculo de Google).
- RF-57: CUANDO Google valide a una persona cuyo `google_sub` no existe y cuyo email pertenece a una cuenta existente, EL SISTEMA marcará esa cuenta como verificada.
- RF-58: CUANDO Google cree una cuenta nueva, EL SISTEMA guardará el nombre completo devuelto por Google como nombre y dejará el apellido ausente.
- RF-59: CUANDO una cuenta creada con Google fije contraseña mediante la recuperación, EL SISTEMA le permitirá después iniciar sesión manual con su email y esa contraseña.
- RF-60: EL SISTEMA mantendrá sin cambios el inicio de sesión con Google, su callback, la consulta de sesión y el cierre de sesión, salvo el vínculo por email descrito.

### Datos de cuenta y sesión
- RF-61: EL SISTEMA almacenará nombre y apellido de la cuenta y teléfono opcional; en el registro manual nombre, apellido y email serán obligatorios y el teléfono opcional.
- RF-62: EL SISTEMA permitirá que una cuenta manual no tenga vínculo de Google, sin rechazar el registro por ello.
- RF-63: EL SISTEMA normalizará el email recortando espacios exteriores y pasándolo a minúsculas para la unicidad, el registro, el login, el reenvío y la recuperación (salida: las variantes de mayúsculas y espacios exteriores identifican la misma cuenta).
- RF-64: EL SISTEMA recortará nombre y apellido y exigirá entre 1 y 80 caracteres en el registro manual.
- RF-65: EL SISTEMA aceptará un teléfono opcional recortado de hasta 30 caracteres que solo contenga dígitos, espacios, `+`, `-` y paréntesis.
- RF-66: EL SISTEMA aplicará y validará la política de contraseña de 8 a 128 caracteres sin requisitos de complejidad en el registro y en el restablecimiento, siendo este servicio la autoridad de esa validación (salida: contraseñas fuera del rango rechazadas con 400).
- RF-67: CUANDO se consulte `GET /accounts/session` con sesión activa, EL SISTEMA devolverá el `name` compuesto por el nombre y el apellido de la cuenta (salida: nombre y apellido unidos por un espacio, sin espacios sobrantes).
- RF-68: DONDE la cuenta no tenga apellido, EL SISTEMA devolverá como `name` solo el nombre (salida: nombre).
- RF-69: EL SISTEMA conservará el nombre visible de las cuentas existentes, incluidas las creadas antes de este corte.
- RF-70: EL SISTEMA abrirá la misma sesión compartida con la cookie `fes_session` en el login manual, la verificación y el restablecimiento, con la vigencia de 30 días ya definida para esa sesión.
- RF-71: CUANDO se consulte la sesión, se cierre sesión o se inicie sesión con Google, EL SISTEMA conservará el contrato y el comportamiento ya definidos en la spec 001.

### Integración con notificaciones
- RF-72: EL SISTEMA enviará los correos de verificación y recuperación de forma asíncrona publicando en el exchange `accounts` (topic durable) con routing key `account.email` (salida: mensaje encolado en la cola `account.email`).
- RF-73: EL SISTEMA construirá cada mensaje de correo con `messageId`, `template` (`ACCOUNT_VERIFICATION` o `PASSWORD_RESET`), `to` y `variables` (`actionUrl`, `expiresInMinutes`, `recipientName`).
- RF-74: EL SISTEMA persistirá la solicitud de correo en un outbox dentro de la misma transacción que crea la cuenta o el token, para que un relay la publique en RabbitMQ (salida: publicación desacoplada y reintentable).
- RF-75: EL SISTEMA usará las plantillas neutrales `ACCOUNT_VERIFICATION` y `PASSWORD_RESET` sin aplicar tema de tienda ni plantilla propia.
- RF-76: EL SISTEMA construirá los enlaces de los correos sobre el origen del `return_to` del flujo para que la persona vuelva a la tienda o panel de donde partió y ese frontend aplique su tema.
- RF-77: EL SISTEMA no realizará llamadas HTTP síncronas a `POST /notifications/emails` ni usará la variable `NOTIFICATIONS_API_BASE_URL` (salida: los correos salen únicamente por RabbitMQ).
- RF-78: SI el envío SMTP o de `notifications-api` falla, ENTONCES EL SISTEMA no revertirá el alta ni hará fallar la respuesta (salida: el mensaje permanece para reintento o DLQ según la política de la cola).
- RF-79: SI no se puede persistir la solicitud de correo en el outbox, ENTONCES EL SISTEMA revertirá la transacción y responderá 503.

## Requisitos no funcionales
- Los mensajes visibles a la persona estarán en español.
- No se almacenarán ni expondrán contraseñas en claro; solo se persistirán hashes seguros.
- Los tokens de verificación y recuperación serán impredecibles, durarán 15 minutos, serán de un solo uso y no se almacenarán en claro.
- La política de contraseña es de 8 a 128 caracteres sin requisitos de complejidad; este servicio es la autoridad y la valida en registro y restablecimiento.
- El email se recorta y pasa a minúsculas para unicidad, registro, login, reenvío y recuperación.
- Nombre y apellido se recortan y miden de 1 a 80 caracteres en el registro manual; el teléfono es opcional, se recorta, admite hasta 30 caracteres y solo dígitos, espacios, `+`, `-` y paréntesis.
- La cookie `fes_session` mantendrá las reglas ya definidas: HttpOnly, SameSite=Lax, Path=/, Domain igual al dominio de cookie de sesión configurado, y Secure solo en entornos HTTPS.
- `return_to` se validará contra los orígenes de navegador configurados (`BROWSER_ORIGINS`) y los enlaces de los correos se construirán solo sobre el origen de un `return_to` permitido.
- El sistema permitirá CORS con credenciales únicamente para los orígenes de navegador configurados, sin cambios respecto a la spec 001.
- El email identificará una sola cuenta entre registro manual y Google; no existirán cuentas duplicadas por la misma dirección de email.
- La contraseña nunca se devolverá en ninguna respuesta.
- El envío asíncrono usará RabbitMQ con exchange `accounts` (topic durable), routing key `account.email` y cola `account.email`; la política de reintentos de 30 segundos, máximo 5 intentos y DLQ de 14 días de esa cola es responsabilidad de `infra`/`notifications-api`.
- La persistencia del outbox será transaccional con la cuenta o el token; si no puede persistirse, la operación se revierte y responde 503. Un fallo de SMTP o de `notifications-api` no revierte el alta ni hace fallar la respuesta.
- No se usará `POST /notifications/emails` ni la variable `NOTIFICATIONS_API_BASE_URL`.

## Casos límite
- Registro con email de una cuenta manual existente, incluidas variantes de mayúsculas o espacios exteriores: 409 `EMAIL_ALREADY_EXISTS`, sin segunda cuenta ni correo (RF-7, RF-63).
- Registro con email de una cuenta de Google existente: 409 `EMAIL_ALREADY_EXISTS`, sin segunda cuenta ni correo (RF-7).
- Registro válido: cuenta creada no verificada, sin sesión, con token de verificación y solicitud de correo en outbox (RF-2, RF-4, RF-5, RF-10).
- Registro con nombre o apellido de 1 y 80 caracteres: aceptado; con 0 o 81: 400 sin efectos (RF-8, RF-64).
- Registro con teléfono vacío o ausente: aceptado como opcional; con 30 caracteres permitidos: aceptado; con 31 o caracteres no permitidos: 400 sin efectos (RF-8, RF-65).
- Registro con contraseña de 8 y 128 caracteres: aceptado aunque no tenga complejidad; con 7 o 129: 400 sin efectos (RF-8, RF-66).
- Login manual con cuenta no verificada: 403 `EMAIL_NOT_VERIFIED`, sin sesión (RF-14).
- Login manual con contraseña incorrecta, email desconocido o cuenta solo-Google sin contraseña: 401 `INVALID_CREDENTIALS`, sin sesión (RF-13).
- Verificación con token válido: cuenta verificada, token consumido, sesión abierta y `return_to` devuelto (RF-16, RF-17, RF-18, RF-20).
- Verificación con token expirado: `EXPIRED_TOKEN`, cuenta sin verificar y sin sesión (RF-22).
- Verificación con token desconocido, alterado, invalidado o ya usado: `INVALID_TOKEN`, sin efectos ni sesión (RF-21).
- Dos consumos simultáneos del mismo token de verificación: solo uno tiene éxito (RF-23).
- Reenvío de verificación con email inválido o `return_to` faltante o no permitido: 400 sin token ni correo (RF-25).
- Reenvío de verificación para correo desconocido o cuenta ya verificada: 202 neutro, sin token ni correo (RF-29).
- Reenvío de verificación para cuenta no verificada: nuevo token de 15 minutos, tokens anteriores de verificación invalidados y nuevo correo `ACCOUNT_VERIFICATION` (RF-26, RF-27, RF-28).
- Uso de un token de verificación anterior después de un nuevo reenvío: `INVALID_TOKEN` (RF-27).
- Recuperación con email inválido o `return_to` faltante o no permitido: 400 sin token ni correo (RF-31).
- Recuperación para correo desconocido: 404 explícito, sin token ni correo (RF-32).
- Recuperación para cuenta manual o de Google existente: token nuevo de 15 minutos, tokens anteriores de recuperación invalidados, correo `PASSWORD_RESET` con enlace `/auth/reset-password` y respuesta 202 (RF-33, RF-34, RF-35, RF-36, RF-37).
- Uso de un token de recuperación anterior después de una nueva recuperación: `INVALID_TOKEN` (RF-34).
- Restablecimiento válido: contraseña reemplazada, contraseña anterior rechazada, token consumido, cuenta verificada, sesión abierta y `return_to` devuelto (RF-39, RF-40, RF-42, RF-43, RF-44, RF-46).
- Restablecimiento con contraseña que no cumple la política: 400 sin cambios (RF-49).
- Restablecimiento con token expirado, desconocido, alterado, invalidado o ya usado: `EXPIRED_TOKEN` o `INVALID_TOKEN`, sin cambios (RF-47, RF-48).
- Dos consumos simultáneos del mismo token de recuperación: solo uno tiene éxito (RF-50).
- Cuenta de Google que fija contraseña por recuperación: después entra con email y contraseña (RF-59).
- Login con Google cuyo `google_sub` no existe y cuyo email coincide con una cuenta manual: se vincula a la misma cuenta y se considera verificada (RF-56, RF-57).
- Login con Google cuyo `google_sub` ya existe: reutiliza esa cuenta, conserva su email actual y no modifica la cuenta dueña del email devuelto (RF-53, RF-54, RF-55).
- Cuenta nueva creada desde Google: nombre completo en el nombre, apellido ausente y email verificado (RF-52, RF-58).
- Flujo nacido en la tienda de un vendedor: el enlace del correo vuelve a la URL de esa tienda y el storefront aplica su tema (RF-6, RF-37, RF-76).
- Sesión consultada tras verificar o restablecer: `name` compuesto por nombre y apellido, o solo nombre si no hay apellido (RF-67, RF-68).
- Cuenta existente de Google de antes del corte: conserva su nombre visible (RF-69).
- Fallo de publicación o de envío de correo: la cuenta y el token quedan confirmados y la respuesta no falla; el mensaje se reintenta o va a DLQ según la política de la cola (RF-78).
- Fallo al persistir la solicitud en outbox: se revierte la transacción completa y se responde 503 (RF-79).

## Fuera de alcance
- Pantallas web de login, registro, recuperación, verificación y restablecimiento (pertenecen a client-web y panel-web).
- Plantillas HTML de correo y envío SMTP (pertenecen a notifications-api).
- Consumo de la cola `account.email`, política de reintentos de 30 segundos, máximo 5 intentos y DLQ de 14 días (pertenecen a infra y notifications-api).
- Proxy del panel y armado del `return_to` relativo del panel (pertenecen a panel-api).
- Despliegue, secretos, configuración de red de RabbitMQ y de la cola (pertenecen a infra).
- Cambio de contraseña estando autenticado.
- Edición del perfil (cambiar nombre, apellido, teléfono o email) desde una pantalla de cuenta.
- Eliminación de cuenta, fusión de cuentas y recuperación de cuentas borradas.
- Proveedores de identidad distintos de Google; el registro manual sí pertenece a este corte.
- Roles, distinciones de comprador y vendedor, o permisos dentro de la cuenta.
- Envío de otros correos transaccionales distintos de la verificación y la recuperación.
- Bloqueo de cuentas, límite de intentos fallidos o captcha.

## Criterios de finalización
- Todos los RF sin marcadores de aclaración tienen prueba automatizada en verde.
- Demostración manual del flujo principal: registrar una cuenta manual, ver la solicitud de verificación persistida en outbox y publicada en RabbitMQ con `template`, `to` y `variables`, verificar con el token, quedar con sesión abierta y volver al `return_to`, cerrar sesión, entrar con email y contraseña, y confirmar el nombre compuesto en la sesión.
- Queda comprobado que el login manual de una cuenta no verificada responde `EMAIL_NOT_VERIFIED`, que el reenvío envía un nuevo correo y que un reenvío invalida el token anterior.
- Queda comprobado que un email ya existente, manual o de Google, no permite crear una segunda cuenta; que un reenvío para correo desconocido o cuenta verificada responde 202 neutro; y que un login con Google sobre una cuenta manual la vincula sin duplicarla.
- Queda comprobado que recuperar contraseña para un correo desconocido responde 404 explícito y que recuperar contraseña en una cuenta de Google le permite después iniciar sesión manual.
- Queda comprobado que verificar y restablecer abren sesión, devuelven el `return_to` y que los tokens de 15 minutos son de un solo uso e informan `INVALID_TOKEN` o `EXPIRED_TOKEN` según corresponda.
- Queda comprobado que la política de contraseña de 8 a 128 caracteres sin complejidad y los límites de nombre, apellido, teléfono y normalización de email se aplican con rechazo 400 sin efectos.
- Queda comprobado que los correos se publican solo a través de RabbitMQ en el exchange `accounts` con routing key `account.email` y payload `messageId`, `template`, `to`, `variables`; que la solicitud se persiste en el outbox dentro de la misma transacción; que un fallo de SMTP/notifications no revierte el alta ni la respuesta; que un fallo de persistencia del outbox revierte y responde 503; y que no se llama a `POST /notifications/emails` ni se usa `NOTIFICATIONS_API_BASE_URL`.

## Decisiones resueltas
- ~~¿Cuándo se crea la cuenta y cuándo se permite el login?~~ La cuenta se crea de inmediato en estado no verificado; el login queda bloqueado hasta verificar y se puede reenviar la verificación (RF-2, RF-14, RF-24, RF-26, RF-28).
- ~~¿Un email existente manual o de Google es otra cuenta?~~ Es la misma cuenta; el registro responde conflicto y el login con Google vincula la cuenta por email (RF-7, RF-51, RF-56).
- ~~¿Una cuenta de Google puede tener contraseña?~~ Sí, puede fijarla desde Recuperar contraseña y luego entrar manualmente (RF-41, RF-59).
- ~~¿Cómo se usan los enlaces de los correos?~~ Abren una pantalla web con token que llama a la API; si el flujo nació en la tienda de un vendedor, el enlace vuelve a esa URL y el storefront aplica su tema (RF-6, RF-37, RF-76).
- ~~¿Qué ocurre al verificar o restablecer?~~ Abren la sesión compartida con la cookie `fes_session` y devuelven al `return_to` del flujo (RF-18, RF-20, RF-44, RF-46).
- ~~¿El panel ofrece registro manual?~~ Sí, panel-web ofrece crear cuenta con registro completo; este servicio expone el registro vía su contrato y la frontera del panel pertenece a panel-api.
- ~~¿Cuál es la política de contraseña aplicable al registro y al restablecimiento?~~ De 8 a 128 caracteres sin requisitos de complejidad; este servicio es la autoridad y la valida en registro y restablecimiento (RF-8, RF-49, RF-66, NFR).
- ~~¿Qué datos debe recibir la solicitud de reenvío de verificación y qué respuesta dar para correo desconocido o cuenta ya verificada?~~ Recibe `email` y `return_to` validado; email inválido o `return_to` faltante o no permitido responde 400; para correo desconocido o cuenta ya verificada responde 202 neutro; si la cuenta existe y no está verificada, genera token nuevo de 15 minutos single-use, invalida los tokens de verificación anteriores de esa cuenta y encola `ACCOUNT_VERIFICATION` (RF-24, RF-25, RF-26, RF-27, RF-28, RF-29).
- ~~¿Qué límites de longitud y formato tienen nombre, apellido, teléfono y email, y la comparación de emails ignora mayúsculas y espacios exteriores?~~ El email se recorta y pasa a minúsculas para unicidad, login, registro, reenvío y recuperación; nombre y apellido se recortan y miden de 1 a 80 caracteres; el teléfono es opcional, se recorta, admite máximo 30 caracteres y solo dígitos, espacios, `+`, `-` y paréntesis (RF-8, RF-63, RF-64, RF-65, NFR).
- ~~¿Qué respuesta dar en la recuperación de contraseña para un correo desconocido?~~ Email o `return_to` inválidos responden 400; correo inexistente responde 404 explícito; correo existente, manual o de Google, crea token de recuperación de 15 minutos single-use, invalida los tokens de recuperación anteriores de esa cuenta, encola `PASSWORD_RESET` y responde 202 (RF-31, RF-32, RF-33, RF-34, RF-35, RF-36).
- ~~¿Qué debe ocurrir con la cuenta y la respuesta si falla el envío a notifications-api al registrar, reenviar o recuperar?~~ El envío es asíncrono con RabbitMQ y outbox transaccional: la cuenta o el token se persisten junto con la solicitud de correo en la misma transacción; un relay publica en RabbitMQ; un fallo de SMTP o de notifications-api no revierte el alta ni hace fallar la respuesta y solo se reintenta o va a DLQ; si no se puede persistir el outbox, se revierte la transacción y se responde 503; se elimina la llamada HTTP síncrona `POST /notifications/emails` y la variable `NOTIFICATIONS_API_BASE_URL` (RF-5, RF-28, RF-35, RF-72, RF-74, RF-77, RF-78, RF-79).
- ~~¿Un nuevo reenvío de verificación o una nueva solicitud de recuperación invalida los tokens anteriores vigentes del mismo tipo?~~ Sí: un nuevo reenvío invalida los tokens de verificación anteriores de la cuenta y una nueva recuperación invalida los tokens de recuperación anteriores (RF-27, RF-34).
- ~~¿Qué contrato de transporte y mensaje usan los correos?~~ Exchange `accounts` (topic durable), routing key `account.email`, cola `account.email` (retry de 30 segundos, máximo 5 intentos y DLQ de 14 días a cargo de infra y notifications-api); payload con `messageId`, `template` (`ACCOUNT_VERIFICATION` o `PASSWORD_RESET`), `to` y `variables` (`actionUrl`, `expiresInMinutes`, `recipientName`) (RF-72, RF-73, RF-74, RF-75, RF-76, NFR).
- ~~¿Cómo resolver el inicio de sesión con Google cuando su email ya pertenece a otra cuenta distinta de la ya vinculada, sin duplicar la cuenta?~~ Si `google_sub` ya existe, se reutiliza esa cuenta conservando su email actual y sin modificar la cuenta dueña del email devuelto, sin duplicar; si `google_sub` no existe y el email pertenece a una cuenta existente, se vincula a esa cuenta y queda verificada; una cuenta Google nueva guarda el nombre completo en el nombre, deja el apellido ausente y queda verificada (RF-51, RF-52, RF-53, RF-54, RF-55, RF-56, RF-57, RF-58).

## Dudas abiertas
Ninguna.
