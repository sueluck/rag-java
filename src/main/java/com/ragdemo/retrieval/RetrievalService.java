package com.ragdemo.retrieval;

import com.ragdemo.config.RagProperties;
import com.ragdemo.domain.ChunkMeta;
import com.ragdemo.domain.RetrievalHit;
import com.ragdemo.es.ElasticsearchRagService;
import com.ragdemo.es.ElasticsearchRagService.ScoredUid;
import com.ragdemo.llm.EmbeddingClient;
import com.ragdemo.storage.ChunkRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 混合检索编排：嵌入查询 → ES kNN + 两路 BM25 → RRF →（可选截断）→ 按 SQLite 元数据做 ACL 过滤。
 */
@Service
public class RetrievalService {

    private final RagProperties props;
    private final ElasticsearchRagService es;
    private final EmbeddingClient embeddingClient;
    private final ChunkRepository chunks;
    private final QueryExpansionService queryExpansion;

    public RetrievalService(
            RagProperties props,
            ElasticsearchRagService es,
            EmbeddingClient embeddingClient,
            ChunkRepository chunks,
            QueryExpansionService queryExpansion
    ) {
        this.props = props;
        this.es = es;
        this.embeddingClient = embeddingClient;
        this.chunks = chunks;
        this.queryExpansion = queryExpansion;
    }

    public List<RetrievalHit> retrieve(String query, List<String> userAclTags, boolean rerank, boolean expandQueries) throws Exception {
        List<String> qs = expandQueries ? queryExpansion.buildQueries(query) : List.of(query);
        List<String> uids = fusedRankedUidsForQueries(qs);
        return materialize(uids, userAclTags, rerank);
    }

    public List<RetrievalHit> retrieveUnfiltered(String query, boolean rerank, boolean expandQueries) throws Exception {
        List<String> qs = expandQueries ? queryExpansion.buildQueries(query) : List.of(query);
        List<String> uids = fusedRankedUidsForQueries(qs);
        return materialize(uids, null, rerank);
    }

    public List<String> fusedRankedUidsForQueries(List<String> queries) throws Exception {
        if (queries.size() == 1) {
            return fusedRankedUidsSingle(queries.get(0));
        }
        List<List<String>> lists = new ArrayList<>();
        for (String q : queries) {
            lists.add(fusedRankedUidsSingle(q));
        }
        return RrfFusion.fuseRankedLists(lists, props.getRetrieval().getRrfFusionK());
    }

    private List<String> fusedRankedUidsSingle(String query) throws Exception {
        List<Float> vec = embeddingClient.embed(query);
        var r = props.getRetrieval();
        String w = r.getRrfWeights();
        double wv = 1, wc = 1, wt = 1;
        if (w != null) {
            String[] parts = w.split(",");
            if (parts.length >= 1) {
                wv = Double.parseDouble(parts[0].trim());
            }
            if (parts.length >= 2) {
                wc = Double.parseDouble(parts[1].trim());
            }
            if (parts.length >= 3) {
                wt = Double.parseDouble(parts[2].trim());
            }
        }
        List<ScoredUid> knn = es.isAvailable() ? es.searchKnnChunks(vec, r.getTopKVec()) : List.of();
        List<ScoredUid> b1 = es.isAvailable() ? es.searchBm25Chunks(query, r.getTopKBm25Chunks()) : List.of();
        List<ScoredUid> b2 = es.isAvailable() ? es.searchBm25Tables(query, r.getTopKBm25Tables()) : List.of();
        return RrfFusion.fuse(knn, b1, b2, r.getRrfFusionK(), wv, wc, wt);
    }

    private List<RetrievalHit> materialize(List<String> uids, List<String> userAclTags, boolean rerank) {
        int cap = props.getRetrieval().getRerankMaxCandidates();
        List<String> slice = uids.size() > cap ? uids.subList(0, cap) : uids;
        List<ChunkRepository.ChunkRow> rows = chunks.findByUids(slice);
        Map<String, ChunkRepository.ChunkRow> byUid = new HashMap<>();
        for (ChunkRepository.ChunkRow row : rows) {
            byUid.put(row.chunkUid(), row);
        }
        List<RetrievalHit> hits = new ArrayList<>();
        double rankScore = 1.0;
        for (String uid : slice) {
            ChunkRepository.ChunkRow row = byUid.get(uid);
            if (row == null) {
                continue;
            }
            ChunkMeta meta = chunks.parseMeta(row.metaJson());
            if (!AclFilter.allows(meta, userAclTags)) {
                continue;
            }
            Map<String, Object> debug = new HashMap<>();
            debug.put("rrf_order", hits.size());
            hits.add(new RetrievalHit(uid, row.body(), row.sourcePath(), meta, rankScore, debug));
            rankScore *= 0.99;
        }
        if (rerank) {
            int top = props.getRetrieval().getTopKRerank();
            if (hits.size() > top) {
                return new ArrayList<>(hits.subList(0, top));
            }
        }
        return hits;
    }
}
