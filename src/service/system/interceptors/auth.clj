(ns service.system.interceptors.auth
  (:require [clojure.string :as str]
            [datomic.client.api :as d]
            [io.pedestal.interceptor :as interceptor]
            [service.db.datomic.customer :as datomic.customer]))

(def require-customer
  (interceptor/interceptor
    {:name  ::require-customer
     :enter (fn [context]
              (let [raw-id  (get-in context [:request :headers "customer-id"])
                    datomic (get-in context [:request :components :datomic])]
                (when (str/blank? raw-id)
                  (throw (ex-info "Missing customer-id header"
                                  {:type :unauthorized})))
                (let [customer-id (parse-uuid raw-id)]
                  (when-not customer-id
                    (throw (ex-info "Invalid customer-id header"
                                    {:type        :bad-request
                                     :customer-id raw-id})))
                  (if-let [customer (datomic.customer/find-by-id customer-id (d/db datomic))]
                    (assoc-in context [:request :customer] customer)
                    (throw (ex-info "Customer not found"
                                    {:type        :unauthorized
                                     :customer-id customer-id}))))))}))
