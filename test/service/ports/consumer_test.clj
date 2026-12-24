(ns service.ports.consumer-test
  (:require [clojure.test :refer :all]
            [schema.test]
            [service.ports.consumer :as ports.consumer]))

(schema.test/deftest handle-order-event!-test
  (testing "Logs event when order status is requested"
    (is (= :logged
           (ports.consumer/handle-order-event! {:id     (random-uuid)
                                                :status :requested}))))

  (testing "Ignores events with created status"
    (is (nil? (ports.consumer/handle-order-event! {:id     (random-uuid)
                                                   :status :created})))))
