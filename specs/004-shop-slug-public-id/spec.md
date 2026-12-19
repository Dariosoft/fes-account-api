# Spec 004 — Slug y public_id de tienda

## Contexto y objetivo
Cada tienda necesita una identidad pública legible y estable para construir su URL canónica `/shop/{slug}-{publicId}` sin exponer ni depender de un UUID. En este corte este servicio, como dueño de las tiendas, genera y conserva un `publicId` opaco de 4 caracteres base62 único y un `slug` legible derivado del nombre, editable por el vendedor y diferente por tienda aunque pueda repetirse entre tiendas. La URL canónica resuelve por `publicId`, de modo que cambiar el `slug` no rompe enlaces anteriores: la consulta devuelve siempre la tienda con su `slug` actual. Además se expone la búsqueda pública por `sellerAccountId` para el storefront global y se mantiene el contrato de imagen por cuenta. Las tiendas existentes se migran con su `slug` y su `publicId` para que sigan siendo consultables.

## Usuarios / actores
- Vendedor: cuenta autenticada dueña de su tienda; define el nombre y puede editar el `slug` de su tienda.
- Consumidor de la tienda propia: el panel que muestra y guarda «Mi tienda» en nombre del vendedor.
- Visitante anónimo y consumidor de la tienda pública: el storefront que resuelve una tienda por su enlace público o por el identificador de la cuenta vendedora.
- Este servicio, como único dueño del `slug` y del `publicId` de la tienda y de la migración de las tiendas existentes.

## Historias de usuario
- H1: Como vendedor quiero que mi tienda tenga un `slug` legible generado desde su nombre para compartir una URL reconocible.
- H2: Como vendedor quiero editar el `slug` de mi tienda para ajustarlo a mi marca sin que los enlaces ya compartidos dejen de funcionar.
- H3: Como visitante anónimo quiero abrir un enlace de tienda aunque el `slug` haya cambiado para llegar igualmente a la tienda correcta.
- H4: Como consumidor del storefront quiero obtener los datos públicos de una tienda tanto por su enlace público como por el identificador de la cuenta vendedora.
- H5: Como responsable del servicio quiero que cada tienda tenga un `publicId` de 4 caracteres único e inmutable para identificar enlaces de forma estable.
- H6: Como responsable del servicio quiero que las tiendas ya existentes reciban `slug` y `publicId` para no perder las tiendas creadas antes de este corte.

