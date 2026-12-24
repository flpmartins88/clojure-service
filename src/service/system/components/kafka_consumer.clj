(ns service.system.components.kafka-consumer
  (:require [com.stuartsierra.component :as component]
            [io.pedestal.log :as log]
            [service.ports.consumer :as ports.consumer])
  (:import (java.time Duration)
           (java.util Map)
           (java.util.concurrent.atomic AtomicBoolean)
           (org.apache.kafka.clients.consumer ConsumerConfig)
           (org.apache.kafka.common.errors WakeupException)
           (org.apache.kafka.common.serialization StringDeserializer)))

(def consumer-configs
  {ConsumerConfig/BOOTSTRAP_SERVERS_CONFIG        "localhost:9092"
   ConsumerConfig/KEY_DESERIALIZER_CLASS_CONFIG   (.getName StringDeserializer)
   ConsumerConfig/VALUE_DESERIALIZER_CLASS_CONFIG (.getName StringDeserializer)
   ConsumerConfig/GROUP_ID_CONFIG                 "orders-service-consumer"
   ConsumerConfig/AUTO_OFFSET_RESET_CONFIG        "earliest"})

(defn ^:private start-poll-loop!
  [consumer ^AtomicBoolean running?]
  (doto (Thread. ^Runnable
                 (fn []
                   (try
                     (.subscribe consumer ["ORDERS"])
                     (while (.get running?)
                       (doseq [record (.poll consumer (Duration/ofMillis 500))]
                         (-> (.value record)
                             ports.consumer/parse-event
                             ports.consumer/handle-order-event!)))
                     (catch WakeupException _
                       (when (.get running?)
                         (log/warn :event :kafka-consumer-unexpected-wakeup)))
                     (catch Exception ex
                       (log/error :event     :kafka-consumer-error
                                  :exception ex))
                     (finally
                       (.close consumer))))
                 "orders-kafka-consumer")
    (.setDaemon true)
    (.start)))

(defrecord KafkaConsumer
  [environment consumer running? worker]
  component/Lifecycle
  (start [this]
    (if (or (= :test environment) consumer)
      this
      (let [local-consumer (org.apache.kafka.clients.consumer.KafkaConsumer. ^Map consumer-configs)
            running?       (AtomicBoolean. true)
            worker         (start-poll-loop! local-consumer running?)]
        (assoc this
               :consumer local-consumer
               :running? running?
               :worker   worker))))

  (stop [this]
    (when running?
      (.set ^AtomicBoolean running? false)
      (when consumer
        (.wakeup consumer))
      (when worker
        (.join ^Thread worker 5000)))
    (assoc this
           :consumer nil
           :running? nil
           :worker   nil)))

(defn new-kafka-consumer
  []
  (map->KafkaConsumer {}))
