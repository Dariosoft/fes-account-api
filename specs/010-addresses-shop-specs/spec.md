# Spec 010 — Direcciones de cuenta y configuración de tienda (`shop_specs`)

## Contexto y objetivo
Este corte añade a `account-api` la gestión de direcciones de la cuenta y la configuración de tienda (`shop_specs`) para pedidos por WhatsApp. Las direcciones pertenecen a una cuenta, pueden tener cualquier uso y no solo compra, y se listan, crean, editan y borran solo las propias. La configuración de tienda se modela como UNA sola fila `shop_specs` por tienda con columnas horizontales: `whatsapp_phone`, `contact_email` y `contact_method`; las etiquetas, los tipos de input, los textos de ayuda y las opciones viven en el frontend, no en la base. Al crear una tienda se crea su única fila `shop_specs` y una migración hace lo mismo con las tiendas existentes. Además, se elimina por completo el teléfono de la cuenta, incluida su columna en la base, y el WhatsApp deja de precargarse desde él. Este servicio sigue siendo el dueño de las cuentas, las direcciones, la tienda y `shop_specs`; no envía mensajes de WhatsApp ni crea pedidos, y los pedidos, el catálogo, los envíos y las pantallas viven en otros repositorios.

## Usuarios / actores
- Persona autenticada dueña de una cuenta que gestiona sus direcciones.
- Cuenta autenticada que consulta y guarda la configuración `shop_specs` de su tienda propia.
- `fes-notifications-api`, como consumidor de la lectura interna de la configuración de tienda sin sesión de usuario.
- Este servicio, como único dueño de las direcciones de cuenta, la tienda y `shop_specs`.

## Historias de usuario
- H1: Como persona autenticada quiero listar, crear, editar y borrar mis direcciones para guardar los lugares que uso en la tienda.
- H2: Como persona autenticada quiero identificar cada dirección con una etiqueta opcional para reconocerla fácilmente.
- H3: Como persona autenticada quiero ver primero mis direcciones más recientes para encontrar rápido la última que guardé.
- H4: Como dueño de una tienda quiero consultar la configuración de mi tienda para saber qué datos se usarán para contactar a mis clientes.
- H5: Como dueño de una tienda quiero editar solo los valores de la configuración de mi tienda sin poder alterar su identificador ni la tienda a la que pertenece.
- H6: Como dueño de una tienda quiero que mi tienda nazca con su configuración por defecto, incluido mi email de contacto, para no configurarla desde cero.
- H7: Como dueño de una tienda quiero poder dejar el número de WhatsApp vacío para desactivar los envíos por ese canal.
- H8: Como consumidor de notificaciones quiero consultar la configuración de una tienda por el identificador de su cuenta dueña para conocer los datos de contacto sin abrir sesión.
- H9: Como responsable del servicio quiero que cada persona solo pueda ver y modificar sus propias direcciones y la configuración de su propia tienda.
- H10: Como responsable del servicio quiero que el teléfono de la cuenta deje de existir para no almacenar ni exponer un dato que ya no se usa.

## Requisitos funcionales (criterios de aceptación en EARS)
### Cuenta sin teléfono
- RF-1: EL SISTEMA eliminará el teléfono de la cuenta de todos sus contratos, sesión, respuestas y persistencia, incluida la columna de teléfono de la base `accounts`.
- RF-2: EL SISTEMA dejará de aceptar el teléfono en el registro manual de cuentas.
- RF-3: EL SISTEMA no almacenará ni expondrá teléfono en la cuenta.
- RF-4: EL SISTEMA no precargará el WhatsApp de la tienda desde el teléfono de la cuenta.

