(ns service.system.components.kafka-consumer
  (:require [clojure.data.json :as json]
            [clojure.edn :as edn]
            [com.stuartsierra.component :as component]
            [io.pedestal.log :as log]
            [schema.coerce :as coerce]
            [schema.utils :as s.utils])
  (:import (java.time Duration)
           (java.util Map)
           (java.util.concurrent ExecutorService Executors ThreadFactory TimeUnit)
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

(defn ^:private parse-raw-value
  [content-type topic-str raw-value]
  (if (string? raw-value)
    (try
      (case content-type
        :edn  (edn/read-string raw-value)
        :json (json/read-str raw-value :key-fn keyword)
        (do
          (log/warn :event        :unsupported-kafka-content-type
                    :topic        topic-str
                    :content-type content-type)
          nil))
      (catch Exception ex
        (log/warn :event        :invalid-kafka-event-parse
                  :topic        topic-str
                  :content-type content-type
                  :raw-value    raw-value
                  :exception    ex)
        nil))
    (do
      (log/warn :event     :invalid-kafka-event-type
                :topic     topic-str
                :raw-value raw-value)
      nil)))

(defn process-record!
  [{:keys [topic-str schema handler-fn content-type]
    :or   {content-type :edn}}
   raw-value]
  (when-let [parsed (parse-raw-value content-type topic-str raw-value)]
    (let [matcher (if (= :json content-type)
                    coerce/json-coercion-matcher
                    coerce/string-coercion-matcher)
          coercer (coerce/coercer schema matcher)
          coerced (coercer parsed)]
      (if (s.utils/error? coerced)
        (do
          (log/warn :event  :invalid-kafka-event-schema
                    :topic  topic-str
                    :errors (s.utils/error-val coerced))
          nil)
        (handler-fn coerced)))))

(defn ^:private daemon-thread-factory
  []
  (let [counter (atom 0)]
    (reify ThreadFactory
      (newThread [_ runnable]
        (doto (Thread. runnable (str "kafka-consumer-" (swap! counter inc)))
          (.setDaemon true))))))

(defn ^:private start-poll-loop!
  [consumer topic-config ^AtomicBoolean running?]
  (let [topic-str (:topic-str topic-config)]
    (try
      (.subscribe consumer [topic-str])
      (while (.get running?)
        (doseq [record (.poll consumer (Duration/ofMillis 500))]
          (process-record! topic-config (.value record))))
      (catch WakeupException _
        (when (.get running?)
          (log/warn :event :kafka-consumer-unexpected-wakeup
                    :topic topic-str)))
      (catch Exception ex
        (log/error :event     :kafka-consumer-error
                   :topic     topic-str
                   :exception ex))
      (finally
        (.close consumer)))))

(defrecord KafkaConsumer
  [environment topic-settings consumers running? executor]
  component/Lifecycle
  (start [this]
    (if (or (= :test environment) executor (empty? topic-settings))
      this
      (let [^ExecutorService pool (Executors/newFixedThreadPool (count topic-settings)
                                                                (daemon-thread-factory))
            running?              (AtomicBoolean. true)
            started-consumers     (mapv (fn [[_topic-key topic-config]]
                                          (let [local-consumer (org.apache.kafka.clients.consumer.KafkaConsumer. ^Map consumer-configs)]
                                            (.submit pool ^Runnable #(start-poll-loop! local-consumer topic-config running?))
                                            local-consumer))
                                        topic-settings)]
        (assoc this
               :consumers started-consumers
               :running?  running?
               :executor  pool))))

  (stop [this]
    (when running?
      (.set ^AtomicBoolean running? false)
      (doseq [consumer consumers]
        (when consumer
          (.wakeup consumer))))
    (when executor
      (.shutdown ^ExecutorService executor)
      (.awaitTermination ^ExecutorService executor 5 TimeUnit/SECONDS))
    (assoc this
           :consumers nil
           :running?  nil
           :executor  nil)))

(defn new-kafka-consumer
  [topic-settings]
  (map->KafkaConsumer {:topic-settings topic-settings}))
