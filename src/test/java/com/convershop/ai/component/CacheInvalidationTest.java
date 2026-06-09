package com.convershop.ai.component;

/**
 * 缓存失效集成测试
 *
 * 运行方式：mvn exec:java -Dexec.mainClass=com.convershop.ai.component.CacheInvalidationManualTest -Dexec.classpathScope=test
 *
 * 注：当前 JUnit @SpringBootTest 在 Java 24 下因 Mockito/ByteBuddy 版本不兼容无法运行，
 * 需等待 Spring Boot 升级或使用 CacheInvalidationManualTest 手动验证。
 */
class CacheInvalidationTest {
}