### Direcciones de cuenta
- RF-5: EL SISTEMA expondrá `GET /accounts/addresses` para listar las direcciones de la cuenta autenticada.
- RF-6: CUANDO se consulte `GET /accounts/addresses` con sesión activa, EL SISTEMA devolverá únicamente las direcciones de la cuenta autenticada (salida: lista de direcciones propias; lista vacía si no tiene).
- RF-7: EL SISTEMA devolverá las direcciones de `GET /accounts/addresses` ordenadas por fecha de creación descendente (salida: la más reciente primero).
- RF-8: EL SISTEMA no aplicará un número máximo de direcciones por cuenta en `GET /accounts/addresses`.
- RF-9: SI se consulta `GET /accounts/addresses` sin sesión activa, ENTONCES EL SISTEMA rechazará la solicitud sin devolver direcciones.
- RF-10: EL SISTEMA expondrá `POST /accounts/addresses` para crear una dirección de la cuenta autenticada con `label` opcional, `street`, `number`, `locality`, `postalCode` y `province`.
- RF-11: CUANDO se reciba una dirección válida con sesión activa, EL SISTEMA creará la dirección asociada a la cuenta autenticada (salida: dirección creada con su identificador).
- RF-12: EL SISTEMA recortará los espacios exteriores de `label`, `street`, `number`, `locality`, `postalCode` y `province` antes de validar y guardar.
- RF-13: DONDE `label` falte o quede vacío tras recortar, EL SISTEMA guardará la dirección con `label` ausente (`null`).
- RF-14: EL SISTEMA aceptará un `label` de hasta 80 caracteres tras recortar.
- RF-15: SI en la creación o edición falta `street`, `number`, `locality`, `postalCode` o `province`, o alguno queda vacío tras recortar, ENTONCES EL SISTEMA responderá 400 sin crear ni modificar la dirección.
- RF-16: EL SISTEMA aceptará `street` de hasta 120 caracteres, `number` de hasta 20, `locality` de hasta 120, `province` de hasta 120 y `postalCode` de 3 a 10 caracteres tras recortar.
- RF-17: SI `label` supera 80 caracteres, algún campo obligatorio supera su longitud máxima o `postalCode` queda fuera de 3 a 10 caracteres, ENTONCES EL SISTEMA responderá 400 sin crear ni modificar la dirección.
- RF-18: EL SISTEMA asociará cada dirección a una única cuenta dueña.
- RF-19: EL SISTEMA no permitirá reasignar una dirección a otra cuenta.
- RF-20: EL SISTEMA no exigirá que una dirección esté asociada a un pedido o a un uso de compra para existir.
- RF-21: EL SISTEMA expondrá `PUT /accounts/addresses/{addressId}` para editar una dirección propia mediante reemplazo completo de sus campos.
- RF-22: CUANDO se reciba una edición válida de una dirección propia con sesión activa, EL SISTEMA reemplazará todos los campos de la dirección (salida: dirección actualizada).
- RF-23: DONDE `label` se omita o llegue `null` en `PUT /accounts/addresses/{addressId}`, EL SISTEMA guardará la dirección con `label` ausente (`null`).
- RF-24: EL SISTEMA expondrá `DELETE /accounts/addresses/{addressId}` para borrar una dirección propia.
- RF-25: CUANDO se borre una dirección propia con sesión activa, EL SISTEMA la eliminará de la cuenta (salida: dirección ausente del listado y no editable).
- RF-26: SI se intenta crear, editar o borrar una dirección sin sesión activa, ENTONCES EL SISTEMA rechazará la operación sin crear ni modificar datos.
- RF-27: SI se intenta editar o borrar una dirección que no existe o que pertenece a otra cuenta, ENTONCES EL SISTEMA responderá 404 con código `ADDRESS_NOT_FOUND` sin modificarla ni borrarla.
- RF-28: SI se intenta editar una dirección con campos obligatorios faltantes o inválidos, ENTONCES EL SISTEMA responderá 400 sin modificar la dirección.
- RF-29: EL SISTEMA no permitirá que una cuenta liste, edite ni borre direcciones de otra cuenta.

