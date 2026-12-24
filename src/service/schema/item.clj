(ns service.schema.item
  (:require [schema.core :as s]))

(def new-item-skeleton
  #:item{:order    s/Uuid
         :name     s/Str
         :quantity s/Int
         :price    BigDecimal})

(def item-skeleton
  (assoc new-item-skeleton :item/id s/Uuid))

(s/defschema NewItem
  new-item-skeleton)

(s/defschema Item
  item-skeleton)
