# One of the three services as it runs online: site, reading or collection. First build the jars: ./mvnw package
# Then, for the ARM machines of AWS: docker build --platform linux/arm64 --build-arg SERVICE=site -t jobfinder .

# Splits the jar: the libraries change rarely, so an update uploads only our code
FROM --platform=$BUILDPLATFORM eclipse-temurin:25-jre AS split
ARG SERVICE
WORKDIR /split
COPY ${SERVICE}/target/jobfinder-${SERVICE}-*.jar app.jar
RUN java -Djarmode=tools -jar app.jar extract --layers --destination layers

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=split /split/layers/dependencies/ ./
COPY --from=split /split/layers/spring-boot-loader/ ./
COPY --from=split /split/layers/snapshot-dependencies/ ./
COPY --from=split /split/layers/application/ ./
# Not root: if somebody breaks into the service, they cannot touch the rest
USER 1000:1000
# application-online.properties: the password must come from outside, or the service does not start
ENV SPRING_PROFILES_ACTIVE=online
EXPOSE 8080
# Of the 1 GB of a service: the rest is for what Java keeps outside its heap. With 75 the collection came to 955 MB.
# The site keeps more outside: with 65 and 40 people clicking for 30 minutes it came to 1,004 MB, and in the heap it really needs about 100
ARG HEAP=65
ENV JDK_JAVA_OPTIONS=-XX:MaxRAMPercentage=$HEAP
ENTRYPOINT ["java", "-jar", "app.jar"]
