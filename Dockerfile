# ============================================================
# 千禾小铺 · 微信云托管镜像（Java 17 多阶段构建）
# 水印合成使用 java.awt + 随包中文字体，运行时需完整字体渲染库，
# 故选用 eclipse-temurin（Ubuntu 基础）而非精简 alpine JRE。
# ============================================================

# ---- 构建阶段 ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY src /app/src
COPY settings.xml pom.xml /app/
# 使用项目内 settings.xml（腾讯镜像源）加速依赖下载；跳过测试（单测在本地跑）
RUN mvn -s /app/settings.xml -f /app/pom.xml -B clean package -DskipTests

# ---- 运行阶段 ----
FROM eclipse-temurin:17-jre
# 上海时区 + 中文字体渲染依赖（java.awt 平铺中文署名所需）
ENV TZ=Asia/Shanghai
RUN ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo $TZ > /etc/timezone \
    && apt-get update -qq \
    && apt-get install -y -qq --no-install-recommends fontconfig libfreetype6 fonts-dejavu-core \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY --from=build /app/target/springboot-wxcloudrun.jar /app/app.jar
# 中文字体已随 jar 打包（classpath:fonts/watermark.ttf），无需单独挂载

EXPOSE 80
# Headless 模式运行 AWT 水印渲染
CMD ["java", "-Djava.awt.headless=true", "-jar", "/app/app.jar"]
