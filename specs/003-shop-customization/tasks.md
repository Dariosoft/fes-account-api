# Tasks 003 — Personalización y logo de la tienda

Implementación paso a paso de `spec.md` / `plan.md` para `account-api`. Cada tarea está pensada para 20–30 minutos, en orden de dependencia. No implementar fuera de este orden. Ninguna tarea modifica CORS, `ApiPathConfig`, `V1`, `V2` ni `V3`. El límite de logo es 2 MB (2 097 152 bytes) y la combinación de archivo con `removeLogo=true` se rechaza sin efectos.

## Persistencia y configuración

- [x] **T1. Dependencia MinIO y configuración de almacenamiento**
  Cubre: **RF-8**, **RF-19**.
  Agregar `io.minio:minio` 8.6.0 a `pom.xml`; crear `config/StorageProperties` (`fes.storage`: `endpoint`, `bucket`, `access-key`, `secret-key`, no vacíos) y `config/StorageConfig` con el bean `MinioClient`; añadir `fes.storage.*` en `application.yaml` con las variables `S3_ENDPOINT`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`.
  **Done when:** el contexto de test arranca con valores ficticios de `fes.storage.*` y un `MinioClient` se construye sin conexión real.

- [x] **T2. Configuración multipart de 2 MB**
  Cubre: **RF-27**.
  Añadir `spring.servlet.multipart.max-file-size: 2MB` y `spring.servlet.multipart.max-request-size: 10MB` en `application.yaml`; reflejar el límite de archivo en la configuración de test.
  **Done when:** una prueba de contexto confirma los valores `2MB`/`10MB` y un `MultipartFile` de 2 MB + 1 byte no llega al servicio.

- [x] **T3. Migración Flyway V4 de personalización**
  Cubre: **RF-1**, **RF-4**, **RF-8**, **RF-11**.
  Crear `src/main/resources/db/migration/V4__add_shop_customization.sql` con `header_background`, `header_border`, `primary_color`, `accent_color`, `component_border` (`VARCHAR(7)`) y `logo_object_key` (`VARCHAR(255)`), todas nullable. No editar `V1`–`V3`.
  **Done when:** `ddl-auto: validate` y Testcontainers aplican `V1`–`V4`, y el esquema contiene las seis columnas nuevas nullable.

## Dominio y DTOs

- [x] **T4. Entidad `Shop`: colores, defaults y logo**
  Cubre: **RF-1**, **RF-4**, **RF-5**, **RF-8**, **RF-9**, **RF-10**, **RF-11**, **RF-22**.
  Agregar a `model/Shop` los cinco colores y `logoObjectKey` nullable; constantes de patrón hex y valores por defecto (`#f8f6f3`, `#3f3a35`, `#5b544e`, `#bd7228`, `#d9d3cd`); métodos `assignLogo`, `clearLogo`, `hasLogo`; aplicar colores en `open`/`updateDetails`. Sin campos de contraste.
  **Done when:** `ShopTest` cubre defaults cuando están en `NULL`, valores guardados que prevalecen, `assignLogo`/`clearLogo`/`hasLogo` y nombre/descripción con sus límites actuales.

- [x] **T5. `ShopThemeDetails` y `ShopDetails` extendido**
  Cubre: **RF-1**, **RF-4**, **RF-6**, **RF-15**, **RF-22**.
  Crear `model/dto/in/ShopThemeDetails` con los cinco colores y `from(ShopRequest)`; extender `ShopDetails` con `theme`, `logo` y `removeLogo`, recortando textos y colores.
  **Done when:** test unitario confirma el mapeo de los cinco colores, el recorte de textos y que no se agregan colores de texto/contraste.

- [x] **T6. `ShopRequest` multipart y `ShopResponse` extendido**
  Cubre: **RF-5**, **RF-6**, **RF-15**, **RF-21**, **RF-22**.
  Cambiar `ShopRequest` a record multipart con `name`, `description`, cinco colores, `MultipartFile logo` y `Boolean removeLogo`; constructor compacto con `strip()`; Bean Validation en español (`@NotBlank`/`@Size` y `@Pattern` hex). Extender `ShopResponse` con los cinco colores y `logoUrl`, sin `@JsonInclude(NON_NULL)`.
  **Done when:** `ShopDtoTest` confirma normalización, patrón hex aceptado/rechazado y `{"description":null,"logoUrl":null}` serializado.

- [x] **T7. `ShopImageContentDetails` y `UrlUtils`**
  Cubre: **RF-19**, **RF-21**.
  Crear `model/dto/in/ShopImageContentDetails` (`Resource`, `contentType`) con `from(InputStream, String)`; crear `util/UrlUtils` para unir base y ruta sin dobles barras.
  **Done when:** test unitario de `UrlUtils` cubre base con y sin barra final y `ShopImageContentDetails.from` devuelve recurso y tipo.

