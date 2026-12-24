(ns service.ports.producer
  (:require [schema.core :as s]
            [service.adapters.customer :as adapters.customer]
            [service.adapters.order :as adapters.order]
            [service.schema.customer :as schema.customer]
            [service.schema.order :as schema.order]
            [service.system.protocols.kafka-producer :as protocols.kafka-producer]
            [service.system.types :as types]
            [service.wire.customer :as wire.customer]
            [service.wire.order :as wire.order]))

(def settings
  {:customers {:schema       wire.customer/Customer
               :topic-str    "CUSTOMERS"
               :content-type :edn}
   :orders    {:schema       wire.order/OrderEvent
               :topic-str    "ORDERS"
               :content-type :edn}})

(s/defn customer-created
  [customer :- schema.customer/Customer
   producer :- types/KafkaProducer]
  (let [customer-id (str (:customer/id customer))
        event       (adapters.customer/internal->wire customer)]
    (protocols.kafka-producer/produce! producer :customers customer-id event)))

(defn ^:private publish-order-event!
  [order producer]
  (let [order-id (str (:order/id order))
        event    (adapters.order/internal->event order)]
    (protocols.kafka-producer/produce! producer :orders order-id event)))

(s/defn order-created
  [order :- schema.order/Order
   producer :- types/KafkaProducer]
  (publish-order-event! order producer))

(s/defn order-requested
  [order :- schema.order/Order
   producer :- types/KafkaProducer]
  (publish-order-event! order producer))
