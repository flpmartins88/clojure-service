(ns service.order-test
  (:require [clojure.data.json :as json]
            [clojure.edn :as edn]
            [clojure.string :as str]
            [clojure.test :refer :all]
            [datomic.client.api :as d]
            [matcher-combinators.test :refer [match?]]
            [schema.test]
            [service.helpers.commons :refer :all]
            [service.helpers.kafka-producer :as helpers.kafka-producer]))

(defn ^:private seed-customer! [datomic name]
  (let [customer #:customer{:id   (random-uuid)
                            :name name
                            :type :customer.type/person}]
    (d/transact datomic {:tx-data [customer]})
    customer))

(defn ^:private order-url [route-name order-id]
  (str/replace (url-for route-name) ":id" (str order-id)))

(schema.test/deftest order-lifecycle-test
  (with-system [sut (new-test-system)]
    (with-database sut [datomic _db]
      (let [customer-a (seed-customer! datomic "Felipe")
            customer-b (seed-customer! datomic "Maria")
            headers-a  {"customer-id" (str (:customer/id customer-a))}
            headers-b  {"customer-id" (str (:customer/id customer-b))}
            order-id   (atom nil)]

        (testing "Creating an order starts in created status with empty items and emits ORDERS event"
          (let [{:keys [status headers body]} (request! :post
                                                        (url-for :orders-create)
                                                        sut
                                                        :headers (assoc headers-a "Accept" "application/edn"))
                parsed (edn/read-string body)]
            (is (= 201 status))
            (is (= "application/edn" (get headers "Content-Type")))
            (is (match? #:order{:id       uuid?
                                :customer (:customer/id customer-a)
                                :status   :order.status/created
                                :items    []}
                        parsed))
            (reset! order-id (:order/id parsed))
            (is (match? [{:topic "ORDERS"
                          :key   (str @order-id)
                          :value {:order/id     @order-id
                                  :order/status :order.status/created}}]
                        (helpers.kafka-producer/produced-messages sut)))))

        (testing "Cannot finalize an empty order"
          (let [{:keys [status body]} (request! :post
                                                (order-url :orders-finalize @order-id)
                                                sut
                                                :headers headers-a)]
            (is (= 400 status))
            (is (match? {:type "bad-request" :message "Cannot finalize an empty order"}
                        (json/read-str body :key-fn keyword)))
            (is (= 1 (count (helpers.kafka-producer/produced-messages sut))))))

        (testing "Rejects invalid item payloads"
          (doseq [bad-body ["{\"name\": \"\", \"quantity\": 1, \"price\": 10}"
                            "{\"name\": \"Mouse\", \"quantity\": 0, \"price\": 10}"
                            "{\"name\": \"Mouse\", \"quantity\": 1, \"price\": -5}"
                            "{}"]]
            (let [{:keys [status body]} (request! :post
                                                  (order-url :orders-add-item @order-id)
                                                  sut
                                                  :headers headers-a
                                                  :body bad-body)]
              (is (= 400 status))
              (is (match? {:type "bad-request" :message "Invalid request payload"}
                          (json/read-str body :key-fn keyword))))))

        (testing "Adding an item in JSON persists it and does not emit Kafka event"
          (let [{:keys [status headers body]} (request! :post
                                                        (order-url :orders-add-item @order-id)
                                                        sut
                                                        :headers headers-a
                                                        :body "{\"name\": \"Teclado\", \"quantity\": 2, \"price\": 350.50}")]
            (is (= 201 status))
            (is (= "application/json" (get headers "Content-Type")))
            (is (match? {:id       string?
                         :order    (str @order-id)
                         :name     "Teclado"
                         :quantity 2
                         :price    350.5}
                        (json/read-str body :key-fn keyword)))
            (is (= 1 (count (helpers.kafka-producer/produced-messages sut))))))

        (testing "Adding an item in EDN also works"
          (let [{:keys [status headers body]} (request! :post
                                                        (order-url :orders-add-item @order-id)
                                                        sut
                                                        :headers (merge headers-a
                                                                        {"Content-Type" "application/edn"
                                                                         "Accept"       "application/edn"})
                                                        :body (pr-str {:name "Mouse" :quantity 1 :price 120.0}))]
            (is (= 201 status))
            (is (= "application/edn" (get headers "Content-Type")))
            (is (match? #:item{:id       uuid?
                               :order    @order-id
                               :name     "Mouse"
                               :quantity 1N
                               :price    120.0M}
                        (edn/read-string body)))))

        (testing "Listing orders isolates customers"
          (let [resp-a (request! :get
                                 (url-for :orders-get)
                                 sut
                                 :headers (assoc headers-a "Accept" "application/edn"))
                resp-b (request! :get
                                 (url-for :orders-get)
                                 sut
                                 :headers (assoc headers-b "Accept" "application/edn"))]
            (is (= 200 (:status resp-a)))
            (is (= 1 (count (edn/read-string (:body resp-a)))))
            (is (= 200 (:status resp-b)))
            (is (= [] (edn/read-string (:body resp-b))))))

        (testing "Another customer cannot view, modify, or finalize the order"
          (is (= 403 (:status (request! :get
                                        (order-url :get-order-by-id @order-id)
                                        sut
                                        :headers headers-b))))
          (is (= 403 (:status (request! :post
                                        (order-url :orders-add-item @order-id)
                                        sut
                                        :headers headers-b
                                        :body "{\"name\": \"Intruso\", \"quantity\": 1, \"price\": 10}"))))
          (is (= 403 (:status (request! :post
                                        (order-url :orders-finalize @order-id)
                                        sut
                                        :headers headers-b)))))

        (testing "Finalizing transitions order to requested and emits ORDERS event"
          (let [{:keys [status body]} (request! :post
                                                (order-url :orders-finalize @order-id)
                                                sut
                                                :headers (assoc headers-a "Accept" "application/edn"))
                parsed (edn/read-string body)]
            (is (= 200 status))
            (is (match? #:order{:id       @order-id
                                :customer (:customer/id customer-a)
                                :status   :order.status/requested
                                :items    [map? map?]}
                        parsed))
            (is (match? [{:topic "ORDERS"
                          :key   (str @order-id)
                          :value {:order/id     @order-id
                                  :order/status :order.status/created}}
                         {:topic "ORDERS"
                          :key   (str @order-id)
                          :value {:order/id     @order-id
                                  :order/status :order.status/requested}}]
                        (helpers.kafka-producer/produced-messages sut)))))

        (testing "Cannot add items or finalize again once requested"
          (let [add-resp (request! :post
                                   (order-url :orders-add-item @order-id)
                                   sut
                                   :headers headers-a
                                   :body "{\"name\": \"Cabo\", \"quantity\": 1, \"price\": 30}")
                fin-resp (request! :post
                                   (order-url :orders-finalize @order-id)
                                   sut
                                   :headers headers-a)]
            (is (= 409 (:status add-resp)))
            (is (match? {:type "conflict"} (json/read-str (:body add-resp) :key-fn keyword)))
            (is (= 409 (:status fin-resp)))
            (is (match? {:type "conflict"} (json/read-str (:body fin-resp) :key-fn keyword)))
            (is (= 2 (count (helpers.kafka-producer/produced-messages sut))))))))))

