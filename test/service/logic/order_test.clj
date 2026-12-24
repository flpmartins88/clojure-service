(ns service.logic.order-test
  (:require [clojure.test :refer :all]
            [matcher-combinators.test :refer [match?]]
            [schema.test]
            [service.logic.order :as logic.order]
            [service.schema.order :as schema.order]))

(defn- make-order
  [status items]
  #:order{:id       (random-uuid)
          :customer (random-uuid)
          :status   status
          :items    items})

(defn- make-item
  [order-id]
  #:item{:id       (random-uuid)
         :order    order-id
         :name     "Mouse"
         :quantity (biginteger 1)
         :price    120.50M})

(schema.test/deftest ensure-owner!-test
  (let [order (make-order schema.order/status-creating [])]
    (testing "When customer owns the order"
      (is (= order (logic.order/ensure-owner! order (:order/customer order)))))

    (testing "When another customer tries to access the order"
      (try
        (logic.order/ensure-owner! order (random-uuid))
        (is false "Expected ExceptionInfo to be thrown")
        (catch clojure.lang.ExceptionInfo ex
          (is (= "Order does not belong to customer" (ex-message ex)))
          (is (match? {:type :forbidden} (ex-data ex))))))))

(schema.test/deftest ensure-can-add-item!-test
  (testing "When order is in creating status"
    (let [order (make-order schema.order/status-creating [])]
      (is (= order (logic.order/ensure-can-add-item! order)))))

  (testing "When order is already requested"
    (let [order (make-order schema.order/status-requested [])]
      (try
        (logic.order/ensure-can-add-item! order)
        (is false "Expected ExceptionInfo to be thrown")
        (catch clojure.lang.ExceptionInfo ex
          (is (= "Cannot add items to a requested order" (ex-message ex)))
          (is (match? {:type :conflict} (ex-data ex))))))))

(schema.test/deftest ensure-can-finalize!-test
  (testing "When order is creating with at least one item"
    (let [order-id (random-uuid)
          order    (-> (make-order schema.order/status-creating [(make-item order-id)])
                       (assoc :order/id order-id))]
      (is (= (assoc order :order/status schema.order/status-requested)
             (logic.order/ensure-can-finalize! order)))))

  (testing "When order is creating without items"
    (let [order (make-order schema.order/status-creating [])]
      (try
        (logic.order/ensure-can-finalize! order)
        (is false "Expected ExceptionInfo to be thrown")
        (catch clojure.lang.ExceptionInfo ex
          (is (= "Cannot finalize an empty order" (ex-message ex)))
          (is (match? {:type :bad-request} (ex-data ex)))))))

  (testing "When order is already requested"
    (let [order-id (random-uuid)
          order    (-> (make-order schema.order/status-requested [(make-item order-id)])
                       (assoc :order/id order-id))]
      (try
        (logic.order/ensure-can-finalize! order)
        (is false "Expected ExceptionInfo to be thrown")
        (catch clojure.lang.ExceptionInfo ex
          (is (= "Order is already requested" (ex-message ex)))
          (is (match? {:type :conflict} (ex-data ex))))))))
