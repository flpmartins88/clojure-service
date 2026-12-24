(ns service.system.interceptors.logging
  (:require [io.pedestal.interceptor :as interceptor]
            [io.pedestal.interceptor.chain :as chain]
            [io.pedestal.log :as log]))

(def route-log-interceptor
  (interceptor/interceptor
    {:name  ::route-log-interceptor
     :enter (fn [context]
              (log/info :event  :route-enter
                        :route  (get-in context [:route :route-name])
                        :method (get-in context [:request :request-method])
                        :uri    (get-in context [:request :uri]))
              (assoc context ::start-time (System/nanoTime)))
     :leave (fn [context]
              (let [start-time  (::start-time context)
                    duration-ms (when start-time
                                  (/ (double (- (System/nanoTime) start-time)) 1e6))]
                (log/info :event       :route-leave
                          :route       (get-in context [:route :route-name])
                          :method      (get-in context [:request :request-method])
                          :uri         (get-in context [:request :uri])
                          :status      (get-in context [:response :status])
                          :duration-ms duration-ms))
              (dissoc context ::start-time))
     :error (fn [context ex]
              (log/error :event     :route-error
                         :route     (get-in context [:route :route-name])
                         :method    (get-in context [:request :request-method])
                         :uri       (get-in context [:request :uri])
                         :exception ex)
              (-> context
                  (dissoc ::start-time)
                  (assoc ::chain/error ex)))}))
