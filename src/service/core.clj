(ns service.core
  (:require [service.system :as system]
            [com.stuartsierra.component :as component]))

(defn -main [& args]
  (println "Initializing")
  (let [env            (or (-> args first keyword) :dev)
        started-system (component/start (system/new-system env))]
    (.addShutdownHook (Runtime/getRuntime)
                      (Thread. ^Runnable
                               (fn []
                                 (println "Stopping")
                                 (component/stop started-system))))))
