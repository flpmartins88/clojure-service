(ns service.ports.consumer-test
  (:require [clojure.test :refer :all]
            [service.ports.consumer :as ports.consumer]))

(deftest parse-event-test
  (testing "Parses valid EDN order event"
    (let [order-id (random-uuid)
          raw      (pr-str {:order/id order-id :order/status :order.status/requested})]
      (is (= {:order/id order-id :order/status :order.status/requested}
             (ports.consumer/parse-event raw)))))

  (testing "Returns nil for malformed EDN"
    (is (nil? (ports.consumer/parse-event "{:order/id"))))

  (testing "Returns nil for non-string input"
    (is (nil? (ports.consumer/parse-event 123)))))

(deftest handle-order-event!-test
  (testing "Logs event when order status is requested"
    (is (= :logged
           (ports.consumer/handle-order-event! {:order/id     (random-uuid)
                                                :order/status :order.status/requested}))))

  (testing "Ignores events with other statuses"
    (is (nil? (ports.consumer/handle-order-event! {:order/id     (random-uuid)
                                                   :order/status :order.status/creating}))))

  (testing "Ignores nil or non-map payloads"
    (is (nil? (ports.consumer/handle-order-event! nil)))
    (is (nil? (ports.consumer/handle-order-event! "invalid")))))
