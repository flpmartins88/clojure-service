(ns service.db.datomic.order
  (:require [datomic.client.api :as d]
            [schema.core :as s]
            [service.schema.order :as schema.order]
            [service.system.types :as types]))

(def ^:private order-pull
  [:order/id
   {:order/customer [:customer/id]}
   {:order/status [:db/ident]}
   {:item/_order [:item/id :item/name :item/quantity :item/price]}])

(defn- format-order [order]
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

(s/defn find-by-customer :- [schema.order/Order]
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
                            :order/status   schema.order/status-creating}
        {:keys [db-after]} (d/transact datomic {:tx-data [tx-order]})]
    (find-by-id order-id db-after)))

(s/defn update-status! :- schema.order/Order
  [order-id :- s/Uuid
   new-status :- schema.order/OrderStatus
   datomic :- types/Datomic]
  (let [{:keys [db-after]} (d/transact datomic {:tx-data [[:db/add [:order/id order-id] :order/status new-status]]})]
    (find-by-id order-id db-after)))
