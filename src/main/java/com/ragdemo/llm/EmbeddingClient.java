package com.ragdemo.llm;

import java.util.List;

/** OpenAI 兼容嵌入接口，便于替换为本地推理或网关实现。 */
public interface EmbeddingClient {
    List<Float> embed(String text);
}
