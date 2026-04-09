package com.ragdemo.exception;

/**
 * ACL 越权：与 Python {@code KnowledgeAccessDenied} 一致，由 {@code GlobalExceptionHandler} 映射为 403，且不调用 LLM。
 */
public class KnowledgeAccessDeniedException extends RuntimeException {

    public KnowledgeAccessDeniedException() {
        super("knowledge_access_denied");
    }
}
