(defproject clojure-service "0.1.0-SNAPSHOT"
  :description "FIXME: write description"
  :url "http://example.com/FIXME"
  :license {:name "EPL-2.0 OR GPL-2.0-or-later WITH Classpath-exception-2.0"
            :url  "https://www.eclipse.org/legal/epl-2.0/"}

  ;:repositories [["cognitect-dev-tools" {:url      "https://dev-tools.cognitect.com/maven/releases/"
  ;                                       :username :env
  ;                                       :password :env}]]

  :main service.core
  :dependencies [[org.clojure/clojure "1.12.8"]
                 [org.clojure/data.json "2.5.2"]

                 [com.datomic/local "1.0.301"]

                 [prismatic/schema "1.4.2"]

                 [com.stuartsierra/component "1.2.0"]
                 [com.stuartsierra/component.repl "1.0.0"]

                 [io.pedestal/pedestal.service "0.5.10"]
                 [io.pedestal/pedestal.route "0.5.10"]
                 [io.pedestal/pedestal.jetty "0.5.10"]
                 [org.eclipse.jetty/jetty-http "9.4.44.v20210927"]
                 [org.eclipse.jetty/jetty-io "9.4.44.v20210927"]
                 [org.eclipse.jetty/jetty-util "9.4.44.v20210927"]
                 [org.eclipse.jetty/jetty-security "9.4.44.v20210927"]
                 [org.eclipse.jetty.http2/http2-common "9.4.44.v20210927"]
                 [org.eclipse.jetty.http2/http2-hpack "9.4.44.v20210927"]
                 [org.eclipse.jetty.websocket/websocket-common "9.4.44.v20210927"]
                 [org.eclipse.jetty.websocket/websocket-client "9.4.44.v20210927"]
                 [org.eclipse.jetty/jetty-client "9.4.44.v20210927"]
                 [org.slf4j/slf4j-simple "2.0.20"]

                 [org.apache.kafka/kafka-clients "3.1.0"]
                 [com.fasterxml.jackson.core/jackson-core "2.23.1"]
                 [com.fasterxml.jackson.core/jackson-databind "2.23.1"]
                 [com.fasterxml.jackson.core/jackson-annotations "2.23"]
                 [com.fasterxml.jackson.dataformat/jackson-dataformat-cbor "2.23.1"]]
  :profiles {:dev {:dependencies [[nubank/matcher-combinators "3.11.1"]]}}
  :repl-options {:init-ns service.core})
