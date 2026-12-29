# syntax=docker/dockerfile:1
FROM node:24-bookworm-slim AS ui
WORKDIR /work/frontend
COPY frontend/package*.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /work
COPY school/pom.xml school/school.sql school/
COPY school/src/main/ school/src/main/
COPY --from=ui /work/frontend/dist/ frontend/dist/
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -f school/pom.xml -Dexec.skip=true -Dmaven.test.skip=true package
COPY deploy/Health.java .
RUN javac -d /opt/health Health.java

FROM eclipse-temurin:17-jre-jammy AS runtime
RUN mkdir -p /app /data/avatars /data/logs && chown -R 10001:10001 /data /app
WORKDIR /app
ENV AVATAR_UPLOAD_DIR=/data/avatars LOG_PATH=/data/logs TZ=Asia/Shanghai
COPY --from=build /work/school/target/niceschool-academic-*.jar /app/academic.jar
COPY --from=build /opt/health/ /opt/health/
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --start-period=60s --interval=15s --timeout=8s --retries=8 CMD ["java","-Xmx32m","-cp","/opt/health","Health"]
ENTRYPOINT ["java","-jar","/app/academic.jar"]
