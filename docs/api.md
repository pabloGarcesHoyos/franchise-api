# Referencia de la API

[Volver al README](../README.md)

Detalle de los endpoints, los errores y las reglas que aplica la API. La especificación OpenAPI está en `/v3/api-docs` y Swagger UI en `/swagger-ui/index.html`.

## Endpoints

| Método | Ruta | Descripción | Éxito |
|---|---|---|---|
| POST | `/api/franchises` | Crea una franquicia | 201 |
| PATCH | `/api/franchises/{franchiseId}/name` | Renombra una franquicia | 200 |
| POST | `/api/franchises/{franchiseId}/branches` | Agrega una sucursal a una franquicia | 201 |
| PATCH | `/api/branches/{branchId}/name` | Renombra una sucursal | 200 |
| POST | `/api/branches/{branchId}/products` | Agrega un producto a una sucursal | 201 |
| DELETE | `/api/branches/{branchId}/products/{productId}` | Elimina un producto de una sucursal | 204 |
| PATCH | `/api/products/{productId}/stock` | Actualiza el stock de un producto | 200 |
| PATCH | `/api/products/{productId}/name` | Renombra un producto | 200 |
| GET | `/api/franchises/{franchiseId}/top-stock-products` | Producto con más stock de cada sucursal de la franquicia | 200 |

Los PATCH responden con el recurso actualizado y el DELETE responde sin cuerpo.

### Ejemplos

Los ejemplos usan variables de shell para encadenar los identificadores. Con la API local:

```bash
API=http://localhost:8080
```

Crear una franquicia:

```bash
curl -s -X POST "$API/api/franchises" \
  -H 'Content-Type: application/json' \
  -d '{"name": "Pizza Place"}'
```

```json
{"id":"6af7a0b1c2d3e4f5a6b7c8d9","name":"Pizza Place"}
```

Renombrar la franquicia:

```bash
FRANCHISE_ID=6af7a0b1c2d3e4f5a6b7c8d9

curl -s -X PATCH "$API/api/franchises/$FRANCHISE_ID/name" \
  -H 'Content-Type: application/json' \
  -d '{"name": "Pizza Palace"}'
```

```json
{"id":"6af7a0b1c2d3e4f5a6b7c8d9","name":"Pizza Palace"}
```

Agregar una sucursal:

```bash
curl -s -X POST "$API/api/franchises/$FRANCHISE_ID/branches" \
  -H 'Content-Type: application/json' \
  -d '{"name": "Airport"}'
```

```json
{"id":"6af7a0b1c2d3e4f5a6b7c8da","franchiseId":"6af7a0b1c2d3e4f5a6b7c8d9","name":"Airport"}
```

Renombrar la sucursal:

```bash
BRANCH_ID=6af7a0b1c2d3e4f5a6b7c8da

curl -s -X PATCH "$API/api/branches/$BRANCH_ID/name" \
  -H 'Content-Type: application/json' \
  -d '{"name": "Airport Terminal 1"}'
```

```json
{"id":"6af7a0b1c2d3e4f5a6b7c8da","franchiseId":"6af7a0b1c2d3e4f5a6b7c8d9","name":"Airport Terminal 1"}
```

Agregar un producto:

```bash
curl -s -X POST "$API/api/branches/$BRANCH_ID/products" \
  -H 'Content-Type: application/json' \
  -d '{"name": "Pepperoni", "stock": 15}'
```

```json
{"id":"6af7a0b1c2d3e4f5a6b7c8db","branchId":"6af7a0b1c2d3e4f5a6b7c8da","name":"Pepperoni","stock":15}
```

Actualizar el stock:

```bash
PRODUCT_ID=6af7a0b1c2d3e4f5a6b7c8db

curl -s -X PATCH "$API/api/products/$PRODUCT_ID/stock" \
  -H 'Content-Type: application/json' \
  -d '{"stock": 35}'
```

```json
{"id":"6af7a0b1c2d3e4f5a6b7c8db","branchId":"6af7a0b1c2d3e4f5a6b7c8da","name":"Pepperoni","stock":35}
```

Renombrar el producto:

```bash
curl -s -X PATCH "$API/api/products/$PRODUCT_ID/name" \
  -H 'Content-Type: application/json' \
  -d '{"name": "Pepperoni Large"}'
```

