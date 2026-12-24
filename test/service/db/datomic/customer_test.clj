(ns service.db.datomic.customer-test
  (:require [clojure.test :refer :all]
            [schema.test]
            [service.db.datomic.customer :as datomic.customer]
            [service.helpers.commons :refer [new-test-system with-system with-database]]
            [matcher-combinators.test :refer [match?]]))

(schema.test/deftest persist!-test
  (with-system [sut (new-test-system)]
    (with-database sut [datomic _db]
      (testing "Given a customer"
        (let [customer #:customer{:name "Felipe"
                                  :type :customer.type/person}]
          (testing "When save a customer"
            (let [saved-customer (datomic.customer/persist! customer datomic)]
              (testing "Then the customer should be returned with an id"
                (is (match? (assoc customer :customer/id uuid?)
                            saved-customer))))))))))

(comment
  (schema.core/set-fn-validation! true)
  (persist!-test))
