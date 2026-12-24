(ns service.adapters.customer
  (:require [schema.core :as s]
            [service.schema.customer :as schema.customer]
            [service.wire.customer :as wire.customer]))

(s/defn wire->new-customer :- schema.customer/NewCustomer
  [{customer-name :name
    customer-type :type} :- wire.customer/NewCustomer]
  #:customer {:name customer-name
              :type (keyword "customer.type" (name customer-type))})

(s/defn internal->wire :- wire.customer/Customer
  [{customer-id   :customer/id
    customer-name :customer/name
    customer-type :customer/type} :- schema.customer/Customer]
  {:id   customer-id
   :name customer-name
   :type (name customer-type)})
