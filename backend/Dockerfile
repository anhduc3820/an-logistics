# Ảnh tms-app (tab 8). Build JAR trước: ./mvnw -B package -DskipTests
FROM amazoncorretto:26-al2023-headless@sha256:b0da2eb05aadd56d17c7644a8f0aaa08b8de145fc64f708741fac06442bd0ef0

WORKDIR /app
COPY target/tms-*.jar app.jar

# Không chạy bằng root. JAVA_TOOL_OPTIONS do compose.yaml đặt, không đóng vào ảnh.
USER 10001:10001
EXPOSE 8080
ENV SPRING_PROFILES_ACTIVE=aws
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
