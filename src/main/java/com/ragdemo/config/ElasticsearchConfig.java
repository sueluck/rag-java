package com.ragdemo.config;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.ElasticsearchTransport;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.URI;

/**
 * 注册 ES 低级 {@link org.elasticsearch.client.RestClient} 与 {@link co.elastic.clients.elasticsearch.ElasticsearchClient}，
 * 供 {@code ElasticsearchRagService} 使用。
 */
@Configuration
public class ElasticsearchConfig {

    @Bean(destroyMethod = "close")
    public RestClient restClient(RagProperties props) {
        URI uri = URI.create(props.getElasticsearch().getUrl());
        String host = uri.getHost() != null ? uri.getHost() : "localhost";
        int port = uri.getPort() > 0 ? uri.getPort() : (uri.getScheme() != null && uri.getScheme().equals("https") ? 443 : 9200);
        String scheme = uri.getScheme() != null ? uri.getScheme() : "http";
        return RestClient.builder(new HttpHost(host, port, scheme)).build();
    }

    @Bean
    public ElasticsearchClient elasticsearchClient(RestClient restClient) {
        ElasticsearchTransport transport = new RestClientTransport(restClient, new JacksonJsonpMapper());
        return new ElasticsearchClient(transport);
    }
}
