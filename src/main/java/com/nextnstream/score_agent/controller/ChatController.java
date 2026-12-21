package com.nextnstream.score_agent.controller;

import com.nextnstream.score_agent.dto.ChatAnswer;
import com.nextnstream.score_agent.dto.ChatRequest;
import com.nextnstream.score_agent.service.ChatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST entry point for conversations with the agent.
 */
@RestController
@RequestMapping("/chat")
@RequiredArgsConstructor
@Tag(name = "Chat", description = "Conversations with the leaderboard agent")
public class ChatController {
    private final ChatService chatService;

    /**
     * Sends a message to the agent and returns its answer.
     *
     * @param request the message and, optionally, the conversation to continue
     * @return the answer with its conversation id
     */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Send a message to the agent",
            description = """
                    Sends a message to the agent and returns its answer.

                    Omit `conversationId` to start a new conversation: the response contains the id to send
                    back with the next messages, so the agent remembers what was said.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The agent's answer"),
            @ApiResponse(responseCode = "400",
                    description = "Invalid body: missing JSON, blank `message`, or a field too long",
                    content = @Content)
    })
    public ChatAnswer chat(@RequestBody @Valid final ChatRequest request) {
        return chatService.chat(request);
    }
}
