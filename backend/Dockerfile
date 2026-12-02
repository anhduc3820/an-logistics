# Ảnh tms-app (tab 8). Build JAR trước: ./mvnw -B package -DskipTests
FROM amazoncorretto:25-al2023-headless@sha256:411162c79452155a12b81211dd0abeeef380f6903e4d0468c06c15c4908cfc9f

WORKDIR /app
COPY target/tms-*.jar app.jar

# Không chạy bằng root. JAVA_TOOL_OPTIONS do compose.yaml đặt, không đóng vào ảnh.
USER 10001:10001
EXPOSE 8080
ENV SPRING_PROFILES_ACTIVE=aws
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
