package com.ragdemo.retrieval;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ragdemo.config.RagProperties;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 查询侧扩展：解析 {@code rag.query-expansion.synonyms-json}，对命中键的子串做替换生成多查询，条数受 {@code multi-query-max} 限制。
 */
@Service
public class QueryExpansionService {

    private final RagProperties props;
    private final ObjectMapper objectMapper;

    public QueryExpansionService(RagProperties props, ObjectMapper objectMapper) {
        this.props = props;
        this.objectMapper = objectMapper;
    }

    public List<String> buildQueries(String original) {
        int max = props.getRetrieval().getMultiQueryMax();
        Set<String> out = new LinkedHashSet<>();
        out.add(original);
        String json = props.getQueryExpansion().getSynonymsJson();
        if (json == null || json.isBlank()) {
            return trim(out, max);
        }
        try {
            Map<String, List<String>> map = objectMapper.readValue(json, new TypeReference<>() {});
            String lower = original.toLowerCase();
            for (Map.Entry<String, List<String>> e : map.entrySet()) {
                String key = e.getKey();
                if (key != null && lower.contains(key.toLowerCase())) {
                    for (String syn : e.getValue()) {
                        if (syn != null && !syn.isBlank()) {
                            out.add(original.replaceAll("(?i)" + java.util.regex.Pattern.quote(key), syn));
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // JSON 非法时静默忽略扩展，避免整链路因运维配置错误而不可用
        }
        return trim(out, max);
    }

    private static List<String> trim(Set<String> out, int max) {
        List<String> list = new ArrayList<>(out);
        return list.size() <= max ? list : list.subList(0, max);
    }
}
