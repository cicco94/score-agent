package com.nextnstream.score_agent;

import org.junit.jupiter.api.Test;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks that the {@code cloud} profile starts with Claude instead of Ollama and without the vector store,
 * which needs an embedding model that does not exist in the cloud yet.
 *
 * <p>No call reaches Anthropic: the key is fake and no message is sent. MongoDB runs in a container.</p>
 */
@SpringBootTest(properties = {
        "spring.ai.anthropic.api-key=test-key",
        "management.otlp.metrics.export.enabled=false"
})
@ActiveProfiles("cloud")
@Import(TestcontainersConfiguration.class)
class CloudProfileTests {

    @Autowired
    private ChatModel chatModel;

    @Autowired
    private ApplicationContext context;

    @Test
    void usesClaudeAndNoVectorStore() {
        assertThat(chatModel).isInstanceOf(AnthropicChatModel.class);
        assertThat(context.getBeanNamesForType(VectorStore.class)).isEmpty();
    }
}