(schema.test/deftest order-auth-and-errors-test
  (with-system [sut (new-test-system)]
    (with-database sut [datomic _db]
      (let [customer (seed-customer! datomic "Ana")
            headers  {"customer-id" (str (:customer/id customer))}]

        (testing "Missing customer-id returns 401"
          (let [{:keys [status body]} (request! :post (url-for :orders-create) sut)]
            (is (= 401 status))
            (is (match? {:type "unauthorized"} (json/read-str body :key-fn keyword)))))

        (testing "Invalid customer-id UUID returns 400"
          (let [{:keys [status body]} (request! :post
                                                (url-for :orders-create)
                                                sut
                                                :headers {"customer-id" "invalid"})]
            (is (= 400 status))
            (is (match? {:type "bad-request"} (json/read-str body :key-fn keyword)))))

        (testing "Unknown customer-id returns 401"
          (let [{:keys [status body]} (request! :post
                                                (url-for :orders-create)
                                                sut
                                                :headers {"customer-id" (str (random-uuid))})]
            (is (= 401 status))
            (is (match? {:type "unauthorized"} (json/read-str body :key-fn keyword)))))

        (testing "Non-existent order returns 403 from require-owner"
          (let [{:keys [status body]} (request! :get
                                                (order-url :get-order-by-id (random-uuid))
                                                sut
                                                :headers headers)]
            (is (= 403 status))
            (is (match? {:type "forbidden"} (json/read-str body :key-fn keyword)))))

        (testing "Invalid order UUID returns 400"
          (let [{:keys [status body]} (request! :get
                                                (order-url :get-order-by-id "not-a-uuid")
                                                sut
                                                :headers headers)]
            (is (= 400 status))
            (is (match? {:type "bad-request"} (json/read-str body :key-fn keyword)))))

        (testing "Unsupported Accept header returns 406"
          (is (= 406 (:status (request! :get
                                        (url-for :orders-get)
                                        sut
                                        :headers (assoc headers "Accept" "application/xml"))))))))))
