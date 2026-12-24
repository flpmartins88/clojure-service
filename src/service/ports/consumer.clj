(ns service.ports.consumer
  (:require [io.pedestal.log :as log]
            [schema.core :as s]
            [service.wire.order :as wire.order]))

(s/defn handle-order-event!
  [{order-id :id
    status   :status} :- wire.order/OrderEvent]
  (when (= wire.order/status-requested status)
    (log/info :event  :order-requested-consumed
              :id     order-id
              :status status)
    :logged))

(def settings
  {:orders {:schema       wire.order/OrderEvent
            :topic-str    "ORDERS"
            :content-type :edn
            :handler-fn   handle-order-event!}})
