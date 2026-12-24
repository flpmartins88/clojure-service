(ns service.ports.http-server
  (:require [schema.core :as s]
            [service.adapters.customer :as adapters.customer]
            [service.adapters.item :as adapters.item]
            [service.controllers.customer :as controllers.customer]
            [service.controllers.order :as controllers.order]
            [service.system.interceptors.auth :as interceptors.auth]
            [service.system.interceptors.schema :as interceptors.schema]
            [service.wire.customer :as wire.customer]
            [service.wire.item :as wire.item]))

(defn status
  [_request]
  {:status 200
   :body   "OK"})

(defn create-customer!
  [{payload                    :validated-body
    {:keys [datomic producer]} :components}]
  {:status 201
   :body   (-> payload
               adapters.customer/wire->new-customer
               (controllers.customer/add! {:datomic datomic :producer producer}))})

(defn customer-by-id!
  [{customer-id        :customer-id
    {datomic :datomic} :components}]
  {:status 200
   :body   (controllers.customer/find-by-id! customer-id {:datomic datomic})})

(defn all-customers!
  [{{datomic :datomic} :components}]
  {:status 200
   :body   (controllers.customer/find-all {:datomic datomic})})

(defn create-order!
  [{{customer-id :id}          :customer
    {:keys [datomic producer]} :components}]
  {:status 201
   :body   (controllers.order/create! customer-id {:datomic datomic :producer producer})})

(defn all-orders!
  [{{customer-id :id} :customer
    {datomic :datomic} :components}]
  {:status 200
   :body   (controllers.order/find-all-by-customer customer-id {:datomic datomic})})

(defn order-by-id!
  [{order-id           :order-id
    {datomic :datomic} :components}]
  {:status 200
   :body   (controllers.order/find-by-id! order-id {:datomic datomic})})

(defn add-order-item!
  [{order-id           :order-id
    payload            :validated-body
    {datomic :datomic} :components}]
  (let [new-item (adapters.item/wire->new-item payload order-id)]
    {:status 201
     :body   (controllers.order/add-item! order-id new-item {:datomic datomic})}))

(defn finalize-order!
  [{order-id                   :order-id
    {:keys [datomic producer]} :components}]
  {:status 200
   :body   (controllers.order/finalize! order-id {:datomic datomic :producer producer})})

(def customer-routes
  #{["/customers"
     :post [(interceptors.schema/validate-body wire.customer/NewCustomer)
            create-customer!]
     :route-name :customers-create]
    ["/customers"
     :get all-customers!
     :route-name :customers-get]
    ["/customers/:id"
     :get [(interceptors.schema/coerce-path-param :id :customer-id s/Uuid)
           customer-by-id!]
     :route-name :get-customer-by-id]})

(def order-routes
  #{["/orders"
     :post [interceptors.auth/require-customer create-order!]
     :route-name :orders-create]
    ["/orders"
     :get [interceptors.auth/require-customer all-orders!]
     :route-name :orders-get]
    ["/orders/:id"
     :get [interceptors.auth/require-customer
           (interceptors.schema/coerce-path-param :id :order-id s/Uuid)
           interceptors.auth/require-order-owner
           order-by-id!]
     :route-name :get-order-by-id]
    ["/orders/:id/items"
     :post [interceptors.auth/require-customer
            (interceptors.schema/coerce-path-param :id :order-id s/Uuid)
            interceptors.auth/require-order-owner
            (interceptors.schema/validate-body wire.item/NewItem)
            add-order-item!]
     :route-name :orders-add-item]
    ["/orders/:id/finalize"
     :post [interceptors.auth/require-customer
            (interceptors.schema/coerce-path-param :id :order-id s/Uuid)
            interceptors.auth/require-order-owner
            finalize-order!]
     :route-name :orders-finalize]})

(def default-routes
  #{["/status"
     :get status
     :route-name :status-route]})
