(ns service.ports.http-server
  (:require [service.adapters.customer :as adapters.customer]
            [service.adapters.item :as adapters.item]
            [service.controllers.customer :as controllers.customer]
            [service.controllers.order :as controllers.order]
            [service.db.datomic.order :as datomic.order]
            [service.system.interceptors.auth :as interceptors.auth]
            [service.system.interceptors.schema :as interceptors.schema]
            [service.wire.customer :as wire.customer]
            [service.wire.item :as wire.item]))

(defn ^:private parse-uuid-param!
  [raw-id message]
  (or (parse-uuid raw-id)
      (throw (ex-info message
                      {:type :bad-request
                       :id   raw-id}))))

(defn ^:private extract-order-id
  [context]
  (parse-uuid-param! (get-in context [:request :path-params :id]) "Invalid order id"))

(defn ^:private extract-customer-id
  [context]
  (get-in context [:request :customer :id]))

(defn ^:private order-owner?
  [owner-id resource-id db]
  (some? (datomic.order/find-by-customer-id-and-order-id owner-id resource-id db)))

(def ^:private require-order-owner
  (interceptors.auth/require-owner extract-order-id
                                   extract-customer-id
                                   order-owner?))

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
  [{{customer-id :id} :path-params
    {datomic :datomic} :components}]
  (let [parsed-id (parse-uuid-param! customer-id "Invalid customer id")]
    {:status 200
     :body   (controllers.customer/find-by-id! parsed-id {:datomic datomic})}))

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
  [{{order-id :id}     :path-params
    {datomic :datomic} :components}]
  (let [parsed-id (parse-uuid-param! order-id "Invalid order id")]
    {:status 200
     :body   (controllers.order/find-by-id! parsed-id {:datomic datomic})}))

(defn add-order-item!
  [{{order-id :id}     :path-params
    payload            :validated-body
    {datomic :datomic} :components}]
  (let [parsed-id (parse-uuid-param! order-id "Invalid order id")
        new-item  (adapters.item/wire->new-item payload parsed-id)]
    {:status 201
     :body   (controllers.order/add-item! parsed-id new-item {:datomic datomic})}))

(defn finalize-order!
  [{{order-id :id}             :path-params
    {:keys [datomic producer]} :components}]
  (let [parsed-id (parse-uuid-param! order-id "Invalid order id")]
    {:status 200
     :body   (controllers.order/finalize! parsed-id {:datomic datomic :producer producer})}))

(def customer-routes
  #{["/customers"
     :post [(interceptors.schema/validate-body wire.customer/NewCustomer)
            create-customer!]
     :route-name :customers-create]
    ["/customers"
     :get all-customers!
     :route-name :customers-get]
    ["/customers/:id"
     :get customer-by-id!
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
           require-order-owner
           order-by-id!]
     :route-name :get-order-by-id]
    ["/orders/:id/items"
     :post [interceptors.auth/require-customer
            require-order-owner
            (interceptors.schema/validate-body wire.item/NewItem)
            add-order-item!]
     :route-name :orders-add-item]
    ["/orders/:id/finalize"
     :post [interceptors.auth/require-customer
            require-order-owner
            finalize-order!]
     :route-name :orders-finalize]})

(def default-routes
  #{["/status"
     :get status
     :route-name :status-route]})
