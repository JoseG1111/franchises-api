# Franchises API

API REST reactiva para gestionar franquicias, sus sucursales y los productos ofertados en cada sucursal.

## Tecnologías

| Aspecto | Elección |
|---|---|
| Lenguaje / framework | Java 21, Spring Boot 3.3, **Spring WebFlux** (programación reactiva con Project Reactor) |
| Persistencia | **MongoDB** (Spring Data MongoDB Reactive); en la nube con **MongoDB Atlas** |
| Infraestructura como código | **Terraform** (provider `mongodb/mongodbatlas`) |
| Empaquetado | **Docker** (imagen multi-stage) y Docker Compose |
| Documentación de la API | OpenAPI / Swagger UI (springdoc) |
| Tests | JUnit 5, WebTestClient y MongoDB embebido (flapdoodle) |

## Diseño

```
controller  ->  service  ->  repository / ReactiveMongoTemplate  ->  MongoDB
   (DTOs + validación)   (lógica de negocio)
```

- **Modelo de datos**: una franquicia es un documento con sus sucursales embebidas y, dentro de cada sucursal, sus productos. Encaja con la relación de composición del dominio y permite leer una franquicia completa en una sola consulta.

  ```json
  {
    "_id": "…",
    "name": "Burger Co",
    "branches": [
      { "_id": "uuid", "name": "Norte",
        "products": [ { "_id": "uuid", "name": "Papas", "stock": 10 } ] }
    ]
  }
  ```

- **Actualizaciones atómicas**: cada escritura es una única operación de MongoDB (`$push`, `$pull`, `$set` con `arrayFilters`) en lugar de "leer, modificar y guardar". Así, dos peticiones concurrentes sobre la misma franquicia no se pisan.
- **Reglas de negocio**:
  - Los nombres son únicos: franquicias a nivel global, sucursales dentro de su franquicia y productos dentro de su sucursal.
  - El stock no puede ser negativo.
- **Errores**: respuesta JSON uniforme con `400` (validación), `404` (recurso inexistente, indicando cuál) y `409` (nombre duplicado).

## Endpoints

Base: `/api/v1/franchises`. Documentación interactiva: `http://localhost:8080/swagger-ui.html`.

| Método | Ruta | Descripción |
|---|---|---|
| `POST` | `/` | Crear franquicia |
| `GET` | `/` | Listar franquicias |
| `GET` | `/{franchiseId}` | Obtener una franquicia con sus sucursales y productos |
| `PATCH` | `/{franchiseId}/name` | Actualizar el nombre de una franquicia |
| `POST` | `/{franchiseId}/branches` | Agregar una sucursal a una franquicia |
| `PATCH` | `/{franchiseId}/branches/{branchId}/name` | Actualizar el nombre de una sucursal |
| `POST` | `/{franchiseId}/branches/{branchId}/products` | Agregar un producto a una sucursal |
| `DELETE` | `/{franchiseId}/branches/{branchId}/products/{productId}` | Eliminar un producto de una sucursal |
| `PATCH` | `/{franchiseId}/branches/{branchId}/products/{productId}/stock` | Modificar el stock de un producto |
| `PATCH` | `/{franchiseId}/branches/{branchId}/products/{productId}/name` | Actualizar el nombre de un producto |
| `GET` | `/{franchiseId}/top-stock-products` | Producto con más stock de cada sucursal de la franquicia |

Health check: `GET /actuator/health`.

### Ejemplo de uso

