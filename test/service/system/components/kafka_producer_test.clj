(ns service.system.components.kafka-producer-test
  (:require [clojure.data.json :as json]
            [clojure.edn :as edn]
            [clojure.test :refer :all]
            [schema.core :as s]
            [service.system.components.kafka-producer :as kafka-producer]
            [service.wire.order :as wire.order]))

(def ^:private test-settings
  {:orders-default {:schema    wire.order/OrderEvent
                    :topic-str "ORDERS"}
   :orders-json    {:schema       wire.order/OrderEvent
                    :topic-str    "ORDERS-JSON"
                    :content-type :json}})

(deftest serialize-payload-test
  (let [order-id (random-uuid)
        event    {:id order-id :status :requested}]

    (testing "Defaults to EDN serialization when content-type is omitted"
      (let [{:keys [topic-str payload]} (kafka-producer/serialize-payload test-settings :orders-default event)]
        (is (= "ORDERS" topic-str))
        (is (= event (edn/read-string payload)))))

    (testing "Supports JSON serialization when configured"
      (let [{:keys [topic-str payload]} (kafka-producer/serialize-payload test-settings :orders-json event)]
        (is (= "ORDERS-JSON" topic-str))
        (is (= {:id (str order-id) :status "requested"}
               (json/read-str payload :key-fn keyword)))))

    (testing "Throws when payload violates schema"
      (is (thrown? clojure.lang.ExceptionInfo
                   (kafka-producer/serialize-payload test-settings :orders-default {:id "not-a-uuid" :status :requested}))))

    (testing "Throws when topic is not configured"
      (is (thrown? clojure.lang.ExceptionInfo
                   (kafka-producer/serialize-payload test-settings :unknown event))))

    (testing "Throws when content-type is unsupported"
      (is (thrown? clojure.lang.ExceptionInfo
                   (kafka-producer/serialize-payload {:bad {:schema s/Any :topic-str "BAD" :content-type :xml}}
                                                     :bad
                                                     {}))))))
