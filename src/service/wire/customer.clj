(ns service.wire.customer
  (:require [schema.core :as s]))

(def customer-type
  #{"person" "company"})

(s/defschema CustomerType (apply s/enum customer-type))

(def new-customer-skeleton {:name s/Str
                            :type CustomerType})

(s/defschema NewCustomer new-customer-skeleton)
