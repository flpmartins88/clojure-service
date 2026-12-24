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
