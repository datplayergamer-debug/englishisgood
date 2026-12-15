package stu.edu.vn.englishbackend.ai;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
final class GeminiClient {
    private static final Logger LOG = LoggerFactory.getLogger(GeminiClient.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(15);
    private static final Duration DRAFT_TIMEOUT = Duration.ofSeconds(30);
    private final ObjectMapper json;
    private final HttpClient http;
    private final URI endpoint;
    private final URI fallback;
    private final URI draftEndpoint;
    private final URI draftFallback;
    private final String apiKey;

    GeminiClient(ObjectMapper json,
                 @Value("${ai.gemini.base-url}") String baseUrl,
                 @Value("${ai.gemini.model}") String model,
                 @Value("${ai.gemini.fallback-model}") String fallbackModel,
                 @Value("${ai.gemini.draft-model}") String draftModel,
                 @Value("${ai.gemini.api-key}") String apiKey) {
        this.json = json;
        this.endpoint = endpoint(baseUrl, model);
        this.fallback = fallbackModel.isBlank() || fallbackModel.equals(model)
                ? null : endpoint(baseUrl, fallbackModel);
        this.draftEndpoint = endpoint(baseUrl, draftModel);
        this.draftFallback = draftEndpoint.equals(endpoint) ? fallback : endpoint;
        this.apiKey = apiKey;
        this.http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    }

    boolean configured() {
        return !apiKey.isBlank();
    }

    JsonNode generate(String instructions, Object input, Map<String, Object> schema) {
        return generate(instructions, input, schema, 4096);
    }

    JsonNode generateFeedback(String instructions, Object input, Map<String, Object> schema) {
        return generate(instructions, input, schema, 768);
    }

    <T> T generateDraft(String instructions, Object input, Map<String, Object> schema, Function<JsonNode, T> validate) {
        String body = requestBody(instructions, input, schema, 4096);
        long deadline = System.nanoTime() + DRAFT_TIMEOUT.toNanos();
        var models = draftFallback == null ? List.of(draftEndpoint, draftEndpoint)
                : List.of(draftEndpoint, draftFallback, draftEndpoint);
        AiFailure failure = AiFailure.unavailable();
        for (int attempt = 0; attempt < models.size(); attempt++) {
            int remainingAttempts = models.size() - attempt - 1;
            if (attempt > 0 && remainingAttempts == 0) pauseBeforeRetry();
            try {
                var response = send(models.get(attempt), body, deadline - Duration.ofSeconds(7L * remainingAttempts).toNanos());
                if (response.statusCode() == 200) {
                    try {
                        return validate.apply(readResult(response.body()));
                    } catch (AiFailure invalid) {
                        failure = invalid;
                    }
                } else {
                    failure = providerError(response.statusCode());
                    if (!retryDraftStatus(response.statusCode())) throw failure;
                }
            } catch (HttpTimeoutException ex) {
                failure = timeoutError();
            } catch (IOException ex) {
                failure = AiFailure.unavailable();
            }
        }
        throw failure;
    }

    private JsonNode generate(String instructions, Object input, Map<String, Object> schema,
                              int maxOutputTokens) {
        String body = requestBody(instructions, input, schema, maxOutputTokens);
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        if (fallback != null) return generateWithAlternate(body, deadline);
        try {
            return generateLearnerResponse(endpoint, body, deadline, false);
        } catch (RetryableProviderFailure first) {
            if (deadline - System.nanoTime() <= Duration.ofSeconds(1).toNanos()) throw first.failure;
            pauseBeforeRetry();
            try {
                return generateLearnerResponse(endpoint, body, deadline, false);
            } catch (RetryableProviderFailure last) {
                throw last.failure;
            }
        }
    }

    private JsonNode generateWithAlternate(String body, long deadline) {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var completed = new ExecutorCompletionService<JsonNode>(executor);
            try {
                completed.submit(() -> generateLearnerResponse(endpoint, body, deadline, true));
                var primary = completed.poll(7, TimeUnit.SECONDS);
                if (primary != null) {
                    try {
                        return providerResult(primary);
                    } catch (RetryableProviderFailure ignored) {
                        // A model-specific failure can be recovered by the alternate.
                    }
                }

                // A slow primary can still answer while the alternate is running.
                completed.submit(() -> generateLearnerResponse(fallback, body, deadline, false));
                int pending = primary == null ? 2 : 1;
                AiFailure failure = timeoutError();
                for (int i = 0; i < pending; i++) {
                    var attempt = completed.poll(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
                    if (attempt == null) throw timeoutError();
                    try {
                        return providerResult(attempt);
                    } catch (RetryableProviderFailure ex) {
                        failure = ex.failure;
                    } catch (AiFailure ex) {
                        failure = ex;
                    }
                }
                throw failure;
            } finally {
                executor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw AiFailure.unavailable();
        }
    }

    private static JsonNode providerResult(Future<JsonNode> attempt) throws InterruptedException {
        try {
            return attempt.get();
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof RuntimeException failure) throw failure;
            if (ex.getCause() instanceof Error error) throw error;
            throw AiFailure.unavailable();
        }
    }

    private JsonNode generateLearnerResponse(URI target, String body, long deadline, boolean hasAlternate) {
        try {
            var response = send(target, body, deadline);
            int status = response.statusCode();
            if (status == 200) return readResult(response.body());

            LOG.warn("Gemini learner request to {} returned HTTP {}", target.getPath(), status);
            if (status == 401 || status == 403) throw AiFailure.providerAuth();
            var failure = providerError(status);
            if ((hasAlternate && (status == 404 || status == 429))
                    || status == 500 || status == 502 || status == 503 || status == 504) {
                throw new RetryableProviderFailure(failure);
            }
            throw failure;
        } catch (HttpTimeoutException ex) {
            LOG.warn("Gemini learner request to {} timed out", target.getPath());
            throw new RetryableProviderFailure(timeoutError());
        } catch (IOException ex) {
            LOG.warn("Gemini learner request to {} failed with {}", target.getPath(), ex.getClass().getSimpleName());
            throw new RetryableProviderFailure(AiFailure.unavailable());
        }
    }

    private String requestBody(String instructions, Object input, Map<String, Object> schema, int maxOutputTokens) {
        return json.writeValueAsString(Map.of(
                "systemInstruction", content(instructions),
                "contents", List.of(content(json.writeValueAsString(input))),
                "generationConfig", Map.of(
                        "responseMimeType", "application/json",
                        "responseJsonSchema", schema,
                        "maxOutputTokens", maxOutputTokens),
                "store", false));
    }

    private JsonNode readResult(String body) {
        try {
            var reader = json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
            JsonNode candidate = reader.readTree(body).path("candidates").path(0);
            if (!"STOP".equals(AiInput.text(candidate, "finishReason"))) {
                throw AiFailure.invalidResponse();
            }
            var parts = candidate.path("content").path("parts");
            if (!parts.isArray()) throw AiFailure.invalidResponse();
            var output = new StringBuilder();
            for (JsonNode part : parts) {
                if (part.path("thought").asBoolean(false)) continue;
                String text = AiInput.text(part, "text");
                if (text == null) throw AiFailure.invalidResponse();
                output.append(text);
            }
            JsonNode result = reader.readTree(output.toString());
            if (!result.isObject()) throw AiFailure.invalidResponse();
            return result;
        } catch (JacksonException ex) {
            throw AiFailure.invalidResponse();
        }
    }

    private static boolean retryDraftStatus(int status) {
        return status == 404 || status == 429 || status == 500 || status == 502 || status == 503 || status == 504;
    }

    private static AiFailure providerError(int status) {
        if (status == 429) {
            return new AiFailure(503, "AI_PROVIDER_QUOTA_EXHAUSTED", "AI tạm hết hạn mức. Vui lòng thử lại sau.");
        }
        return status == 504 ? timeoutError() : AiFailure.unavailable();
    }

    private static void pauseBeforeRetry() {
        try {
            Thread.sleep(Duration.ofMillis(400));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw AiFailure.unavailable();
        }
    }

    private HttpResponse<String> send(URI target, String body, long deadline) throws IOException {
        long remaining = deadline - System.nanoTime();
        if (remaining <= 0) throw new HttpTimeoutException("Gemini deadline exceeded");
        var request = HttpRequest.newBuilder(target)
                .timeout(Duration.ofNanos(remaining))
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        var response = http.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        try {
            // The future includes reading the response body after headers arrive.
            return response.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
        } catch (TimeoutException ex) {
            response.cancel(true);
            throw new HttpTimeoutException("Gemini deadline exceeded");
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof IOException failure) throw failure;
            throw AiFailure.unavailable();
        } catch (InterruptedException ex) {
            response.cancel(true);
            Thread.currentThread().interrupt();
            throw AiFailure.unavailable();
        }
    }

    private static AiFailure timeoutError() {
        return new AiFailure(504, "AI_PROVIDER_TIMEOUT", "AI phản hồi quá thời gian chờ. Bạn có thể thử lại.");
    }

    private static Map<String, Object> content(String text) {
        return Map.of("parts", List.of(Map.of("text", text)));
    }

    private static URI endpoint(String baseUrl, String model) {
        if (!model.matches("[a-zA-Z0-9][a-zA-Z0-9._-]*")) throw new IllegalArgumentException("Invalid Gemini model name");
        return URI.create(baseUrl + "/v1beta/models/" + model + ":generateContent");
    }

    private static final class RetryableProviderFailure extends RuntimeException {
        private final AiFailure failure;

        private RetryableProviderFailure(AiFailure failure) {
            this.failure = failure;
        }
    }
}
