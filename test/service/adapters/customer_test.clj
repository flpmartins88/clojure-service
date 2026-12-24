(ns service.adapters.customer-test
  (:require [clojure.test :refer :all]
            [matcher-combinators.test :refer [match?]]
            [schema.test]
            [service.adapters.customer :as adapters.customer]))

(schema.test/deftest wire->new-customer-test
  (testing "Given a company customer"
    (let [customer {:name "Google" :type "company"}]
      (is (match? {:customer/name "Google" :customer/type :customer.type/company}
                  (adapters.customer/wire->new-customer customer))))))

(schema.test/deftest internal->wire-test
  (testing "Converts internal Customer to wire format"
    (let [id       (random-uuid)
          customer #:customer{:id   id
                              :name "Felipe"
                              :type :customer.type/person}]
      (is (= {:id   id
              :name "Felipe"
              :type "person"}
             (adapters.customer/internal->wire customer))))))