## Requisitos funcionales (criterios de aceptación en EARS)
- RF-1: EL SISTEMA asignará a cada tienda un `publicId` de exactamente 4 caracteres base62 (`A-Z`, `a-z`, `0-9`) único globalmente.
- RF-2: CUANDO se cree una tienda, EL SISTEMA generará su `publicId` y reintentará la generación si colisiona con uno ya existente hasta obtener uno libre.
- RF-3: CUANDO se cree una tienda, EL SISTEMA ignorará cualquier `publicId` provisto por el cliente y generará uno propio.
- RF-4: EL SISTEMA conservará el `publicId` de una tienda inmutable después de su creación.
- RF-5: CUANDO se actualice una tienda con `publicId` omitido o igual al vigente, EL SISTEMA conservará el `publicId` vigente.
- RF-6: SI en la actualización de una tienda se envía un `publicId` distinto del vigente, ENTONCES EL SISTEMA rechazará la operación sin guardar cambios.
- RF-7: CUANDO se guarde una tienda sin `slug`, EL SISTEMA generará el `slug` a partir del nombre eliminando acentos, pasando a minúsculas y usando kebab-case con minúsculas ASCII, dígitos y guiones simples.
- RF-8: CUANDO se guarde una tienda con un `slug` válido, EL SISTEMA aceptará ese `slug` como el `slug` vigente de la tienda.
- RF-9: CUANDO una cuenta autenticada guarde su tienda con un `slug` válido distinto del vigente, EL SISTEMA actualizará el `slug` de esa tienda sin alterar su `publicId`.
- RF-10: SI el `slug` recibido no mide entre 1 y 80 caracteres o contiene caracteres distintos de minúsculas ASCII, dígitos y guiones simples, ENTONCES EL SISTEMA rechazará la operación sin guardar cambios.
- RF-11: SI el `slug` recibido comienza o termina con guion o contiene guiones consecutivos, ENTONCES EL SISTEMA rechazará la operación sin guardar cambios.
- RF-12: SI el `slug` recibido pertenece a la lista de slugs reservados, ENTONCES EL SISTEMA rechazará la operación sin guardar cambios.
- RF-13: SI la normalización del nombre no produce caracteres válidos o produce un slug reservado, ENTONCES EL SISTEMA usará `shop-<publicId en minúsculas>` como `slug` autogenerado.
- RF-14: SI el `slug` normalizado desde el nombre supera los 80 caracteres, ENTONCES EL SISTEMA lo recortará a 80 caracteres eliminando un guion final si lo hubiera.
- RF-15: EL SISTEMA permitirá que dos tiendas distintas tengan el mismo `slug` sin rechazar el guardado.
- RF-16: EL SISTEMA expondrá en `GET /accounts/shop` la tienda propia de la cuenta autenticada con `slug`, `publicId`, nombre, descripción, tema y logo.
- RF-17: EL SISTEMA expondrá en `PUT /accounts/shop` el guardado multipart de la tienda propia aceptando `slug` y `publicId` además de los campos existentes y devolviendo la tienda con `slug` y `publicId`.
- RF-18: SI se intenta guardar o consultar la tienda propia sin sesión activa, ENTONCES EL SISTEMA rechazará la operación sin crear ni modificar datos.
- RF-19: EL SISTEMA solo permitirá modificar el `slug` de la tienda de la cuenta autenticada, sin permitir modificar la tienda de otra cuenta.
- RF-20: CUANDO un visitante anónimo consulte `GET /accounts/shops/{shopSlug}` con un identificador cuyo `publicId` (últimos 4 caracteres) corresponde a una tienda, EL SISTEMA devolverá los datos públicos de esa tienda con su `slug` actual, ignorando el slug recibido.
- RF-21: SI el identificador consultado en `GET /accounts/shops/{shopSlug}` tiene formato UUID, ENTONCES EL SISTEMA responderá 404.
- RF-22: SI el identificador consultado en `GET /accounts/shops/{shopSlug}` tiene menos de 4 caracteres, sus últimos 4 caracteres no son base62 o su `publicId` no corresponde a ninguna tienda, ENTONCES EL SISTEMA responderá 404.
- RF-23: CUANDO cambie el `slug` de una tienda, EL SISTEMA seguirá resolviendo por su `publicId` los enlaces anteriores con el `slug` anterior y devolverá el `slug` actual de la tienda.
- RF-24: CUANDO un visitante anónimo consulte `GET /accounts/shops/by-account/{sellerAccountId}` de una cuenta con tienda, EL SISTEMA devolverá los datos públicos de esa tienda.
- RF-25: SI la consulta `GET /accounts/shops/by-account/{sellerAccountId}` recibe un identificador que no corresponde a ninguna cuenta, ENTONCES EL SISTEMA responderá 404.
- RF-26: SI la consulta `GET /accounts/shops/by-account/{sellerAccountId}` corresponde a una cuenta sin tienda, ENTONCES EL SISTEMA informará explícitamente que esa cuenta no tiene tienda con respuesta 404.
- RF-27: EL SISTEMA incluirá en la respuesta pública de la tienda `sellerAccountId`, `slug`, `publicId`, `name`, `description`, `theme` y `logoUrl`.
- RF-28: EL SISTEMA no expondrá en la respuesta pública el correo ni credenciales de la cuenta vendedora.
- RF-29: EL SISTEMA conservará sin cambios el contrato de `GET /accounts/shops/{sellerAccountId}/image` resuelto por el UUID de la cuenta.
- RF-30: CUANDO se despliegue este corte, EL SISTEMA asignará `publicId` único de 4 caracteres base62 a todas las tiendas existentes.
- RF-31: CUANDO se despliegue este corte, EL SISTEMA asignará a todas las tiendas existentes un `slug` generado desde su nombre con las mismas reglas de normalización y reservados que las tiendas nuevas.
- RF-32: SI se consulta `GET /accounts/shops/{shopSlug}` con el UUID de una tienda como identificador, ENTONCES EL SISTEMA responderá 404 y el enlace basado en UUID dejará de funcionar.
- RF-33: EL SISTEMA mantendrá las validaciones existentes del guardado de tienda sobre nombre, descripción, tema, logo y sesión sin cambios.