## Errores y almacén

- [x] **T8. Excepciones de logo, conflicto y almacén**
  Cubre: **RF-16**, **RF-20**, **RF-27**, **RF-28**.
  Agregar `ShopNotFoundException.logoMissing()` (`LOGO_NOT_FOUND`); crear `InvalidShopImageException` (tipo o tamaño inválido), `InvalidShopRequestException` (archivo + `removeLogo`) y `StorageUnavailableException`.
  **Done when:** tests unitarios confirman los códigos y mensajes en español de cada excepción.

- [x] **T9. Handlers de error para logo y almacén**
  Cubre: **RF-16**, **RF-20**, **RF-27**, **RF-28**.
  Extender `GlobalExceptionHandler` con `400 VALIDATION_ERROR` para `InvalidShopImageException` y `InvalidShopRequestException`, `400 VALIDATION_ERROR` para `MaxUploadSizeExceededException` ("El logo no puede superar los 2 MB.") y `503 STORAGE_UNAVAILABLE` para `StorageUnavailableException`; conservar los handlers actuales.
  **Done when:** test de slice confirma `400` con mensaje en español para tipo/tamaño/conflicto y `503` para almacén, sin alterar los `401`/`404`/`400` existentes.

- [x] **T10. Contrato `ImageStorage` y `StoredImage`**
  Cubre: **RF-8**, **RF-19**.
  Crear `client/storage/ImageStorage` con `store(UUID shopId, MultipartFile file)`, `load(String objectKey)` y `delete(String objectKey)`; crear `StoredImage` (`objectKey`, `contentType`).
  **Done when:** el contrato compila y un doble de prueba permite simular guardar, leer y eliminar sin acoplarse a MinIO.

- [x] **T11. `MinioImageStorage` con clave determinista**
  Cubre: **RF-8**, **RF-11**, **RF-19**.
  Implementar `store` (`PutObjectArgs`, `contentType`, clave `shops/{shopId}/logo`), `load` (`statObject` + `getObject`) y `delete`; traducir fallos a `StorageUnavailableException`; el borrado es best-effort.
  **Done when:** `MinioImageStorageTest` verifica la clave determinista, el `contentType`, la lectura del stream, el borrado y el `503` ante fallo del SDK.

## Servicio

- [x] **T12. `ShopService`: dependencias y lectura propia**
  Cubre: **RF-2**, **RF-5**, **RF-21**, **RF-23**.
  Inyectar `ImageStorage` y `AuthProperties` en `ShopService`; extender `readOwnShop` para devolver colores, `logoUrl` y logo ausente; sin sesión → `401`; sin tienda → mensaje propio.
  **Done when:** `ShopServiceTest` cubre con tienda, sin tienda, sin sesión y `logoUrl` `null`/absoluta.

- [x] **T13. `ShopService`: upsert con nombre, descripción y colores**
  Cubre: **RF-6**, **RF-7**, **RF-12**, **RF-13**, **RF-14**, **RF-15**, **RF-17**, **RF-18**.
  Extender `saveOwnShop` para aplicar nombre, descripción y los cinco colores; crear si no existe y actualizar si existe, sin segunda tienda; la cuenta sale solo de la sesión.
  **Done when:** `ShopServiceTest` confirma primer guardado, segundo guardado sobre la misma tienda, validaciones de nombre/descripción/color y que la cuenta B no modifica la tienda de A.

- [x] **T14. `ShopService`: validación previa del logo**
  Cubre: **RF-16**, **RF-27**, **RF-28**.
  Antes de leer o escribir la tienda y antes de tocar `ImageStorage`, rechazar archivo de logo no vacío junto con `removeLogo=true` (`InvalidShopRequestException`) y archivo con tipo no admitido o tamaño mayor a 2 MB (`InvalidShopImageException`). Un `part` vacío cuenta como ausencia de archivo.
  **Done when:** `ShopServiceTest` confirma `400` sin invocar `ShopRepository.save`, `ImageStorage.store` ni `ImageStorage.delete`, para tipo inválido, tamaño de 2 MB + 1 byte y combinación archivo + `removeLogo`.

- [x] **T15. `ShopService`: guardar, reemplazar, quitar y conservar logo**
  Cubre: **RF-8**, **RF-9**, **RF-10**, **RF-11**.
  Implementar las ramas de logo después de la validación: archivo válido → `store` + `assignLogo`; `removeLogo=true` sin archivo → `clearLogo` + `delete` best-effort; sin archivo ni `removeLogo` → conservar; reemplazo sobreescribe la misma clave y deja un solo logo.
  **Done when:** `ShopServiceTest` cubre las cuatro ramas y confirma un solo `logoObjectKey` tras un reemplazo.