### Configuración de tienda (`shop_specs`)
- RF-30: EL SISTEMA modelará la configuración de tienda como UNA sola fila `shop_specs` por tienda con exactamente las columnas `id`, `shopId`, `whatsappPhone`, `contactEmail` y `contactMethod`.
- RF-31: EL SISTEMA almacenará `whatsappPhone` como nullable.
- RF-32: EL SISTEMA almacenará `contactEmail` como obligatorio (no nulo).
- RF-33: EL SISTEMA almacenará `contactMethod` como obligatorio (no nulo) con valor por defecto `email` y valores permitidos `email` o `whatsapp`.
- RF-34: EL SISTEMA asociará cada fila `shop_specs` a una única tienda mediante `shopId` como clave foránea única a `shops`.
- RF-35: EL SISTEMA no almacenará columnas `label`, `value`, `type`, `description`, `extras` ni metadatos en `shop_specs`; las etiquetas, los tipos de input, los textos de ayuda y las opciones viven en el frontend.
- RF-36: EL SISTEMA no permitirá reasignar una fila `shop_specs` a otra tienda.
- RF-37: CUANDO se cree una tienda, EL SISTEMA creará automáticamente su única fila `shop_specs`.
- RF-38: EL SISTEMA creará la fila `shop_specs` de una tienda nueva con `contactEmail` igual al email de la cuenta dueña, `contactMethod` igual a `email` y `whatsappPhone` ausente (`null`).
- RF-39: EL SISTEMA permitirá al vendedor editar solo `whatsappPhone`, `contactEmail` y `contactMethod` de la fila `shop_specs` propia.
- RF-40: EL SISTEMA mantendrá `email` como `contactMethod` por defecto hasta que el vendedor lo cambie.
- RF-41: CUANDO se despliegue el corte, EL SISTEMA sembrará mediante migración una fila `shop_specs` por cada tienda existente con `contactEmail` igual al email de la cuenta dueña, `contactMethod` igual a `email` y `whatsappPhone` ausente (`null`).
- RF-42: EL SISTEMA expondrá `GET /accounts/shop-specs` para consultar la configuración de la tienda propia de la cuenta autenticada.
- RF-43: CUANDO se consulte `GET /accounts/shop-specs` con sesión activa y tienda existente, EL SISTEMA devolverá el objeto único `{id, shopId, whatsappPhone, contactEmail, contactMethod}` de la tienda propia.
- RF-44: SI se consulta `GET /accounts/shop-specs` con sesión activa en una cuenta sin tienda, ENTONCES EL SISTEMA responderá 404 de tienda inexistente sin devolver datos.
- RF-45: SI se consulta `GET /accounts/shop-specs` sin sesión activa, ENTONCES EL SISTEMA rechazará la operación sin devolver datos.
- RF-46: EL SISTEMA expondrá `PUT /accounts/shop-specs` para actualizar la configuración recibiendo el objeto `{whatsappPhone, contactEmail, contactMethod}`.
- RF-47: CUANDO se reciba una actualización válida de `PUT /accounts/shop-specs` con sesión activa y tienda existente, EL SISTEMA actualizará solo `whatsappPhone`, `contactEmail` y `contactMethod` de la fila `shop_specs` de la tienda propia.
- RF-48: SI se actualiza `PUT /accounts/shop-specs` sin sesión activa, ENTONCES EL SISTEMA rechazará la operación sin modificar datos.
- RF-49: CUANDO se guarde `PUT /accounts/shop-specs` con éxito, EL SISTEMA devolverá el objeto único actualizado con la misma forma que `GET /accounts/shop-specs`.
- RF-50: EL SISTEMA no permitirá que el vendedor cambie `id` ni `shopId` mediante `PUT /accounts/shop-specs`; solo actualizará `whatsappPhone`, `contactEmail` y `contactMethod`.
- RF-51: SI se intenta actualizar `PUT /accounts/shop-specs` en una cuenta sin tienda, ENTONCES EL SISTEMA responderá 404 de tienda inexistente sin modificar datos.
- RF-52: EL SISTEMA validará `contactEmail` como obligatorio con formato de email.
- RF-53: SI `contactEmail` falta o no tiene formato de email válido en `PUT /accounts/shop-specs`, ENTONCES EL SISTEMA responderá 400 sin modificar la configuración.
- RF-54: EL SISTEMA validará `contactMethod` como obligatorio y uno de `email` o `whatsapp`, con `email` por defecto.
- RF-55: SI `contactMethod` no es `email` ni `whatsapp`, ENTONCES EL SISTEMA responderá 400 sin modificar la configuración.
- RF-56: EL SISTEMA validará `whatsappPhone` como opcional; si está presente, debe cumplir E.164 con `+` seguido de 8 a 15 dígitos; si queda vacío o `null`, se considera desactivado para envíos de WhatsApp.
- RF-57: SI `whatsappPhone` está presente y no cumple el formato permitido, ENTONCES EL SISTEMA responderá 400 sin modificar la configuración.
- RF-58: DONDE `whatsappPhone` quede vacío o `null`, EL SISTEMA lo considerará desactivado para envíos de WhatsApp.
- RF-59: EL SISTEMA no permitirá crear, borrar ni reordenar filas `shop_specs` desde el vendedor; `PUT /accounts/shop-specs` actualiza el objeto único de la tienda propia y no acepta listas ni actualizaciones por filas.
- RF-60: EL SISTEMA no expondrá en este corte campos de medios de pago ni de métodos de envío en `shop_specs`.
- RF-61: EL SISTEMA no re-sincronizará `contactEmail` con el email de la cuenta dueña después de la creación; el vendedor puede editar su valor.

