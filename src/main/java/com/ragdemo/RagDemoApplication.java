package com.ragdemo;

import com.ragdemo.config.RagProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * 企业 RAG 服务入口：启用 {@link RagProperties} 绑定 {@code application.yml} 中 {@code rag.*} 配置。
 */
@SpringBootApplication
@EnableConfigurationProperties(RagProperties.class)
public class RagDemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(RagDemoApplication.class, args);
    }
}
