package com.nextnstream.score_agent.config;

import com.nextnstream.score_agent.tools.LeaderboardTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

/**
 * Builds the {@link ChatClient} used by the agent.
 *
 * <p>The {@link ChatClient.Builder} is auto-configured by Spring AI for the model on the classpath
 * (Ollama today): switching to another provider changes the starter, not this class.</p>
 */
@Configuration
public class ChatClientConfig {

    /**
     * Chat client with the agent's system prompt, its tools and two advisors:
     * <ul>
     *     <li>{@link MessageChatMemoryAdvisor}: adds the previous messages of the conversation to every
     *     request and stores the new ones, in MongoDB through the auto-configured {@link ChatMemory};</li>
     *     <li>{@link SimpleLoggerAdvisor}: logs request and response at DEBUG level.</li>
     * </ul>
     *
     * <p>{@code defaultTools} reads the {@code @Tool} methods of {@link LeaderboardTools} and sends their
     * name, description and parameters to the model with every request.</p>
     *
     * @param builder          builder auto-configured by Spring AI
     * @param chatMemory       conversation memory (a window of the last messages)
     * @param leaderboardTools tools that read leaderboards from score-manager
     * @param systemPrompt     system prompt, kept as a file in {@code src/main/resources/prompts}
     * @return the chat client
     */
    @Bean
    ChatClient chatClient(ChatClient.Builder builder,
                          ChatMemory chatMemory,
                          LeaderboardTools leaderboardTools,
                          @Value("classpath:prompts/system.st") Resource systemPrompt) {
        return builder
                .defaultSystem(systemPrompt)
                .defaultTools(leaderboardTools)
                .defaultAdvisors(
                        MessageChatMemoryAdvisor.builder(chatMemory).build(),
                        new SimpleLoggerAdvisor())
                .build();
    }
}
