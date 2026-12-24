(ns service.ports.producer
  (:require [schema.core :as s]
            [service.schema.customer :as schema.customer]
            [service.schema.order :as schema.order]
            [service.system.protocols.kafka-producer :as protocols.kafka-producer]
            [service.system.types :as types]))

(s/defn customer-created
  [customer :- schema.customer/Customer
   producer :- types/KafkaProducer]
  (let [customer-id (str (:customer/id customer))]
    (protocols.kafka-producer/produce! producer "CUSTOMERS" customer-id customer)))

(defn ^:private publish-order-event!
  [order producer]
  (let [order-id (str (:order/id order))
        event    {:order/id     (:order/id order)
                  :order/status (:order/status order)}]
    (protocols.kafka-producer/produce! producer "ORDERS" order-id event)))

(s/defn order-created
  [order :- schema.order/Order
   producer :- types/KafkaProducer]
  (publish-order-event! order producer))

(s/defn order-requested
  [order :- schema.order/Order
   producer :- types/KafkaProducer]
  (publish-order-event! order producer))
