(ns service.system.interceptors.schema
  (:require [io.pedestal.interceptor :as interceptor]
            [schema.coerce :as coerce]
            [schema.core :as s]
            [schema.utils :as s.utils]))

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

(defn coerce-path-param
  [path-key dest-key schema]
  (let [coercer   (coerce/coercer schema coerce/string-coercion-matcher)
        dest-path (if (vector? dest-key)
                    (into [:request] dest-key)
                    [:request dest-key])]
    (interceptor/interceptor
      {:name  ::coerce-path-param
       :enter (fn [context]
                (let [raw-val (get-in context [:request :path-params path-key])
                      coerced (coercer raw-val)]
                  (if (s.utils/error? coerced)
                    (throw (ex-info (str "Invalid path param " (name path-key))
                                    {:type   :bad-request
                                     :param  path-key
                                     :value  raw-val
                                     :errors (s.utils/error-val coerced)}))
                    (assoc-in context dest-path coerced))))})))
