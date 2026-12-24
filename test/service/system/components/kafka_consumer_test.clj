(ns service.system.components.kafka-consumer-test
  (:require [clojure.data.json :as json]
            [clojure.test :refer :all]
            [service.system.components.kafka-consumer :as kafka-consumer]
            [service.wire.order :as wire.order]))

(deftest process-record!-test
  (let [order-id (random-uuid)
        event    {:id order-id :status :requested}]

    (testing "Defaults to EDN parsing, validates schema, and calls handler-fn"
      (let [received (atom nil)
            config   {:topic-str  "ORDERS"
                      :schema     wire.order/OrderEvent
                      :handler-fn #(reset! received %)}
            result   (kafka-consumer/process-record! config (pr-str event))]
        (is (= event result))
        (is (= event @received))))

    (testing "Supports JSON parsing and coerces UUID/enum before calling handler-fn"
      (let [received (atom nil)
            config   {:topic-str    "ORDERS"
                      :schema       wire.order/OrderEvent
                      :content-type :json
                      :handler-fn   #(reset! received %)}
            raw      (json/write-str {:id (str order-id) :status "requested"})
            result   (kafka-consumer/process-record! config raw)]
        (is (= event result))
        (is (= event @received))))

    (testing "Returns nil and skips handler on schema mismatch"
      (let [called? (atom false)
            config  {:topic-str  "ORDERS"
                     :schema     wire.order/OrderEvent
                     :handler-fn (fn [_] (reset! called? true))}]
        (is (nil? (kafka-consumer/process-record! config (pr-str {:id order-id :status :invalid}))))
        (is (false? @called?))))

    (testing "Returns nil and skips handler on malformed payload"
      (let [called? (atom false)
            config  {:topic-str  "ORDERS"
                     :schema     wire.order/OrderEvent
                     :handler-fn (fn [_] (reset! called? true))}]
        (is (nil? (kafka-consumer/process-record! config "{:id")))
        (is (false? @called?))))

    (testing "Returns nil for non-string raw value"
      (let [called? (atom false)
            config  {:topic-str  "ORDERS"
                     :schema     wire.order/OrderEvent
                     :handler-fn (fn [_] (reset! called? true))}]
        (is (nil? (kafka-consumer/process-record! config 123)))
        (is (false? @called?))))))
