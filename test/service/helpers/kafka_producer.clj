(ns service.helpers.kafka-producer
  (:require [com.stuartsierra.component :as component]
            [service.system.components.kafka-producer :as components.kafka-producer]
            [service.system.protocols.kafka-producer :as protocols.kafka-producer]))

(defrecord MockKafkaProducer
  [messages topic-settings]
  component/Lifecycle
  (start [this]
    (if messages
      this
      (assoc this :messages (atom []))))

  (stop [this]
    (assoc this :messages nil))

  protocols.kafka-producer/KafkaProducer
  (produce! [this topic key value]
    (let [{:keys [topic-str payload]} (components.kafka-producer/serialize-payload topic-settings topic value)]
      (swap! (:messages this) conj {:topic   topic-str
                                    :key     (str key)
                                    :value   value
                                    :payload payload}))))

(defn new-mock-kafka-producer
  [topic-settings]
  (map->MockKafkaProducer {:topic-settings topic-settings}))

(defn produced-messages
  [system]
  (some-> (get-in system [:kafka-producer :messages]) deref))
