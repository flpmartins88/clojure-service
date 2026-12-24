(ns service.controllers.item
  (:require [datomic.client.api :as d]
            [schema.core :as s]
            [service.db.datomic.item :as datomic.item]
            [service.schema.context :as schema.context]
            [service.schema.item :as schema.item]))

(s/defn save! :- schema.item/Item
  [item :- schema.item/NewItem
   {:keys [datomic]} :- schema.context/Context]
  (datomic.item/persist! item datomic))

(s/defn find-by-id :- (s/maybe schema.item/Item)
  [item-id :- s/Uuid
   {:keys [datomic]} :- schema.context/Context]
  (datomic.item/find-by-id item-id (d/db datomic)))

(s/defn find-all :- [schema.item/Item]
  [{:keys [datomic]} :- schema.context/Context]
  (datomic.item/find-all datomic))
