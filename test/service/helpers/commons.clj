(ns service.helpers.commons
  (:require [clojure.string :as str]
            [com.stuartsierra.component :as component]
            [datomic.client.api :as d]
            [io.pedestal.connector.test :refer [response-for]]
            [io.pedestal.http.route :as route]
            [service.helpers.kafka-producer :as helpers.kafka-producer]
            [service.ports.producer :as ports.producer]
            [service.routes]
            [service.system]
            [service.system.components.datomic :as components.datomic]))

(def url-for (route/url-for-routes
               (route/expand-routes service.routes/routes)))

(defn connector
  [system]
  (get-in system [:pedestal :service]))

(defn new-test-system
  []
  (assoc (service.system/new-system :test)
         :kafka-producer (helpers.kafka-producer/new-mock-kafka-producer ports.producer/settings)))

(defmacro with-system
  [[bound-var binding-expr] & body]
  `(let [~bound-var (component/start ~binding-expr)]
     (try
       ~@body
       (finally
         (component/stop ~bound-var)))))

(defmacro with-database
  "Get a connection and current db value from components"
  [system [datomic db] & body]
  (let [client (gensym "client")]
    `(let [~client  (get-in ~system [:datomic :client])
           ~datomic (d/connect ~client components.datomic/db-params)
           ~db      (d/db ~datomic)]
       ~@body)))

(def default-headers
  {"content-type" "application/json"
   "accept"       "application/json"})

(defn ^:private normalize-headers [headers]
  (update-keys headers (comp str/lower-case name)))

(defn request!
  ([verb url system & {:keys [headers body]}]
   (response-for (connector system)
                 verb
                 url
                 :headers (merge default-headers (normalize-headers headers))
                 :body body)))
