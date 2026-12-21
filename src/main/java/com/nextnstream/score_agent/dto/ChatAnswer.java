package com.nextnstream.score_agent.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The agent's answer. Named {@code ChatAnswer} to avoid confusion with Spring AI's {@code ChatResponse}.
 *
 * @param conversationId conversation the answer belongs to: send it back to continue the conversation
 * @param answer         the agent's reply
 */
@Schema(name = "ChatAnswer", description = "The agent's answer")
public record ChatAnswer(
        @Schema(description = "Conversation id, to send back with the next message",
                example = "3f2b8c1e-5d4a-4f6b-9c7d-1e2f3a4b5c6d")
        String conversationId,

        @Schema(description = "The agent's reply", example = "I can't see leaderboards yet.")
        String answer) {
}
