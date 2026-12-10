package com.barangay.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.ExpectedCount.manyTimes;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

/**
 * Verifies the Gemini ("Cog") assistant integration: the model's text is returned
 * on success, and the chatbot degrades to a helpful fallback message (instead of a
 * crash or stack trace) when the service is down or the API key is missing.
 */
class ChatServiceTest {

    private ChatService service(RestTemplate rest, String apiKey) {
        return new ChatService(rest, apiKey, "gemini-3.5-flash",
                "gemini-3.6-flash,gemini-flash-lite-latest",
                "https://generativelanguage.googleapis.com");
    }

    @Test
    void returnsModelTextWhenGeminiResponds() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        server.expect(anything()).andRespond(withSuccess("""
                {"candidates":[{"content":{"parts":[{"text":"You can request a Barangay Clearance online."}]}}]}
                """, MediaType.APPLICATION_JSON));

        String reply = service(rest, "test-api-key").reply("How do I get a clearance?");

        assertEquals("You can request a Barangay Clearance online.", reply);
        server.verify();
    }

    @Test
    void fallsBackGracefullyWhenGeminiIsDown() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        // Every model in the fallback chain fails, so allow every attempt to fail.
        server.expect(manyTimes(), anything()).andRespond(withServerError());

        String reply = service(rest, "test-api-key").reply("hello");

        assertEquals(ChatService.FALLBACK_REPLY, reply);
    }

    @Test
    void fallsBackWhenApiKeyIsNotConfigured() {
        String reply = service(new RestTemplate(), "").reply("hello");

        assertEquals(ChatService.FALLBACK_REPLY, reply);
    }
}
