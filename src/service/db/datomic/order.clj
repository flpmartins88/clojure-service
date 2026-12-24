(ns service.db.datomic.order
  (:require [datomic.client.api :as d]
            [schema.core :as s]
            [service.schema.order :as schema.order]
            [service.system.types :as types])
  (:import (clojure.lang ExceptionInfo)))

(def ^:private order-pull
  [:order/id
   {:order/customer [:customer/id]}
   {:order/status [:db/ident]}
   {:item/_order [:item/id :item/name :item/quantity :item/price]}])

(defn ^:private format-order [order]
  (let [order-id (:order/id order)
        items    (->> (:item/_order order)
                      (mapv #(-> %
                                 (assoc :item/order order-id)
                                 (dissoc :db/id))))]
    (-> order
        (update :order/customer :customer/id)
        (update :order/status :db/ident)
        (assoc :order/items items)
        (dissoc :item/_order :db/id))))

(s/defn find-by-id :- (s/maybe schema.order/Order)
  [order-id :- s/Uuid
   db :- s/Any]
  (some-> (d/q {:query '{:find  [(pull ?order pattern)]
                         :in    [$ ?order-id pattern]
                         :where [[?order :order/id ?order-id]]}
                :args  [db order-id order-pull]})
          ffirst
          format-order))

(s/defn find-by-customer-id-and-order-id :- (s/maybe schema.order/Order)
  [customer-id :- s/Uuid
   order-id :- s/Uuid
   db :- s/Any]
  (some-> (d/q {:query '{:find  [(pull ?order pattern)]
                         :in    [$ ?customer-id ?order-id pattern]
                         :where [[?customer :customer/id ?customer-id]
                                 [?order :order/id ?order-id]
                                 [?order :order/customer ?customer]]}
                :args  [db customer-id order-id order-pull]})
          ffirst
          format-order))

(s/defn find-all-by-customer :- [schema.order/Order]
  [customer-id :- s/Uuid
   db :- s/Any]
  (->> (d/q {:query '{:find  [(pull ?order pattern)]
                      :in    [$ ?customer-id pattern]
                      :where [[?customer :customer/id ?customer-id]
                              [?order :order/customer ?customer]]}
             :args  [db customer-id order-pull]})
       (mapv (comp format-order first))))

(s/defn create! :- schema.order/Order
  [customer-id :- s/Uuid
   datomic :- types/Datomic]
  (let [order-id           (random-uuid)
        tx-order           {:order/id       order-id
                            :order/customer [:customer/id customer-id]
                            :order/status   schema.order/status-created}
        {:keys [db-after]} (d/transact datomic {:tx-data [tx-order]})]
    (find-by-id order-id db-after)))

(defn ^:private ident->eid [ident db]
  (:db/id (d/pull db {:selector [:db/id] :eid ident})))

(s/defn update-status! :- schema.order/Order
  [order-id :- s/Uuid
   current-status :- schema.order/OrderStatus
   new-status :- schema.order/OrderStatus
   datomic :- types/Datomic]
  (let [db          (d/db datomic)
        current-eid (ident->eid current-status db)
        new-eid     (ident->eid new-status db)]
    (try
      (let [{:keys [db-after]}
            (d/transact datomic {:tx-data [[:db/cas [:order/id order-id] :order/status current-eid new-eid]]})]
        (find-by-id order-id db-after))
      (catch ExceptionInfo ex
        (if (= :cognitect.anomalies/conflict (:cognitect.anomalies/category (ex-data ex)))
          (throw (ex-info "Order status conflict"
                          {:type        :conflict
                           :order/id    order-id
                           :from-status current-status
                           :to-status   new-status}))
          (throw ex))))))
