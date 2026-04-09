package com.ragdemo.ingest;

import com.ragdemo.config.RagProperties;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 语义组块：先按段落、句末标点拆成较小单元，再合并为不超过 {@code rag.chunk.size-chars} 的块，并在块边界保留重叠。
 * <p>与 Python {@code semantic_chunks_for_rag} 策略同类，实现为简化版。</p>
 */
public class SemanticChunker {

    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[。！？\\.\\!\\?])\\s*");

    private final RagProperties props;

    public SemanticChunker(RagProperties props) {
        this.props = props;
    }

    public List<String> chunkPlain(String text) {
        int max = props.getChunk().getSizeChars();
        int overlap = props.getChunk().getOverlapChars();
        String extra = props.getChunk().getExtraSplitMarkers();
        List<String> units = splitUnits(text, extra);
        return mergeWithOverlap(units, max, overlap);
    }

    private List<String> splitUnits(String text, String extraMarkers) {
        List<String> parts = new ArrayList<>();
        for (String para : text.split("\n\\s*\n")) {
            String p = para.trim();
            if (p.isEmpty()) {
                continue;
            }
            String[] sentences = SENTENCE_END.split(p);
            for (String s : sentences) {
                String t = s.trim();
                if (!t.isEmpty()) {
                    parts.add(t);
                }
            }
        }
        if (parts.isEmpty() && !text.isBlank()) {
            parts.add(text.trim());
        }
        if (extraMarkers != null && !extraMarkers.isBlank()) {
            List<String> exploded = new ArrayList<>();
            for (String part : parts) {
                String[] sub = part.split(Pattern.quote(extraMarkers));
                for (String s : sub) {
                    if (!s.isBlank()) {
                        exploded.add(s.trim());
                    }
                }
            }
            if (!exploded.isEmpty()) {
                parts = exploded;
            }
        }
        return parts;
    }

    private List<String> mergeWithOverlap(List<String> units, int maxChars, int overlap) {
        List<String> chunks = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String u : units) {
            String addition = cur.isEmpty() ? u : "\n" + u;
            if (cur.length() + addition.length() <= maxChars) {
                cur.append(addition);
            } else {
                if (cur.length() > 0) {
                    emitChunk(chunks, cur, overlap, maxChars);
                }
                if (u.length() <= maxChars) {
                    if (!cur.isEmpty()) {
                        cur.append('\n');
                    }
                    cur.append(u);
                } else {
                    for (int i = 0; i < u.length(); i += Math.max(1, maxChars - overlap)) {
                        int end = Math.min(u.length(), i + maxChars);
                        chunks.add(u.substring(i, end));
                        if (end >= u.length()) {
                            break;
                        }
                    }
                    cur.setLength(0);
                }
            }
        }
        if (cur.length() > 0) {
            chunks.add(cur.toString());
        }
        return chunks;
    }

    private void emitChunk(List<String> chunks, StringBuilder cur, int overlap, int maxChars) {
        String s = cur.toString();
        chunks.add(s);
        cur.setLength(0);
        if (overlap > 0 && s.length() > overlap) {
            cur.append(s, s.length() - overlap, s.length());
        }
    }
}
