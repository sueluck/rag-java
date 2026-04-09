package com.ragdemo.storage;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * 多轮会话：{@code conversations} / {@code messages}；历史消息在 {@link com.ragdemo.pipeline.RagPipeline} 中拼装进 Chat 请求。
 */
@Repository
public class ConversationRepository {

    private final JdbcTemplate jdbc;

    public ConversationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String ensureConversation(String conversationId) {
        if (conversationId != null && !conversationId.isBlank()) {
            Integer c = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM conversations WHERE id = ?",
                    Integer.class,
                    conversationId
            );
            if (c != null && c > 0) {
                return conversationId;
            }
        }
        String id = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO conversations (id, created_at) VALUES (?, ?)", id, Instant.now().toString());
        return id;
    }

    public void appendMessage(String conversationId, String role, String content) {
        jdbc.update(
                "INSERT INTO messages (conversation_id, role, content, created_at) VALUES (?,?,?,?)",
                conversationId, role, content, Instant.now().toString()
        );
    }

    public List<MessageRow> recentMessages(String conversationId, int limit) {
        List<MessageRow> rows = new ArrayList<>(jdbc.query(
                """
                SELECT role, content FROM messages
                WHERE conversation_id = ?
                ORDER BY id DESC
                LIMIT ?
                """,
                (rs, i) -> new MessageRow(rs.getString("role"), rs.getString("content")),
                conversationId,
                limit
        ));
        Collections.reverse(rows);
        return rows;
    }

    public record MessageRow(String role, String content) {}
}
