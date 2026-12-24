(ns service.adapters.item
  (:require [schema.core :as s]
            [service.schema.item :as schema.item]
            [service.wire.item :as wire.item]))

(s/defn wire->new-item :- schema.item/NewItem
  [{:keys [name quantity price]} :- wire.item/NewItem
   order-id :- s/Uuid]
  #:item{:order    order-id
         :name     name
         :quantity (biginteger quantity)
         :price    (bigdec price)})

(s/defn internal->wire :- wire.item/Item
  [{item-id       :item/id
    order-id      :item/order
    item-name     :item/name
    item-quantity :item/quantity
    item-price    :item/price} :- schema.item/Item]
  {:id       item-id
   :order    order-id
   :name     item-name
   :quantity item-quantity
   :price    item-price})
