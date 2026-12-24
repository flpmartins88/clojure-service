(ns service.logic.order
  (:require [schema.core :as s]
            [service.schema.order :as schema.order]))

(def valid-status-transitions
  {schema.order/status-created   #{schema.order/status-requested}
   schema.order/status-requested #{}})

(s/defn valid-transition? :- s/Bool
  [from-status :- schema.order/OrderStatus
   to-status :- schema.order/OrderStatus]
  (contains? (get valid-status-transitions from-status #{}) to-status))

(s/defn transition-status! :- schema.order/Order
  [order :- schema.order/Order
   target-status :- schema.order/OrderStatus]
  (let [current-status (:order/status order)]
    (if (valid-transition? current-status target-status)
      (assoc order :order/status target-status)
      (throw (ex-info (str "Invalid order status transition from " (name current-status) " to " (name target-status))
                      {:type        :conflict
                       :order/id    (:order/id order)
                       :from-status current-status
                       :to-status   target-status})))))

(s/defn ensure-owner! :- schema.order/Order
  [order :- schema.order/Order
   customer-id :- s/Uuid]
  (if (= (:order/customer order) customer-id)
    order
    (throw (ex-info "Order does not belong to customer"
                    {:type     :forbidden
                     :order/id (:order/id order)}))))

(s/defn ensure-can-add-item! :- schema.order/Order
  [order :- schema.order/Order]
  (if (= (:order/status order) schema.order/status-created)
    order
    (throw (ex-info "Cannot add items to a requested order"
                    {:type         :conflict
                     :order/id     (:order/id order)
                     :order/status (:order/status order)}))))

(s/defn ensure-can-finalize! :- schema.order/Order
  [order :- schema.order/Order]
  (let [transitioned (transition-status! order schema.order/status-requested)]
    (when (empty? (:order/items order))
      (throw (ex-info "Cannot finalize an empty order"
                      {:type     :bad-request
                       :order/id (:order/id order)})))
    transitioned))
