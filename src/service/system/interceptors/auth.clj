(ns service.system.interceptors.auth
  (:require [clojure.string :as str]
            [datomic.client.api :as d]
            [io.pedestal.interceptor :as interceptor]
            [service.db.datomic.customer :as datomic.customer]
            [service.db.datomic.order :as datomic.order]))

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
                  (if-let [_customer (datomic.customer/find-by-id customer-id (d/db datomic))]
                    (assoc-in context [:request :customer :id] customer-id)
                    (throw (ex-info "Customer not found"
                                    {:type        :unauthorized
                                     :customer-id customer-id}))))))}))

(defn require-owner
  [resource-id-extract-fn
   owner-id-extract-fn
   validation-fn]
  (interceptor/interceptor
    {:name  ::require-owner
     :enter (fn [context]
              (let [datomic     (get-in context [:request :components :datomic])
                    owner-id    (owner-id-extract-fn context)
                    resource-id (resource-id-extract-fn context)]
                (when-not (validation-fn owner-id resource-id (d/db datomic))
                  (throw (ex-info "Resource does not belong to owner"
                                  {:type        :forbidden
                                   :owner-id    owner-id
                                   :resource-id resource-id})))
                context))}))

(defn ^:private extract-order-id
  [context]
  (get-in context [:request :order-id]))

(defn ^:private extract-customer-id
  [context]
  (get-in context [:request :customer :id]))

(defn ^:private order-owner?
  [owner-id resource-id db]
  (some? (datomic.order/find-by-customer-id-and-order-id owner-id resource-id db)))

(def require-order-owner
  (require-owner extract-order-id
                 extract-customer-id
                 order-owner?))
