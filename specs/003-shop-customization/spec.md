# Spec 003 — Personalización y logo de la tienda

## Contexto y objetivo
La tienda que este servicio ya posee por cuenta necesita una identidad visual propia: cinco colores de tema, un logo y la descripción que el vendedor ya guarda. En este corte el vendedor autenticado personaliza esos datos desde «Mi tienda», el servicio almacena la imagen del logo en un almacén de imágenes dedicado, la sirve públicamente y expone colores, descripción y logo en los contratos de tienda propia y de tienda pública. Así el storefront puede aplicar la apariencia de cada tienda cuando el visitante navega su catálogo o el detalle de uno de sus productos, sin que este servicio aplique temas ni calcule contraste. La tienda sigue siendo una sola por cuenta y solo se publican datos públicos.

## Usuarios / actores
- Vendedor: cuenta autenticada dueña de su tienda; en este corte no se distingue un rol de vendedor dentro de la cuenta.
- Consumidor de la tienda propia: el panel que muestra y guarda «Mi tienda» en nombre del vendedor.
- Visitante anónimo y consumidor de la tienda pública: el storefront que muestra la tienda del vendedor y descarga su logo.
- Este servicio, como único dueño de la tienda, de sus colores, de su descripción y de la imagen del logo.

## Historias de usuario
- H1: Como vendedor quiero elegir cinco colores de tema para mi tienda para que el catálogo y el detalle de mis productos reflejen mi identidad visual.
- H2: Como vendedor quiero subir un logo propio para que reemplace la marca por defecto en las páginas de mi tienda.
- H3: Como vendedor quiero quitar mi logo para volver a la marca por defecto.
- H4: Como vendedor quiero guardar colores, logo y descripción en una sola operación para mantener mi tienda al día sin pasos adicionales.
- H5: Como visitante anónimo quiero ver los colores, el logo y la descripción de la tienda del vendedor para reconocerla mientras navego su catálogo.
- H6: Como consumidor de los datos públicos quiero recibir los mismos campos visuales en la tienda propia y en la tienda pública para no manejar dos formas distintas.

## Requisitos funcionales (criterios de aceptación en EARS)
- RF-1: EL SISTEMA expondrá en la tienda propia y en la tienda pública el nombre, la descripción, los cinco colores de tema y el logo de la tienda, con los mismos campos visuales en ambos contratos.
- RF-2: EL SISTEMA expondrá la tienda propia de la cuenta autenticada en `GET /accounts/shop`.
- RF-3: EL SISTEMA expondrá la tienda pública de una cuenta en `GET /accounts/shops/{accountId}` sin requerir sesión activa.
- RF-4: EL SISTEMA devolverá los cinco colores por defecto cuando la tienda todavía no tenga colores guardados: `headerBackground` `#f8f6f3`, `headerBorder` `#3f3a35`, `primary` `#5b544e`, `accent` `#bd7228` y `componentBorder` `#d9d3cd`.
- RF-5: MIENTRAS la tienda no tenga logo, EL SISTEMA devolverá el logo como ausente en la tienda propia y en la tienda pública.
- RF-6: EL SISTEMA expondrá el guardado de la tienda propia en `PUT /accounts/shop` para una sesión activa, recibiendo el nombre, la descripción, los cinco colores de tema y un logo opcional.
- RF-7: CUANDO una cuenta autenticada guarde su tienda, EL SISTEMA aplicará el nombre, la descripción y los cinco colores recibidos a la tienda de esa cuenta, creándola si aún no existe y actualizándola si ya existe, sin crear una segunda tienda.
- RF-8: CUANDO una cuenta autenticada guarde su tienda con un archivo de logo válido y sin `removeLogo=true`, EL SISTEMA almacenará ese logo y lo asociará a la tienda (salida: tienda con logo vigente).
- RF-9: CUANDO una cuenta autenticada guarde su tienda con `removeLogo=true` y sin archivo de logo, EL SISTEMA eliminará el logo vigente (salida: tienda sin logo).
- RF-10: SI el guardado no incluye un archivo de logo ni `removeLogo=true`, ENTONCES EL SISTEMA conservará el logo vigente sin cambios.
- RF-11: CUANDO se guarde un logo sobre una tienda que ya tenía uno, EL SISTEMA reemplazará el logo anterior por el nuevo (salida: un solo logo vigente).
- RF-12: SI el nombre falta, está compuesto solo por espacios, o tras recortar los extremos tiene menos de 1 o más de 80 caracteres, ENTONCES EL SISTEMA rechazará la operación sin guardar cambios.
- RF-13: DONDE la tienda tenga descripción, EL SISTEMA aceptará hasta 1000 caracteres tras recortar los extremos, y guardará como ausente una descripción vacía o compuesta solo por espacios.
- RF-14: SI la descripción supera los 1000 caracteres tras recortar los extremos, ENTONCES EL SISTEMA rechazará la operación sin guardar cambios.
- RF-15: SI alguno de los cinco colores no es un código hexadecimal de seis dígitos con el prefijo `#`, ENTONCES EL SISTEMA rechazará la operación sin guardar cambios.
- RF-16: SI el archivo de logo no es PNG, JPG ni WebP, ENTONCES EL SISTEMA rechazará la operación sin guardar cambios.
- RF-17: SI se intenta guardar la tienda sin sesión activa, ENTONCES EL SISTEMA rechazará la operación sin crear ni modificar datos.
- RF-18: EL SISTEMA solo modificará la tienda de la cuenta autenticada, sin permitir modificar la tienda de otra cuenta.
- RF-19: EL SISTEMA expondrá la imagen del logo de una tienda en `GET /accounts/shops/{accountId}/image` con su tipo de contenido, sin requerir sesión activa.
- RF-20: SI la tienda consultada no tiene logo, ENTONCES EL SISTEMA responderá 404 en la consulta de la imagen del logo.
- RF-21: EL SISTEMA devolverá una URL absoluta del logo que apunte a la consulta de la imagen cuando la tienda tenga logo, y el logo como ausente cuando no lo tenga.
- RF-22: EL SISTEMA no almacenará ni expondrá colores de texto de contraste; solo los cinco colores de tema.
- RF-23: CUANDO una cuenta autenticada consulte su propia tienda y todavía no tenga una, EL SISTEMA informará explícitamente que la cuenta aún no tiene tienda, sin tratarlo como error del sistema.
- RF-24: CUANDO un visitante anónimo consulte la tienda de una cuenta que no creó tienda, EL SISTEMA informará explícitamente que esa cuenta no tiene tienda, sin tratarlo como error del sistema.
- RF-25: SI el identificador consultado en la tienda pública o en la imagen del logo no corresponde a ninguna cuenta, ENTONCES EL SISTEMA responderá que no existe.
- RF-26: EL SISTEMA no expondrá en la tienda pública el correo ni credenciales de la cuenta vendedora.
- RF-27: SI el tamaño del archivo de logo supera los 2 MB (2 097 152 bytes), ENTONCES EL SISTEMA rechazará el guardado sin guardar ningún cambio e informará el rechazo.
- RF-28: SI el guardado incluye a la vez un archivo de logo y `removeLogo=true`, ENTONCES EL SISTEMA rechazará el guardado sin alterar la tienda ni el logo vigente.

