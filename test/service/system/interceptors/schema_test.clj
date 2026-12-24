(ns service.system.interceptors.schema-test
  (:require [clojure.test :refer :all]
            [matcher-combinators.test :refer [match?]]
            [schema.core :as s]
            [service.system.interceptors.schema :as interceptors.schema]
            [service.wire.customer :as wire.customer]))

(def ^:private enter-fn
  (:enter (interceptors.schema/validate-body wire.customer/NewCustomer)))

(deftest validate-body-test
  (testing "When :json-params is valid"
    (let [payload {:name "Felipe" :type "person"}
          context (enter-fn {:request {:json-params payload}})]
      (is (= payload (get-in context [:request :validated-body])))))

  (testing "When :edn-params is valid"
    (let [payload {:name "Maria" :type "company"}
          context (enter-fn {:request {:edn-params payload}})]
      (is (= payload (get-in context [:request :validated-body])))))

  (testing "When payload is invalid"
    (try
      (enter-fn {:request {:json-params {:name "Invalid" :type "alien"}}})
      (is false "Expected ExceptionInfo to be thrown")
      (catch clojure.lang.ExceptionInfo ex
        (is (= "Invalid request payload" (ex-message ex)))
        (is (match? {:type :bad-request} (ex-data ex))))))

  (testing "When payload is missing"
    (try
      (enter-fn {:request {}})
      (is false "Expected ExceptionInfo to be thrown")
      (catch clojure.lang.ExceptionInfo ex
        (is (= "Invalid request payload" (ex-message ex)))
        (is (match? {:type :bad-request} (ex-data ex)))))))

(deftest coerce-path-param-test
  (testing "Coerces valid UUID string into dest-key"
    (let [uuid     (random-uuid)
          enter    (:enter (interceptors.schema/coerce-path-param :id :order-id s/Uuid))
          result   (enter {:request {:path-params {:id (str uuid)}}})]
      (is (= uuid (get-in result [:request :order-id])))))

  (testing "Coerces valid Int string into nested dest-key vector"
    (let [enter  (:enter (interceptors.schema/coerce-path-param :num [:params :num] s/Int))
          result (enter {:request {:path-params {:num "42"}}})]
      (is (= 42 (get-in result [:request :params :num])))))

  (testing "Throws bad-request for invalid UUID"
    (let [enter (:enter (interceptors.schema/coerce-path-param :id :order-id s/Uuid))]
      (try
        (enter {:request {:path-params {:id "not-a-uuid"}}})
        (is false "Expected ExceptionInfo to be thrown")
        (catch clojure.lang.ExceptionInfo ex
          (is (= "Invalid path param id" (ex-message ex)))
          (is (match? {:type :bad-request :param :id :value "not-a-uuid"} (ex-data ex)))))))

  (testing "Throws bad-request when path param is missing"
    (let [enter (:enter (interceptors.schema/coerce-path-param :id :order-id s/Uuid))]
      (try
        (enter {:request {:path-params {}}})
        (is false "Expected ExceptionInfo to be thrown")
        (catch clojure.lang.ExceptionInfo ex
          (is (match? {:type :bad-request :param :id} (ex-data ex))))))))