- [x] **T16. `ShopService`: lectura pública con campos visuales**
  Cubre: **RF-1**, **RF-3**, **RF-24**, **RF-25**, **RF-26**.
  Extender `readPublicShop` para devolver los mismos campos visuales que la tienda propia; distinguir cuenta inexistente (`ACCOUNT_NOT_FOUND`) de cuenta sin tienda (`SHOP_NOT_FOUND`); no exponer correo ni credenciales.
  **Done when:** `ShopServiceTest` confirma igualdad de campos visuales, los dos `404` diferenciados y ausencia de datos privados.

- [x] **T17. `ShopService`: lectura de la imagen del logo**
  Cubre: **RF-19**, **RF-20**, **RF-25**.
  Implementar `readShopImage(accountId)`: cuenta inexistente → `ACCOUNT_NOT_FOUND`; sin tienda o sin logo → `LOGO_NOT_FOUND`; con logo → `ImageStorage.load` y devolver bytes + `contentType` sin transformar.
  **Done when:** `ShopServiceTest` cubre `200` con tipo, `404` sin logo y `404` de cuenta inexistente.

- [x] **T18. `ShopService`: URL absoluta del logo**
  Cubre: **RF-21**.
  Construir `logoUrl` con `{publicApiBaseUrl}/accounts/shops/{accountId}/image` usando `UrlUtils`; `null` cuando no hay logo.
  **Done when:** `ShopServiceTest` cubre base con y sin barra final y `null` sin logo.

## Controladores

- [x] **T19. `ShopController`: PUT multipart**
  Cubre: **RF-6**, **RF-7**.
  Cambiar `PUT /shop` a `consumes = MULTIPART_FORM_DATA_VALUE` con `@Valid @ModelAttribute ShopRequest` y `@CookieValue`; mapear a `ShopDetails` y delegar en `ShopService`. `GET /shop` se conserva.
  **Done when:** `ShopControllerTest` confirma `200` con multipart válido, `401` sin cookie y `400` de Bean Validation sin invocar el guardado.

- [x] **T20. `PublicShopController`: GET imagen del logo**
  Cubre: **RF-19**, **RF-20**, **RF-25**.
  Agregar `GET /shops/{accountId}/image` que devuelve `ResponseEntity<Resource>` con el `Content-Type` del almacén y sin transformar los bytes; conservar `GET /shops/{accountId}`.
  **Done when:** `ShopControllerTest` confirma `200` con `Content-Type`, `404` sin logo y `404` de cuenta inexistente, sin sesión.

## Pruebas y cierre

- [x] **T21. Pruebas web de validaciones y errores de logo**
  Cubre: **RF-12**, **RF-13**, **RF-14**, **RF-15**, **RF-16**, **RF-27**, **RF-28**.
  Ampliar `ShopControllerTest` para nombre/descripción/color inválidos, tipo inválido, archivo de más de 2 MB y archivo + `removeLogo=true`; en todos los rechazos verificar `400` y que no se modifica la tienda ni el logo vigente.
  **Done when:** cada caso devuelve `400 VALIDATION_ERROR` con mensaje en español y el estado persistido/almacenado queda intacto.

- [x] **T22. Pruebas de aceptación end-to-end**
  Cubre: **RF-1** … **RF-28**.
  Ampliar `AccountShopAcceptanceTest`: guardar colores y logo, doble guardado sin segunda tienda, consulta pública anónima con los mismos campos y sin `email`, descarga de imagen, `removeLogo=true` → `logoUrl: null` e imagen `404`, logo de más de 2 MB → `400` sin cambios, archivo + `removeLogo` → `400` sin cambios, `401` sin cookie y cuenta B sin alterar A.
  **Done when:** la aceptación pasa y demuestra todos los criterios de finalización de la spec.

- [x] **T23. No regresión, verificación y trazabilidad**
  Cubre: **RF-1** … **RF-28**.
  Verificar que `GET /accounts/session`, `POST /accounts/logout`, `GET /accounts/shops/{accountId}` y CORS `GET` siguen funcionando; ejecutar `./mvnw verify` (Checkstyle + tests + JaCoCo) y revisar que cada RF tenga prueba en verde según el plan.
  **Done when:** `./mvnw verify` pasa, la cobertura de líneas es ≥ 80 % y la tabla de trazabilidad RF → prueba queda completa sin RF abiertos.
