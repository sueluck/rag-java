package com.ragdemo.retrieval;

import com.ragdemo.domain.ChunkMeta;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 块级 ACL：与 Python {@code meta.acl_tags} 及 {@code user_acl_tags} 语义一致。
 */
public final class AclFilter {

    private AclFilter() {}

    /** {@code null}：不过滤；{@code []}：仅公共块；非空：公共或标签交集。 */
    public static boolean allows(ChunkMeta meta, List<String> userAclTags) {
        if (userAclTags == null) {
            return true;
        }
        List<String> chunkTags = meta.getAclTags();
        boolean chunkPublic = chunkTags == null || chunkTags.isEmpty();
        if (userAclTags.isEmpty()) {
            return chunkPublic;
        }
        if (chunkPublic) {
            return true;
        }
        Set<String> user = new HashSet<>();
        for (String t : userAclTags) {
            if (t != null && !t.isBlank()) {
                user.add(t.trim());
            }
        }
        for (String c : chunkTags) {
            if (c != null && user.contains(c.trim())) {
                return true;
            }
        }
        return false;
    }
}
