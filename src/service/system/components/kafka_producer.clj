(ns service.system.components.kafka-producer
  (:require [clojure.data.json :as json]
            [com.stuartsierra.component :as component]
            [schema.core :as s]
            [service.system.protocols.kafka-producer :as protocols.kafka-producer])
  (:import (java.util Map UUID)
           (org.apache.kafka.clients.producer Callback ProducerConfig ProducerRecord)
           (org.apache.kafka.common.serialization StringSerializer)))

(def producer-configs
  {ProducerConfig/BOOTSTRAP_SERVERS_CONFIG      "localhost:9092"
   ProducerConfig/KEY_SERIALIZER_CLASS_CONFIG   (.getName StringSerializer)
   ProducerConfig/VALUE_SERIALIZER_CLASS_CONFIG (.getName StringSerializer)})

(def callback
  (reify Callback
    (onCompletion [_this metadata exception]
      (if exception
        (println "Error:" exception)
        (println {:topic     (.topic metadata)
                  :partition (.partition metadata)
                  :offset    (.offset metadata)})))))

(defn ^:private json-value-fn [_k v]
  (cond
    (instance? UUID v) (str v)
    (keyword? v)       (name v)
    :else              v))

(defn serialize-payload
  [topic-settings topic value]
  (if-let [{:keys [topic-str schema content-type]
            :or   {content-type :edn}} (get topic-settings topic)]
    (do
      (s/validate schema value)
      (let [payload (case content-type
                      :edn  (pr-str value)
                      :json (json/write-str value :value-fn json-value-fn)
                      (throw (ex-info (str "Unsupported Kafka content-type: " content-type)
                                      {:topic        topic
                                       :content-type content-type})))]
        {:topic-str topic-str
         :payload   payload}))
    (throw (ex-info (str "Unknown Kafka topic setting: " topic)
                    {:topic topic}))))

(defrecord KafkaProducer
  [producer topic-settings]
  component/Lifecycle
  (start [this]
    (if producer
      this
      (let [local-producer (org.apache.kafka.clients.producer.KafkaProducer. ^Map producer-configs)]
        (assoc this :producer local-producer))))

  (stop [this]
    (when producer
      (.close producer))
    (assoc this :producer nil))

  protocols.kafka-producer/KafkaProducer
  (produce! [this topic key value]
    (let [{:keys [topic-str payload]} (serialize-payload topic-settings topic value)
          record                      (ProducerRecord. topic-str (str key) payload)]
      (.send (:producer this) record callback))))

(defn new-kafka-producer
  [topic-settings]
  (map->KafkaProducer {:topic-settings topic-settings}))
