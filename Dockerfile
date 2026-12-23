# ==============================================================================
# DOCKERFILE - BUS TICKET BOOKING SYSTEM (SPRING BOOT & TCP SOCKET)
# Sẵn sàng triển khai lên Cloud (Render, Railway, VPS, AWS, Docker Hub)
# ==============================================================================

# STAGE 1: Build JAR bằng Maven
FROM maven:3.9.6-eclipse-temurin-17 AS builder
WORKDIR /app
COPY pom.xml .
COPY src ./src
COPY web ./web
COPY database ./database
RUN mvn clean package -DskipTests

# STAGE 2: Image Runtime siêu nhẹ (JRE 17)
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

# Cài đặt thư viện font chữ tiếng Việt
RUN apk add --no-cache ttf-dejavu

# Copy tệp thực thi JAR và thư mục tài nguyên từ Stage 1
COPY --from=builder /app/target/*.jar app.jar
COPY --from=builder /app/web ./web
COPY --from=builder /app/database ./database

# Thiết lập biến môi trường mặc định
ENV PORT=8080 \
    DB_HOST=localhost \
    DB_PORT=3306 \
    DB_NAME=bus_booking \
    DB_USER=root \
    DB_PASSWORD=

# Mở các cổng giao tiếp:
# 8080: Spring Boot Web Portal & REST API
# 8888: TCP Socket Server (Client kết nối)
# 8889/udp: UDP Audio Relay (Đàm thoại trực tiếp)
EXPOSE 8080 8888 8889/udp

# Lệnh khởi chạy
ENTRYPOINT ["java", "-Djava.security.egd=file:/dev/./urandom", "-jar", "app.jar"]