### Lectura interna para notificaciones
- RF-62: EL SISTEMA expondrá `GET /accounts/shop-specs/by-account/{accountId}` como lectura interna de la configuración de tienda sin requerir sesión de usuario.
- RF-63: CUANDO se consulte `GET /accounts/shop-specs/by-account/{accountId}` para una cuenta con tienda y `shop_specs`, EL SISTEMA devolverá el mismo objeto único `{id, shopId, whatsappPhone, contactEmail, contactMethod}`.
- RF-64: EL SISTEMA no abrirá sesión al atender `GET /accounts/shop-specs/by-account/{accountId}`.
- RF-65: SI el `accountId` de `GET /accounts/shop-specs/by-account/{accountId}` no corresponde a ninguna cuenta, ENTONCES EL SISTEMA responderá 404 sin devolver datos.
- RF-66: SI `GET /accounts/shop-specs/by-account/{accountId}` corresponde a una cuenta sin tienda o sin `shop_specs`, ENTONCES EL SISTEMA responderá 404 sin devolver datos.
- RF-67: EL SISTEMA no permitirá que `GET /accounts/shop-specs/by-account/{accountId}` modifique la configuración.

### Persistencia y alcance
- RF-68: EL SISTEMA añadirá la persistencia de direcciones y `shop_specs` mediante una migración nueva sin editar migraciones ya aplicadas.
- RF-69: EL SISTEMA eliminará la columna de teléfono de la cuenta mediante una migración nueva sin editar migraciones ya aplicadas.
- RF-70: EL SISTEMA conservará los demás datos existentes al aplicar la migración nueva.
- RF-71: EL SISTEMA conservará sin cambios los contratos y comportamientos existentes de `/accounts` —salvo la eliminación del teléfono de cuenta—, sesión, tienda, autenticación y Actuator.
- RF-72: EL SISTEMA no enviará mensajes de WhatsApp ni creará pedidos.
- RF-73: EL SISTEMA seguirá siendo dueño de direcciones, tienda y `shop_specs`.

