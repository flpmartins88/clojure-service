(ns service.wire.item
  (:require [clojure.string :as str]
            [schema.core :as s]))

(def new-item-skeleton
  {:name     (s/constrained s/Str (complement str/blank?))
   :quantity (s/constrained s/Int pos?)
   :price    (s/constrained s/Num pos?)})

(s/defschema NewItem
  new-item-skeleton)
