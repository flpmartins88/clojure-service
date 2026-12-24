# Especificação — `Order` (Pedidos, Itens, Máquina de Estados e Kafka `ORDERS`)

> **Status:** Aprovada (SDD — Fase 2 em implementação)  
> **Escopo:** API HTTP de pedidos e adição de itens, autorização do customer solicitante, máquina de estados do pedido, publicação de evento no tópico `ORDERS` e consumidor Kafka para `ORDERS`.

---

## 1. Visão Geral e Objetivo

Permitir que um `Customer` autenticado (identificado na requisição):
1. Crie um pedido (`Order`) no estado inicial `created` (emitindo evento no tópico `ORDERS`).
2. Consulte seus próprios pedidos (`GET /orders` e `GET /orders/:id`).
3. Adicione itens (`Item`) ao pedido **enquanto** ele estiver no estado `created`.
4. Finalize o pedido, mudando o estado de `created` → `requested` (usando Datomic `:db/cas`), tornando-o imutável (não aceita mais novos itens nem nova finalização).
5. Dispare um evento no tópico Kafka **`ORDERS`** contendo o `id` e o `status` do pedido ao criar (`created`) e ao transitar para `requested`.
6. Tenha um **consumidor Kafka** para o tópico **`ORDERS`** que, ao receber um evento com status `requested`, registre uma mensagem no log.

---

## 2. Identificação e Autorização do Customer

Como o serviço ainda não possui autenticação JWT/OAuth, a identificação do customer solicitante será feita via header HTTP obrigatório em todas as rotas de `/orders`:

- **Header:** `customer-id: <uuid>`
- **Interceptor de rota:** `service.system.interceptors.auth/require-customer`
  - Extrai o header `customer-id` (case-insensitive no ring/pedestal).
  - Valida existência e formato UUID.
  - Consulta o customer no Datomic (`datomic.customer/find-by-id`).
  - Se válido, injeta `[:request :customer :id]` com o `customer-id` para os handlers/interceptors seguintes.

- **Interceptor genérico de propriedade:** `service.system.interceptors.auth/require-owner`
  - Assinatura: `(require-owner resource-id-extract-fn owner-id-extract-fn validation-fn)`.
  - Nas rotas de `/orders/:id*`, é instanciado com `extract-order-id`, `extract-customer-id` e `(some? (datomic.order/find-by-customer-id-and-order-id owner-id resource-id db))`.
  - Se a validação retornar `false`, lança `ex-info` `{:type :forbidden}` (`403`), evitando vazar existência de recursos de outros customers.

### Mapeamento de erros no `error-interceptor`
Adicionar dois novos mapeamentos em `service.system.interceptors.error/type->status`:
- `:unauthorized` → **`401 Unauthorized`**
- `:forbidden` → **`403 Forbidden`**

| Condição | `:type` lançado no `ex-info` | Status HTTP |
|---|---|---|
| Header `customer-id` ausente | `:unauthorized` | `401` |
| Header `customer-id` não é UUID válido | `:bad-request` | `400` |
| Customer não existe no Datomic | `:unauthorized` | `401` |
| Pedido pertence a outro customer | `:forbidden` | `403` |
| Pedido não encontrado | `:not-found` | `404` |

> **Regra de propriedade (ownership):**
> - `POST /orders`: cria o pedido vinculado **sempre** ao customer do header `customer-id` (não aceita `customer-id` no body).
> - `GET /orders`: retorna apenas os pedidos do customer do header.
> - `GET /orders/:id`, `POST /orders/:id/items`, `POST /orders/:id/finalize`: verificam se `(:order/customer order)` == `(:customer/id request-customer)`; caso contrário lançam `(ex-info "Order does not belong to customer" {:type :forbidden})`.

---

## 3. Máquina de Estados do `Order`

### Estados válidos
- `:order.status/created` — estado inicial ao criar o pedido; permite adicionar itens e finalizar.
- `:order.status/requested` — estado final após finalização; **imutável**.

```mermaid
stateDiagram-v2
  [*] --> created: POST /orders
  created --> created: POST /orders/:id/items
  created --> requested: POST /orders/:id/finalize (com >= 1 item, via :db/cas)
```

### Transições válidas (`service.logic.order/valid-status-transitions`)
```clojure
(def valid-status-transitions
  {schema.order/status-created   #{schema.order/status-requested}
   schema.order/status-requested #{}})
```