## Requisitos no funcionales
- Los mensajes visibles al vendedor estarán en español.
- Los cinco colores se aceptarán y devolverán en notación hexadecimal de seis dígitos con prefijo `#`.
- El logo admitirá imágenes PNG, JPG y WebP.
- El tamaño máximo del archivo de logo será de 2 MB (2 097 152 bytes).
- La consulta de la tienda pública y la consulta de la imagen del logo no requerirán sesión activa.
- La imagen del logo se servirá con su tipo de contenido y sin transformaciones.
- El logo se almacenará en un almacén de imágenes dedicado, separado de los datos de la cuenta.
- Solo existirá una tienda por cuenta.
- No se persistirán colores de texto ni se calculará contraste en este servicio.
- La descripción seguirá siendo opcional y el nombre obligatorio, con los límites de la tienda ya existente.
- El nombre de la tienda no necesita ser único entre vendedores.

## Casos límite
- Tienda recién creada sin colores guardados: se devuelven los cinco colores por defecto (RF-4).
- Tienda con colores guardados: se devuelven los colores guardados en lugar de los valores por defecto (RF-1, RF-7).
- Guardado con un archivo de logo válido y sin `removeLogo=true`: la tienda queda con ese logo vigente (RF-8).
- Guardado con `removeLogo=true` y sin archivo de logo: la tienda queda sin logo y la consulta de la imagen responde 404 (RF-9, RF-20).
- Guardado sin archivo de logo y sin `removeLogo=true`: se conserva el logo vigente (RF-10).
- Guardado con un logo nuevo sobre uno existente: se reemplaza el anterior y queda un solo logo vigente (RF-11).
- Guardado con un archivo de logo y `removeLogo=true` a la vez: se rechaza el guardado sin alterar la tienda ni el logo vigente (RF-28).
- Logo de tipo distinto de PNG, JPG o WebP: se rechaza el guardado (RF-16).
- Logo de exactamente 2 MB (2 097 152 bytes): se acepta (RF-27).
- Logo de 2 MB + 1 byte o mayor: se rechaza el guardado sin guardar cambios y se informa el rechazo (RF-27).
- Color con formato distinto de `#` seguido de seis dígitos hexadecimales: se rechaza el guardado (RF-15).
- Nombre ausente, compuesto solo por espacios o fuera del rango de 1 a 80 caracteres tras recortar: se rechaza el guardado (RF-12).
- Nombre de exactamente 1 carácter y de exactamente 80 caracteres tras recortar: se acepta (RF-12).
- Descripción de exactamente 1000 caracteres: se acepta (RF-13).
- Descripción de 1001 caracteres o más: se rechaza sin guardar cambios (RF-14).
- Descripción vacía o compuesta solo por espacios: se guarda como ausente (RF-13).
- Guardado sin sesión activa: se rechaza sin efectos (RF-17).
- Intento de modificar la tienda de otra cuenta: no se modifica (RF-18).
- Consulta de imagen de una tienda sin logo: 404 (RF-20).
- Consulta de imagen de un identificador que no corresponde a ninguna cuenta: se responde que no existe (RF-25).
- Consulta de la tienda propia sin tienda: se informa que aún no tiene tienda (RF-23).
- Consulta pública de una cuenta sin tienda: se informa que esa cuenta no tiene tienda (RF-24).
- Cuenta que consulta la tienda pública de otra cuenta con logo: se devuelven los colores, la descripción y la URL del logo de esa otra tienda (RF-1, RF-21).