## Requisitos no funcionales
- Los mensajes visibles a la persona estarán en español.
- Los endpoints de usuario de direcciones y `shop_specs` usarán la sesión y cookies existentes de `account-api` y los códigos de error del proyecto.
- Cada cuenta accederá y modificará solo sus propias direcciones y la configuración de su propia tienda.
- La lectura interna `GET /accounts/shop-specs/by-account/{accountId}` no requerirá sesión de usuario y no abrirá sesión.
- Las respuestas no expondrán contraseñas, credenciales ni datos ajenos a los campos contratados.
- Las direcciones y `shop_specs` persistirán únicamente en la base `accounts`.
- El listado de direcciones no tendrá número máximo y se ordenará de la más reciente a la más antigua.
- Las validaciones de direcciones se aplicarán tras recortar los espacios exteriores de todos sus campos.
- `shop_specs` tendrá exactamente una fila por tienda con las cinco columnas contratadas (`id`, `shop_id`, `whatsapp_phone`, `contact_email`, `contact_method`).
- `shop_specs` no almacenará etiquetas, tipos, descripciones, opciones ni metadatos; esos datos pertenecen al frontend.
- El número de WhatsApp vacío o nulo se aceptará y se considerará canal desactivado.
- `shop_specs` quedará preparada para futuras especificaciones de tienda sin exponer medios de pago ni métodos de envío en este corte.
- `account-api` no enviará mensajes de WhatsApp ni creará pedidos.
- La cuenta dejará de almacenar y exponer teléfono en todos sus contratos y respuestas.

