(ns examples.no-auto-commit-consumer
  (:import (org.apache.kafka.clients.consumer ConsumerConfig OffsetAndMetadata KafkaConsumer)
           (org.apache.kafka.common.serialization StringDeserializer)
           (org.apache.kafka.common TopicPartition)
           (java.time Duration)
           (java.util Map)))

(def consumer-configs
  {ConsumerConfig/BOOTSTRAP_SERVERS_CONFIG        "localhost:9092"
   ConsumerConfig/KEY_DESERIALIZER_CLASS_CONFIG   (.getName StringDeserializer)
   ConsumerConfig/VALUE_DESERIALIZER_CLASS_CONFIG (.getName StringDeserializer)
   ConsumerConfig/GROUP_ID_CONFIG                 "grupo-clojure-001"
   ConsumerConfig/AUTO_OFFSET_RESET_CONFIG        "earliest"
   ConsumerConfig/ENABLE_AUTO_COMMIT_CONFIG       false
   ConsumerConfig/MAX_POLL_RECORDS_CONFIG         "1"})

(defn ^:private consume-record
  "Consome o evento do kafka. Deve retornar boolean se teve sucesso ou não"
  [record]
  (println "Consumed event:" (.value record)
           "Key:" (.key record)
           "Partition:" (.partition record)
           "Offset:" (.offset record))
  true)

(defn build-commit-map
  ([record] (build-commit-map (.topic record) (.partition record) (.offset record)))
  ([topic partition offset] {(TopicPartition. topic partition) (OffsetAndMetadata. (+ 1 offset))}))

(defn seek
  ([consumer record]
   (seek consumer (.topic record) (.partition record) (.offset record)))
  ([consumer topic partition lastOffset]
   (Thread/sleep 1000)                                      ; Segundo a doc, esse tempo deve ser menor que o tempo de poll para não causar um rebalanceamento
   (.seek consumer (TopicPartition. topic partition) lastOffset)))

(defn ^:private process-batch! [consumer records]
  (loop [remaining records]
    (when-let [record (first remaining)]
      (if (consume-record record)
        (do
          (.commitSync consumer ^Map (build-commit-map record))
          (recur (rest remaining)))
        (seek consumer record)))))

(defn consume []
  (with-open [consumer (KafkaConsumer. ^Map consumer-configs)]
    (.subscribe consumer ["TEST-TOPIC-001"])
    (loop []
      (let [records (seq (.poll consumer ^Duration (Duration/ofSeconds 1)))]
        (process-batch! consumer records))
      (recur))))

(defn -main [& _args]
  (consume))
