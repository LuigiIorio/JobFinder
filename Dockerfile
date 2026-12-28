# The app as it runs online. First build the jar: ./mvnw package
# Then, for the ARM machines of AWS: docker build --platform linux/arm64 -t jobfinder .

# Splits the jar: the libraries change rarely, so an update uploads only our code
FROM --platform=$BUILDPLATFORM eclipse-temurin:25-jre AS split
WORKDIR /split
COPY site/target/jobfinder-site-*.jar app.jar
RUN java -Djarmode=tools -jar app.jar extract --layers --destination layers

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=split /split/layers/dependencies/ ./
COPY --from=split /split/layers/spring-boot-loader/ ./
COPY --from=split /split/layers/snapshot-dependencies/ ./
COPY --from=split /split/layers/application/ ./
# Not root: if somebody breaks into the app, they cannot touch the rest
USER 1000:1000
# application-online.properties: the password must come from outside, or the app does not start
ENV SPRING_PROFILES_ACTIVE=online
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