```bash
API=http://localhost:8080/api/v1/franchises

# Crear franquicia
FID=$(curl -s -X POST $API -H 'Content-Type: application/json' \
  -d '{"name":"Burger Co"}' | jq -r .id)

# Agregar sucursal
BID=$(curl -s -X POST $API/$FID/branches -H 'Content-Type: application/json' \
  -d '{"name":"Norte"}' | jq -r .id)

# Agregar producto
PID=$(curl -s -X POST $API/$FID/branches/$BID/products -H 'Content-Type: application/json' \
  -d '{"name":"Papas","stock":10}' | jq -r .id)

# Modificar stock
curl -s -X PATCH $API/$FID/branches/$BID/products/$PID/stock \
  -H 'Content-Type: application/json' -d '{"stock":25}'

# Producto con más stock por sucursal
curl -s $API/$FID/top-stock-products
# [{"branchId":"…","branchName":"Norte","productId":"…","productName":"Papas","stock":25}]

# Eliminar producto
curl -s -X DELETE $API/$FID/branches/$BID/products/$PID
```

Ejemplo de error:

```json
{
  "timestamp": "2026-12-17T18:00:00Z",
  "status": 404,
  "error": "Not Found",
  "message": "Branch with id 'abc' not found",
  "path": "/api/v1/franchises/123/branches/abc/products",
  "details": []
}
```

## Ejecución en local

### Variables de entorno

| Variable | Valor por defecto | Descripción |
|---|---|---|
| `MONGODB_URI` | `mongodb://localhost:27017/franchises_db` | Cadena de conexión a MongoDB |
| `SERVER_PORT` | `8080` | Puerto HTTP |

Copia `.env.example` a `.env` si quieres cambiarlas; Docker Compose lo lee automáticamente.

### Opción 1: Docker Compose (recomendada)

Requisitos: Docker con el plugin Compose.

```bash
docker compose up --build
```

Levanta MongoDB y la API en `http://localhost:8080`. Para usar MongoDB Atlas en lugar del contenedor local, define `MONGODB_URI` en `.env`.

### Opción 2: Maven

Requisitos: Java 21, Maven 3.9 y un MongoDB accesible. Puedes levantar solo la base de datos con `docker compose up -d mongodb`.

```bash
mvn spring-boot:run
# o
mvn package && java -jar target/franchises-api-0.0.1-SNAPSHOT.jar
```

### Tests

```bash
mvn test
```

Los tests de integración levantan un **MongoDB embebido**, por lo que no necesitan Docker ni una base de datos instalada. La primera ejecución descarga el binario de MongoDB (~70 MB).

## Persistencia en la nube con Terraform (MongoDB Atlas)

`infra/terraform` crea en MongoDB Atlas:

- un proyecto;
- un clúster (por defecto **M0 gratuito** en AWS `US_EAST_1`);
- un usuario de base de datos con rol `readWrite` sobre `franchises_db`;
- la lista de IPs permitidas.

Requisitos:

- Terraform 1.5 o superior.
- Una cuenta de Atlas con una **API key de organización** con rol *Organization Project Creator*.

```bash
cd infra/terraform

export MONGODB_ATLAS_PUBLIC_KEY="<public-key>"
export MONGODB_ATLAS_PRIVATE_KEY="<private-key>"

cp terraform.tfvars.example terraform.tfvars   # completar atlas_org_id y db_password
terraform init
terraform apply

# Cadena de conexión para la aplicación
terraform output -raw mongodb_uri
```

Usa ese valor como `MONGODB_URI`, ya sea en `.env` para Docker Compose o en el servicio donde despliegues la API.

> Atlas solo permite un clúster M0 por proyecto. Por defecto `allowed_cidrs` es `0.0.0.0/0` para facilitar la demo; en un entorno real restríngelo a las IPs de la aplicación.

Para eliminar la infraestructura: `terraform destroy`.

## Estructura del proyecto

```
src/main/java/com/franchises/api
├── controller/   # Endpoints REST
├── service/      # Lógica de negocio y actualizaciones atómicas
├── repository/   # Repositorio reactivo de Spring Data
├── model/        # Documento Franchise y objetos embebidos Branch / Product
├── dto/          # Requests (con validación) y responses
├── mapper/       # Conversión modelo -> DTO
└── exception/    # Excepciones de dominio y manejador global
infra/terraform/  # Aprovisionamiento de MongoDB Atlas
Dockerfile, docker-compose.yml
```
