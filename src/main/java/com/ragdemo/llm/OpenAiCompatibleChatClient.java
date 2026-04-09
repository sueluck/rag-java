package com.ragdemo.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ragdemo.config.RagProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** OpenAI 兼容 {@code /chat/completions}，解析 {@code choices[0].message.content} 作为助手正文。 */
@Component
public class OpenAiCompatibleChatClient implements ChatCompletionClient {

    private final RagProperties props;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public OpenAiCompatibleChatClient(RagProperties props, ObjectMapper objectMapper) {
        this.props = props;
        this.objectMapper = objectMapper;
        String base = props.getLlm().getBaseUrl();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        this.restClient = RestClient.builder().baseUrl(base).build();
    }

    @Override
    public String complete(List<Map<String, String>> messages) {
        String path = props.getLlm().getPath();
        if (!path.startsWith("/")) {
            path = "/" + path;
        }
        Map<String, Object> payload = new HashMap<>();
        payload.put("model", props.getLlm().getModel());
        payload.put("messages", messages);
        String body;
        try {
            body = objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        String key = props.getLlm().getApiKey();
        var spec = restClient.post().uri(path).contentType(MediaType.APPLICATION_JSON);
        if (key != null && !key.isBlank()) {
            spec = spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + key);
        }
        String resp = spec.body(body).retrieve().body(String.class);
        try {
            JsonNode root = objectMapper.readTree(resp);
            return root.path("choices").path(0).path("message").path("content").asText("");
        } catch (Exception e) {
            throw new IllegalStateException("parse chat: " + e.getMessage(), e);
        }
    }
}
