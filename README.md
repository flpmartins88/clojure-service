# Serviço de exemplo em Clojure

Serviço usando coisas que fui aprendendo

Versão inicial baseada [nesse tutorial](http://pedestal.io/guides/pedestal-with-component)

## Passos iniciais para executar o projeto:

### Datomic
O projeto usa `com.datomic/local` (`1.0.301`), disponível diretamente no Maven Central (não requer mais credenciais da Cognitect). Em desenvolvimento e testes, o armazenamento está configurado em memória (`:storage-dir :mem`).

### Kafka
O arquivo do docker-compose sobe o Kafka em modo KRaft (sem ZooKeeper, compatível com `kafka-clients` 4.x):

    docker compose up -d kafka-broker

Para criar os tópicos (`CUSTOMERS`, `ORDERS` e `TEST-TOPIC-001`):

    docker compose up kafka-setup

## API HTTP

Os endpoints respeitam os headers `Content-Type` (entrada) e `Accept` (saída), suportando `application/edn` (padrão) e `application/json`, com respostas convertidas para o formato wire via adapters (`internal->wire`).

Produtor e consumidor Kafka são configurados de forma declarativa em `service.ports.producer/settings` e `service.ports.consumer/settings` (`:topic-str`, `:schema`, `:content-type` padrão `:edn` com suporte a `:json`, e `:handler-fn` no consumidor).

Rotas de `/orders` exigem o header `customer-id: <uuid>` identificando um customer cadastrado.

Erros lançados como `ExceptionInfo` com `:type` no `ex-data` são tratados pelo interceptor global:
- `:bad-request`, `:invalid-input`, `:schema.core/error` → `400`
- `:unauthorized` → `401`
- `:forbidden` → `403`
- `:not-found` → `404`
- `:conflict` → `409`
- Demais erros → `500`

## Testes

Passos necessários para rodar os testes do projeto:

### Datomic
Usa `com.datomic/local` em memória automaticamente no ambiente `:test`.

### Kafka
Os testes usam `MockKafkaProducer` em memória (`test/service/helpers/kafka_producer.clj`), então não exigem um broker Kafka em execução.

## Libs

- [Components](https://github.com/stuartsierra/component)
- [Pedestal](http://pedestal.io/guides)
- [Schema](https://github.com/plumatic/schema)
- [Datomic](https://datomic.com) (usando `com.datomic/local`)
- [Kafka](https://kafka.apache.org)
- [Matcher Combinators](https://github.com/nubank/matcher-combinators)

# Futuro

- Melhorar a integração com o Datomic
- Melhorar a estrutura do projeto
- Achar um Datomic em Docker????
- Separar os testes unitários dos testes de integração
- Consumir eventos do Kafka
