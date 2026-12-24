(ns service.adapters.order
  (:require [schema.core :as s]
            [service.adapters.item :as adapters.item]
            [service.schema.order :as schema.order]
            [service.wire.order :as wire.order]))

(s/defn internal->wire :- wire.order/Order
  [{order-id     :order/id
    customer-id  :order/customer
    order-status :order/status
    order-items  :order/items} :- schema.order/Order]
  {:id       order-id
   :customer customer-id
   :status   (keyword (name order-status))
   :items    (mapv adapters.item/internal->wire order-items)})

(s/defn internal->event :- wire.order/OrderEvent
  [{order-id     :order/id
    order-status :order/status} :- schema.order/Order]
  {:id     order-id
   :status (keyword (name order-status))})
