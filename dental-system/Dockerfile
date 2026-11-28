FROM node:24-bookworm-slim AS frontend
WORKDIR /work
RUN npm install --global pnpm@11.25.0
COPY package.json pnpm-lock.yaml pnpm-workspace.yaml .npmrc ./
RUN pnpm install --frozen-lockfile
COPY dental-user ./dental-user
COPY dental-admin ./dental-admin
COPY frontend ./frontend
RUN pnpm run build
FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /work
COPY backend ./
COPY --from=frontend /work/backend/src/main/resources/static ./src/main/resources/static
RUN mvn -B package
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN mkdir -p /app/uploads && chown -R 10001:10001 /app
COPY --from=backend /work/target/dental-backend-1.0.0.jar app.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java","-Dfile.encoding=UTF-8","-jar","app.jar","--spring.profiles.active=mysql"]