### Regras de transição (funções puras em `service.logic.order`)
1. **`valid-transition?` / `transition-status!`**
   - Verifica se a transição está permitida em `valid-status-transitions`; caso contrário lança `:conflict` (`409`).
2. **`ensure-can-add-item!`**
   - Permitido apenas quando `(= (:order/status order) :order.status/created)`.
   - Em `:order.status/requested`: lança `:conflict` (`409`).
3. **`ensure-can-finalize!`**
   - Valida a transição para `:order.status/requested` via `transition-status!`.
   - Se `(empty? (:order/items order))`: lança `:bad-request` (`400`).
   - Persistência usa `:db/cas` no Datomic em `service.db.datomic.order/update-status!`.

---

## 4. Modelo de Dados

### 4.1. Datomic (`service.db.datomic.schemas`)
Adicionar `:order/status` e os idents de status em `order-schema`:

```clojure
(def order-schema
  [{:db/ident       :order/id
    :db/valueType   :db.type/uuid
    :db/cardinality :db.cardinality/one
    :db/unique      :db.unique/identity}
   {:db/ident       :order/customer
    :db/valueType   :db.type/ref
    :db/cardinality :db.cardinality/one}
   {:db/ident       :order/status
    :db/valueType   :db.type/ref
    :db/cardinality :db.cardinality/one}
   {:db/ident :order.status/created}
   {:db/ident :order.status/requested}])
```

O `item-schema` já existente será reutilizado sem alterações:
- `:item/id` (`:db.type/uuid`, `:db.unique/identity`)
- `:item/order` (`:db.type/ref`)
- `:item/name` (`:db.type/string`)
- `:item/quantity` (`:db.type/bigint`)
- `:item/price` (`:db.type/bigdec`)

### 4.2. Domínio (`service.schema.order` e `service.schema.item`)

```clojure
;; service.schema.order
(def status-created :order.status/created)
(def status-requested :order.status/requested)

(def order-status
  #{status-created
    status-requested})

(s/defschema OrderStatus
  (apply s/enum order-status))

(def order-skeleton
  #:order{:id       s/Uuid
          :customer s/Uuid
          :status   OrderStatus
          :items    [schema.item/Item]})

(s/defschema Order order-skeleton)
```

```clojure
;; service.schema.item
(def new-item-skeleton
  #:item{:order    s/Uuid
         :name     s/Str
         :quantity s/Int
         :price    BigDecimal})

(def item-skeleton
  (assoc new-item-skeleton :item/id s/Uuid))

(s/defschema NewItem new-item-skeleton)
(s/defschema Item item-skeleton)
```

> Nota: `service.db.datomic.order` formata o pull para retornar `:order/customer` como UUID, `:order/status` como keyword (`:db/ident`) e `:order/items` como vetor (vazio `[]` quando ainda não houver itens), além de remover `:db/id`.

### 4.3. Wire (`service.wire.item`)
Validação feita na borda HTTP pelo interceptor `service.system.interceptors.schema/validate-body`:

```clojure
(ns service.wire.item
  (:require [clojure.string :as str]
            [schema.core :as s]))

(def new-item-skeleton
  {:name     (s/constrained s/Str (complement str/blank?))
   :quantity (s/constrained s/Int pos?)
   :price    (s/constrained s/Num pos?)})

(s/defschema NewItem new-item-skeleton)
```

O adapter `service.adapters.item/wire->new-item` permanece simples e puro, convertendo `quantity` para `bigint` (`clojure.core/bigint`) e `price` para `bigdec` (`clojure.core/bigdec`) para compatibilidade entre JSON/EDN e Datomic.

---

## 5. Contrato HTTP (Endpoints)

Todas as rotas utilizam os interceptors globais já existentes:
`route-log-interceptor` → `coerce-body` → `negotiate-content` → `error-interceptor` → `body-params` → `db-interceptor` → `kafka-producer-interceptor`.

E os interceptors de rota `auth/require-customer`, `(schema/coerce-path-param :id :order-id s/Uuid)`, `auth/require-order-owner` (nas rotas com `:id`) e `(schema/validate-body wire.item/NewItem)` (em `POST /orders/:id/items`).

