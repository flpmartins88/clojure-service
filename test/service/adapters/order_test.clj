(ns service.adapters.order-test
  (:require [clojure.test :refer :all]
            [schema.test]
            [service.adapters.order :as adapters.order]))

(schema.test/deftest internal->wire-test
  (testing "Converts internal Order and nested items to wire format"
    (let [order-id    (random-uuid)
          customer-id (random-uuid)
          item-id     (random-uuid)
          order       #:order{:id       order-id
                              :customer customer-id
                              :status   :order.status/created
                              :items    [#:item{:id       item-id
                                                :order    order-id
                                                :name     "Teclado"
                                                :quantity (biginteger 2)
                                                :price    350.50M}]}]
      (is (= {:id       order-id
              :customer customer-id
              :status   :created
              :items    [{:id       item-id
                          :order    order-id
                          :name     "Teclado"
                          :quantity (biginteger 2)
                          :price    350.50M}]}
             (adapters.order/internal->wire order))))))

(schema.test/deftest internal->event-test
  (testing "Converts internal Order to OrderEvent with only id and status"
    (let [order-id    (random-uuid)
          customer-id (random-uuid)
          order       #:order{:id       order-id
                              :customer customer-id
                              :status   :order.status/requested
                              :items    []}]
      (is (= {:id     order-id
              :status :requested}
             (adapters.order/internal->event order))))))