## Casos límite
- Cuenta sin direcciones: `GET /accounts/addresses` devuelve lista vacía (RF-6).
- Listado de direcciones de dos cuentas distintas: cada cuenta ve solo las suyas (RF-6, RF-18, RF-29).
- Listado de direcciones con varias direcciones: se devuelven de la más reciente a la más antigua (RF-7).
- Listado de direcciones sin un máximo de direcciones por cuenta: se devuelven todas las de la cuenta (RF-8).
- Listado de direcciones sin sesión activa: se rechaza sin devolver direcciones (RF-9).
- Creación, edición o borrado de direcciones sin sesión activa: se rechaza sin efectos (RF-26).
- Creación de dirección sin `label`: se guarda con `label` ausente (RF-13).
- Creación de dirección con `label` compuesto solo por espacios: se guarda con `label` ausente (RF-13).
- Creación de dirección con `label` de exactamente 80 caracteres: se acepta; 81 caracteres: 400 (RF-14, RF-17).
- Creación o edición de dirección con espacios exteriores en sus campos: se recortan antes de validar y guardar (RF-12).
- Creación o edición de dirección sin `street`, `number`, `locality`, `postalCode` o `province`, o con alguno vacío tras recortar: 400 sin crear ni modificar (RF-15).
- Creación o edición con `street` o `locality` o `province` de 120 caracteres: se acepta; 121: 400 (RF-16, RF-17).
- Creación o edición con `number` de 20 caracteres: se acepta; 21: 400 (RF-16, RF-17).
- Creación o edición con `postalCode` de 3 y 10 caracteres: se acepta; 2 y 11: 400 (RF-16, RF-17).
- Creación de dirección válida: queda asociada solo a la cuenta autenticada y aparece en su listado (RF-11, RF-18).
- Edición válida de dirección propia: reemplaza todos los campos y conserva su cuenta dueña (RF-21, RF-22).
- Edición de dirección propia con `label` omitido o `null`: limpia la etiqueta (RF-23).
- Edición o borrado de dirección inexistente: 404 `ADDRESS_NOT_FOUND` sin efectos (RF-27).
- Edición o borrado de dirección ajena: 404 `ADDRESS_NOT_FOUND` sin modificar ni borrar la dirección ajena (RF-27).
- Borrado de dirección propia: desaparece del listado y ya no se puede editar (RF-25).
- Edición de dirección con campos obligatorios faltantes o inválidos: 400 sin modificar (RF-28).
- Intento de reasignar una dirección a otra cuenta: no se permite (RF-19).
- Dirección creada sin relación con ningún pedido: existe aunque no tenga uso de compra (RF-20).
- Registro manual sin teléfono: se acepta y la cuenta no guarda teléfono (RF-1, RF-2, RF-3).
- Consulta de cuenta después del despliegue: no expone teléfono y la columna de teléfono ya no existe (RF-1, RF-3, RF-69).
- Creación de tienda nueva: se crea una sola fila `shop_specs` con `contactEmail` igual al email de la cuenta dueña, `contactMethod` `email` y `whatsappPhone` `null` (RF-37, RF-38, RF-40).
- Despliegue con tiendas existentes: cada tienda recibe una sola fila `shop_specs` con `contactEmail` igual al email de su cuenta dueña, `contactMethod` `email` y `whatsappPhone` `null` (RF-41).
- Primer render de `contactMethod`: `email` aparece seleccionado y se mantiene hasta que el vendedor lo cambie (RF-33, RF-40).
- Consulta de `GET /accounts/shop-specs` con sesión activa y tienda existente: devuelve el objeto único `{id, shopId, whatsappPhone, contactEmail, contactMethod}` (RF-43).
- Consulta de `GET /accounts/shop-specs` con sesión activa sin tienda: 404 de tienda inexistente (RF-44).
- Consulta de `GET /accounts/shop-specs` sin sesión activa: se rechaza sin devolver datos (RF-45).
- Actualización de `PUT /accounts/shop-specs` sin sesión activa: se rechaza sin modificar datos (RF-48).
- Actualización de `PUT /accounts/shop-specs` con sesión activa sin tienda: 404 de tienda inexistente sin modificar (RF-51).
- Guardado válido de `PUT /accounts/shop-specs`: actualiza solo `whatsappPhone`, `contactEmail` y `contactMethod` de la fila propia y devuelve el objeto actualizado (RF-47, RF-49).
- Intento de cambiar `id` o `shopId` en `PUT /accounts/shop-specs`: no se modifican (RF-50).
- `PUT /accounts/shop-specs` con una lista de filas o con actualizaciones parciales: no se acepta; solo se recibe el objeto único con los tres valores (RF-46, RF-59).
- `whatsappPhone` vacío o `null`: se acepta y queda desactivado (RF-56, RF-58).
- `whatsappPhone` con `+` y 8 dígitos: se acepta; con `+` y 15 dígitos: se acepta; con 7 dígitos, 16 dígitos o sin `+`: 400 sin modificar (RF-56, RF-57).
- `contactEmail` con formato de email válido: se acepta; ausente o con formato inválido: 400 sin modificar (RF-52, RF-53).
- `contactMethod` con `whatsapp` o `email`: se acepta; con cualquier otro valor: 400 sin modificar (RF-54, RF-55).
- Consulta de `GET /accounts/shop-specs/by-account/{accountId}` para cuenta con tienda y `shop_specs`: devuelve el mismo objeto único sin requerir sesión y sin abrir sesión (RF-62, RF-63, RF-64).
- Consulta de `GET /accounts/shop-specs/by-account/{accountId}` para cuenta inexistente: 404 sin devolver datos (RF-65).
- Consulta de `GET /accounts/shop-specs/by-account/{accountId}` para cuenta sin tienda o sin `shop_specs`: 404 sin devolver datos (RF-66).
- Intento de modificar la configuración mediante la lectura interna: no produce cambios (RF-67).
- Despliegue del corte con datos existentes: las cuentas (sin teléfono), sesiones, tiendas y demás datos previos se conservan (RF-68, RF-69, RF-70, RF-71).

