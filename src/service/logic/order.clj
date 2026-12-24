(ns service.logic.order
  (:require [schema.core :as s]
            [service.schema.order :as schema.order]))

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
  (if (= (:order/status order) schema.order/status-creating)
    order
    (throw (ex-info "Cannot add items to a requested order"
                    {:type         :conflict
                     :order/id     (:order/id order)
                     :order/status (:order/status order)}))))

(s/defn ensure-can-finalize! :- schema.order/Order
  [order :- schema.order/Order]
  (cond
    (not= (:order/status order) schema.order/status-creating)
    (throw (ex-info "Order is already requested"
                    {:type         :conflict
                     :order/id     (:order/id order)
                     :order/status (:order/status order)}))

    (empty? (:order/items order))
    (throw (ex-info "Cannot finalize an empty order"
                    {:type     :bad-request
                     :order/id (:order/id order)}))

    :else
    (assoc order :order/status schema.order/status-requested)))
