package com.nextnstream.score_agent.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A message sent by the user to the agent.
 *
 * @param message        the user's question
 * @param conversationId conversation to continue; when missing, a new conversation is started
 */
@Schema(name = "ChatRequest", description = "A message for the agent")
public record ChatRequest(
        @Schema(description = "The user's question", example = "Who is first in game 1?")
        @NotBlank
        @Size(max = 2000)
        String message,

        @Schema(description = "Conversation to continue (omit to start a new one)",
                example = "3f2b8c1e-5d4a-4f6b-9c7d-1e2f3a4b5c6d", nullable = true)
        @Size(max = 100)
        String conversationId) {
}
