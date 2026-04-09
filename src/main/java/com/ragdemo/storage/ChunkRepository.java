package com.ragdemo.storage;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ragdemo.domain.ChunkMeta;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * SQLite {@code chunks} / {@code faiss_map} 访问层：块正文权威存储；与 ES 文档通过 {@code chunk_uid} 关联。
 */
@Repository
public class ChunkRepository {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public ChunkRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    private final RowMapper<ChunkRow> rowMapper = (rs, i) -> new ChunkRow(
            rs.getString("chunk_uid"),
            rs.getString("source_path"),
            rs.getString("body"),
            rs.getString("meta_json")
    );

    public void upsert(String chunkUid, String sourcePath, String body, ChunkMeta meta) {
        String metaJson;
        try {
            metaJson = objectMapper.writeValueAsString(meta);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        String now = Instant.now().toString();
        jdbc.update(
                """
                INSERT INTO chunks (chunk_uid, source_path, body, meta_json, created_at)
                VALUES (?,?,?,?,?)
                ON CONFLICT(chunk_uid) DO UPDATE SET
                  source_path = excluded.source_path,
                  body = excluded.body,
                  meta_json = excluded.meta_json,
                  created_at = excluded.created_at
                """,
                chunkUid, sourcePath, body, metaJson, now
        );
        jdbc.update("INSERT OR IGNORE INTO faiss_map (chunk_uid) VALUES (?)", chunkUid);
    }

    public Optional<ChunkRow> findByUid(String uid) {
        List<ChunkRow> list = jdbc.query("SELECT * FROM chunks WHERE chunk_uid = ?", rowMapper, uid);
        return list.stream().findFirst();
    }

    public List<ChunkRow> findByUids(List<String> uids) {
        if (uids.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(",", uids.stream().map(u -> "?").toList());
        return jdbc.query("SELECT * FROM chunks WHERE chunk_uid IN (" + placeholders + ")", rowMapper, uids.toArray());
    }

    public void clearAll() {
        jdbc.update("DELETE FROM faiss_map");
        jdbc.update("DELETE FROM chunks");
    }

    public record ChunkRow(String chunkUid, String sourcePath, String body, String metaJson) {}

    public ChunkMeta parseMeta(String metaJson) {
        try {
            return objectMapper.readValue(metaJson, ChunkMeta.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
