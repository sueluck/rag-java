package com.ragdemo.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 全局 RAG 配置，对应 {@code rag.*} 与部分环境变量；与 Python {@code rag_demo/settings.py} 语义对齐。
 * <p>新增字段时请在 {@code application.yml} 中补充键名，并在字段旁用中文注释标明含义、单位及 env 覆盖名。</p>
 */
@ConfigurationProperties(prefix = "rag")
public class RagProperties {

    private String projectRoot = System.getProperty("user.dir");
    private String sqliteFilename = "rag_demo.db";
    private String dataDir = "data";
    private long maxIngestFileBytes = 50L * 1024 * 1024;

    private final Elasticsearch elasticsearch = new Elasticsearch();
    private final Embedding embedding = new Embedding();
    private final Llm llm = new Llm();
    private final Chunk chunk = new Chunk();
    private final Retrieval retrieval = new Retrieval();
    private final QueryExpansion queryExpansion = new QueryExpansion();
    private final Behavior behavior = new Behavior();

    public String getProjectRoot() {
        return projectRoot;
    }

    public void setProjectRoot(String projectRoot) {
        this.projectRoot = projectRoot;
    }

    public String getSqliteFilename() {
        return sqliteFilename;
    }

    public void setSqliteFilename(String sqliteFilename) {
        this.sqliteFilename = sqliteFilename;
    }

    public String getDataDir() {
        return dataDir;
    }

    public void setDataDir(String dataDir) {
        this.dataDir = dataDir;
    }

    public long getMaxIngestFileBytes() {
        return maxIngestFileBytes;
    }

    public void setMaxIngestFileBytes(long maxIngestFileBytes) {
        this.maxIngestFileBytes = maxIngestFileBytes;
    }

    public Elasticsearch getElasticsearch() {
        return elasticsearch;
    }

    public Embedding getEmbedding() {
        return embedding;
    }

    public Llm getLlm() {
        return llm;
    }

    public Chunk getChunk() {
        return chunk;
    }

    public Retrieval getRetrieval() {
        return retrieval;
    }

    public QueryExpansion getQueryExpansion() {
        return queryExpansion;
    }

    public Behavior getBehavior() {
        return behavior;
    }

    /** Elasticsearch 连接与索引名；向量存在 {@code dense_vector} 字段，等价替代 Python 版 FAISS 文件。 */
    public static class Elasticsearch {
        private String url = "http://localhost:9200";
        private String indexChunks = "rag_chunks";
        private String indexTables = "rag_tables";
        /** 预留：当前实现主要在 {@code ElasticsearchRagService#ping} 中标记可用性，未完整实现「仅 SQLite」检索降级。 */
        private boolean skipOnFailure = false;

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public String getIndexChunks() {
            return indexChunks;
        }

        public void setIndexChunks(String indexChunks) {
            this.indexChunks = indexChunks;
        }

        public String getIndexTables() {
            return indexTables;
        }

        public void setIndexTables(String indexTables) {
            this.indexTables = indexTables;
        }

        public boolean isSkipOnFailure() {
            return skipOnFailure;
        }

        public void setSkipOnFailure(boolean skipOnFailure) {
            this.skipOnFailure = skipOnFailure;
        }
    }

    /** 嵌入模型 HTTP 客户端配置；{@code dimensions} 须与模型输出维数一致，否则 kNN 映射会失败。 */
    public static class Embedding {
        private String baseUrl = "https://api.openai.com/v1";
        private String apiKey = "";
        private String model = "text-embedding-3-small";
        private int dimensions = 1536;
        private String path = "/embeddings";

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public int getDimensions() {
            return dimensions;
        }

        public void setDimensions(int dimensions) {
            this.dimensions = dimensions;
        }

        public String getPath() {
            return path;
        }

        public void setPath(String path) {
            this.path = path;
        }
    }

    /** 对话补全（OpenAI 兼容 {@code /chat/completions}）。 */
    public static class Llm {
        private String baseUrl = "https://api.openai.com/v1";
        private String apiKey = "";
        private String model = "gpt-4o-mini";
        private String path = "/chat/completions";

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public String getPath() {
            return path;
        }

        public void setPath(String path) {
            this.path = path;
        }
    }

    /** 切块：最大字符数与重叠，对应 Python {@code CHUNK_SIZE_CHARS} / {@code CHUNK_OVERLAP_CHARS}。 */
    public static class Chunk {
        private int sizeChars = 512;
        private int overlapChars = 102;
        private String extraSplitMarkers = "";

        public int getSizeChars() {
            return sizeChars;
        }

        public void setSizeChars(int sizeChars) {
            this.sizeChars = sizeChars;
        }

