(ns service.helpers.datomic
  (:require [schema.core :as s]
            [service.schema.customer :as schema.customer]
            [service.helpers.commons :refer [with-database]]
            [datomic.client.api :as d]))

(s/defn add-customer!
  [customer :- schema.customer/Customer
   system]
  (with-database system [datomic _db]
    (d/transact datomic {:tx-data [customer]})))
