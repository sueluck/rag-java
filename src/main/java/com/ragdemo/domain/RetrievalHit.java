package com.ragdemo.domain;

import java.util.Map;

/**
 * 单次检索命中：正文以 SQLite 为准加载，{@code score} 用于拒答阈值与审计（当前为 RRF 序导出分，非 Cross-Encoder）。
 */
public class RetrievalHit {
    private final String chunkUid;
    private final String body;
    private final String sourcePath;
    private final ChunkMeta meta;
    private double score;
    private final Map<String, Object> debug;

    public RetrievalHit(String chunkUid, String body, String sourcePath, ChunkMeta meta, double score, Map<String, Object> debug) {
        this.chunkUid = chunkUid;
        this.body = body;
        this.sourcePath = sourcePath;
        this.meta = meta;
        this.score = score;
        this.debug = debug;
    }

    public String getChunkUid() {
        return chunkUid;
    }

    public String getBody() {
        return body;
    }

    public String getSourcePath() {
        return sourcePath;
    }

    public ChunkMeta getMeta() {
        return meta;
    }

    public double getScore() {
        return score;
    }

    public void setScore(double score) {
        this.score = score;
    }

    public Map<String, Object> getDebug() {
        return debug;
    }
}
