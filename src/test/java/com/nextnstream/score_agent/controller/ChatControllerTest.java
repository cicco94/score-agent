package com.nextnstream.score_agent.controller;

import com.nextnstream.score_agent.dto.ChatAnswer;
import com.nextnstream.score_agent.dto.ChatRequest;
import com.nextnstream.score_agent.service.ChatService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ChatController.class)
class ChatControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChatService chatService;

    @Test
    void shouldReturnTheAgentAnswer() throws Exception {
        // Given
        when(chatService.chat(new ChatRequest("Hi", null)))
                .thenReturn(new ChatAnswer("conv-1", "Hello!"));

        // When / Then
        mockMvc.perform(post("/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message": "Hi"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value("conv-1"))
                .andExpect(jsonPath("$.answer").value("Hello!"));
    }

    @Test
    void shouldPassTheConversationIdToTheService() throws Exception {
        // Given
        when(chatService.chat(any())).thenReturn(new ChatAnswer("conv-1", "Second answer"));

        // When
        mockMvc.perform(post("/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message": "And second?", "conversationId": "conv-1"}
                                """))
                .andExpect(status().isOk());

        // Then
        verify(chatService).chat(new ChatRequest("And second?", "conv-1"));
    }

    @Test
    void shouldRejectABlankMessage() throws Exception {
        mockMvc.perform(post("/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message": "  "}
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(chatService);
    }

    @Test
    void shouldRejectAMissingBody() throws Exception {
        mockMvc.perform(post("/chat").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(chatService);
    }
}
