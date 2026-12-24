(ns service.wire.order
  (:require [schema.core :as s]
            [service.wire.item :as wire.item]))

(def status-created
  :created)

(def status-requested
  :requested)

(def order-status
  #{status-created
    status-requested})

(s/defschema OrderStatus
  (apply s/enum order-status))

(def order-skeleton
  {:id       s/Uuid
   :customer s/Uuid
   :status   OrderStatus
   :items    [wire.item/Item]})

(def order-event-skeleton
  {:id     s/Uuid
   :status OrderStatus})

(s/defschema Order
  order-skeleton)

(s/defschema OrderEvent
  order-event-skeleton)
