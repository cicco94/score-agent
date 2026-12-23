package com.nextnstream.score_agent.logging;

import com.nextnstream.score_agent.client.ScoreManagerClient;
import com.nextnstream.score_agent.config.ResilienceConfig;
import com.nextnstream.score_agent.controller.ChatController;
import com.nextnstream.score_agent.service.ChatService;
import com.nextnstream.score_agent.tools.LeaderboardTools;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.boot.reactor.autoconfigure.ReactorAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * One trace id from the call received by score-agent to the calls received by score-manager, over real HTTP:
 * only the model (which asks for the tool, then answers) and score-manager are fakes.
 */
@WebMvcTest(ChatController.class)
@Import({ChatService.class, LeaderboardTools.class, ScoreManagerClient.class, ResilienceConfig.class,
        TracingConfig.class, TracePropagationTest.Config.class})
@ImportAutoConfiguration({ReactorAutoConfiguration.class, TaskExecutionAutoConfiguration.class})
@ExtendWith(OutputCaptureExtension.class)
class TracePropagationTest {

    private static final String TRACE = "2261ab395568909c8e829cf8d8249586";
    private static final String OUTGOING = "00-" + TRACE + "-(?!0{16})[0-9a-f]{16}-01";

    private static final List<String> received = new CopyOnWriteArrayList<>();
    private static final List<Integer> nextStatuses = new CopyOnWriteArrayList<>();
    private static final HttpServer scoreManager = startScoreManager();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ChatClient chatClient;

    @Autowired
    private ScoreManagerClient client;

    @Autowired
    private AsyncTaskExecutor taskExecutor;

    @DynamicPropertySource
    static void scoreManagerUrl(DynamicPropertyRegistry registry) {
        registry.add("score-agent.score-manager.base-url",
                () -> "http://localhost:" + scoreManager.getAddress().getPort());
    }

    @BeforeEach
    void reset() {
        received.clear();
        nextStatuses.clear();
    }

    @AfterAll
    static void stop() {
        scoreManager.stop(0);
    }

    @Test
    void shouldSendTheIncomingTraceIdToScoreManagerRetriesIncluded(CapturedOutput output) throws Exception {
        nextStatuses.add(429);

        mockMvc.perform(post("/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\": \"Who is first in game 1?\"}")
                        .header("traceparent", "00-" + TRACE + "-36b1deada9e6dc01-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("done"))
                .andExpect(header().string("X-Trace-Id", TRACE));

        assertThat(received).hasSize(2).doesNotHaveDuplicates().allMatch(value -> value.matches(OUTGOING));
        assertThat(output.getOut().lines().filter(line -> line.contains("Outgoing GET") || line.contains("POST /chat ->")))
                .hasSize(3).allMatch(line -> line.contains(TRACE));
        assertThat(MDC.get("traceId")).isNull();
    }

    @Test
    void shouldKeepTheTraceWhenAStreamedAnswerRunsTheToolOnAReactorThread(CapturedOutput output) {
        try (var _ = new TraceContext(TRACE, true).open()) {
            chatClient.prompt().user("Who is first?").stream().content().blockLast();
        }

        // Spring Boot's text pattern keeps the last 15 characters of the thread name
        assertThat(output.getOut().lines().filter(line -> line.contains("Outgoing GET"))).singleElement().asString()
                .contains("Elastic-", TRACE);
        assertThat(received).singleElement().asString().matches(OUTGOING);
    }

    @Test
    void shouldKeepTheTraceOnTheTaskExecutorAndCleanTheThreadAfterwards() throws Exception {
        try (var _ = new TraceContext(TRACE, true).open()) {
            taskExecutor.submit(() -> client.getScores(1, "")).get(10, TimeUnit.SECONDS);
        }

        assertThat(received).singleElement().asString().matches(OUTGOING);
        assertThat(taskExecutor.submit(() -> TraceContext.current().isPresent()).get(10, TimeUnit.SECONDS)).isFalse();
    }

    private static HttpServer startScoreManager() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/scores", exchange -> {
                received.add(String.valueOf(exchange.getRequestHeaders().getFirst("traceparent")));
                int status = nextStatuses.isEmpty() ? 200 : nextStatuses.removeFirst();
                byte[] body = "[{\"gameId\":1,\"username\":\"bob\",\"score\":5}]".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @TestConfiguration
    static class Config {

        @Bean
        ChatClient chatClient(LeaderboardTools tools) {
            ChatModel model = new ChatModel() {
                @Override
                public ChatOptions getOptions() {
                    return ToolCallingChatOptions.builder().build(); // Spring AI runs tools only with these options
                }

                @Override
                public ChatResponse call(Prompt prompt) {
                    if (prompt.getInstructions().getLast() instanceof ToolResponseMessage) {
                        return new ChatResponse(List.of(new Generation(new AssistantMessage("done"))));
                    }
                    var toolCall = new AssistantMessage.ToolCall("1", "function", "get_leaderboard", "{\"gameId\": 1}");
                    return new ChatResponse(List.of(new Generation(
                            AssistantMessage.builder().content("").toolCalls(List.of(toolCall)).build())));
                }

                @Override
                public Flux<ChatResponse> stream(Prompt prompt) {
                    return Flux.defer(() -> Flux.just(call(prompt)));
                }
            };
            return ChatClient.builder(model).defaultTools(tools).build();
        }
    }
}