## Fuera de alcance
- La UI de «Mi tienda» en el panel y su preview en vivo (pertenecen a panel-web).
- La aplicación del tema y del logo en el storefront y la elección de rutas donde se aplica (pertenecen a client-web).
- La sustitución de la marca por el logo en el storefront, que no afecta otras marcas de la plataforma (pertenece a client-web).
- El cálculo de contraste WCAG, los colores de texto derivados y la regla de contraste de la marca (pertenecen a panel-web y client-web).
- La descripción de la tienda al pie del catálogo y el detalle de producto dentro del contexto de tienda (pertenecen a client-web).
- El proxy del panel que reenvía el guardado multipart (pertenece a panel-api).
- La provisión del almacén de imágenes, sus credenciales, variables, backup/restore y documentación (pertenecen a infra).
- Cambios en catálogo, pedidos, pagos, analítica o notificaciones.
- Persistir o calcular colores de texto o de contraste.
- Transformar, redimensionar u optimizar la imagen del logo.
- Imágenes de producto.
- Más de una tienda por cuenta, eliminar la tienda, listar o buscar tiendas.
- Roles o distinciones de comprador y vendedor dentro de la cuenta.
- Editar el correo o el nombre de la persona desde la tienda.

## Criterios de finalización
- Todos los RF resueltos (sin marcadores de aclaración pendientes) tienen prueba automatizada en verde.
- Demostración manual: un vendedor autenticado guarda colores, logo y descripción; la tienda propia devuelve esos datos; un visitante anónimo consulta la tienda pública y recibe los mismos campos visuales; la consulta de la imagen devuelve los bytes con su tipo de contenido.
- Queda comprobado que una tienda sin personalización devuelve los cinco colores por defecto y el logo ausente.
- Queda comprobado que `removeLogo=true` elimina el logo y que después la consulta de la imagen responde 404.
- Queda comprobado que un logo de más de 2 MB se rechaza sin guardar cambios y con mensaje de rechazo.
- Queda comprobado que enviar a la vez un archivo de logo y `removeLogo=true` se rechaza sin alterar la tienda ni el logo vigente.
- Queda comprobado que solo el dueño puede modificar su tienda, que guardar sin sesión se rechaza y que la tienda pública y la imagen se consultan sin sesión.
- Queda comprobado que guardar dos veces no crea una segunda tienda y que no se exponen el correo ni credenciales en la tienda pública.

## Decisiones resueltas
- ~~¿dónde se almacena el archivo del logo?~~ Se almacena en un almacén de imágenes dedicado provisto por infra, separado de los datos de la cuenta (RF-8, RF-11).
- ~~¿qué reemplaza el logo en el storefront?~~ Solo la marca por defecto de las páginas de esa tienda; el resto de la plataforma conserva su aspecto (fuera de alcance de este repo, pertenece a client-web).
- ~~¿la tienda pública y la propia exponen los mismos campos visuales?~~ Sí; ambos contratos incluyen nombre, descripción, los cinco colores y el logo (RF-1).
- ~~¿la personalización cambia la relación cuenta-tienda?~~ No; la tienda sigue siendo una sola por cuenta (RF-7).
- ~~¿quién puede modificar la tienda?~~ Solo la cuenta dueña de esa tienda (RF-18).
- ~~¿qué tamaño máximo de archivo debe aceptar el logo y qué se responde si lo supera?~~ El máximo es 2 MB (2 097 152 bytes); un archivo mayor se rechaza, no se guarda ningún cambio y se informa el rechazo (RF-27).
- ~~¿qué debe ocurrir si el guardado incluye a la vez un archivo de logo y `removeLogo=true`?~~ Se rechaza el guardado sin alterar la tienda ni el logo vigente (RF-28).

## Dudas abiertas
Ninguna.
