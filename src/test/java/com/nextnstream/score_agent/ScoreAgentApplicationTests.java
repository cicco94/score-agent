package com.nextnstream.score_agent;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks that the application context starts and that the Spring AI beans are wired.
 *
 * <p>MongoDB runs in a container. Ollama is not needed: no model is pulled at startup and the
 * vector index is not created, because both would call the model. Tests that talk to a real
 * model will use an Ollama container.</p>
 */
@SpringBootTest(properties = {
        "spring.ai.ollama.init.pull-model-strategy=never",
        "spring.ai.vectorstore.mongodb.initialize-schema=false",
        "management.otlp.metrics.export.enabled=false"
})
@Import(TestcontainersConfiguration.class)
class ScoreAgentApplicationTests {

    @Autowired
    private ChatModel chatModel;

    @Autowired
    private VectorStore vectorStore;

    @Test
    void contextLoadsWithSpringAiBeans() {
        assertThat(chatModel).isNotNull();
        assertThat(vectorStore).isNotNull();
    }
}
