package com.ragdemo.llm;

import java.util.List;
import java.util.Map;

/** OpenAI 兼容对话补全，供 {@link com.ragdemo.pipeline.RagPipeline} 调用。 */
public interface ChatCompletionClient {
    String complete(List<Map<String, String>> messages);
}