        public int getOverlapChars() {
            return overlapChars;
        }

        public void setOverlapChars(int overlapChars) {
            this.overlapChars = overlapChars;
        }

        public String getExtraSplitMarkers() {
            return extraSplitMarkers;
        }

        public void setExtraSplitMarkers(String extraSplitMarkers) {
            this.extraSplitMarkers = extraSplitMarkers;
        }
    }

    /** 检索各阶段 Top-K、RRF 参数与上下文截断上限。 */
    public static class Retrieval {
        private int topKVec = 20;
        private int topKBm25Chunks = 20;
        private int topKBm25Tables = 10;
        private int topKRerank = 5;
        private int rerankMaxCandidates = 30;
        private int rrfFusionK = 60;
        /** 向量路、chunks BM25、tables BM25 */
        private String rrfWeights = "1.0,1.0,1.0";
        private int contextMaxChars = 12000;
        private int rerankPassageMaxChars = 512;
        private int multiQueryMax = 4;

        public int getTopKVec() {
            return topKVec;
        }

        public void setTopKVec(int topKVec) {
            this.topKVec = topKVec;
        }

        public int getTopKBm25Chunks() {
            return topKBm25Chunks;
        }

        public void setTopKBm25Chunks(int topKBm25Chunks) {
            this.topKBm25Chunks = topKBm25Chunks;
        }

        public int getTopKBm25Tables() {
            return topKBm25Tables;
        }

        public void setTopKBm25Tables(int topKBm25Tables) {
            this.topKBm25Tables = topKBm25Tables;
        }

        public int getTopKRerank() {
            return topKRerank;
        }

        public void setTopKRerank(int topKRerank) {
            this.topKRerank = topKRerank;
        }

        public int getRerankMaxCandidates() {
            return rerankMaxCandidates;
        }

        public void setRerankMaxCandidates(int rerankMaxCandidates) {
            this.rerankMaxCandidates = rerankMaxCandidates;
        }

        public int getRrfFusionK() {
            return rrfFusionK;
        }

        public void setRrfFusionK(int rrfFusionK) {
            this.rrfFusionK = rrfFusionK;
        }

        public String getRrfWeights() {
            return rrfWeights;
        }

        public void setRrfWeights(String rrfWeights) {
            this.rrfWeights = rrfWeights;
        }

        public int getContextMaxChars() {
            return contextMaxChars;
        }

        public void setContextMaxChars(int contextMaxChars) {
            this.contextMaxChars = contextMaxChars;
        }

        public int getRerankPassageMaxChars() {
            return rerankPassageMaxChars;
        }

        public void setRerankPassageMaxChars(int rerankPassageMaxChars) {
            this.rerankPassageMaxChars = rerankPassageMaxChars;
        }

        public int getMultiQueryMax() {
            return multiQueryMax;
        }

        public void setMultiQueryMax(int multiQueryMax) {
            this.multiQueryMax = multiQueryMax;
        }
    }

    /** 同义词 JSON 字符串，见 README 中 {@code QUERY_EXPANSION_SYNONYMS_JSON}。 */
    public static class QueryExpansion {
        private String synonymsJson = "";

        public String getSynonymsJson() {
            return synonymsJson;
        }

        public void setSynonymsJson(String synonymsJson) {
            this.synonymsJson = synonymsJson;
        }
    }

    /** 拒答、PII、检索侧 LLM 改写等行为开关。 */
    public static class Behavior {
        private boolean refuseWithoutEvidence = true;
        private Double answerMinRerankScore;
        private boolean piiMaskOnIngest = false;
        private boolean queryLlmRewrite = false;

        public boolean isRefuseWithoutEvidence() {
            return refuseWithoutEvidence;
        }

        public void setRefuseWithoutEvidence(boolean refuseWithoutEvidence) {
            this.refuseWithoutEvidence = refuseWithoutEvidence;
        }

        public Double getAnswerMinRerankScore() {
            return answerMinRerankScore;
        }

        public void setAnswerMinRerankScore(Double answerMinRerankScore) {
            this.answerMinRerankScore = answerMinRerankScore;
        }

        public boolean isPiiMaskOnIngest() {
            return piiMaskOnIngest;
        }

        public void setPiiMaskOnIngest(boolean piiMaskOnIngest) {
            this.piiMaskOnIngest = piiMaskOnIngest;
        }

        public boolean isQueryLlmRewrite() {
            return queryLlmRewrite;
        }

        public void setQueryLlmRewrite(boolean queryLlmRewrite) {
            this.queryLlmRewrite = queryLlmRewrite;
        }
    }
}
