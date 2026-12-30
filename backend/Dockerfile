# The jar is platform-independent, so it is always built on the native platform.
FROM --platform=$BUILDPLATFORM eclipse-temurin:25-jdk AS build
WORKDIR /build

# Dependencies change rarely. This layer stays cached until pom.xml changes.
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -B -q dependency:go-offline

# Tests need Docker and run in ./mvnw verify, not here.
COPY src src
RUN ./mvnw -B -q package -Dmaven.test.skip=true \
	&& cp target/sammich-*.jar sammich.jar \
	&& java -Djarmode=tools -jar sammich.jar extract --layers --destination extracted

FROM eclipse-temurin:25-jre
WORKDIR /app

COPY --from=build /build/extracted/dependencies/ ./
COPY --from=build /build/extracted/spring-boot-loader/ ./
COPY --from=build /build/extracted/snapshot-dependencies/ ./
COPY --from=build /build/extracted/application/ ./

# A numeric ID needs no RUN, so building for another platform needs no emulation.
USER 10001:10001

EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "sammich.jar"]
