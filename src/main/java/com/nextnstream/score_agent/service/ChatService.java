package com.nextnstream.score_agent.service;

import com.nextnstream.score_agent.dto.ChatAnswer;
import com.nextnstream.score_agent.dto.ChatRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.MemoryAdvisor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.UUID;

/**
 * Sends the user's messages to the model and returns its answers.
 */
@Service
@RequiredArgsConstructor
public class ChatService {
    private final ChatClient chatClient;

    /**
     * Answers a message, continuing the given conversation or starting a new one.
     *
     * @param request the user's message and, optionally, the conversation to continue
     * @return the answer and the id of the conversation it belongs to
     */
    public ChatAnswer chat(final ChatRequest request) {
        String conversationId = StringUtils.hasText(request.conversationId())
                ? request.conversationId()
                : UUID.randomUUID().toString();

        String answer = chatClient.prompt()
                .user(request.message())
                .advisors(advisor -> advisor.param(MemoryAdvisor.CONVERSATION_ID, conversationId))
                .call()
                .content();

        return new ChatAnswer(conversationId, answer);
    }
}
