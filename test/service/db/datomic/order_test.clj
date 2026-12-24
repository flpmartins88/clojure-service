(ns service.db.datomic.order-test
  (:require [clojure.test :refer :all]
            [datomic.client.api :as d]
            [matcher-combinators.test :refer [match?]]
            [schema.test]
            [service.db.datomic.order :as datomic.order]
            [service.helpers.commons :refer [new-test-system with-database with-system]]
            [service.schema.order :as schema.order]))

(schema.test/deftest order-queries-and-cas-test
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

          (testing "find-by-customer-id-and-order-id returns order only for owner"
            (is (match? #:order{:id       (:order/id order)
                                :customer (:customer/id owner)
                                :status   schema.order/status-created
                                :items    []}
                        (datomic.order/find-by-customer-id-and-order-id (:customer/id owner)
                                                                        (:order/id order)
                                                                        (d/db datomic))))
            (is (nil? (datomic.order/find-by-customer-id-and-order-id (:customer/id other)
                                                                      (:order/id order)
                                                                      (d/db datomic)))))

          (testing "find-all-by-customer returns only orders of that customer"
            (is (= 1 (count (datomic.order/find-all-by-customer (:customer/id owner) (d/db datomic)))))
            (is (= [] (datomic.order/find-all-by-customer (:customer/id other) (d/db datomic)))))

          (testing "update-status! succeeds with matching CAS current-status"
            (let [updated (datomic.order/update-status! (:order/id order)
                                                        schema.order/status-created
                                                        schema.order/status-requested
                                                        datomic)]
              (is (= schema.order/status-requested (:order/status updated)))))

          (testing "update-status! throws conflict when CAS current-status does not match"
            (try
              (datomic.order/update-status! (:order/id order)
                                            schema.order/status-created
                                            schema.order/status-requested
                                            datomic)
              (is false "Expected ExceptionInfo to be thrown")
              (catch clojure.lang.ExceptionInfo ex
                (is (match? {:type        :conflict
                             :order/id    (:order/id order)
                             :from-status schema.order/status-created
                             :to-status   schema.order/status-requested}
                            (ex-data ex)))))))))))