| Método | Rota | Interceptors extras | Request Body | Sucesso | Erros possíveis |
|---|---|---|---|---|---|
| `POST` | `/orders` | `require-customer` | *(vazio)* | `201` — `Order` (`status: created`, `items: []`) | `400`, `401`, `406` |
| `GET` | `/orders` | `require-customer` | — | `200` — `[Order]` (somente do customer) | `400`, `401`, `406` |
| `GET` | `/orders/:id` | `require-customer`, `(coerce-path-param :id :order-id s/Uuid)`, `require-order-owner` | — | `200` — `Order` | `400`, `401`, `403`, `406` |
| `POST` | `/orders/:id/items` | `require-customer`, `(coerce-path-param :id :order-id s/Uuid)`, `require-order-owner`, `(validate-body wire.item/NewItem)` | `{:name :quantity :price}` | `201` — `Item` criado | `400`, `401`, `403`, `406`, `409` |
| `POST` | `/orders/:id/finalize` | `require-customer`, `(coerce-path-param :id :order-id s/Uuid)`, `require-order-owner` | *(vazio)* | `200` — `Order` (`status: requested`) | `400`, `401`, `403`, `406`, `409` |

### Exemplos de payload

**Request `POST /orders/:id/items` (JSON):**
```json
{
  "name": "Teclado Mecânico",
  "quantity": 2,
  "price": 350.50
}
```

**Response `GET /orders/:id` (JSON):**
```json
{
  "id": "a1b2c3d4-...",
  "customer": "e5f6a7b8-...",
  "status": "creating",
  "items": [
    {
      "id": "99887766-...",
      "order": "a1b2c3d4-...",
      "name": "Teclado Mecânico",
      "quantity": 2,
      "price": 350.50
    }
  ]
}
```

**Response `GET /orders/:id` (EDN):**
```clojure
#:order{:id       #uuid "a1b2c3d4-..."
        :customer #uuid "e5f6a7b8-..."
        :status   :order.status/creating
        :items    [#:item{:id       #uuid "99887766-..."
                          :order    #uuid "a1b2c3d4-..."
                          :name     "Teclado Mecânico"
                          :quantity 2N
                          :price    350.50M}]}
```

*(Nota: o `json-value-fn` em `content.clj` já converte `UUID` para string e keywords para `name`; verificar preservação de `BigDecimal`/`BigInt` no JSON com `clojure.data.json/write-str`.)*

---

## 6. Mensageria Kafka (`ORDERS`)

### 6.1. Infraestrutura (`docker-compose.yml`)
Adicionar criação do tópico **`ORDERS`** (em uppercase) no serviço `kafka-setup`, ao lado de `CUSTOMERS` e `TEST-TOPIC-001`.

### 6.2. Produtor (`service.ports.producer/order-created` e `order-requested`)
- Disparado ao criar (`POST /orders`, status `:order.status/created`) e ao finalizar (`POST /orders/:id/finalize`, status `:order.status/requested`).
- **Tópico:** `"ORDERS"`
- **Key:** `(str (:order/id order))`
- **Value:**
  ```clojure
  {:order/id     (:order/id order)
   :order/status (:order/status order)}
  ```

### 6.3. Consumidor (`service.system.components.kafka-consumer` + `service.ports.consumer`)
- **Namespace `service.ports.consumer`:**
  - Função pura/isolada `handle-order-event!`:
    - Recebe o evento desserializado (mapa Clojure lido via `clojure.edn/read-string`, alinhado com `(str value)` do `KafkaProducer` atual).
    - Quando `(= (:order/status event) :order.status/requested)`, registra via `io.pedestal.log/info`:
      ```clojure
      (log/info :event        :order-requested-consumed
                :order/id     (:order/id event)
                :order/status (:order/status event))
      ```
    - Eventos com outros status (ou malformados) são ignorados com log de `warn` sem derrubar o loop do consumidor.
- **Namespace `service.system.components.kafka-consumer`:**
  - Implementa `component/Lifecycle` com `start`/`stop` idempotentes e seguros:
    - Assina o tópico `"ORDERS"` (`bootstrap.servers` `"localhost:9092"`, `group.id` `"orders-service-consumer"`).
    - Roda loop de polling em thread daemon dedicada usando `AtomicBoolean` para shutdown limpo e `(.wakeup consumer)` no `stop`.
    - No ambiente `:test`, não inicia conexão com broker Kafka real (retorna o componente sem subir thread).
  - Registrado em `service.system/new-system` como `:kafka-consumer` (dependendo de `:environment`).

### 6.4. Estratégia de Testes
- **Integração HTTP + Datomic + `MockKafkaProducer`:**
  - Verifica criação, listagem filtrada por customer, busca por ID, adição de itens, finalização e publicação exata no tópico `"ORDERS"`.
  - Verifica que nenhum evento é publicado em `ORDERS` ao criar pedido, adicionar item ou falhar em `400`/`401`/`403`/`404`/`409`.
