package com.ragdemo.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ragdemo.config.RagProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * {@code POST .../embeddings}：请求体含 {@code model}、{@code input}；校验返回向量维数（{@code dimensions>0} 时）。
 */
@Component
public class OpenAiCompatibleEmbeddingClient implements EmbeddingClient {

    private final RagProperties props;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public OpenAiCompatibleEmbeddingClient(RagProperties props, ObjectMapper objectMapper) {
        this.props = props;
        this.objectMapper = objectMapper;
        this.restClient = RestClient.builder()
                .baseUrl(trimSlash(props.getEmbedding().getBaseUrl()))
                .build();
    }

    private static String trimSlash(String u) {
        if (u.endsWith("/")) {
            return u.substring(0, u.length() - 1);
        }
        return u;
    }

    @Override
    public List<Float> embed(String text) {
        String path = props.getEmbedding().getPath();
        if (!path.startsWith("/")) {
            path = "/" + path;
        }
        String key = props.getEmbedding().getApiKey();
        var spec = restClient.post()
                .uri(path)
                .contentType(MediaType.APPLICATION_JSON);
        if (key != null && !key.isBlank()) {
            spec = spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + key);
        }
        String body;
        try {
            body = objectMapper.writeValueAsString(Map.of(
                    "model", props.getEmbedding().getModel(),
                    "input", text
            ));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        String resp = spec.body(body).retrieve().body(String.class);
        try {
            JsonNode root = objectMapper.readTree(resp);
            JsonNode data = root.path("data");
            if (!data.isArray() || data.isEmpty()) {
                throw new IllegalStateException("embedding response missing data: " + resp);
            }
            JsonNode emb = data.get(0).path("embedding");
            List<Float> out = new ArrayList<>(emb.size());
            for (JsonNode n : emb) {
                out.add((float) n.asDouble());
            }
            int expected = props.getEmbedding().getDimensions();
            if (expected > 0 && out.size() != expected) {
                throw new IllegalStateException("embedding dim mismatch: got " + out.size() + ", expected " + expected + "; set rag.embedding.dimensions=0 to skip check");
            }
            return out;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("parse embedding: " + e.getMessage(), e);
        }
    }
}
