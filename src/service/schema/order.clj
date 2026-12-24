(ns service.schema.order
  (:require [schema.core :as s]
            [service.schema.item :as schema.item]))

(def status-creating
  :order.status/creating)

(def status-requested
  :order.status/requested)

(def order-status
  #{status-creating
    status-requested})

(s/defschema OrderStatus
  (apply s/enum order-status))

(def order-skeleton
  #:order{:id       s/Uuid
          :customer s/Uuid
          :status   OrderStatus
          :items    [schema.item/Item]})

(s/defschema Order
  order-skeleton)
