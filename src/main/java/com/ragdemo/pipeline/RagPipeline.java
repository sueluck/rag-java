package com.ragdemo.pipeline;

import com.ragdemo.config.RagProperties;
import com.ragdemo.domain.ChunkMeta;
import com.ragdemo.domain.RetrievalHit;
import com.ragdemo.exception.KnowledgeAccessDeniedException;
import com.ragdemo.llm.ChatCompletionClient;
import com.ragdemo.prompt.PromptGuard;
import com.ragdemo.retrieval.RetrievalService;
import com.ragdemo.storage.ConversationRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 对话主流程：ACL 越权探测 → 混合检索 → 拒答门控 → 拼装带抬头的上下文 → {@link PromptGuard} 封装 → LLM → 写会话 → {@code retrieval_audit}。
 */
@Service
public class RagPipeline {

    private static final String REFUSE_GENERIC = "抱歉，当前检索未找到足够依据，无法据此作答。";

    private final RagProperties props;
    private final RetrievalService retrievalService;
    private final ChatCompletionClient chatClient;
    private final ConversationRepository conversations;

    public RagPipeline(
            RagProperties props,
            RetrievalService retrievalService,
            ChatCompletionClient chatClient,
            ConversationRepository conversations
    ) {
        this.props = props;
        this.retrievalService = retrievalService;
        this.chatClient = chatClient;
        this.conversations = conversations;
    }

    public ChatResult chat(String userQuery, String conversationId, List<String> userAclTags) throws Exception {
        String retrievedAt = Instant.now().toString();
        Map<String, Object> audit = new LinkedHashMap<>();
        audit.put("retrieved_at", retrievedAt);
        audit.put("llm_invoked", false);
        audit.put("rerank_top_score", null);
        audit.put("refusal_reason", null);
        audit.put("evidence", List.of());
        audit.put("context_available", false);

        if (userQuery == null || userQuery.isBlank()) {
            audit.put("refusal_reason", "empty_user_query");
            return new ChatResult(REFUSE_GENERIC, conversationId, List.of(), audit);
        }

        boolean expand = true;
        // 先做一次「无 ACL 过滤」检索：用于判断是否存在「有命中但被权限挡掉」的越权场景（与 Python /chat 一致）
        List<RetrievalHit> unfiltered = retrievalService.retrieveUnfiltered(userQuery, true, expand);
        List<RetrievalHit> filtered = retrievalService.retrieve(userQuery, userAclTags, true, expand);

        if (userAclTags != null && filtered.isEmpty() && !unfiltered.isEmpty()) {
            throw new KnowledgeAccessDeniedException();
        }

        if (filtered.isEmpty()) {
            audit.put("refusal_reason", "no_retrieval_hits");
            if (props.getBehavior().isRefuseWithoutEvidence()) {
                return new ChatResult(REFUSE_GENERIC, conversationId, List.of(), audit);
            }
        }

        Double minScore = props.getBehavior().getAnswerMinRerankScore();
        if (minScore != null && !filtered.isEmpty() && filtered.get(0).getScore() < minScore) {
            audit.put("refusal_reason", "low_rerank_score");
            audit.put("rerank_top_score", filtered.get(0).getScore());
            if (props.getBehavior().isRefuseWithoutEvidence()) {
                return new ChatResult(REFUSE_GENERIC, conversationId, toContexts(filtered), audit);
            }
        }

        String context = formatContext(filtered);
        if (context.isBlank() && props.getBehavior().isRefuseWithoutEvidence()) {
            audit.put("refusal_reason", "empty_context_after_format");
            return new ChatResult(REFUSE_GENERIC, conversationId, toContexts(filtered), audit);
        }

        audit.put("context_available", !context.isBlank());
        audit.put("evidence", evidenceList(filtered));
        if (!filtered.isEmpty()) {
            audit.put("rerank_top_score", filtered.get(0).getScore());
        }

        String conv = conversations.ensureConversation(conversationId);
        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", PromptGuard.systemPrompt()));
        for (ConversationRepository.MessageRow m : conversations.recentMessages(conv, 10)) {
            messages.add(Map.of("role", m.role(), "content", m.content()));
        }
        String userMsg = PromptGuard.wrapRetrievalContext(context) + "\n\n" + PromptGuard.wrapUserQuestion(userQuery);
        messages.add(Map.of("role", "user", "content", userMsg));

        audit.put("llm_invoked", true);
        String answer = chatClient.complete(messages);
        conversations.appendMessage(conv, "user", userQuery);
        conversations.appendMessage(conv, "assistant", answer);
        return new ChatResult(answer, conv, toContexts(filtered), audit);
    }

    private static List<Map<String, Object>> evidenceList(List<RetrievalHit> hits) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (RetrievalHit h : hits) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("chunk_uid", h.getChunkUid());
            e.put("source_path", h.getSourcePath());
            ChunkMeta m = h.getMeta();
            if (m.getSourceVersion() != null) {
                e.put("version", m.getSourceVersion());
            }
            if (m.getFileModifiedAt() != null) {
                e.put("mtime", m.getFileModifiedAt());
            }
            if (m.getHeadingPath() != null) {
                e.put("heading", m.getHeadingPath());
            }
            list.add(e);
        }
        return list;
    }

    private String formatContext(List<RetrievalHit> hits) {
        int max = props.getRetrieval().getContextMaxChars();
        int perPass = props.getRetrieval().getRerankPassageMaxChars();
        StringBuilder sb = new StringBuilder();
        for (RetrievalHit h : hits) {
            String body = h.getBody();
            if (body.length() > perPass) {
                body = body.substring(0, perPass);
            }
            ChunkMeta m = h.getMeta();
            StringBuilder line = new StringBuilder();
            line.append("[chunk_uid=").append(h.getChunkUid()).append("]");
            line.append(" path=").append(h.getSourcePath());
            if (m.getHeadingPath() != null) {
                line.append(" heading=").append(m.getHeadingPath());
            }
            if (m.getSourceVersion() != null) {
                line.append(" version=").append(m.getSourceVersion());
            }
            line.append("\n").append(body).append("\n\n");
            if (sb.length() + line.length() > max) {
                break;
            }
            sb.append(line);
        }
        return sb.toString().trim();
    }

    private static List<Map<String, Object>> toContexts(List<RetrievalHit> hits) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (RetrievalHit h : hits) {
            Map<String, Object> m = new HashMap<>();
            m.put("chunk_uid", h.getChunkUid());
            m.put("body", h.getBody());
            m.put("source_path", h.getSourcePath());
            m.put("meta", h.getMeta());
            out.add(m);
        }
        return out;
    }

    public record ChatResult(String answer, String conversationId, List<Map<String, Object>> contexts, Map<String, Object> retrievalAudit) {}
}
