package com.ragdemo.retrieval;

import com.ragdemo.es.ElasticsearchRagService.ScoredUid;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reciprocal Rank Fusion：对多路有序结果按秩倒数加权求和；权重对应向量路、正文 BM25、表格 BM25。
 */
public final class RrfFusion {

    private RrfFusion() {}

    public static List<String> fuse(
            List<ScoredUid> vec,
            List<ScoredUid> bm25Chunks,
            List<ScoredUid> bm25Tables,
            int k,
            double wVec,
            double wChunks,
            double wTables
    ) {
        Map<String, Double> scores = new HashMap<>();
        accumulate(vec, scores, k, wVec);
        accumulate(bm25Chunks, scores, k, wChunks);
        accumulate(bm25Tables, scores, k, wTables);
        List<Map.Entry<String, Double>> entries = new ArrayList<>(scores.entrySet());
        entries.sort(Comparator.comparingDouble((Map.Entry<String, Double> e) -> e.getValue()).reversed());
        return entries.stream().map(Map.Entry::getKey).toList();
    }

    private static void accumulate(List<ScoredUid> list, Map<String, Double> scores, int k, double weight) {
        for (ScoredUid su : list) {
            double add = weight / (k + su.rank());
            scores.merge(su.chunkUid(), add, Double::sum);
        }
    }

    public static List<String> fuseRankedLists(List<List<String>> rankedLists, int k) {
        Map<String, Double> scores = new HashMap<>();
        for (List<String> list : rankedLists) {
            int rank = 1;
            for (String uid : list) {
                scores.merge(uid, 1.0 / (k + rank), Double::sum);
                rank++;
            }
        }
        List<Map.Entry<String, Double>> entries = new ArrayList<>(scores.entrySet());
        entries.sort(Comparator.comparingDouble((Map.Entry<String, Double> e) -> e.getValue()).reversed());
        return entries.stream().map(Map.Entry::getKey).toList();
    }
}
