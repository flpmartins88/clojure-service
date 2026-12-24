(ns service.controllers.order
  (:require [datomic.client.api :as d]
            [schema.core :as s]
            [service.db.datomic.item :as datomic.item]
            [service.db.datomic.order :as datomic.order]
            [service.logic.order :as logic.order]
            [service.ports.producer :as ports.producer]
            [service.schema.context :as schema.context]
            [service.schema.item :as schema.item]
            [service.schema.order :as schema.order]))

(s/defn create! :- schema.order/Order
  [customer-id :- s/Uuid
   {:keys [datomic producer]} :- schema.context/Context]
  (doto (datomic.order/create! customer-id datomic)
    (ports.producer/order-created producer)))

(s/defn find-all-by-customer :- [schema.order/Order]
  [customer-id :- s/Uuid
   {:keys [datomic]} :- schema.context/Context]
  (datomic.order/find-all-by-customer customer-id (d/db datomic)))

(s/defn find-by-id! :- schema.order/Order
  [order-id :- s/Uuid
   {:keys [datomic]} :- schema.context/Context]
  (if-let [order (datomic.order/find-by-id order-id (d/db datomic))]
    order
    (throw (ex-info "Order not found"
                    {:type     :not-found
                     :order/id order-id}))))

(s/defn add-item! :- schema.item/Item
  [order-id :- s/Uuid
   new-item :- schema.item/NewItem
   {:keys [datomic] :as context} :- schema.context/Context]
  (-> (find-by-id! order-id context)
      logic.order/ensure-can-add-item!)
  (datomic.item/persist! (assoc new-item :item/order order-id) datomic))

(s/defn finalize! :- schema.order/Order
  [order-id :- s/Uuid
   {:keys [datomic producer] :as context} :- schema.context/Context]
  (let [order     (find-by-id! order-id context)
        finalized (logic.order/ensure-can-finalize! order)]
    (doto (datomic.order/update-status! order-id
                                        (:order/status order)
                                        (:order/status finalized)
                                        datomic)
      (ports.producer/order-requested producer))))
