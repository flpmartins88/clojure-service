(ns service.ports.http-server
  (:require [service.adapters.customer :as adapters.customer]
            [service.controllers.customer :as controllers.customer]
            [service.system.interceptors.schema :as interceptors.schema]
            [service.wire.customer :as wire.customer]))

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
  (if-let [parsed-id (parse-uuid customer-id)]
    {:status 200
     :body   (controllers.customer/find-by-id! parsed-id {:datomic datomic})}
    (throw (ex-info "Invalid customer id"
                    {:type :bad-request
                     :id   customer-id}))))

(defn all-customers!
  [{{datomic :datomic} :components}]
  {:status 200
   :body   (controllers.customer/find-all {:datomic datomic})})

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

(def default-routes
  #{["/status"
     :get status
     :route-name :status-route]})
