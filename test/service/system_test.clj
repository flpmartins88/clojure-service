(ns service.system-test
  (:require [clojure.data.json :as json]
            [clojure.edn :as edn]
            [clojure.test :refer :all]
            [io.pedestal.connector.test :refer [response-for]]
            [schema.test]
            [service.helpers.commons :refer :all]
            [service.routes]))

(schema.test/deftest status-test
  (with-system [sut (new-test-system)]
    (testing "When send a request to get status with no Accept header, defaults to application/edn"
      (let [{:keys [status headers body]} (response-for (connector sut) :get (url-for :status-route))]
        (is (= 200 status))
        (is (= "application/edn" (get headers "Content-Type")))
        (is (= "OK" (edn/read-string body)))))

    (testing "When send a request to get status with Accept application/json"
      (let [{:keys [status headers body]} (request! :get (url-for :status-route) sut)]
        (is (= 200 status))
        (is (= "application/json" (get headers "Content-Type")))
        (is (= "OK" (json/read-str body)))))))
