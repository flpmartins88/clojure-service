(ns service.helpers.kafka-producer
  (:require [com.stuartsierra.component :as component]
            [service.system.protocols.kafka-producer :as protocols.kafka-producer]))

(defrecord MockKafkaProducer
  [messages]
  component/Lifecycle
  (start [this]
    (if messages
      this
      (assoc this :messages (atom []))))

  (stop [this]
    (assoc this :messages nil))

  protocols.kafka-producer/KafkaProducer
  (produce! [this topic key value]
    (swap! (:messages this) conj {:topic topic
                                  :key   (str key)
                                  :value value})))

(defn new-mock-kafka-producer
  []
  (map->MockKafkaProducer {}))

(defn produced-messages
  [system]
  (some-> (get-in system [:kafka-producer :messages]) deref))
