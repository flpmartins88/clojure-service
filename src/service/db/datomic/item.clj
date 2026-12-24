(ns service.db.datomic.item
  (:require [datomic.client.api :as d]
            [schema.core :as s]
            [service.schema.item :as schema.item]
            [service.system.types :as types]))

(def ^:private item-pull
  [:item/id
   {:item/order [:order/id]}
   :item/name
   :item/quantity
   :item/price])

(defn ^:private format-item [item]
  (-> item
      (update :item/order :order/id)
      (dissoc :db/id)))

(s/defn find-by-id :- (s/maybe schema.item/Item)
  [item-id :- s/Uuid
   db :- s/Any]
  (some-> (d/q {:query '{:find  [(pull ?item pattern)]
                         :in    [$ ?item-id pattern]
                         :where [[?item :item/id ?item-id]]}
                :args  [db item-id item-pull]})
          ffirst
          format-item))

(s/defn persist! :- schema.item/Item
  [item :- schema.item/NewItem
   datomic :- types/Datomic]
  (let [item-id            (random-uuid)
        tx-item            {:item/id       item-id
                            :item/order    [:order/id (:item/order item)]
                            :item/name     (:item/name item)
                            :item/quantity (biginteger (:item/quantity item))
                            :item/price    (bigdec (:item/price item))}
        {:keys [db-after]} (d/transact datomic {:tx-data [tx-item]})]
    (find-by-id item-id db-after)))

(s/defn find-all :- [schema.item/Item]
  [datomic :- types/Datomic]
  (->> (d/q {:query '{:find  [(pull ?item pattern)]
                      :in    [$ pattern]
                      :where [[?item :item/id _]]}
             :args  [(d/db datomic) item-pull]})
       (map (comp format-item first))))
