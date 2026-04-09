package com.ragdemo.web;

import com.ragdemo.exception.KnowledgeAccessDeniedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/**
 * 将 {@link com.ragdemo.exception.KnowledgeAccessDeniedException} 映射为 403 {@code knowledge_access_denied}；其它异常返回 500。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(KnowledgeAccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> accessDenied(KnowledgeAccessDeniedException ex) {
        log.warn("knowledge_access_denied");
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                "detail", Map.of("error", "knowledge_access_denied")
        ));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> generic(Exception ex) {
        log.error("unhandled", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of(
                "detail", ex.getMessage() != null ? ex.getMessage() : "error"
        ));
    }
}
