(ns service.system-test
  (:require [clojure.data.json :as json]
            [clojure.test :refer :all]
            [schema.test]
            [service.helpers.commons :refer :all]
            [service.routes]))

(schema.test/deftest status-test
  (with-system [sut (new-test-system)]
    (testing "When send a request to get status"
      (let [{:keys [status headers body]} (request! :get (url-for :status-route) sut)]
        (testing "Then the result"
          (testing "status code should be 200"
            (is (= 200 status)))

          (testing "Content-Type header should be application/json"
            (is (= "application/json" (get headers "Content-Type"))))

          (testing "body should be OK"
            (is (= "OK" (json/read-str body)))))))))

(comment
  (status-test))
