package com.nextnstream.score_agent.service;

import com.nextnstream.score_agent.dto.ChatAnswer;
import com.nextnstream.score_agent.dto.ChatRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests {@link ChatService} with a fake model, so no Ollama is needed: the fake records every prompt
 * it receives, which lets the test check what the memory advisor sends to the model.
 */
class ChatServiceTest {

    private final List<Prompt> prompts = new ArrayList<>();

    private ChatService chatService;

    @BeforeEach
    void setUp() {
        ChatModel fakeModel = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                prompts.add(prompt);
                return new ChatResponse(List.of(new Generation(new AssistantMessage("answer " + prompts.size()))));
            }
        };
        var chatMemory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(new InMemoryChatMemoryRepository())
                .build();
        ChatClient chatClient = ChatClient.builder(fakeModel)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .build();
        chatService = new ChatService(chatClient);
    }

    @Test
    void shouldStartANewConversationWhenNoIdIsGiven() {
        ChatAnswer answer = chatService.chat(new ChatRequest("Hi", null));

        assertThat(answer.conversationId()).isNotBlank();
        assertThat(answer.answer()).isEqualTo("answer 1");
    }

    @Test
    void shouldStartANewConversationWhenTheIdIsBlank() {
        ChatAnswer answer = chatService.chat(new ChatRequest("Hi", " "));

        assertThat(answer.conversationId()).isNotBlank();
    }

    @Test
    void shouldSendThePreviousMessagesOfTheSameConversation() {
        ChatAnswer first = chatService.chat(new ChatRequest("My name is Andrea", null));

        chatService.chat(new ChatRequest("What is my name?", first.conversationId()));

        assertThat(textsOf(prompts.get(1)))
                .containsSubsequence("My name is Andrea", "answer 1", "What is my name?");
    }

    @Test
    void shouldKeepConversationsSeparate() {
        chatService.chat(new ChatRequest("My name is Andrea", null));

        chatService.chat(new ChatRequest("What is my name?", null));

        assertThat(textsOf(prompts.get(1))).doesNotContain("My name is Andrea");
    }

    private static List<String> textsOf(Prompt prompt) {
        return prompt.getInstructions().stream().map(Message::getText).toList();
    }
}