```json
{"id":"6af7a0b1c2d3e4f5a6b7c8db","branchId":"6af7a0b1c2d3e4f5a6b7c8da","name":"Pepperoni Large","stock":35}
```

Consultar el producto con más stock de cada sucursal:

```bash
curl -s "$API/api/franchises/$FRANCHISE_ID/top-stock-products"
```

```json
[{"branchId":"6af7a0b1c2d3e4f5a6b7c8da","branchName":"Airport Terminal 1","productId":"6af7a0b1c2d3e4f5a6b7c8db","productName":"Pepperoni Large","stock":35}]
```

Eliminar el producto (responde 204 sin cuerpo):

```bash
curl -s -o /dev/null -w '%{http_code}\n' -X DELETE "$API/api/branches/$BRANCH_ID/products/$PRODUCT_ID"
```

```
204
```

Los identificadores de los ejemplos son ilustrativos; MongoDB genera uno distinto en cada creación.

## Errores

Todos los errores que genera la aplicación responden con el mismo cuerpo:

```json
{"code":"FRANCHISE_NOT_FOUND","message":"Franchise not found"}
```

| HTTP | code | Cuándo |
|---|---|---|
| 400 | `INVALID_NAME` | Nombre ausente, nulo, vacío o compuesto solo por espacios o caracteres invisibles |
| 400 | `NAME_TOO_LONG` | Nombre de más de 100 caracteres después de recortarlo |
| 400 | `INVALID_STOCK` | Stock ausente, nulo o negativo |
| 400 | `INVALID_REQUEST` | Cuerpo vacío, JSON mal formado, nombre que no es un texto JSON (`123`, `true`) o stock que no es un entero JSON (`1.5`, `"10"`, `true`) |
| 404 | `FRANCHISE_NOT_FOUND` | La franquicia no existe |
| 404 | `BRANCH_NOT_FOUND` | La sucursal no existe |
| 404 | `PRODUCT_NOT_FOUND` | El producto no existe o no pertenece a la sucursal indicada |
| 409 | `FRANCHISE_NAME_ALREADY_EXISTS` | Ya existe una franquicia con ese nombre |
| 409 | `BRANCH_NAME_ALREADY_EXISTS` | Ya existe una sucursal con ese nombre en la franquicia |
| 409 | `PRODUCT_NAME_ALREADY_EXISTS` | Ya existe un producto con ese nombre en la sucursal |
| 404 | `NOT_FOUND` | Ruta inexistente, o método no definido para la ruta (incluidos `HEAD` y `OPTIONS`) |
| 413 | `PAYLOAD_TOO_LARGE` | Cuerpo de más de 256 KB, el límite del decodificador de WebFlux |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | `Content-Type` distinto de JSON en una petición con cuerpo |
| 500 | `INTERNAL_ERROR` | Error inesperado; se registra en el log y no se exponen detalles |

La API no produce 405 ni 406: un método no definido sobre una ruta existente responde 404, y la cabecera `Accept` no se negocia, porque todas las respuestas con cuerpo son JSON. Una URI de más de unos 4 KB la rechaza el servidor HTTP (Netty) con 414 y sin cuerpo, antes de llegar a la aplicación.

Algunos ejemplos:

```bash
curl -s -X POST "$API/api/franchises" -H 'Content-Type: application/json' -d '{"name": "   "}'
```

```json
{"code":"INVALID_NAME","message":"Name must not be empty"}
```

```bash
curl -s -X POST "$API/api/branches/$BRANCH_ID/products" -H 'Content-Type: application/json' -d '{"name": "Calzone"}'
```

```json
{"code":"INVALID_STOCK","message":"Stock is required and must be greater than or equal to zero"}
```

```bash
curl -s -X POST "$API/api/franchises" -H 'Content-Type: application/json' -d '{"name": '
```

```json
{"code":"INVALID_REQUEST","message":"Request body is missing or malformed"}
```

```bash
curl -s -X POST "$API/api/franchises" -H 'Content-Type: application/json' -d '{"name": "Pizza Palace"}'
```

```json
{"code":"FRANCHISE_NAME_ALREADY_EXISTS","message":"A franchise with this name already exists"}
```

```bash
curl -s "$API/api/franchises/000000000000000000000000/top-stock-products"
```

```json
{"code":"FRANCHISE_NOT_FOUND","message":"Franchise not found"}
```