- **Unitários:**
  - `service.logic.order-test`: transições válidas e erros da máquina de estados.
  - `service.adapters.item-test`: conversão `wire->new-item` (`bigint`/`bigdec`).
  - `service.ports.consumer-test`: `handle-order-event!` com status `requested`, outros status e payload inválido.
  - `service.system.interceptors.auth-test`: `require-customer` com header ausente, UUID inválido, customer inexistente e válido.

---

## 7. Critérios de Aceitação (Given / When / Then)

1. **Criação de pedido**
   - *Given* um customer existente identificado em `customer-id`
   - *When* enviar `POST /orders`
   - *Then* retorna `201` com `:order/status :order.status/creating`, `:order/customer` igual ao customer do header, `:order/items []`, e **nenhum** evento é publicado em `ORDERS`.

2. **Adição de item em pedido em criação**
   - *Given* um pedido do customer em `:order.status/creating`
   - *When* enviar `POST /orders/:id/items` com `{name, quantity > 0, price > 0}`
   - *Then* retorna `201`, o item fica persistido vinculado ao pedido em `GET /orders/:id`, e **nenhum** evento é publicado em `ORDERS`.

3. **Validação de payload do item**
   - *Given* um pedido do customer em `:order.status/creating`
   - *When* enviar `POST /orders/:id/items` com `name` em branco, `quantity <= 0`, `price <= 0` ou campo obrigatório ausente
   - *Then* retorna `400` (`{:type "bad-request" :message "Invalid request payload"}`) e o item não é salvo.

4. **Finalização do pedido e evento Kafka**
   - *Given* um pedido do customer em `:order.status/creating` com pelo menos 1 item
   - *When* enviar `POST /orders/:id/finalize`
   - *Then* retorna `200` com `:order/status :order.status/requested` e publica em `ORDERS` com key `(str order-id)` e value `{:order/id order-id :order/status :order.status/requested}`.

5. **Imutabilidade após finalização**
   - *Given* um pedido em `:order.status/requested`
   - *When* enviar `POST /orders/:id/items`
   - *Then* retorna `409` (`:type :conflict`), o pedido permanece inalterado e nenhum novo evento é publicado.
   - *When* enviar `POST /orders/:id/finalize` novamente
   - *Then* retorna `409` (`:type :conflict`) e nenhum novo evento é publicado.

6. **Finalizar pedido vazio**
   - *Given* um pedido em `:order.status/creating` sem itens
   - *When* enviar `POST /orders/:id/finalize`
   - *Then* retorna `400` (`:type :bad-request`), o pedido continua em `:order.status/creating` e nenhum evento é publicado.

7. **Autorização e isolamento entre customers**
   - *When* enviar qualquer requisição a `/orders` sem `customer-id` → `401` (`:unauthorized`).
   - *When* enviar `customer-id` com UUID inválido → `400` (`:bad-request`).
   - *When* enviar `customer-id` de customer inexistente → `401` (`:unauthorized`).
   - *Given* um pedido do customer A
   - *When* customer B chamar `GET /orders` → não lista o pedido do customer A.
   - *When* customer B chamar `GET /orders/:id`, `POST /orders/:id/items` ou `POST /orders/:id/finalize` no pedido do customer A → `403` (`:forbidden`).

8. **Consumidor de `ORDERS`**
   - *When* o consumidor recebe um evento `{:order/id <uuid> :order/status :order.status/requested}` do tópico `ORDERS`
   - *Then* registra a mensagem no log com `:event :order-requested-consumed`, `:order/id` e `:order/status`.
   - *When* recebe outro status ou payload inválido
   - *Then* não lança exceção que derrube o consumidor.

9. **Negociação de conteúdo**
   - Todos os endpoints e erros respeitam `Content-Type` (`application/json` e `application/edn`) e `Accept` (`application/json`, `application/edn`, retornando `406` para não suportados) e geram logs `:route-enter` / `:route-leave`.

---

## 8. Decisões Consolidadas

1. **Identificação do customer:** header obrigatório `customer-id: <uuid>` (sem JWT por enquanto).
2. **Finalizar pedido vazio:** bloqueado com `400 Bad Request` quando não houver itens.
3. **Endpoint de finalização:** `POST /orders/:id/finalize`.
4. **Resposta de `POST /orders/:id/items`:** retorna o `Item` criado (`201`).
