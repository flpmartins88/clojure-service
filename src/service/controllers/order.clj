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
   {:keys [datomic]} :- schema.context/Context]
  (datomic.order/create! customer-id datomic))

(s/defn find-by-customer :- [schema.order/Order]
  [customer-id :- s/Uuid
   {:keys [datomic]} :- schema.context/Context]
  (datomic.order/find-by-customer customer-id (d/db datomic)))

(s/defn add-item! :- schema.item/Item
  [order :- schema.order/Order
   new-item :- schema.item/NewItem
   {:keys [datomic]} :- schema.context/Context]
  (logic.order/ensure-can-add-item! order)
  (datomic.item/persist! (assoc new-item :item/order (:order/id order)) datomic))

(s/defn finalize! :- schema.order/Order
  [order :- schema.order/Order
   {:keys [datomic producer]} :- schema.context/Context]
  (let [finalized (logic.order/ensure-can-finalize! order)]
    (doto (datomic.order/update-status! (:order/id order) (:order/status finalized) datomic)
      (ports.producer/order-requested producer))))
