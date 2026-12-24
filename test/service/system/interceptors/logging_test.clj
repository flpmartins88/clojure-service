(ns service.system.interceptors.logging-test
  (:require [clojure.test :refer :all]
            [service.system.interceptors.logging :as interceptors.logging]))

(deftest route-log-interceptor-test
  (let [enter-fn (:enter interceptors.logging/route-log-interceptor)
        leave-fn (:leave interceptors.logging/route-log-interceptor)
        base-ctx {:route    {:route-name :customers-get}
                  :request  {:request-method :get
                             :uri            "/customers"}}]
    (testing "When entering a route"
      (let [entered (enter-fn base-ctx)]
        (is (number? (::interceptors.logging/start-time entered)))
        (testing "When leaving the route"
          (let [left (leave-fn (assoc entered :response {:status 200}))]
            (is (nil? (::interceptors.logging/start-time left)))
            (is (= {:status 200} (:response left)))))))))
