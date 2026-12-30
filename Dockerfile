# The dashboard and the jar are platform-independent, so both are always built on the native platform.
FROM --platform=$BUILDPLATFORM node:24-slim AS dashboard
WORKDIR /build
ENV NEXT_TELEMETRY_DISABLED=1

# Dependencies change rarely. This layer stays cached until the lock file changes.
COPY dashboard/package.json dashboard/package-lock.json ./
RUN npm ci --no-audit --no-fund

COPY dashboard/ ./
RUN npm run build

FROM --platform=$BUILDPLATFORM eclipse-temurin:25-jdk AS build
WORKDIR /build

# Dependencies change rarely. This layer stays cached until pom.xml changes.
COPY backend/.mvn .mvn
COPY backend/mvnw backend/pom.xml ./
RUN ./mvnw -B -q dependency:go-offline

# Tests need Docker and run in ./mvnw verify, not here.
COPY backend/src src
COPY --from=dashboard /build/out src/main/resources/dashboard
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

# By default, glibc opens up to 8 arenas per CPU core and keeps the memory that was freed in them. This was
# the largest part of the memory outside of the heap.
ENV MALLOC_ARENA_MAX=2

EXPOSE 8080

# Every large area has a limit, so that the total stays below 512 MB:
# - The heap gets 40% of the container's limit, the areas below need the rest.
# - The serial collector needs almost no memory itself. G1 needs about 50 MB and one thread per core.
# - Only the first compiler. The second one needs much memory for a short time, and one user needs no peak speed.
# - Requests run on virtual threads, whose stacks are in the heap. The last two options limit their carriers.
ENTRYPOINT ["java", \
	"-XX:MaxRAMPercentage=40", \
	"-XX:+UseSerialGC", \
	"-XX:TieredStopAtLevel=1", \
	"-XX:MaxMetaspaceSize=128m", \
	"-XX:ReservedCodeCacheSize=48m", \
	"-XX:MaxDirectMemorySize=16m", \
	"-Xss1m", \
	"-Djdk.virtualThreadScheduler.parallelism=4", \
	"-Djdk.virtualThreadScheduler.maxPoolSize=16", \
	"-jar", "sammich.jar"]
