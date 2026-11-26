# ms-analytics-recommendations (puerto 8088)

Consume el tópico Kafka `user-events` (grupo `analytics-recommendations-group`), guarda cada evento de
usuario y expone recomendaciones, un ranking global y un resumen.

```
productos-service ──PRODUCT_VIEWED──────────────┐
carrito-service ──ADDED / REMOVED / CONFIRMED───┤──► user-events (key = userId) ──► este servicio ──► H2
                                                └─────────────────────────────────── /analytics/...
```

## Evento (contrato con los productores)
Los productores deben enviar exactamente estos campos (`UserEventDto`), en JSON y sin headers de tipo:
```json
{
  "eventId": "6f1c2b9e-...",
  "userId": "oid-del-usuario",
  "eventType": "ADDED_TO_CART",
  "productId": 12,
  "productCategory": "Deportivo",
  "brand": "Casio",
  "quantity": 2,
  "timestamp": "2026-11-16T15:00:00Z"
}
```
`eventType`: `PRODUCT_VIEWED`, `ADDED_TO_CART`, `REMOVED_FROM_CART` o `CART_CONFIRMED`.
`productCategory`, `brand`, `quantity` y `timestamp` pueden venir `null`.

- **Idempotencia:** si llega un `eventId` ya guardado, se ignora (Kafka entrega "al menos una vez").
- **Tiempo del evento:** se usa `timestamp`; si viene `null`, se usa `receivedAt` (cuándo llegó).
- Un evento sin `eventId`, `userId`, `eventType` o `productId` se descarta con un warning.

### ¿Por qué el userId es la key del mensaje?
Kafka decide la partición con `hash(key) % particiones`. Con **key = userId**, todos los eventos de un
mismo usuario caen **siempre en la misma partición**, y dentro de una partición Kafka **garantiza el
orden**. Por eso el consumidor ve "miró → agregó → quitó → compró" en el orden real de cada usuario,
mientras que usuarios distintos se reparten entre las 3 particiones y se procesan en paralelo.
Cada evento guardado registra su `kafkaPartition` y `kafkaOffset` para poder demostrarlo.

## Puntaje (pesos)
| Evento | Peso |
|---|---|
| `CART_CONFIRMED` | +5 |
| `ADDED_TO_CART` | +3 |
| `PRODUCT_VIEWED` | +1 |
| `REMOVED_FROM_CART` | −3 |

El puntaje de cada producto es la suma ponderada de sus eventos y **se corta en 0 al final**: un producto
que se agregó y quitó varias veces queda en 0, nunca en negativo. La categoría y la marca de un producto
son las **últimas no nulas** que llegaron en cualquier evento.

## Recomendaciones (algoritmo)
0. **Candidatos:** el **catálogo real** de productos-service (`GET /productos`), cada reloj con su
   popularidad global (0 si nadie lo ha visto). Así un reloj nuevo también puede recomendarse.
1. **Afinidad:** se suma el puntaje del usuario en cada producto a la categoría y la marca de ese producto.
   Se toman sus **3 categorías** y **3 marcas** favoritas. Un reloj borrado del catálogo no aporta afinidad.
2. Primero los candidatos de esas categorías o marcas, ordenados por **popularidad global**.
   Un producto sin categoría no entra por categoría (sí por marca).
3. Se excluyen los productos que el usuario **ya compró** (`CART_CONFIRMED`).
4. Se devuelven **hasta 5**; si faltan, se completa con los más populares. **Sin historial** →
   los más populares y `basadoEnHistorial: false`.

Cada producto trae `nombre`, `precio`, `imagenUrl` (del catálogo) y `motivo`:
"Porque te interesan los relojes X" (categoría), "Porque te interesa la marca X", "Popular en la tienda"
o "Te puede gustar". El frontend no necesita llamadas extra.

### Llamada a productos-service (servicio a servicio)
- Se **reenvía el JWT del usuario**. Todos los scopes son del mismo app registration (`api://<client-id>`),
  así que el token ya trae `productos.read` y productos-service lo valida completo (firma, emisor,
  audiencia, expiración y scope). No hay secreto nuevo.
- **Fail-open:** si productos-service no responde (timeout `PRODUCTOS_TIMEOUT_MS`), da error o rechaza
  el token, se recomienda solo con los productos conocidos por los eventos (`nombre`, `precio` e
  `imagenUrl` salen `null`). La petición del usuario no falla.

## Seguridad (JWT de Azure Entra ID)
El servicio valida el token por su cuenta, además del API Gateway (`config/SecurityConfig`):
- **Firma** con las llaves públicas de Azure (JWKS; se descargan con el primer token, no al arrancar).
- **Emisor** `https://login.microsoftonline.com/<tenant>/v2.0`, **audiencia** `api://<client-id>` o `<client-id>`
  y **expiración** (60 s de tolerancia).
