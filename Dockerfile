FROM eclipse-temurin:21-jre-alpine AS jvm

WORKDIR /app

COPY target/quarkus-app/lib/ /app/lib/
COPY target/quarkus-app/*.jar /app/
COPY target/quarkus-app/app/ /app/app/
COPY target/quarkus-app/quarkus/ /app/quarkus/

EXPOSE 8080

ENV JAVA_OPTS="-Xms64m -Xmx256m --enable-preview"
ENV JAVA_APP_JAR="/app/quarkus-run.jar"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar $JAVA_APP_JAR"]

FROM quay.io/quarkus/quarkus-micro-image:2.0 AS native

WORKDIR /app

COPY --from=build /app/target/*-runner /app/application

EXPOSE 8080

CMD ["./application", "-Dquarkus.http.host=0.0.0.0"]
