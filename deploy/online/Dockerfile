FROM node:22-bookworm-slim AS admin
WORKDIR /src
COPY admin-web/package.json admin-web/package-lock.json ./
RUN npm ci
COPY admin-web/index.html admin-web/tsconfig.json admin-web/vite.config.mjs ./
COPY admin-web/src ./src
RUN npm run build -- --base=/demo-admin/

FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /src
COPY backend/pom.xml ./
COPY backend/src/main ./src/main
COPY --from=admin /src/dist ./src/main/resources/static/demo-admin
RUN mvn --batch-mode -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=backend /src/target/english-backend-0.0.1-SNAPSHOT.jar /app/backend.jar
COPY deploy/online/start.sh /app/start.sh
COPY deploy/online/mysql-demo-ca.crt /app/mysql-demo-ca.crt
RUN sed -i 's/\r$//' /app/start.sh \
    && keytool -importcert -noprompt -alias mysql-demo-ca -file /app/mysql-demo-ca.crt \
       -storetype PKCS12 -keystore /app/mysql-demo-trust.p12 -storepass changeit
USER 10001
EXPOSE 8080
ENTRYPOINT ["/bin/sh", "/app/start.sh"]
