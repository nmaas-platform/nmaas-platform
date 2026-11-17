package net.geant.nmaas.mcp.llm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LlmProviderFactoryTest {

    @Test
    void ollamaBaseUrlShouldBeTrimmedOfTrailingSlash() {
        assertEquals("http://localhost:11434",
                OllamaProviderFactory.normalizeBaseUrl("http://localhost:11434/"));
        assertEquals("https://webui.example.com/ollama",
                OllamaProviderFactory.normalizeBaseUrl("https://webui.example.com/ollama"));
    }

    @Test
    void ollamaBaseUrlShouldRejectInvalidInput() {
        assertThrows(IllegalArgumentException.class,
                () -> OllamaProviderFactory.normalizeBaseUrl(null));
        assertThrows(IllegalArgumentException.class,
                () -> OllamaProviderFactory.normalizeBaseUrl("  "));
        assertThrows(IllegalArgumentException.class,
                () -> OllamaProviderFactory.normalizeBaseUrl("ftp://localhost:11434"));
    }

    @Test
    void openAiBaseUrlShouldDefaultWhenMissing() {
        assertEquals(OpenAiProviderFactory.DEFAULT_BASE_URL,
                OpenAiProviderFactory.normalizeBaseUrl(null));
        assertEquals(OpenAiProviderFactory.DEFAULT_BASE_URL,
                OpenAiProviderFactory.normalizeBaseUrl("  "));
    }

    @Test
    void openAiBaseUrlShouldAppendV1WhenMissing() {
        assertEquals("https://api.openai.com/v1",
                OpenAiProviderFactory.normalizeBaseUrl("https://api.openai.com"));
        assertEquals("https://api.groq.com/openai/v1",
                OpenAiProviderFactory.normalizeBaseUrl("https://api.groq.com/openai"));
        assertEquals("http://localhost:1234/v1",
                OpenAiProviderFactory.normalizeBaseUrl("http://localhost:1234"));
    }

    @Test
    void openAiBaseUrlShouldKeepExistingV1Suffix() {
        assertEquals("https://openrouter.ai/api/v1",
                OpenAiProviderFactory.normalizeBaseUrl("https://openrouter.ai/api/v1"));
        assertEquals("https://openrouter.ai/api/v1",
                OpenAiProviderFactory.normalizeBaseUrl("https://openrouter.ai/api/v1/"));
    }

    @Test
    void openAiBaseUrlShouldRejectInvalidScheme() {
        assertThrows(IllegalArgumentException.class,
                () -> OpenAiProviderFactory.normalizeBaseUrl("ftp://api.openai.com"));
    }
}
