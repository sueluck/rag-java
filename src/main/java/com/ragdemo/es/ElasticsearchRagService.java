package com.ragdemo.es;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.mapping.Property;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import com.fasterxml.jackson.databind.JsonNode;
import com.ragdemo.config.RagProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Elasticsearch：索引映射、文档写入、kNN 与 BM25 查询；向量存 {@code dense_vector}，等价替代 Python 版的 FAISS 文件。
 * <p>嵌入维度须与 {@code rag.embedding.dimensions} 一致，否则建索引/检索会失败。</p>
 */
@Service
public class ElasticsearchRagService {

    private static final Logger log = LoggerFactory.getLogger(ElasticsearchRagService.class);

    private final ElasticsearchClient client;
    private final RagProperties props;
    private volatile boolean available = true;

    public ElasticsearchRagService(ElasticsearchClient client, RagProperties props) {
        this.client = client;
        this.props = props;
    }

    public boolean ping() {
        try {
            client.cluster().health(h -> h.timeout(t -> t.time("2s")));
            available = true;
            return true;
        } catch (Exception e) {
            log.warn("Elasticsearch unavailable: {}", e.getMessage());
            available = false;
            return false;
        }
    }

    public boolean isAvailable() {
        return available;
    }

    public void ensureIndices(int embeddingDims) throws IOException {
        String chunks = props.getElasticsearch().getIndexChunks();
        String tables = props.getElasticsearch().getIndexTables();
        if (!client.indices().exists(e -> e.index(chunks)).value()) {
            client.indices().create(c -> c.index(chunks).mappings(m -> m.properties(propsMap(embeddingDims))));
        }
        if (!client.indices().exists(e -> e.index(tables)).value()) {
            client.indices().create(c -> c.index(tables).mappings(m -> m.properties(tablePropsMap(embeddingDims))));
        }
    }

    private Map<String, Property> propsMap(int dims) {
        Map<String, Property> map = new HashMap<>();
        map.put("chunk_uid", Property.of(p -> p.keyword(k -> k)));
        map.put("body", Property.of(p -> p.text(t -> t)));
        map.put("keyword_hints", Property.of(p -> p.text(t -> t)));
        map.put("source_path", Property.of(p -> p.keyword(k -> k)));
        map.put("heading_path", Property.of(p -> p.text(t -> t)));
        map.put("source_version", Property.of(p -> p.keyword(k -> k)));
        map.put("file_modified_at", Property.of(p -> p.keyword(k -> k)));
        map.put("chunk_type", Property.of(p -> p.keyword(k -> k)));
        map.put("acl_tags", Property.of(p -> p.keyword(k -> k)));
        map.put("embedding", Property.of(p -> p.denseVector(dv -> dv.dims(dims).index(true).similarity("cosine"))));
        return map;
    }

    private Map<String, Property> tablePropsMap(int dims) {
        Map<String, Property> map = new HashMap<>();
        map.put("chunk_uid", Property.of(p -> p.keyword(k -> k)));
        map.put("body", Property.of(p -> p.text(t -> t)));
        map.put("source_path", Property.of(p -> p.keyword(k -> k)));
        map.put("acl_tags", Property.of(p -> p.keyword(k -> k)));
        map.put("embedding", Property.of(p -> p.denseVector(dv -> dv.dims(dims).index(true).similarity("cosine"))));
        return map;
    }

    public void deleteIndicesIfExist() throws IOException {
        String chunks = props.getElasticsearch().getIndexChunks();
        String tables = props.getElasticsearch().getIndexTables();
        if (client.indices().exists(e -> e.index(chunks)).value()) {
            client.indices().delete(d -> d.index(chunks));
        }
        if (client.indices().exists(e -> e.index(tables)).value()) {
            client.indices().delete(d -> d.index(tables));
        }
    }

    public void indexChunkDocument(Map<String, Object> doc) throws IOException {
        String id = doc.get("chunk_uid").toString();
        client.index(i -> i.index(props.getElasticsearch().getIndexChunks()).id(id).document(doc));
    }

    public void indexTableDocument(Map<String, Object> doc) throws IOException {
        String id = doc.get("chunk_uid").toString();
        client.index(i -> i.index(props.getElasticsearch().getIndexTables()).id(id).document(doc));
    }

    public List<ScoredUid> searchKnnChunks(List<Float> vector, int k) throws IOException {
        if (!available) {
            return List.of();
        }
        int numCand = Math.max(k * 4, 50);
        SearchResponse<JsonNode> resp = client.search(s -> s
                        .index(props.getElasticsearch().getIndexChunks())
                        .size(k)
                        .knn(kn -> kn
                                .field("embedding")
                                .queryVector(vector)
                                .k(k)
                                .numCandidates(numCand)),
                JsonNode.class);
        return hitsToScored(resp, "knn_chunks");
    }

    public List<ScoredUid> searchBm25Chunks(String query, int k) throws IOException {
        if (!available) {
            return List.of();
        }
        Query q = Query.of(qb -> qb.multiMatch(m -> m
                .query(query)
                .fields("body", "keyword_hints^0.5", "heading_path")));
        SearchResponse<JsonNode> resp = client.search(s -> s
                        .index(props.getElasticsearch().getIndexChunks())
                        .size(k)
                        .query(q),
                JsonNode.class);
        return hitsToScored(resp, "bm25_chunks");
    }

    public List<ScoredUid> searchBm25Tables(String query, int k) throws IOException {
        if (!available) {
            return List.of();
        }
        Query q = Query.of(qb -> qb.multiMatch(m -> m.query(query).fields("body")));
        SearchResponse<JsonNode> resp = client.search(s -> s
                        .index(props.getElasticsearch().getIndexTables())
                        .size(k)
                        .query(q),
                JsonNode.class);
        return hitsToScored(resp, "bm25_tables");
    }

    private List<ScoredUid> hitsToScored(SearchResponse<JsonNode> resp, String channel) {
        List<ScoredUid> out = new ArrayList<>();
        int rank = 1;
        for (Hit<JsonNode> hit : resp.hits().hits()) {
            JsonNode src = hit.source();
            if (src != null && src.has("chunk_uid")) {
                double score = hit.score() != null ? hit.score() : 0.0;
                out.add(new ScoredUid(src.get("chunk_uid").asText(), score, rank++, channel));
            }
        }
        return out;
    }

    public record ScoredUid(String chunkUid, double rawScore, int rank, String channel) {}
}
