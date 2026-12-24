(ns service.adapters.customer
  (:require [schema.core :as s]
            [service.schema.customer :as schema.customer]
            [service.wire.customer :as wire.customer]))

(s/defn wire->new-customer :- schema.customer/NewCustomer
  [wire-customer :- wire.customer/NewCustomer]
  (when-let [errors (s/check wire.customer/NewCustomer wire-customer)]
    (throw (ex-info "Invalid customer payload"
                    {:type   :bad-request
                     :errors errors})))
  (let [{customer-name :name
         customer-type :type} wire-customer
        customer-type (keyword "customer.type" (name customer-type))]
    #:customer {:name customer-name
                :type customer-type}))