## Reglas y casos borde

### Modelo y reglas

- Las entidades son inmutables. Se crean con métodos de fábrica (`create`) y cada cambio (`rename`, `updateStock`) devuelve una instancia nueva después de validar sus reglas.
- Los nombres se recortan (`"  Pizza Place  "` se guarda como `"Pizza Place"`) y no pueden quedar vacíos. El recorte quita en los extremos espacios, tabulaciones, saltos de línea, separadores Unicode como U+00A0 o U+2003, caracteres de formato como U+200B o U+FEFF y caracteres de control. Un nombre compuesto solo por esos caracteres responde `INVALID_NAME`; dentro del nombre se conservan.
- Un nombre admite como máximo 100 caracteres después del recorte. Cada carácter Unicode cuenta como uno, también los emoji y las letras con tilde.
- El stock es un entero mayor o igual a cero y es obligatorio, tanto al crear el producto como al actualizarlo.
- Las validaciones del dominio corren dentro del flujo reactivo, de modo que un dato inválido llega como error del `Mono` y nunca como una excepción fuera de él.

### Nombres únicos

- La unicidad la garantizan los índices únicos de MongoDB y no una consulta previa del tipo "existe": `franchises.name`, `branches (franchiseId, name)` y `products (branchId, name)`. Así no hay carrera entre dos peticiones simultáneas con el mismo nombre. El adaptador traduce la `DuplicateKeyException` al 409 que corresponde.
- El ámbito de la unicidad cambia según el recurso: el nombre de una franquicia es único en todo el sistema, el de una sucursal solo dentro de su franquicia y el de un producto solo dentro de su sucursal.
- La comparación distingue mayúsculas de minúsculas: `Pizza Place` y `pizza place` son nombres distintos y pueden convivir en el mismo ámbito.

### Producto con más stock

- Recorre las sucursales de la franquicia ordenadas por nombre y devuelve, para cada una, el producto con más stock.
- Las sucursales sin productos se omiten y una franquicia sin sucursales devuelve `[]`.
- Si dos productos empatan en stock, gana el de nombre menor en orden ascendente. La consulta lo resuelve en MongoDB ordenando por stock descendente y nombre ascendente.
- El orden por nombre, tanto el de las sucursales como el del desempate, compara los textos tal como están guardados y distingue mayúsculas: las mayúsculas van antes que las minúsculas. Con `Zeta`, `alpha` y `Beta` empatados, gana `Beta`, y una sucursal `Zona` aparece antes que `aeropuerto`.

### Validación de peticiones

- Un cuerpo vacío o un JSON mal formado responden 400 `INVALID_REQUEST` sin llegar al caso de uso.
- Un `name` o `stock` ausente o nulo llega al dominio y responde 400 `INVALID_NAME` o `INVALID_STOCK`, nunca 500.
- Jackson está configurado para no convertir tipos de forma implícita: `1.5` no se trunca a `1`, `"10"` no se convierte en `10` y un número o booleano enviado como nombre (`{"name": 123}`, `{"name": true}`) no se convierte en texto. Todos responden 400 `INVALID_REQUEST`.
- Un cuerpo de más de 256 KB responde 413 `PAYLOAD_TOO_LARGE` sin llegar al caso de uso.
- Cuando el recurso no existe y además el nombre o el stock son inválidos, la respuesta es 404, porque el caso de uso comprueba primero la existencia. Un cuerpo vacío o mal formado, en cambio, responde 400 aunque el recurso no exista, porque se rechaza antes de llegar al caso de uso.
- Un identificador con formato que no es un ObjectId válido responde 404 del recurso correspondiente, no 400.
- Al eliminar un producto se valida primero la sucursal (`BRANCH_NOT_FOUND`) y luego que el producto pertenezca a ella (`PRODUCT_NOT_FOUND`). Un producto existente no se puede borrar a través de otra sucursal.

### Respuestas HTTP

- Los POST responden 201 con el recurso creado y sin cabecera `Location`, porque la API no expone un GET por identificador.
- Las rutas son funciones de router: un método no definido sobre una ruta existente responde 404 `NOT_FOUND`, no 405.
- El manejador global de errores convierte los tipos de error del dominio (`VALIDATION`, `NOT_FOUND`, `CONFLICT`) en códigos HTTP, de modo que el dominio no conoce HTTP.
