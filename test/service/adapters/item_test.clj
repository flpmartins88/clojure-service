(ns service.adapters.item-test
  (:require [clojure.test :refer :all]
            [matcher-combinators.test :refer [match?]]
            [schema.test]
            [service.adapters.item :as adapters.item]))

(schema.test/deftest wire->new-item-test
  (testing "Converts wire item into domain NewItem with bigint quantity and bigdec price"
    (let [order-id  (random-uuid)
          wire-item {:name "Teclado" :quantity 2 :price 350.5}
          result    (adapters.item/wire->new-item wire-item order-id)]
      (is (match? #:item{:order    order-id
                         :name     "Teclado"
                         :quantity 2N
                         :price    350.5M}
                  result))
      (is (instance? java.math.BigInteger (:item/quantity result)))
      (is (instance? BigDecimal (:item/price result))))))

(schema.test/deftest internal->wire-test
  (testing "Converts internal Item to wire format"
    (let [item-id  (random-uuid)
          order-id (random-uuid)
          item     #:item{:id       item-id
                          :order    order-id
                          :name     "Mouse"
                          :quantity (biginteger 1)
                          :price    120.50M}]
      (is (= {:id       item-id
              :order    order-id
              :name     "Mouse"
              :quantity (biginteger 1)
              :price    120.50M}
             (adapters.item/internal->wire item))))))
