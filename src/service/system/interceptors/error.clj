(ns service.system.interceptors.error
  (:require [io.pedestal.interceptor :as interceptor]
            [io.pedestal.interceptor.chain :as chain])
  (:import (clojure.lang ExceptionInfo)))

(def type->status
  {:bad-request       400
   :invalid-input     400
   :schema.core/error 400
   :unauthorized      401
   :forbidden         403
   :not-found         404
   :conflict          409})

(defn ^:private unwrap-exception [ex]
  (or (:exception (ex-data ex)) ex))

(defn ^:private error-response [ex]
  (let [real-ex (unwrap-exception ex)]
    (if (instance? ExceptionInfo real-ex)
      (let [data       (ex-data real-ex)
            error-type (:type data)
            status     (get type->status error-type 500)]
        {:status status
         :body   (if (= status 500)
                   {:type    (or error-type :internal-server-error)
                    :message "Internal server error"}
                   {:type    error-type
                    :message (ex-message real-ex)})})
      {:status 500
       :body   {:type    :internal-server-error
                :message "Internal server error"}})))

(def error-interceptor
  (interceptor/interceptor
    {:name  ::error-interceptor
     :error (fn [context ex]
              (-> context
                  (dissoc ::chain/error)
                  (assoc :response (error-response ex))))}))