## Requisitos no funcionales
- Los mensajes visibles al vendedor estarán en español.
- El `publicId` será exactamente de 4 caracteres del alfabeto base62 y único en toda la base de tiendas.
- El `slug` admitirá entre 1 y 80 caracteres con el patrón de minúsculas ASCII, dígitos y guiones simples.
- La lista de slugs reservados será: `admin`, `api`, `accounts`, `account`, `session`, `login`, `logout`, `shop`, `shops`, `by-account`, `image`, `panel`, `storefront`, `seller`, `catalog`, `products`, `orders`, `cart`, `checkout`, `search`.
- La consulta pública por `shopSlug`, la consulta pública por `sellerAccountId` y la consulta de imagen no requerirán sesión activa.
- La tienda seguirá siendo una sola por cuenta y el `publicId` no cambiará tras la creación.
- Los enlaces públicos se resolverán por los últimos 4 caracteres del segmento `{shopSlug}`, que corresponden al `publicId`.
- Solo existirá un `publicId` por tienda y ninguna otra tienda compartirá ese valor.
- El nombre de la tienda no necesita ser único y el `slug` tampoco.

## Casos límite
- Creación de tienda sin `slug`: se autogenera desde el nombre y se guarda con el `publicId` asignado (RF-7, RF-1).
- Creación con nombre `Café & Pan`: el slug autogenerado es `cafe-pan` (RF-7).
- Creación con nombre compuesto solo por símbolos o cuyo slug normalizado queda vacío: el slug es `shop-<publicId en minúsculas>` (RF-13).
- Nombre cuyo slug normalizado es un slug reservado: el slug es `shop-<publicId en minúsculas>` (RF-12, RF-13).
- Nombre cuyo slug normalizado supera 80 caracteres: se recorta a 80 y se elimina un guion final (RF-14).
- Slug con mayúsculas, acentos, espacios, guiones al inicio o al final o guiones consecutivos en el guardado: se rechaza sin guardar cambios (RF-10, RF-11).
- Slug de exactamente 1 carácter y de exactamente 80 caracteres válidos: se acepta; 81 caracteres o vacío: se rechaza (RF-10).
- Slug reservado enviado en el guardado: se rechaza sin guardar cambios (RF-12).
- Dos tiendas con el mismo slug y distinto `publicId`: ambas se guardan y se resuelven sin ambigüedad por su `publicId` (RF-15, RF-20).
- Colisión al generar el `publicId`: se reintenta hasta obtener uno libre (RF-2).
- Intento de cambiar `publicId` en una actualización: se rechaza sin guardar cambios (RF-6).
- `publicId` omitido o igual al vigente en una actualización: se conserva el vigente (RF-5).
- Consulta `GET /accounts/shops/{slug-viejo}-{publicId}` después de cambiar el slug: devuelve la tienda con el slug actual (RF-20, RF-23).
- Consulta `GET /accounts/shops/{publicId}` sin slug delante: se resuelve por los últimos 4 caracteres y devuelve la tienda (RF-20).
- Consulta `GET /accounts/shops/{uuid}`: responde 404 y el enlace basado en UUID deja de funcionar (RF-21, RF-32).
- Consulta `GET /accounts/shops/{shopSlug}` con identificador de menos de 4 caracteres, con últimos 4 caracteres no base62 o con `publicId` inexistente: responde 404 (RF-22).
- Consulta `GET /accounts/shops/by-account/{sellerAccountId}` de cuenta con tienda: devuelve los datos públicos con `sellerAccountId`, `slug`, `publicId`, nombre, descripción, tema y logo (RF-24, RF-27).
- Consulta `GET /accounts/shops/by-account/{sellerAccountId}` de cuenta inexistente: responde 404 (RF-25).
- Consulta `GET /accounts/shops/by-account/{sellerAccountId}` de cuenta sin tienda: responde 404 con mensaje explícito de ausencia de tienda (RF-26).
- Guardado de tienda sin sesión: se rechaza sin efectos (RF-18).
- Intento de modificar la tienda de otra cuenta: no se modifica (RF-19).
- Consulta de `GET /accounts/shops/{sellerAccountId}/image` con tienda sin logo: se mantiene el 404 existente (RF-29).
- Despliegue con tiendas existentes: todas reciben `publicId` único y `slug` generado desde su nombre (RF-30, RF-31).
- Tienda pública consultada: no expone correo ni credenciales (RF-28).

