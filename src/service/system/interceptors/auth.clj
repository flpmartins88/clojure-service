(ns service.system.interceptors.auth
  (:require [clojure.string :as str]
            [datomic.client.api :as d]
            [io.pedestal.interceptor :as interceptor]
            [service.db.datomic.customer :as datomic.customer]
            [service.db.datomic.order :as datomic.order]
            [service.logic.order :as logic.order]))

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

(def require-order-owner
  (interceptor/interceptor
    {:name  ::require-order-owner
     :enter (fn [context]
              (let [raw-order-id (get-in context [:request :path-params :id])
                    customer-id  (get-in context [:request :customer :customer/id])
                    datomic      (get-in context [:request :components :datomic])
                    order-id     (parse-uuid raw-order-id)]
                (when-not order-id
                  (throw (ex-info "Invalid order id"
                                  {:type :bad-request
                                   :id   raw-order-id})))
                (if-let [order (datomic.order/find-by-id order-id (d/db datomic))]
                  (do
                    (logic.order/ensure-owner! order customer-id)
                    (assoc-in context [:request :order] order))
                  (throw (ex-info "Order not found"
                                  {:type     :not-found
                                   :order/id order-id})))))}))
