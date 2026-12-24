(ns service.ports.consumer
  (:require [clojure.edn :as edn]
            [io.pedestal.log :as log]))

(defn parse-event
  [raw-value]
  (if (string? raw-value)
    (try
      (edn/read-string raw-value)
      (catch Exception ex
        (log/warn :event     :invalid-order-event
                  :raw-value raw-value
                  :exception ex)
        nil))
    (do
      (log/warn :event     :invalid-order-event
                :raw-value raw-value)
      nil)))

(defn handle-order-event!
  [event]
  (if (and (map? event)
           (= :order.status/requested (:order/status event)))
    (do
      (log/info :event        :order-requested-consumed
                :order/id     (:order/id event)
                :order/status (:order/status event))
      :logged)
    nil))
