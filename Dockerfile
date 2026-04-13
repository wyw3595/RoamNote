# 使用 JDK 8 基础镜像
FROM eclipse-temurin:8-jre-alpine

# 设置时区（防止日志时间对不上）
RUN apk add --no-cache tzdata && cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime && echo "Asia/Shanghai" > /etc/timezone

# 设置工作目录
WORKDIR /app

# 将打包好的 jar 包复制进去
# 注意：你的项目 artifactId 是 hm-dianping，版本是 0.0.1-SNAPSHOT
# 如果打包出的名字不一样，请根据 target 目录下的实际文件名修改
COPY target/hm-dianping-0.0.1-SNAPSHOT.jar app.jar

# 暴露端口
EXPOSE 8081

# 启动命令
ENTRYPOINT ["java", "-jar", "app.jar"]