# rag-demo-java

基于 `D:\workspace\rag-demo` 中 Python 基线需求文档（`README.md`、`项目简介.md`、`RULES.md`、`常见问题.md`）实现的企业级 RAG 知识库 **Java 版**：多格式文档解析与语义切块、**Elasticsearch 混合检索**（稠密向量 kNN + BM25）、**RRF 多路融合**、OpenAI 兼容的 **Embedding / Chat** 调用、**SQLite** 持久化块文本与会话历史；支持 **ACL 过滤**、**拒答门控**、`retrieval_audit` 审计字段及 **403 `knowledge_access_denied`**（与 Python 版 `/chat` 语义对齐）。

详细架构、模块对照与扩展说明见 [项目资料.md](项目资料.md)。

## 技术栈

| 组件 | 说明 |
| --- | --- |
| Java 17、Spring Boot 3.2 | Web、校验、JDBC |
| SQLite | `chunks` / `faiss_map` / `conversations` / `messages`（块正文为权威来源） |
| Elasticsearch 8.x | 索引 `rag_chunks`、`rag_tables`：BM25 + `dense_vector` kNN |
| PDFBox、POI、Jsoup | PDF / Office / HTML 解析 |
| OpenAI 兼容 HTTP | `embeddings` 与 `chat/completions`（可对接网关、GLM、本地推理服务等） |

### 与 Python 版的主要差异

- **向量索引**：Python 使用本地 **FAISS 文件**；Java 版将向量写入 **Elasticsearch `dense_vector`**，便于与 BM25 同集群运维，无需 JNI 绑定 FAISS。
- **Cross-Encoder 重排**：Python 默认 Qwen3 系重排模型；Java 版当前在检索链路中按 **RRF 顺序截断 Top-K** 近似「精排后入模」（可后续接入独立重排 HTTP 服务或 ONNX）。
- **PDF 表格 / OCR / 图片**：Java 版为 **文本抽取基线**（PDFBox 字层、Excel 表作为文本块）；复杂版式可外接与 Python 相同的预处理服务后再入库。

## 环境要求

- JDK **17+**
- Maven **3.9+**
- Elasticsearch **8.x**（默认 `http://localhost:9200`）
- 可用的 **Embedding** 与 **Chat** 端点（密钥建议仅通过环境变量注入）

## 快速开始

```bash
cd d:\workspace\rag-demo-java
mvn -q spring-boot:run
```

默认端口 **8080**。健康检查：`GET http://127.0.0.1:8080/health`（返回 `elasticsearch` 是否可用）。

### 配置说明

主配置见 `src/main/resources/application.yml`，可通过环境变量覆盖（与 Python 版命名尽量一致）：

| 环境变量 | 含义 |
| --- | --- |
| `OPENAI_API_KEY` | Embedding / LLM 共用密钥（若网关要求可拆分为自定义配置项） |
| `OPENAI_BASE_URL` | 兼容 OpenAI 的 API 根路径 |
| `OPENAI_MODEL` | 对话模型名 |
| `EMBEDDING_MODEL` | 嵌入模型名 |
| `EMBEDDING_DIMS` | 向量维度；**必须与模型一致**（如 bge-m3 为 `1024`）；设为 `0` 跳过维度校验 |
| `ES_URL` | Elasticsearch 地址 |
| `QUERY_EXPANSION_SYNONYMS_JSON` | 同义词扩展 JSON（见 `application.yml` 中 `rag.query-expansion`） |
| `REFUSE_ANSWER_WITHOUT_EVIDENCE` | 无检索证据时是否拒答 |
| `ANSWER_MIN_RERANK_SCORE` | 可选：Top1 分数低于阈值则拒答（与当前打分实现绑定，需自行标定） |
| `PII_MASK_ON_INGEST` | 入库前是否做轻量 PII 占位符替换 |

**项目根路径**：`rag.project-root` 默认 `${user.dir}`。SQLite 库文件为 **`{project-root}/rag_demo.db`**，与进程启动目录解耦；请在项目根目录启动或显式设置 `rag.project-root`。

### 入库

待入库路径支持**单文件**或**目录递归**（扩展名：`txt`、`md`、`html`、`pdf`、`docx`、`xlsx`/`xls`）。单文件超过 `rag.max-ingest-file-bytes`（默认 50MiB）会跳过。

**Windows**：JSON 中路径请使用 `D:\\docs` 或 `D:/docs`，避免 `D:file.txt` 这类歧义写法。

```bash
curl -s -X POST http://127.0.0.1:8080/ingest ^
  -H "Content-Type: application/json" ^
  -d "{\"input\":\"D:/workspace/rag-demo-java/data\",\"rebuild\":true}"
```

`rebuild=true` 会清空 SQLite 中块数据并删除 ES 索引后重建（请谨慎在生产使用）。

### 检索与对话

```bash
curl -s -X POST http://127.0.0.1:8080/retrieve -H "Content-Type: application/json" ^
  -d "{\"query\":\"你的问题\",\"rerank\":false}"

curl -s -X POST http://127.0.0.1:8080/chat -H "Content-Type: application/json" ^
  -d "{\"query\":\"你的问题\",\"conversation_id\":null,\"user_acl_tags\":null}"
```

- `user_acl_tags`：`null` 表示不按 ACL 过滤；`[]` 表示仅「公共」块（未打标）；非空列表表示公共块或标签有交集的块。
- 当传入 `user_acl_tags`（含空数组）且**无 ACL 过滤时仍有命中、过滤后为空**时，`/chat` 返回 **HTTP 403**，`detail.error` 为 `knowledge_access_denied`。

## HTTP 接口一览

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/health` | 健康检查；含 ES 是否可用 |
| POST | `/ingest` | 入库：`input`、`rebuild`、`aclTags`、`sourceVersion` |
| POST | `/retrieve` | 混合检索：`query`、`userAclTags`、`rerank` |
| POST | `/chat` | 多轮对话 + `retrieval_audit` |

## 构建

```bash
mvn -q -DskipTests package
java -jar target/rag-demo-java-1.0.0-SNAPSHOT.jar
```

## 许可与声明

示例工程用于演示企业 RAG 流水线；生产环境请自行补充鉴权、限流、密钥托管、ES 安全与审计策略。
