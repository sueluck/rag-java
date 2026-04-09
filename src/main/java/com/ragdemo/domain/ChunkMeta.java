package com.ragdemo.domain;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * 块级业务/技术元数据，持久化在 SQLite {@code chunks.meta_json}，部分字段同步到 ES 便于过滤与展示。
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class ChunkMeta {
    private String sourceBasename;
    private String fileModifiedAt;
    private String sourceVersion;
    private String headingPath;
    private List<String> aclTags;
    private String keywordHints;
    private String chunkType = "text";

    public String getSourceBasename() {
        return sourceBasename;
    }

    public void setSourceBasename(String sourceBasename) {
        this.sourceBasename = sourceBasename;
    }

    public String getFileModifiedAt() {
        return fileModifiedAt;
    }

    public void setFileModifiedAt(String fileModifiedAt) {
        this.fileModifiedAt = fileModifiedAt;
    }

    public String getSourceVersion() {
        return sourceVersion;
    }

    public void setSourceVersion(String sourceVersion) {
        this.sourceVersion = sourceVersion;
    }

    public String getHeadingPath() {
        return headingPath;
    }

    public void setHeadingPath(String headingPath) {
        this.headingPath = headingPath;
    }

    public List<String> getAclTags() {
        return aclTags;
    }

    public void setAclTags(List<String> aclTags) {
        this.aclTags = aclTags;
    }

    public String getKeywordHints() {
        return keywordHints;
    }

    public void setKeywordHints(String keywordHints) {
        this.keywordHints = keywordHints;
    }

    public String getChunkType() {
        return chunkType;
    }

    public void setChunkType(String chunkType) {
        this.chunkType = chunkType;
    }
}
