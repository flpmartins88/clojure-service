(ns service.system.components.pedestal
  (:require [com.stuartsierra.component :as component]
            [io.pedestal.connector :as conn]
            [io.pedestal.http.jetty :as jetty]))

(defn test?
  [{:keys [env]}]
  (= :test env))

(defrecord Pedestal
  [service-map interceptors service]
  component/Lifecycle

  (start [this]
    (if service
      this
      (let [{:keys [port routes join?]} service-map
            connector (-> (conn/default-connector-map port)
                          (assoc :join? (boolean join?))
                          (conn/with-default-interceptors)
                          (conn/with-routes routes)
                          (conn/with-interceptors (:common interceptors))
                          (jetty/create-connector nil))]
        (when-not (test? service-map)
          (conn/start! connector))
        (assoc this :service connector))))

  (stop [this]
    (when (and service (not (test? service-map)))
      (conn/stop! service))
    (assoc this :service nil)))

(defn new-pedestal
  []
  (map->Pedestal {}))
