(ns service.schema.item
  (:require [schema.core :as s]))

(def item-skeleton
  #:item{:id       s/Uuid
         :order    s/Uuid
         :name     s/Str
         :quantity s/Int
         :price    BigDecimal})

(s/defschema Item
  item-skeleton)