## Fuera de alcance
- Pedidos, estados, timeline, ítems, totales y stock (pertenecen a `fes-order-api` y `fes-catalog-api`).
- Envío de mensajes de WhatsApp, plantillas y armado del link del pedido (pertenecen a `fes-notifications-api`).
- Endpoints de ventas del panel (pertenecen a `fes-panel-api` y `fes-order-api`).
- Pantallas de direcciones, configuración de tienda y ventas (pertenecen a `fes-client-web` y `fes-panel-web`).
- Etiquetas, tipos de input, textos de ayuda y opciones de `shop_specs` (pertenecen al frontend).
- Medios de pago y métodos de envío en `shop_specs`; solo queda preparada la tabla para futuras especificaciones.
- Crear, borrar o reordenar filas `shop_specs` desde el vendedor; solo se actualizan los tres valores de la fila única.
- Editar el nombre o el email de la cuenta desde `shop_specs`.
- Cálculo de envíos, validación de direcciones contra servicios externos o direcciones de otros dominios.
- Roles, distinciones de comprador y vendedor o permisos dentro de la cuenta.
- Cambios en autenticación, sesión, cookies, tienda o Actuator existentes, salvo la eliminación del teléfono de la cuenta.
- Editar migraciones ya aplicadas, puertos, rutas, manifiestos, secretos o configuración de infraestructura (pertenecen a `infra`).
- Notificaciones por canales distintos de WhatsApp o envío efectivo de mensajes desde este servicio.

## Criterios de finalización
- Todos los RF tienen prueba automatizada en verde.
- Demostración manual: una cuenta autenticada crea una dirección con y sin `label`, la lista de la más reciente a la más antigua, la edita y la borra; otra cuenta no ve ni puede modificar esa dirección y recibe 404 `ADDRESS_NOT_FOUND` al intentar editarla o borrarla.
- Queda comprobado que los endpoints de direcciones y `shop_specs` rechazan solicitudes sin sesión activa y que cada cuenta solo opera sobre sus propios datos.
- Queda comprobado que el teléfono de la cuenta ya no existe en el registro manual, la sesión, las respuestas, el modelo ni la base, y que el WhatsApp no se precarga desde él.
- Queda comprobado que al crear una tienda se crea su única fila `shop_specs` con `contactEmail` igual al email de la cuenta dueña, `contactMethod` `email` y `whatsappPhone` `null`.
- Queda comprobado que la migración siembra una fila `shop_specs` por cada tienda existente con el email de su cuenta dueña.
- Queda comprobado que `GET /accounts/shop-specs` devuelve el objeto único, que `PUT /accounts/shop-specs` actualiza solo los tres valores y valida WhatsApp, email y método de contacto, y que sin tienda ambos responden 404.
- Queda comprobado que `GET /accounts/shop-specs/by-account/{accountId}` devuelve el mismo objeto sin sesión de usuario, sin abrir sesión, sin modificar datos y con 404 para cuenta inexistente o sin tienda/`shop_specs`.
- Queda comprobado que la migración nueva crea la persistencia de direcciones y `shop_specs`, elimina la columna de teléfono sin alterar los demás datos existentes y que el comportamiento previo de `/accounts`, sesión, tienda, autenticación y Actuator sigue intacto.

