package com.ragdemo.web;

import com.ragdemo.es.ElasticsearchRagService;
import com.ragdemo.ingest.IngestService;
import com.ragdemo.pipeline.RagPipeline;
import com.ragdemo.retrieval.RetrievalService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * HTTP API：{@code /health}、{@code /ingest}、{@code /retrieve}、{@code /chat}，与 Python FastAPI 路由语义对齐。
 */
@RestController
public class RagController {

    private final IngestService ingestService;
    private final RetrievalService retrievalService;
    private final RagPipeline ragPipeline;
    private final ElasticsearchRagService es;

    public RagController(IngestService ingestService, RetrievalService retrievalService, RagPipeline ragPipeline, ElasticsearchRagService es) {
        this.ingestService = ingestService;
        this.retrievalService = retrievalService;
        this.ragPipeline = ragPipeline;
        this.es = es;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        boolean ok = es.ping();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", ok ? "ok" : "degraded");
        m.put("elasticsearch", ok);
        return m;
    }

    @PostMapping("/ingest")
    public Map<String, Object> ingest(@Valid @RequestBody IngestRequest req) throws Exception {
        int n = ingestService.ingestPath(req.input(), req.rebuild() != null && req.rebuild(), req.aclTags(), req.sourceVersion());
        return Map.of("indexed_chunks", n, "input", req.input());
    }

    @PostMapping("/retrieve")
    public Map<String, Object> retrieve(@Valid @RequestBody RetrieveRequest req) throws Exception {
        var hits = retrievalService.retrieve(req.query(), req.userAclTags(), req.rerank() != null && req.rerank(), true);
        return Map.of("hits", hits.stream().map(this::hitToMap).toList());
    }

    private Map<String, Object> hitToMap(com.ragdemo.domain.RetrievalHit h) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("chunk_uid", h.getChunkUid());
        m.put("body", h.getBody());
        m.put("source_path", h.getSourcePath());
        m.put("score", h.getScore());
        m.put("meta", h.getMeta());
        return m;
    }

    @PostMapping("/chat")
    public ResponseEntity<Map<String, Object>> chat(@Valid @RequestBody ChatRequest req) throws Exception {
        var result = ragPipeline.chat(req.query(), req.conversationId(), req.userAclTags());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("answer", result.answer());
        body.put("conversation_id", result.conversationId());
        body.put("contexts", result.contexts());
        body.put("retrieval_audit", result.retrievalAudit());
        return ResponseEntity.ok(body);
    }

    public record IngestRequest(
            @NotBlank String input,
            Boolean rebuild,
            List<String> aclTags,
            String sourceVersion
    ) {}

    public record RetrieveRequest(
            @NotBlank String query,
            List<String> userAclTags,
            Boolean rerank
    ) {}

    public record ChatRequest(
            @NotBlank String query,
            String conversationId,
            List<String> userAclTags
    ) {}
}
