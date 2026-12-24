(ns service.customer-test
  (:require [clojure.data.json :as json]
            [clojure.edn :as edn]
            [clojure.string :as str]
            [clojure.test :refer :all]
            [datomic.client.api :as d]
            [matcher-combinators.matchers :as matchers]
            [matcher-combinators.test :refer [match?]]
            [schema.test]
            [service.helpers.commons :refer :all]
            [service.helpers.kafka-producer :as helpers.kafka-producer]
            [service.routes]))

(schema.test/deftest create-customer-test
  (with-system [sut (new-test-system)]
    (testing "When send a JSON request with Accept application/edn"
      (let [{:keys [status headers body]} (request! :post
                                                    (url-for :customers-create)
                                                    sut
                                                    :headers {"Content-Type" "application/json"
                                                              "Accept"       "application/edn"}
                                                    :body "{\"name\": \"Felipe\", \"type\": \"person\"}")]
        (testing "Then the result"
          (testing "status code should be 201"
            (is (= 201 status)))

          (testing "Content-Type header should be application/edn"
            (is (= "application/edn" (get headers "Content-Type"))))

          (testing "body should be in wire format"
            (is (match? {:id uuid?, :name "Felipe", :type "person"}
                        (edn/read-string body)))))))

    (testing "When send a JSON request with Accept application/json"
      (let [{:keys [status headers body]} (request! :post
                                                    (url-for :customers-create)
                                                    sut
                                                    :headers {"Content-Type" "application/json"
                                                              "Accept"       "application/json"}
                                                    :body "{\"name\": \"Maria\", \"type\": \"company\"}")]
        (is (= 201 status))
        (is (= "application/json" (get headers "Content-Type")))
        (is (match? {:id   string?
                     :name "Maria"
                     :type "company"}
                    (json/read-str body :key-fn keyword)))))

    (testing "When send an EDN request with Accept application/edn"
      (let [{:keys [status headers body]} (request! :post
                                                    (url-for :customers-create)
                                                    sut
                                                    :headers {"Content-Type" "application/edn"
                                                              "Accept"       "application/edn"}
                                                    :body (pr-str {:name "Ana" :type "person"}))]
        (is (= 201 status))
        (is (= "application/edn" (get headers "Content-Type")))
        (is (match? {:id uuid?, :name "Ana", :type "person"}
                    (edn/read-string body)))))

    (testing "Published Kafka events should match the 3 created customers in wire format"
      (is (match? [{:topic "CUSTOMERS"
                    :key   string?
                    :value {:id uuid?, :name "Felipe", :type "person"}}
                   {:topic "CUSTOMERS"
                    :key   string?
                    :value {:id uuid?, :name "Maria", :type "company"}}
                   {:topic "CUSTOMERS"
                    :key   string?
                    :value {:id uuid?, :name "Ana", :type "person"}}]
                  (helpers.kafka-producer/produced-messages sut))))

    (testing "When send an invalid customer type"
      (let [{:keys [status headers body]} (request! :post
                                                    (url-for :customers-create)
                                                    sut
                                                    :body "{\"name\": \"Invalid\", \"type\": \"alien\"}")]
        (is (= 400 status))
        (is (= "application/json" (get headers "Content-Type")))
        (is (match? {:type "bad-request" :message "Invalid request payload"}
                    (json/read-str body :key-fn keyword)))
        (is (= 3 (count (helpers.kafka-producer/produced-messages sut))))))

    (testing "When send a payload missing required fields"
      (let [{:keys [status headers body]} (request! :post
                                                    (url-for :customers-create)
                                                    sut
                                                    :body "{}")]
        (is (= 400 status))
        (is (= "application/json" (get headers "Content-Type")))
        (is (match? {:type "bad-request" :message "Invalid request payload"}
                    (json/read-str body :key-fn keyword)))
        (is (= 3 (count (helpers.kafka-producer/produced-messages sut))))))

    (testing "When send an unsupported Accept header"
      (let [{:keys [status]} (request! :get
                                       (url-for :customers-get)
                                       sut
                                       :headers {"Accept" "application/xml"})]
        (is (= 406 status))))))

(schema.test/deftest get-customer-by-id
  (with-system [sut (new-test-system)]
    (with-database sut [datomic _db]
      (testing "Given a customer in database"
        (let [customer #:customer{:id (random-uuid) :name "Pedro" :type :customer.type/person}]
          (d/transact datomic {:tx-data [customer]})
          (testing "When send a request to get a customer by ID"
            (let [{:keys [status headers body]} (request! :get
                                                          (str/replace (url-for :get-customer-by-id)
                                                                       ":id"
                                                                       (str (:customer/id customer)))
                                                          sut
                                                          :headers {"Accept" "application/edn"})]
              (testing "Then the result"
                (testing "status should be 200"
                  (is (= 200 status)))

                (testing "Content-Type header should be application/edn"
                  (is (= "application/edn" (get headers "Content-Type"))))

                (testing "body should return the customer in wire format"
                  (is (match? {:id   (:customer/id customer)
                               :name "Pedro"
                               :type "person"}
                              (edn/read-string body)))))))))

      (testing "When send a request with an invalid UUID"
        (let [{:keys [status headers body]} (request! :get
                                                      (str/replace (url-for :get-customer-by-id)
                                                                   ":id"
                                                                   "not-a-uuid")
                                                      sut
                                                      :headers {"Accept" "application/json"})]
          (is (= 400 status))
          (is (= "application/json" (get headers "Content-Type")))
          (is (match? {:type "bad-request" :message "Invalid path param id"}
                      (json/read-str body :key-fn keyword)))))

      (testing "When send a request for a non-existent customer"
        (let [{:keys [status headers body]} (request! :get
                                                      (str/replace (url-for :get-customer-by-id)
                                                                   ":id"
                                                                   (str (random-uuid)))
                                                      sut
                                                      :headers {"Accept" "application/json"})]
          (is (= 404 status))
          (is (= "application/json" (get headers "Content-Type")))
          (is (match? {:type "not-found" :message "Customer not found"}
                      (json/read-str body :key-fn keyword))))))))

(schema.test/deftest get-customers-test
  (with-system [sut (new-test-system)]
    (with-database sut [datomic _db]
      (testing "Given some customers"
        (let [customer-1 #:customer{:id (random-uuid), :name "João", :type :customer.type/person}
              customer-2 #:customer{:id (random-uuid), :name "Maria", :type :customer.type/person}]
          (d/transact datomic {:tx-data [customer-1 customer-2]})
          (testing "When send a request to get all customers"
            (let [{:keys [status headers body]} (request! :get
                                                          (url-for :customers-get)
                                                          sut
                                                          :headers {"Accept" "application/edn"})]
              (testing "Then the result"
                (testing "status code should be 200"
                  (is (= 200 status)))

                (testing "Content-Type header should be application/edn"
                  (is (= "application/edn" (get headers "Content-Type"))))

                (testing "body should be in wire format"
                  (is (match? (matchers/in-any-order [{:id (:customer/id customer-1) :name "João" :type "person"}
                                                      {:id (:customer/id customer-2) :name "Maria" :type "person"}])
                              (edn/read-string body))))))))))))
