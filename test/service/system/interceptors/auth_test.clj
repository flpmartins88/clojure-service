(ns service.system.interceptors.auth-test
  (:require [clojure.test :refer :all]
            [datomic.client.api :as d]
            [matcher-combinators.test :refer [match?]]
            [schema.test]
            [service.db.datomic.order :as datomic.order]
            [service.helpers.commons :refer [new-test-system with-database with-system]]
            [service.system.interceptors.auth :as interceptors.auth]))

(def ^:private enter-fn
  (:enter interceptors.auth/require-customer))

(def ^:private owner-enter-fn
  (:enter interceptors.auth/require-order-owner))

(schema.test/deftest require-customer-test
  (with-system [sut (new-test-system)]
    (with-database sut [datomic _db]
      (let [customer #:customer{:id   (random-uuid)
                                :name "Felipe"
                                :type :customer.type/person}]
        (d/transact datomic {:tx-data [customer]})

        (testing "When customer-id header is missing"
          (try
            (enter-fn {:request {:headers    {}
                                 :components {:datomic datomic}}})
            (is false "Expected ExceptionInfo to be thrown")
            (catch clojure.lang.ExceptionInfo ex
              (is (match? {:type :unauthorized} (ex-data ex))))))

        (testing "When customer-id header is not a valid UUID"
          (try
            (enter-fn {:request {:headers    {"customer-id" "not-a-uuid"}
                                 :components {:datomic datomic}}})
            (is false "Expected ExceptionInfo to be thrown")
            (catch clojure.lang.ExceptionInfo ex
              (is (match? {:type :bad-request} (ex-data ex))))))

        (testing "When customer does not exist"
          (try
            (enter-fn {:request {:headers    {"customer-id" (str (random-uuid))}
                                 :components {:datomic datomic}}})
            (is false "Expected ExceptionInfo to be thrown")
            (catch clojure.lang.ExceptionInfo ex
              (is (match? {:type :unauthorized} (ex-data ex))))))

        (testing "When customer exists, sets [:request :customer :id]"
          (let [result (enter-fn {:request {:headers    {"customer-id" (str (:customer/id customer))}
                                            :components {:datomic datomic}}})]
            (is (= (:customer/id customer) (get-in result [:request :customer :id])))))))))

(schema.test/deftest require-order-owner-test
  (with-system [sut (new-test-system)]
    (with-database sut [datomic _db]
      (let [owner #:customer{:id   (random-uuid)
                             :name "Felipe"
                             :type :customer.type/person}
            other #:customer{:id   (random-uuid)
                             :name "Maria"
                             :type :customer.type/person}]
        (d/transact datomic {:tx-data [owner other]})
        (let [order (datomic.order/create! (:customer/id owner) datomic)]

          (testing "When order does not exist"
            (try
              (owner-enter-fn {:request {:order-id   (random-uuid)
                                         :customer   {:id (:customer/id owner)}
                                         :components {:datomic datomic}}})
              (is false "Expected ExceptionInfo to be thrown")
              (catch clojure.lang.ExceptionInfo ex
                (is (match? {:type :forbidden} (ex-data ex))))))

          (testing "When order belongs to another customer"
            (try
              (owner-enter-fn {:request {:order-id   (:order/id order)
                                         :customer   {:id (:customer/id other)}
                                         :components {:datomic datomic}}})
              (is false "Expected ExceptionInfo to be thrown")
              (catch clojure.lang.ExceptionInfo ex
                (is (match? {:type :forbidden} (ex-data ex))))))

          (testing "When customer owns the order, returns context"
            (let [ctx    {:request {:order-id   (:order/id order)
                                    :customer   {:id (:customer/id owner)}
                                    :components {:datomic datomic}}}
                  result (owner-enter-fn ctx)]
              (is (= ctx result)))))))))

(schema.test/deftest require-owner-generic-test
  (with-system [sut (new-test-system)]
    (with-database sut [datomic _db]
      (let [interceptor (interceptors.auth/require-owner
                          #(get-in % [:request :res])
                          #(get-in % [:request :own])
                          (fn [owner-id resource-id _db]
                            (= owner-id resource-id)))
            enter       (:enter interceptor)]
        (testing "Allows when validation-fn returns true"
          (let [ctx {:request {:res 1 :own 1 :components {:datomic datomic}}}]
            (is (= ctx (enter ctx)))))

        (testing "Throws forbidden when validation-fn returns false"
          (try
            (enter {:request {:res 1 :own 2 :components {:datomic datomic}}})
            (is false "Expected ExceptionInfo to be thrown")
            (catch clojure.lang.ExceptionInfo ex
              (is (match? {:type :forbidden :owner-id 2 :resource-id 1} (ex-data ex))))))))))