- `scp` → `SCOPE_xxx`, `roles` → `ROLE_xxx`. Cualquier ruta no listada está denegada.
- **401**: sin token o token inválido (firma, emisor, audiencia, expirado). **403**: token válido sin el scope.

| Método | Ruta | Scope |
|---|---|---|
| GET | `/analytics/recommendations/{userId}` | `analytics.read` |
| GET | `/analytics/top-products` | `analytics.read` |
| GET | `/analytics/summary` | `analytics.read` |

Los permisos de la tabla de abajo (mismo usuario, Admin) se revisan después, en `JwtClaims`, y no cambiaron.

## Endpoints
**Todos exigen un token válido con `analytics.read`** (si no, 401/403 según la sección anterior).

| Método | Ruta | Permiso |
|---|---|---|
| GET | `/analytics/recommendations/{userId}` | El propio usuario (`oid`); otro `userId` solo con rol **Admin** (si no, 403) |
| GET | `/analytics/top-products?limit=10` | Cualquier token válido. `limit` entre 1 y 50 (si no, 400) |
| GET | `/analytics/summary` | Solo **Admin** |

### GET /analytics/recommendations/{userId}
```json
{
  "userId": "oid-ana",
  "basadoEnHistorial": true,
  "topCategorias": ["Elegante"],
  "topMarcas": ["Omega", "Rolex"],
  "productos": [
    { "productId": 3, "nombre": "Rolex Submariner", "precio": 9500000, "imagenUrl": "https://.../3.png",
      "category": "Elegante", "brand": "Rolex", "score": 30, "motivo": "Porque te interesan los relojes Elegante" },
    { "productId": 9, "nombre": "Tissot PRX", "precio": 450000, "imagenUrl": "https://.../9.png",
      "category": "Elegante", "brand": "Tissot", "score": 0, "motivo": "Porque te interesan los relojes Elegante" }
  ]
}
```

### GET /analytics/top-products?limit=3
```json
[
  { "productId": 1, "category": "Deportivo", "brand": "Casio", "score": 50 },
  { "productId": 2, "category": "Deportivo", "brand": "Seiko", "score": 40 },
  { "productId": 7, "category": null, "brand": "Casio", "score": 8 }
]
```

### GET /analytics/summary
```json
{
  "totalEventos": 120,
  "eventosPorTipo": { "PRODUCT_VIEWED": 80, "ADDED_TO_CART": 25, "REMOVED_FROM_CART": 5, "CART_CONFIRMED": 10 },
  "usuariosDistintos": 14,
  "eventosUltimaHora": 9,
  "generadoEn": "2026-11-16T15:00:00Z"
}
```
"Última hora" se cuenta por el momento en que **ocurrió** el evento (`timestamp`, o `receivedAt` si faltó).

## Kafka (consumidor)
- `ErrorHandlingDeserializer` + `JacksonJsonDeserializer` (tipo por defecto `UserEventDto`, paquetes de
  confianza), `auto.offset.reset=earliest`, `AckMode.RECORD`.
- `DefaultErrorHandler` + `FixedBackOff(1 s, 2 reintentos)`: después se loguea y se sigue (sin DLT).
- El servicio **no crea tópicos** (los crea `kafka-infra/create-topics.sh`) y no produce mensajes.

## Variables de entorno
| Variable | Por defecto | Descripción |
|---|---|---|
| `AZURE_TENANT_ID` | tenant del proyecto | Tenant de Entra ID (emisor y JWKS) |
| `AZURE_CLIENT_ID` | client ID de la API | Audiencia válida del token |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Brokers Kafka |
| `KAFKA_LISTENER_AUTO_STARTUP` | `true` | Arrancar el consumidor |
| `DB_USERNAME` / `DB_PASSWORD` | `sa` / vacío | H2 |
| `SPRING_PROFILES_ACTIVE` | — | `prod` en el servidor |
| `PRODUCTOS_URL` | `http://localhost:8081` | productos-service (en la EC2: `http://productos-service:8081`) |
| `PRODUCTOS_TIMEOUT_MS` | `1500` | Espera máxima a productos-service antes del fail-open |

## Cómo probarlo
```bash
mvn clean package     # 26 tests, sin broker (perfil test: listener apagado)
docker build -t ms-analytics-recommendations .
docker run -d --name ms-analytics -p 8088:8088 --env-file .env ms-analytics-recommendations
```
Para cargar eventos a mano (sin productos/carrito), desde el servidor de Kafka:
```bash
docker exec -it kafka1 kafka-console-producer --bootstrap-server kafka1:29092 --topic user-events \
  --property parse.key=true --property key.separator='|'
oid-ana|{"eventId":"e1","userId":"oid-ana","eventType":"PRODUCT_VIEWED","productId":3,"productCategory":"Elegante","brand":"Rolex","quantity":null,"timestamp":"2026-11-16T15:00:00Z"}
```
Luego `GET /analytics/recommendations/oid-ana` con un token cuyo `oid` sea `oid-ana`.
