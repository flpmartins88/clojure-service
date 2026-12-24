(ns service.db.datomic.customer
  (:require [schema.core :as s]
            [service.schema.customer :as schema.customer]
            [datomic.client.api :as d]
            [service.system.types :as types]))

(defn ^:private format-customer [customer]
  (-> customer
      (assoc :customer/type (get-in customer [:customer/type :db/ident]))
      (dissoc :db/id)))

(s/defn find-by-id :- (s/maybe schema.customer/Customer)
  [customer-id :- s/Uuid
   db :- s/Any]
  (some-> (d/q '{:find  [(pull ?customer [* {:customer/type [:db/ident]}])]
                 :in    [$ ?customer-id]
                 :where [[?customer :customer/id ?customer-id]]}
               db customer-id)
          ffirst
          format-customer))

(s/defn persist! :- schema.customer/Customer
  [customer :- schema.customer/NewCustomer
   datomic :- types/Datomic]
  (let [customer-id        (random-uuid)
        customer-with-id   (assoc customer :customer/id customer-id)
        {:keys [db-after]} (d/transact datomic {:tx-data [customer-with-id]})]
    (find-by-id customer-id db-after)))

(s/defn find-all :- [schema.customer/Customer]
  [datomic :- types/Datomic]
  (->> (d/q '{:find  [(pull ?customer [* {:customer/type [:db/ident]}])]
              :where [[?customer :customer/id _]]}
            (d/db datomic))
       (map (comp format-customer first))))
