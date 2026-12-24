(ns service.system.interceptors.schema
  (:require [io.pedestal.interceptor :as interceptor]
            [schema.core :as s]))

(defn ^:private request-payload [request]
  (or (:json-params request) (:edn-params request)))

(defn validate-body
  [schema]
  (interceptor/interceptor
    {:name  ::validate-body
     :enter (fn [context]
              (let [payload (request-payload (:request context))]
                (when-let [errors (s/check schema payload)]
                  (throw (ex-info "Invalid request payload"
                                  {:type   :bad-request
                                   :errors errors})))
                (assoc-in context [:request :validated-body] payload)))}))
