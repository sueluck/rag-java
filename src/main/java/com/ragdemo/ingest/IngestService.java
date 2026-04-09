package com.ragdemo.ingest;

import com.ragdemo.config.RagProperties;
import com.ragdemo.domain.ChunkMeta;
import com.ragdemo.es.ElasticsearchRagService;
import com.ragdemo.llm.EmbeddingClient;
import com.ragdemo.storage.ChunkRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 入库编排：遍历路径 → 解析 →（可选 PII）→ 切块 → 嵌入 → 写 SQLite + ES。
 * <p>{@code rebuild=true} 时清空本地块表并删除 ES 索引，用于全量重建；生产慎用。</p>
 */
@Service
public class IngestService {

    private static final Logger log = LoggerFactory.getLogger(IngestService.class);

    private final RagProperties props;
    private final MultiFormatDocumentLoader loader;
    private final SemanticChunker chunker;
    private final ChunkRepository chunkRepository;
    private final EmbeddingClient embeddingClient;
    private final ElasticsearchRagService es;

    public IngestService(
            RagProperties props,
            MultiFormatDocumentLoader loader,
            SemanticChunker chunker,
            ChunkRepository chunkRepository,
            EmbeddingClient embeddingClient,
            ElasticsearchRagService es
    ) {
        this.props = props;
        this.loader = loader;
        this.chunker = chunker;
        this.chunkRepository = chunkRepository;
        this.embeddingClient = embeddingClient;
        this.es = es;
    }

    public int ingestPath(String inputPath, boolean rebuild, List<String> aclTags, String sourceVersion) throws Exception {
        Path root = Path.of(inputPath).normalize().toAbsolutePath();
        if (rebuild) {
            chunkRepository.clearAll();
            if (es.ping()) {
                es.deleteIndicesIfExist();
            }
        }
        es.ping();
        if (es.isAvailable()) {
            es.ensureIndices(props.getEmbedding().getDimensions());
        }
        List<Path> files = collectFiles(root);
        int count = 0;
        for (Path file : files) {
            if (Files.size(file) > props.getMaxIngestFileBytes()) {
                log.warn("skip large file: {}", file);
                continue;
            }
            if (!loader.supports(file)) {
                continue;
            }
            count += ingestFile(file, aclTags, sourceVersion);
        }
        return count;
    }

    private List<Path> collectFiles(Path root) throws Exception {
        List<Path> out = new ArrayList<>();
        if (Files.isRegularFile(root)) {
            out.add(root);
            return out;
        }
        try (var stream = Files.walk(root)) {
            stream.filter(Files::isRegularFile).forEach(out::add);
        }
        return out;
    }

    private int ingestFile(Path file, List<String> aclTags, String sourceVersion) throws Exception {
        var parsed = loader.load(file);
        String mtime = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(Files.getLastModifiedTime(file).toMillis()));
        String basename = file.getFileName().toString();
        int n = 0;
        String ext = extension(file);
        if ("md".equals(ext) || "markdown".equals(ext)) {
            for (MarkdownSections.Section sec : MarkdownSections.split(parsed.mainText())) {
                for (String piece : chunker.chunkPlain(sec.body())) {
                    n += writeChunk(file, piece, sec.headingPath(), mtime, basename, sourceVersion, aclTags, "text");
                }
            }
        } else {
            for (String piece : chunker.chunkPlain(parsed.mainText())) {
                n += writeChunk(file, piece, null, mtime, basename, sourceVersion, aclTags, "text");
            }
        }
        int tIdx = 0;
        for (MultiFormatDocumentLoader.TableText tt : parsed.tables()) {
            String body = tt.markdownLikeRows();
            if (props.getBehavior().isPiiMaskOnIngest()) {
                body = PiiMasker.mask(body);
            }
            String heading = "table:" + basename + "#" + (tIdx++);
            n += writeChunk(file, body, heading, mtime, basename, sourceVersion, aclTags, "table");
        }
        return n;
    }

    private int writeChunk(
            Path file,
            String body,
            String headingPath,
            String mtime,
            String basename,
            String sourceVersion,
            List<String> aclTags,
            String chunkType
    ) throws Exception {
        String text = body;
        if (props.getBehavior().isPiiMaskOnIngest()) {
            text = PiiMasker.mask(text);
        }
        if (text.isBlank()) {
            return 0;
        }
        String uid = UUID.randomUUID().toString();
        ChunkMeta meta = new ChunkMeta();
        meta.setSourceBasename(basename);
        meta.setFileModifiedAt(mtime);
        meta.setSourceVersion(sourceVersion);
        meta.setHeadingPath(headingPath);
        meta.setAclTags(aclTags == null || aclTags.isEmpty() ? null : aclTags);
        meta.setKeywordHints(text.length() > 120 ? text.substring(0, 120) : text);
        meta.setChunkType(chunkType);
        String pathStr = file.toAbsolutePath().toString();
        chunkRepository.upsert(uid, pathStr, text, meta);
        List<Float> vec = embeddingClient.embed(text);
        if (es.isAvailable()) {
            var doc = new java.util.HashMap<String, Object>();
            doc.put("chunk_uid", uid);
            doc.put("body", text);
            doc.put("keyword_hints", meta.getKeywordHints());
            doc.put("source_path", pathStr);
            doc.put("heading_path", headingPath != null ? headingPath : "");
            doc.put("source_version", sourceVersion != null ? sourceVersion : "");
            doc.put("file_modified_at", mtime);
            doc.put("chunk_type", chunkType);
            doc.put("acl_tags", aclTags != null ? aclTags : List.of());
            doc.put("embedding", vec);
            if ("table".equals(chunkType)) {
                es.indexTableDocument(doc);
            } else {
                es.indexChunkDocument(doc);
            }
        }
        return 1;
    }

    private static String extension(Path path) {
        String n = path.getFileName().toString();
        int d = n.lastIndexOf('.');
        return d < 0 ? "" : n.substring(d + 1).toLowerCase();
    }
}
