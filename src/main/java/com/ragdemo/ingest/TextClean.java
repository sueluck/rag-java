package com.ragdemo.ingest;

/** 入库前正文清洗：BOM/零宽、换行归一、空白压缩，对应 Python {@code clean_document_body} 子集。 */
public final class TextClean {

    private TextClean() {}

    public static String cleanDocumentBody(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.replace("\uFEFF", "");
        s = s.replace("\u200B", "").replace("\u200C", "").replace("\u200D", "");
        s = s.replace("\r\n", "\n").replace('\r', '\n');
        s = s.replaceAll("[ \\t]+", " ");
        s = s.replaceAll("\n{3,}", "\n\n");
        return s.trim();
    }
}
