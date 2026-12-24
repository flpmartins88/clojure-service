(ns service.system.interceptors.content
  (:require [clojure.data.json :as json]
            [io.pedestal.http.content-negotiation :as content-negotiation]
            [io.pedestal.interceptor :as interceptor])
  (:import (java.util UUID)))

(def supported-types
  ["application/edn" "application/json"])

(def negotiate-content
  (content-negotiation/negotiate-content supported-types))

(defn ^:private json-value-fn [_k v]
  (cond
    (instance? UUID v) (str v)
    (keyword? v)       (name v)
    :else              v))

(defn ^:private encode-body [content-type body]
  (case content-type
    "application/json" (json/write-str body :value-fn json-value-fn)
    "application/edn"  (pr-str body)
    body))

(def coerce-body
  (interceptor/interceptor
    {:name  ::coerce-body
     :leave (fn [context]
              (let [response     (:response context)
                    body         (:body response)
                    accept-hdr   (get-in context [:request :headers "accept"])
                    content-type (or (get-in context [:request :accept :field])
                                     (when (nil? accept-hdr) (first supported-types)))
                    already-set? (get-in response [:headers "Content-Type"])]
                (if (and response
                         (some? body)
                         (contains? (set supported-types) content-type)
                         (not already-set?))
                  (update context :response
                          #(-> %
                               (assoc :body (encode-body content-type body))
                               (assoc-in [:headers "Content-Type"] content-type)))
                  context)))}))