## Fuera de alcance
- Slugs y `public_id` de productos (pertenecen a `fes-catalog-api`).
- El formulario y la UI del panel para editar la tienda (pertenecen a `fes-panel-web`).
- Las rutas, URLs canónicas, redirecciones al slug actual y manejo del storefront (pertenecen a `fes-client-web`).
- El proxy del panel que reenvía el guardado multipart (pertenece a `fes-panel-api`).
- Cambiar la ruta o el contrato de `GET /accounts/shops/{sellerAccountId}/image`.
- Mantener compatibilidad con enlaces basados en UUID de la tienda.
- Agregar roles o distinciones de comprador y vendedor dentro de la cuenta.
- Buscar, listar o filtrar tiendas por slug.
- Más de una tienda por cuenta, eliminar la tienda o reasignar su dueño.
- Cambios en el formato, validaciones o almacenamiento del logo y del tema.
- Cambios en catálogo, pedidos, pagos, analítica o notificaciones.
- Cambios en `/accounts/session`, login, logout o cookies.

## Criterios de finalización
- Todos los RF tienen prueba automatizada en verde.
- Demostración manual: una cuenta autenticada crea su tienda, recibe `slug` autogenerado y `publicId` de 4 caracteres base62; un visitante anónimo consulta la tienda por `/{slug}-{publicId}` y por `by-account/{sellerAccountId}` y obtiene los datos públicos; el vendedor cambia el slug y el enlace anterior sigue resolviendo y devolviendo el slug actual.
- Queda comprobado que `GET /accounts/shops/{uuid}` responde 404 y que la imagen por `sellerAccountId` sigue funcionando.
- Queda comprobado que un `publicId` provisto por el cliente se ignora al crear, que no se puede cambiar en una actualización y que las colisiones se reintentan.
- Queda comprobado que los slugs inválidos o reservados se rechazan sin guardar cambios y que dos tiendas pueden compartir slug con distinto `publicId`.
- Queda comprobado que las tiendas existentes reciben `publicId` y `slug` tras la migración y que no se pierden consultas públicas.
- Queda comprobado que el guardado sin sesión se rechaza, que solo el dueño modifica su tienda y que la respuesta pública no expone correo ni credenciales.

## Decisiones resueltas
- ~~¿quién es dueño de `shops.slug` y `shops.public_id`?~~ `fes-account-api`; la migración y el backfill de tiendas existentes viven en este servicio (RF-30, RF-31).
- ~~¿cómo se identifica la URL pública de la tienda?~~ La URL canónica es `/shop/{slug}-{publicId}`; `GET /accounts/shops/{shopSlug}` resuelve por los últimos 4 caracteres (`publicId`), ignora el slug recibido y devuelve el slug actual (RF-20, RF-23).
- ~~¿el slug debe ser único?~~ No; el `publicId` es el que diferencia a las tiendas y es único global (RF-1, RF-15).
- ~~¿cambiar el slug rompe enlaces anteriores?~~ No; el enlace anterior conserva el `publicId` y sigue resolviendo (RF-23).
- ~~¿qué ocurre con el identificador UUID de tienda?~~ Un identificador con formato UUID responde 404 y los enlaces basados en UUID dejan de funcionar (RF-21, RF-32).
- ~~¿cómo se genera el `publicId`?~~ 4 caracteres base62, único global, generado al crear la tienda con reintento ante colisión e inmutable después (RF-1 a RF-6).
- ~~¿qué ocurre si no se envía slug al guardar?~~ Se autogenera desde el nombre con normalización sin acentos, minúsculas y kebab-case (RF-7).
- ~~¿qué datos devuelve la respuesta pública?~~ `sellerAccountId`, `slug`, `publicId`, `name`, `description`, `theme` y `logoUrl` (RF-27).
- ~~¿cambia la consulta de imagen de la tienda?~~ No; `/accounts/shops/{sellerAccountId}/image` conserva su contrato por UUID (RF-29).
- ~~¿quién implementa el formulario del panel, las rutas del storefront y el proxy del panel?~~ Fuera de este repo: `panel-web`, `client-web` y `panel-api` respectivamente.
- ~~¿qué longitud y formato tiene el slug?~~ Entre 1 y 80 caracteres, minúsculas ASCII, dígitos y guiones simples, sin guiones al inicio, al final ni consecutivos (RF-10, RF-11).
- ~~¿qué ocurre si el slug autogenerado queda vacío o es reservado?~~ Se usa `shop-<publicId en minúsculas>` (RF-13).
- ~~¿cómo se comporta un `publicId` enviado en el guardado?~~ Al crear se ignora y se genera uno propio; al actualizar se conserva el vigente y se rechaza si se intenta cambiarlo (RF-3, RF-5, RF-6).

## Dudas abiertas
Ninguna.