## Decisiones resueltas
- ~~¿Las direcciones solo sirven para compras?~~ No; pertenecen a la cuenta y pueden tener cualquier uso, no solo compra (RF-20).
- ~~¿Qué campos tiene una dirección?~~ `label` opcional, `street`, `number`, `locality`, `postalCode` y `province` (RF-10, RF-13, RF-15).
- ~~¿Qué reglas de formato, longitud máxima, obligatoriedad y recorte de espacios se aplican a los campos de dirección?~~ `label` opcional máximo 80 (vacío queda `null`); `street` obligatorio máximo 120; `number` obligatorio máximo 20; `locality` obligatorio máximo 120; `postalCode` obligatorio de 3 a 10 caracteres; `province` obligatorio máximo 120; se recortan espacios exteriores en todos (RF-12 a RF-17).
- ~~¿La edición `PUT /accounts/addresses/{addressId}` reemplaza todos los campos o admite actualización parcial?~~ Reemplazo completo; `label` es opcional y `null` lo limpia (RF-21, RF-22, RF-23).
- ~~¿Qué respuesta y código de error debe dar `PUT` o `DELETE /accounts/addresses/{addressId}` cuando la dirección no existe o pertenece a otra cuenta?~~ 404 con código `ADDRESS_NOT_FOUND` en ambos casos (RF-27).
- ~~¿Existe un número máximo de direcciones por cuenta y un orden definido para `GET /accounts/addresses`?~~ Sin máximo; orden por creación descendente, más reciente primero (RF-7, RF-8).
- ~~¿Cuándo se crea el registro `shop_specs` de una cuenta, requiere que la cuenta tenga tienda y qué debe devolver `GET /accounts/shop-specs` si aún no existe?~~ Se crea al crear la tienda; sin tienda `GET` y `PUT /accounts/shop-specs` responden 404 de tienda inexistente (RF-37, RF-44, RF-51).
- ~~¿Qué estructura tiene `shop_specs`?~~ Una sola fila por tienda con exactamente las columnas `id`, `shop_id`, `whatsapp_phone`, `contact_email` y `contact_method`; sin `label`, `value`, `type`, `description`, `extras` ni metadatos, porque etiquetas, inputs, ayudas y opciones viven en el frontend (RF-30 a RF-35, RF-39).
- ~~¿Qué datos iniciales tiene la fila `shop_specs` de una tienda y cómo se crean?~~ `contact_email` igual al email de la cuenta dueña, `contact_method` `email` y `whatsapp_phone` `null`; una única fila se crea al crear la tienda y mediante migración para las existentes (RF-37, RF-38, RF-40, RF-41).
- ~~¿Qué formato y longitud debe cumplir el WhatsApp y puede quedar vacío?~~ Opcional: vacío o `null` permitido y desactiva envíos; si viene, E.164 con `+` y 8 a 15 dígitos (RF-56 a RF-58).
- ~~¿Qué recibe y valida `PUT /accounts/shop-specs` y qué puede cambiar el vendedor?~~ Recibe `{whatsappPhone, contactEmail, contactMethod}`; valida `contactEmail` obligatorio con formato email, `contactMethod` obligatorio `email` o `whatsapp` y `whatsappPhone` vacío/nulo o E.164; el vendedor no puede cambiar `id` ni `shopId` y solo actualiza esos tres valores (RF-46 a RF-59).
- ~~¿Qué respuesta y código de error debe dar `GET /accounts/shop-specs/by-account/{accountId}` cuando la cuenta no existe o existe pero no tiene `shop_specs`?~~ 404 en ambos casos (RF-65, RF-66).
- ~~¿Qué pasa con `account.phone` y la precarga de WhatsApp?~~ Se elimina `account.phone` del formulario de registro manual y de todos los lugares donde se use (modelo, DTO, sesión, respuestas, migración y base, incluida la columna); el WhatsApp ya no se precarga desde el teléfono de la cuenta (RF-1 a RF-4).
- ~~¿Cómo se consulta la configuración de tienda para notificaciones?~~ Mediante `GET /accounts/shop-specs/by-account/{accountId}`, lectura interna sin sesión de usuario consumida por `fes-notifications-api` (RF-62 a RF-67).
- ~~¿Qué queda fuera de este repositorio?~~ Pedidos, catálogo, envío de WhatsApp, ventas del panel y pantallas pertenecen a otros repositorios (ver Fuera de alcance); `account-api` sigue siendo dueño de direcciones, tienda y `shop_specs` (RF-72, RF-73).
- ~~¿Cómo se añade la persistencia?~~ Con una migración nueva, sin editar migraciones ya aplicadas (RF-68, RF-69).

## Dudas abiertas
Ninguna.
