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

        (testing "When customer exists"
          (let [result (enter-fn {:request {:headers    {"customer-id" (str (:customer/id customer))}
                                            :components {:datomic datomic}}})]
            (is (match? customer (get-in result [:request :customer])))))))))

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

          (testing "When order id is not a valid UUID"
            (try
              (owner-enter-fn {:request {:path-params {:id "not-a-uuid"}
                                         :customer    owner
                                         :components  {:datomic datomic}}})
              (is false "Expected ExceptionInfo to be thrown")
              (catch clojure.lang.ExceptionInfo ex
                (is (match? {:type :bad-request} (ex-data ex))))))

          (testing "When order does not exist"
            (try
              (owner-enter-fn {:request {:path-params {:id (str (random-uuid))}
                                         :customer    owner
                                         :components  {:datomic datomic}}})
              (is false "Expected ExceptionInfo to be thrown")
              (catch clojure.lang.ExceptionInfo ex
                (is (match? {:type :not-found} (ex-data ex))))))

          (testing "When order belongs to another customer"
            (try
              (owner-enter-fn {:request {:path-params {:id (str (:order/id order))}
                                         :customer    other
                                         :components  {:datomic datomic}}})
              (is false "Expected ExceptionInfo to be thrown")
              (catch clojure.lang.ExceptionInfo ex
                (is (match? {:type :forbidden} (ex-data ex))))))

          (testing "When customer owns the order"
            (let [result (owner-enter-fn {:request {:path-params {:id (str (:order/id order))}
                                                    :customer    owner
                                                    :components  {:datomic datomic}}})]
              (is (match? order (get-in result [:request :order]))))))))))
