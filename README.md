# Franchise API

[![CI](https://github.com/pabloGarcesHoyos/franchise-api/actions/workflows/ci.yml/badge.svg)](https://github.com/pabloGarcesHoyos/franchise-api/actions/workflows/ci.yml)

API REST reactiva para gestionar franquicias, sus sucursales y el stock de los productos. Dada una franquicia, responde cuál es el producto con más stock en cada sucursal.

Es una prueba técnica resuelta con Java 21, Spring Boot WebFlux, Clean Architecture y MongoDB, y desplegada en AWS con Terraform.

- **Swagger UI:** http://3.219.22.151:8080/swagger-ui/index.html
- **Estado:** http://3.219.22.151:8080/actuator/health

> La demo corre en una sola instancia, sin HTTPS ni autenticación. Si se elimina la infraestructura, estas direcciones dejan de responder.

## Qué mirar primero

| Tema | Dónde |
|---|---|
| Un caso de uso reactivo sin dependencias de Spring | [`GetTopStockProductsUseCase`](domain/usecase/src/main/java/co/com/accenture/usecase/gettopstockproducts/GetTopStockProductsUseCase.java) |
| Reglas de negocio dentro de las entidades | [`Product`](domain/model/src/main/java/co/com/accenture/model/product/Product.java), [`NameRules`](domain/model/src/main/java/co/com/accenture/model/common/NameRules.java) |
| Errores del dominio convertidos a HTTP en un solo lugar | [`GlobalErrorHandler`](infrastructure/entry-points/reactive-web/src/main/java/co/com/accenture/api/error/GlobalErrorHandler.java) |
| Prueba que falla si algo bloquea el event loop | [`NonBlockingEndToEndTest`](applications/app-service/src/test/java/co/com/accenture/blocking/NonBlockingEndToEndTest.java) |
| Reglas de capas verificadas con ArchUnit | [`LayerDependencyTest`](applications/app-service/src/test/java/co/com/accenture/architecture/LayerDependencyTest.java) |
| Permisos mínimos de la instancia | [`iam.tf`](deployment/terraform/iam.tf) |

## Tecnologías

| Área | Tecnología |
|---|---|
| Lenguaje y build | Java 21, Gradle 9.9.1 (wrapper incluido), Lombok |
| Framework | Spring Boot 4.1.2, Spring WebFlux con router functions, Project Reactor |
| Persistencia | MongoDB 8.0 con Spring Data Reactive; MongoDB Atlas M0 en el despliegue |
| Documentación | springdoc-openapi con Swagger UI |
| Pruebas | JUnit 5, Mockito, StepVerifier, WebTestClient, Testcontainers, BlockHound, ArchUnit, JaCoCo, Pitest |
| Infraestructura | Docker, Terraform, AWS (EC2 arm64, ECR, SSM Parameter Store, IAM) |

## Ejecución local

### Con Docker

```bash
docker compose up --build
```

Levanta MongoDB y la API en http://localhost:8080. Swagger UI queda en http://localhost:8080/swagger-ui/index.html.

```bash
curl http://localhost:8080/actuator/health
# {"groups":["liveness","readiness"],"status":"UP"}
```

`docker compose down -v` detiene todo y borra los datos.

### Sin Docker para la API

Requiere JDK 21. La conexión se lee de `MONGODB_URI`; si no está definida, usa `mongodb://localhost:27017/franchises`.

```bash
docker compose up -d mongo
./gradlew :app-service:bootRun
```

MongoDB debe estar disponible antes de arrancar la aplicación, porque los índices únicos se crean al inicio.

## Endpoints

| Método | Ruta | Descripción | Éxito |
|---|---|---|---|
| POST | `/api/franchises` | Crea una franquicia | 201 |
| PATCH | `/api/franchises/{franchiseId}/name` | Renombra una franquicia | 200 |
| POST | `/api/franchises/{franchiseId}/branches` | Agrega una sucursal | 201 |
| PATCH | `/api/branches/{branchId}/name` | Renombra una sucursal | 200 |
| POST | `/api/branches/{branchId}/products` | Agrega un producto | 201 |
| DELETE | `/api/branches/{branchId}/products/{productId}` | Elimina un producto de la sucursal | 204 |
| PATCH | `/api/products/{productId}/stock` | Actualiza el stock | 200 |
| PATCH | `/api/products/{productId}/name` | Renombra un producto | 200 |
| GET | `/api/franchises/{franchiseId}/top-stock-products` | Producto con más stock por sucursal | 200 |

```bash
curl -s http://localhost:8080/api/franchises/$FRANCHISE_ID/top-stock-products
```

```json
[{"branchId":"6af7a0b1c2d3e4f5a6b7c8da","branchName":"Airport Terminal 1","productId":"6af7a0b1c2d3e4f5a6b7c8db","productName":"Pepperoni Large","stock":35}]
```

Los errores de la aplicación tienen siempre la misma forma, con un código estable:

```json
{"code":"FRANCHISE_NOT_FOUND","message":"Franchise not found"}
```

En la [referencia de la API](docs/api.md) hay un ejemplo con `curl` de cada endpoint, la tabla completa de errores y los casos borde.

## Arquitectura

Clean Architecture sobre el plugin [Scaffold Clean Architecture](https://github.com/bancolombia/scaffold-clean-architecture) de Bancolombia, en su variante reactiva. Cada capa es un módulo de Gradle:

```mermaid
flowchart TD
    app["app-service<br/>arranque y configuración"]
    web["reactive-web<br/>entry point: routers, handlers, DTOs"]
    mongo["mongo-repository<br/>driven adapter: documentos y repositorios"]
    usecase["usecase<br/>un caso de uso por acción"]
    model["model<br/>entidades, gateways y errores de negocio"]

    app --> web
    app --> mongo
    app --> usecase
    app --> model
    web --> usecase
    web --> model
    mongo --> model
    usecase --> model
```

- `model` contiene las entidades inmutables, las interfaces de repositorio (gateways) y el catálogo de errores. No depende de Spring.
- `usecase` tiene una clase por acción, con un único método público `execute`, y solo depende de `model`.
- `mongo-repository` implementa los gateways. Sus documentos no salen del módulo.
- `reactive-web` traduce HTTP a casos de uso, con DTOs separados del dominio.
- `app-service` arranca la aplicación y registra los casos de uso como beans, así el dominio no lleva anotaciones de Spring.

La dirección de las dependencias la limitan los módulos de Gradle y la comprueba `LayerDependencyTest` en cada build.

```
applications/app-service                         arranque y configuración
domain/model, domain/usecase                     dominio
infrastructure/driven-adapters/mongo-repository  persistencia
infrastructure/entry-points/reactive-web         HTTP
deployment                                       Dockerfile y Terraform
docs                                             referencia de la API y despliegue
```

## Decisiones de diseño

- **Unicidad en la base de datos.** Los nombres repetidos los rechazan los índices únicos de MongoDB, no una consulta previa. Dos peticiones simultáneas con el mismo nombre no pueden crear duplicados; el adaptador traduce el error a un 409.
- **Actualizaciones atómicas por campo.** Cambiar el nombre o el stock de un producto modifica solo ese campo con `findAndModify`. Así, dos peticiones simultáneas no se pisan y una actualización no vuelve a crear un producto recién borrado.
- **Tres colecciones en lugar de un documento anidado.** Franquicias, sucursales y productos se guardan por separado, con su propio identificador. Cambiar el stock de un producto no reescribe la franquicia completa. A cambio, la consulta de mayor stock hace una búsqueda por sucursal.
- **Desempate definido.** Si dos productos empatan en stock, gana el primero por nombre. El orden lo resuelve MongoDB y las sucursales sin productos se omiten.
- **Validación dentro del flujo reactivo.** Un dato inválido llega como error del `Mono`. El dominio define el tipo de error y solo la capa web conoce los códigos HTTP.
- **JSON estricto.** `"10"` o `1.5` no se convierten en un stock entero: responden 400.

## Pruebas

```bash
./gradlew build
```

El build compila, ejecuta las 249 pruebas, valida la cobertura (mínimo 80 % de líneas por módulo) y corre las pruebas de mutación con Pitest.

| Módulo | Pruebas | Cobertura de líneas | Mutantes eliminados |
|---|---|---|---|
| model | 67 | 100 % | 30 de 30 |
| usecase | 38 | 100 % | 32 de 32 |
| mongo-repository | 39 | 100 % | 23 de 23 |
| reactive-web | 93 | 99 % | 58 de 58 |
| app-service | 12 | sin regla | sin mutación |

La cobertura excluye la clase principal y los paquetes `config`. Los reportes quedan en `<módulo>/build/reports`.

Doce pruebas usan Docker: diez ejercitan los adaptadores contra un MongoDB real con Testcontainers y dos recorren la API completa con BlockHound activo. Sin Docker se marcan como omitidas y el build no falla.

GitHub Actions ejecuta el mismo comando en cada pull request y en cada push a `main` y `develop`.

## Despliegue

Terraform crea el cluster de MongoDB Atlas y, en AWS, el repositorio ECR, el parámetro cifrado con la conexión, el rol de IAM y la instancia EC2.

```mermaid
flowchart LR
    cliente["Cliente"] -->|"HTTP 8080"| ec2["EC2 t4g.micro<br/>contenedor de la API"]
    ec2 -->|"descarga la imagen"| ecr["ECR"]
    ec2 -->|"lee la conexión"| ssm["SSM Parameter Store"]
    ec2 -->|"TLS"| atlas["MongoDB Atlas M0"]
```

- La instancia no tiene SSH: se administra con Session Manager.
- Su rol solo puede leer el parámetro de la conexión y descargar imágenes de su propio repositorio.
- El contenedor corre con un usuario sin privilegios.
- MongoDB Atlas solo acepta conexiones desde la IP de la instancia.

Los pasos completos y el detalle de seguridad están en la [guía de despliegue](docs/despliegue.md).

## Limitaciones conocidas

- **Sin HTTPS ni autenticación.** El enunciado no los pedía; cualquiera puede escribir en la demo.
- **La última escritura prevalece.** Si dos peticiones cambian a la vez el stock del mismo producto, queda el valor de la última; no hay control de versiones.
- **Una sola instancia,** sin alta disponibilidad, y un cluster M0 compartido, sin backups.
- **Publicación manual.** GitHub Actions compila y prueba, pero no despliega. El estado de Terraform es local.
- **Solo los endpoints del enunciado.** No hay listados, consultas por identificador ni borrado de franquicias o sucursales.

## Requisitos de la prueba

| Requisito | Tipo | Estado |
|---|---|---|
| Spring Boot | Obligatorio | Spring Boot 4.1.2 con WebFlux |
| Agregar franquicia, sucursal y producto | Obligatorio | Tres `POST` |
| Eliminar un producto y modificar su stock | Obligatorio | `DELETE` y `PATCH` |
| Producto con más stock por sucursal de una franquicia | Obligatorio | `GET .../top-stock-products` |
| Persistencia en un proveedor de nube | Obligatorio | MongoDB Atlas |
| Empaquetar con Docker | Extra | `deployment/Dockerfile` y `docker-compose.yml` |
| Programación reactiva | Extra | WebFlux y Reactor de extremo a extremo |
| Renombrar franquicia, sucursal y producto | Extra | Tres `PATCH` |
| Persistencia como infraestructura como código | Extra | Terraform |
| Solución desplegada en la nube | Extra | AWS |

El trabajo se hizo con ramas `main` y `develop`, un pull request por cambio, Conventional Commits y versiones publicadas como releases.
