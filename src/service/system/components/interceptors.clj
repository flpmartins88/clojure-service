(ns service.system.components.interceptors
  (:require [com.stuartsierra.component :as component]
            [io.pedestal.http.body-params :as http.body-params]
            [service.system.interceptors.content :as interceptors.content]
            [service.system.interceptors.datomic :as interceptors.datomic]
            [service.system.interceptors.error :as interceptors.error]
            [service.system.interceptors.kafka-producer :as interceptors.kafka-producer]
            [service.system.interceptors.logging :as interceptors.logging]))

; Here, I create an interceptor to add it to interceptors list in pedestal
; :common will hold all common interceptors to this project
(defrecord Interceptors
  [datomic kafka-producer]
  component/Lifecycle

  (start
    [component]
    (assoc component :common [interceptors.logging/route-log-interceptor
                              interceptors.content/coerce-body
                              interceptors.content/negotiate-content
                              interceptors.error/error-interceptor
                              (http.body-params/body-params)
                              (interceptors.datomic/db-interceptor datomic)
                              (interceptors.kafka-producer/kafka-producer-interceptor kafka-producer)]))

  (stop
    [component]
    (assoc component :common nil)))

(defn new-interceptors
  []
  (map->Interceptors {}))
