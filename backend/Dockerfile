# Ảnh tms-app (tab 8). Build JAR trước: ./mvnw -B package -DskipTests
FROM amazoncorretto:27-al2023-headless@sha256:50eb062ff2ecbaad147774908765c75bf33480dd80b6955b7b70b13a9457eff2

WORKDIR /app
COPY target/tms-*.jar app.jar

# Không chạy bằng root. JAVA_TOOL_OPTIONS do compose.yaml đặt, không đóng vào ảnh.
USER 10001:10001
EXPOSE 8080
ENV SPRING_PROFILES_ACTIVE=aws
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
