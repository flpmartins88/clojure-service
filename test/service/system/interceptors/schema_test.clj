(ns service.system.interceptors.schema-test
  (:require [clojure.test :refer :all]
            [matcher-combinators.test :refer [match?]]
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
