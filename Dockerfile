# 使用 JDK 17 基础镜像
FROM eclipse-temurin:17-jre-alpine

# 设置时区（防止日志时间对不上）
RUN apk add --no-cache tzdata && cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime && echo "Asia/Shanghai" > /etc/timezone

# 设置工作目录
WORKDIR /app

# 将打包好的 jar 包复制进去
COPY target/convershop-ai-0.0.1-SNAPSHOT.jar app.jar

# 暴露端口
EXPOSE 8081

# 启动命令
ENTRYPOINT ["java", "-jar", "app.jar"]