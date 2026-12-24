(ns service.routes
  (:require [service.ports.http-server :as http-server]))

(def routes
  (-> http-server/default-routes
      (into http-server/customer-routes)
      (into http-server/order-routes)))
