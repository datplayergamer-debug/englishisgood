package stu.edu.vn.englishbackend.ai;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import stu.edu.vn.englishbackend.auth.AuthDtos;
import stu.edu.vn.englishbackend.auth.AuthService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration")
@EnabledIfEnvironmentVariable(named = "DB_INTEGRATION_ENABLED", matches = "true")
class AiIntegrationTest {
    private static final String LOOKUP = "/ai/word-lookup";
    private static final String PRACTICE = "/ai/sentence-feedback";
    private static final String NOTEBOOK = "/me/notebook/ai-words";
    private static final String STORY_GENERATE = "/admin/stories/generate";
    private static final String QUIZ_GENERATE = "/admin/quizzes/generate";
    private static final String SNAPSHOT = """
            {"meaningVi":"thích nghi","exampleEn":"We adapt.","exampleVi":"Chúng tôi thích nghi."}
            """;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final ConcurrentLinkedQueue<String> DRAFT_MODELS = new ConcurrentLinkedQueue<>();
    private static final HttpServer GEMINI = stub();
    private final HttpClient http = HttpClient.newHttpClient();
    private final List<Long> users = new ArrayList<>();
    private final List<Long> topics = new ArrayList<>();

    @Autowired AuthService auth;
    @Autowired JdbcTemplate jdbc;
    @Value("${local.server.port}") int port;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry config) {
        config.add("ai.gemini.base-url", () -> "http://127.0.0.1:" + GEMINI.getAddress().getPort());
        config.add("ai.gemini.model", () -> "test-model");
        config.add("ai.gemini.fallback-model", () -> "test-fallback");
        config.add("ai.gemini.draft-model", () -> "test-draft");
        config.add("ai.gemini.api-key", () -> "test-key");
    }

    @AfterAll
    static void stopStub() {
        GEMINI.stop(0);
    }

    @AfterEach
    void cleanup() {
        for (var id : users) {
            jdbc.update("DELETE FROM notebook_entries WHERE user_id = ?", id);
            jdbc.update("DELETE FROM refresh_tokens WHERE user_id = ?", id);
            jdbc.update("DELETE FROM users WHERE id = ?", id);
        }
        for (var topic : topics) {
            jdbc.update("DELETE qq FROM quiz_questions qq JOIN quizzes q ON q.id = qq.quiz_id WHERE q.topic_id = ?", topic);
            jdbc.update("DELETE FROM quizzes WHERE topic_id = ?", topic);
            jdbc.update("DELETE FROM story_keywords WHERE topic_id = ?", topic);
            jdbc.update("DELETE FROM stories WHERE topic_id = ? AND replaces_story_id IS NOT NULL", topic);
            jdbc.update("DELETE FROM stories WHERE topic_id = ?", topic);
            jdbc.update("DELETE FROM vocabulary WHERE topic_id = ?", topic);
            jdbc.update("DELETE FROM topics WHERE id = ?", topic);
        }
    }

    @Test
    void retriesStoryAndQuizWithAnotherModelWhenDraftModelCannotServe() throws Exception {
        var admin = user("ADMIN");
        long topicId = quizTopic();
        for (String word : List.of("airport", "passport", "ticket", "luggage", "failovermarker")) {
            addWord(topicId, word, "Nghĩa của " + word, "PUBLISHED");
        }
        String input = JSON.writeValueAsString(Map.of("topicId", topicId));

        var story = send("POST", STORY_GENERATE, admin, input);
        assertThat(story.statusCode()).as("%s", story.body()).isEqualTo(201);
        assertThat(body(story).path("story").path("status").asString()).isEqualTo("DRAFT");
        var quiz = send("POST", QUIZ_GENERATE, admin, input);
        assertThat(quiz.statusCode()).as("%s", quiz.body()).isEqualTo(201);
        assertThat(body(quiz).path("quiz").path("status").asString()).isEqualTo("DRAFT");
        assertThat(DRAFT_MODELS).containsExactly("story:test-draft", "story:test-model",
                "quiz:test-draft", "quiz:test-model", "quiz:test-draft");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM stories WHERE topic_id = ?", Integer.class, topicId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM quizzes WHERE topic_id = ?", Integer.class, topicId)).isEqualTo(1);
    }

    @Test
    void generatesBilingualStoryDraftAndPublishesReadingAndExercises() throws Exception {
        var learner = user("USER");
        var admin = user("ADMIN");
        long topicId = quizTopic();
        for (String word : List.of("airport", "passport", "luggage", "ticket")) {
            addWord(topicId, word, "Nghĩa của " + word, "PUBLISHED");
        }
        addWord(topicId, "hiddenmarker", "Từ đã ẩn", "HIDDEN");
        String input = JSON.writeValueAsString(Map.of("topicId", topicId));
        assertThat(send("POST", STORY_GENERATE, learner, input).statusCode()).isEqualTo(403);
        error(send("POST", STORY_GENERATE, admin, input), 422, "AI_INVALID_INPUT");
        addWord(topicId, "gate", "Nghĩa của gate", "PUBLISHED");

        var created = send("POST", STORY_GENERATE, admin, input);
        assertThat(created.statusCode()).as("%s", created.body()).isEqualTo(201);
        var draft = body(created);
        assertThat(draft.path("story").path("status").asString()).isEqualTo("DRAFT");
        long storyId = draft.path("story").path("id").asLong();
        String translation = draft.path("translationVi").asString();
        assertThat(translation.lines()).hasSize(12).allMatch(line -> line.endsWith("."));
        assertThat(draft.path("content").asString().lines()).hasSize(12);
        assertThat(draft.path("keywords").size()).isEqualTo(5);
        assertThat(draft.path("content").asString()).contains("passport", "luggage").doesNotContain("{{");
        String publicList = "/topics/" + topicId + "/stories";
        String publicStory = "/stories/" + storyId;
        assertThat(body(send("GET", publicList, learner, null)).size()).isZero();
        assertThat(send("GET", publicStory, learner, null).statusCode()).isEqualTo(404);

        String adminStory = "/admin/stories/" + storyId;
        String editedTranslation = translation.replaceFirst("Tôi", "Em");
        var edited = new java.util.HashMap<String, Object>(Map.of(
                "topicId", topicId, "title", "Edited travel story", "content", draft.path("content").asString(),
                "translationVi", editedTranslation, "keywords", List.of()));
        error(send("POST", adminStory + "/publish", admin, JSON.writeValueAsString(edited)),
                422, "VALIDATION_ERROR");
        assertThat(body(send("GET", adminStory, admin, null)).path("translationVi").asString()).isEqualTo(translation);
        assertThat(send("GET", publicStory, learner, null).statusCode()).isEqualTo(404);

        edited.put("keywords", draft.path("keywords"));
        String editedInput = JSON.writeValueAsString(edited);
        assertThat(send("POST", adminStory + "/publish", admin, editedInput).statusCode()).isEqualTo(200);
        assertThat(send("POST", adminStory + "/publish", admin, editedInput).statusCode()).isEqualTo(409);
        assertThat(body(send("GET", publicList, learner, null)).path(0).path("id").asLong()).isEqualTo(storyId);
        var published = body(send("GET", publicStory, learner, null));
        assertThat(published.path("title").asString()).isEqualTo("Edited travel story");
        assertThat(published.path("translationVi").asString()).isEqualTo(editedTranslation);
        assertThat(body(send("POST", adminStory + "/draft", admin, null)).path("translationVi").asString())
                .isEqualTo(editedTranslation);
        for (String mode : List.of("EASY", "HARD")) {
            var exercise = body(send("GET", publicStory + "/test?mode=" + mode, learner, null));
            assertThat(exercise.path("storyId").asLong()).isEqualTo(storyId);
            assertThat(exercise.path("blanks").size()).isEqualTo(5);
            assertThat(exercise.has("translationVi")).isFalse();
            assertThat(exercise.has("wordBank")).isEqualTo(mode.equals("EASY"));
        }
    }

    @Test
    void invalidStoryMarkersDoNotCreateDraft() throws Exception {
        var admin = user("ADMIN");
        long topicId = quizTopic();
        for (String word : List.of("invalidmarker", "passport", "luggage", "ticket", "gate")) {
            addWord(topicId, word, "Nghĩa của " + word, "PUBLISHED");
        }
        error(send("POST", STORY_GENERATE, admin, JSON.writeValueAsString(Map.of("topicId", topicId))),
                502, "AI_INVALID_PROVIDER_RESPONSE");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM stories WHERE topic_id = ?", Integer.class, topicId))
                .isZero();
    }

    @Test
    void rejectsShortProviderStoryWithoutCreatingDraft() throws Exception {
        var admin = user("ADMIN");
        long topicId = quizTopic();
        for (String word : List.of("shortmarker", "passport", "luggage", "ticket", "gate")) {
            addWord(topicId, word, "Nghĩa của " + word, "PUBLISHED");
        }
        error(send("POST", STORY_GENERATE, admin, JSON.writeValueAsString(Map.of("topicId", topicId))),
                502, "AI_INVALID_PROVIDER_RESPONSE");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM stories WHERE topic_id = ?", Integer.class, topicId))
                .isZero();
    }

    @Test
    void generatesAdminOnlyQuizDraftAndPublishesThroughExistingFlow() throws Exception {
        var learner = user("USER");
        var admin = user("ADMIN");
        long topicId = quizTopic();
        var words = new java.util.HashMap<Long, String>();
        var meanings = new java.util.HashMap<String, String>();
        for (String word : List.of("airport", "passport", "luggage", "ticket", "arrival", "gate")) {
            String meaning = "Nghĩa của " + word;
            words.put(addWord(topicId, word, meaning, "PUBLISHED"), word);
            meanings.put(word, meaning);
        }
        addWord(topicId, "hiddenmarker", "Từ đã ẩn", "HIDDEN");
        String input = JSON.writeValueAsString(Map.of("topicId", topicId));
        assertThat(send("POST", QUIZ_GENERATE, learner, input).statusCode()).isEqualTo(403);
        var created = send("POST", QUIZ_GENERATE, admin, input);
        assertThat(created.statusCode()).as("%s", created.body()).isEqualTo(201);
        var draft = body(created);
        assertThat(draft.path("quiz").path("status").asString()).isEqualTo("DRAFT");
        long quizId = draft.path("quiz").path("id").asLong();
        var questions = draft.path("questions");
        assertThat(questions.size()).isEqualTo(6);
        int clozeCount = 0;
        for (var question : questions) {
            var options = List.of("A", "B", "C", "D").stream()
                    .map(key -> question.path("option" + key).asString()).toList();
            assertThat(options).doesNotHaveDuplicates();
            String answer = question.path("option" + question.path("correctKey").asString()).asString();
            String prompt = question.path("prompt").asString();
            if (prompt.contains("___")) {
                clozeCount++;
                long id = Long.parseLong(prompt.substring("Question ".length(), prompt.indexOf(':')));
                assertThat(answer).isEqualTo(words.get(id));
                assertThat(options).allMatch(words::containsValue);
            } else {
                String word = prompt.substring(1, prompt.indexOf('”'));
                assertThat(answer).isEqualTo(meanings.get(word));
                assertThat(options).allMatch(meanings::containsValue);
            }
        }
        assertThat(clozeCount).isEqualTo(3);
        String publicList = "/topics/" + topicId + "/quizzes";
        assertThat(body(send("GET", publicList, learner, null)).size()).isZero();
        String adminQuiz = "/admin/quizzes/" + quizId;
        String publish = adminQuiz + "/publish";
        String empty = JSON.writeValueAsString(Map.of("topicId", topicId, "title", "Đề rỗng", "questions", List.of()));
        assertThat(send("POST", publish, admin, empty).statusCode()).isEqualTo(409);
        assertThat(body(send("GET", adminQuiz, admin, null))).isEqualTo(draft);

        String revisedTitle = "Ôn từ vựng sân bay";
        String revisedQuestion = "Câu hỏi được admin rà soát";
        questions.get(0).asObject().put("prompt", revisedQuestion);
        String revised = JSON.writeValueAsString(Map.of("topicId", topicId, "title", revisedTitle, "questions", questions));
        assertThat(send("POST", publish, admin, revised).statusCode()).isEqualTo(200);
        var published = body(send("GET", publicList, learner, null)).path(0);
        assertThat(published.path("id").asLong()).isEqualTo(quizId);
        assertThat(published.path("title").asString()).isEqualTo(revisedTitle);
        assertThat(body(send("GET", "/quizzes/" + quizId, learner, null)).path("questions").path(0).path("prompt")
                .asString()).isEqualTo(revisedQuestion);
        assertThat(send("POST", publish, admin, revised).statusCode()).isEqualTo(409);
    }

    @Test
    void generatesExactlyTheRequestedNumberOfQuestions() throws Exception {
        var admin = user("ADMIN");
        long topicId = quizTopic();
        for (int index = 1; index <= 19; index++) {
            addWord(topicId, "term" + index, "Nghĩa " + index, "PUBLISHED");
        }
        addWord(topicId, "synonym", "Nghĩa 1", "PUBLISHED");
        addWord(topicId, "hiddenmarker", "Từ đã ẩn", "HIDDEN");

        for (String count : List.of("3", "21", "4.5", "20")) {
            String input = "{\"topicId\":%d,\"questionCount\":%s}".formatted(topicId, count);
            assertThat(send("POST", QUIZ_GENERATE, admin, input).statusCode()).as("questionCount=%s", count).isEqualTo(422);
        }
        assertThat(body(send("GET", "/admin/quizzes?topicId=" + topicId, admin, null)).size()).isZero();

        addWord(topicId, "boarding pass", "Thẻ lên máy bay", "PUBLISHED");
        for (int count : List.of(4, 7, 20)) {
            var response = send("POST", QUIZ_GENERATE, admin,
                    JSON.writeValueAsString(Map.of("topicId", topicId, "questionCount", count)));
            assertThat(response.statusCode()).as("%s", response.body()).isEqualTo(201);
            var draft = body(response);
            assertThat(draft.path("quiz").path("questionCount").asInt()).isEqualTo(count);
            assertThat(draft.path("questions").size()).isEqualTo(count);
        }
    }

    @Test
    void rejectsInsufficientVocabularyAndInvalidModelOutputWithoutSavingADraft() throws Exception {
        var admin = user("ADMIN");
        long topicId = quizTopic();
        String input = JSON.writeValueAsString(Map.of("topicId", topicId));
        for (String word : List.of("invalidmarker", "passport", "luggage")) {
            addWord(topicId, word, "Nghĩa của " + word, "PUBLISHED");
        }
        error(send("POST", QUIZ_GENERATE, admin, input), 422, "AI_INVALID_INPUT");
        addWord(topicId, "ticket", "Nghĩa của ticket", "PUBLISHED");
        error(send("POST", QUIZ_GENERATE, admin, input), 502, "AI_INVALID_PROVIDER_RESPONSE");
        assertThat(body(send("GET", "/admin/quizzes?topicId=" + topicId, admin, null)).size()).isZero();
    }

    @Test
    void returnsValidatedResponsesAndMatchesOnlyPublishedWord() throws Exception {
        var learner = user("USER");
        String word = newWord();
        vocabulary(word, "HIDDEN", "PUBLISHED");
        vocabulary(word, "PUBLISHED", "HIDDEN");
        long published = vocabulary(word.toUpperCase(Locale.ROOT), "PUBLISHED", "PUBLISHED");
        vocabulary(word, "PUBLISHED", "PUBLISHED");
        var lookup = send("POST", LOOKUP, learner, JSON.writeValueAsString(Map.of("word", "  " + word + "  ")));
        assertThat(lookup.statusCode()).isEqualTo(200);
        assertThat(body(lookup).path("word").asString()).isEqualTo(word);
        assertThat(body(lookup).path("vocabularyId").asLong()).isEqualTo(published);
        assertThat(body(lookup).path("meaningVi").asString()).isEqualTo("thích nghi");

        var unmatched = send("POST", LOOKUP, learner, "{\"word\":\"another\"}");
        assertThat(unmatched.statusCode()).isEqualTo(200);
        assertThat(body(unmatched).path("vocabularyId").isNull()).isTrue();

        String original = "She adapt to change.";
        var practice = send("POST", PRACTICE, learner,
                JSON.writeValueAsString(Map.of("word", "adapt", "sentence", "  " + original + "  ")));
        assertThat(practice.statusCode()).isEqualTo(200);
        assertThat(body(practice).path("originalSentence").asString()).isEqualTo(original);
        assertThat(body(practice).path("issues").get(0).path("type").asString()).isEqualTo("GRAMMAR");
        assertThat(body(practice).path("suggestedSentence").asString()).isEqualTo("She adapts to change.");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM point_transactions WHERE user_id = ?", Integer.class,
                users.getFirst())).isZero();
    }

    @Test
    void checksFreeFormSpellingAndPreservesSentencesWithoutTypos() throws Exception {
        var learner = user("USER");
        var typo = send("POST", PRACTICE, learner, """
                {"sentence":"  I recieved your email.  "}
                """);
        assertThat(typo.statusCode()).isEqualTo(200);
        assertThat(body(typo).path("originalSentence").asString()).isEqualTo("I recieved your email.");
        assertThat(body(typo).path("suggestedSentence").asString()).isEqualTo("I received your email.");
        assertThat(body(typo).path("translationVi").asString()).isEqualTo("Tôi đã nhận được email của bạn.");
        assertThat(body(typo).path("issues").get(0).path("type").asString()).isEqualTo("SPELLING");
        assertThat(body(typo).path("issues").get(0).path("fragment").asString()).isEqualTo("recieved");

        var noTypos = send("POST", PRACTICE, learner, """
                {"sentence":"She go home."}
                """);
        assertThat(noTypos.statusCode()).isEqualTo(200);
        assertThat(body(noTypos).path("issues").size()).isZero();
        assertThat(body(noTypos).path("suggestedSentence").asString()).isEqualTo("She go home.");
        assertThat(body(noTypos).path("translationVi").asString()).isEqualTo("Cô ấy về nhà.");
        error(send("POST", PRACTICE, learner, "{\"sentence\":\"  \"}"), 422, "AI_INVALID_INPUT");
    }

    @Test
    void rejectsMissingOrBlankSentenceTranslation() throws Exception {
        var learner = user("USER");
        for (String sentence : List.of("missingtranslation", "blanktranslation")) {
            error(send("POST", PRACTICE, learner,
                    JSON.writeValueAsString(Map.of("sentence", sentence))), 502, "AI_INVALID_PROVIDER_RESPONSE");
        }
    }

    @Test
    void validatesAuthenticationRoleAndInput() throws Exception {
        var learner = user("USER");
        var admin = user("ADMIN");
        error(send("POST", LOOKUP, null, "{}"), 401, "AUTH_REQUIRED");
        error(send("POST", LOOKUP, admin, "{}"), 403, "FORBIDDEN");
        error(send("GET", NOTEBOOK, admin, null), 403, "FORBIDDEN");
        error(send("POST", LOOKUP, learner, "{"), 422, "VALIDATION_ERROR");
        for (String invalid : List.of("", "  ", "two words", "a".repeat(51))) {
            error(send("POST", LOOKUP, learner, JSON.writeValueAsString(Map.of("word", invalid))),
                    422, "AI_INVALID_INPUT");
        }
        error(send("POST", LOOKUP, learner, "{\"word\":123}"), 422, "AI_INVALID_INPUT");
        assertThat(send("POST", LOOKUP, learner,
                JSON.writeValueAsString(Map.of("word", "a".repeat(50)))).statusCode()).isEqualTo(200);
        assertThat(send("POST", PRACTICE, learner,
                JSON.writeValueAsString(Map.of("word", "adapt", "sentence", "😀".repeat(300)))).statusCode())
                .isEqualTo(200);
        error(send("POST", PRACTICE, learner,
                JSON.writeValueAsString(Map.of("word", "adapt", "sentence", "😀".repeat(301)))),
                422, "AI_INVALID_INPUT");
    }

    @Test
    void sharesRateLimitBetweenRoutesAndRetainsProviderFailures() throws Exception {
        var learner = user("USER");
        var other = user("USER");
        error(send("POST", LOOKUP, learner, "{}"), 422, "AI_INVALID_INPUT");
        error(send("POST", LOOKUP, learner, "{\"word\":\"quota\"}"), 503, "AI_PROVIDER_QUOTA_EXHAUSTED");
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var requests = new ArrayList<java.util.concurrent.Future<HttpResponse<String>>>();
            for (int i = 0; i < 15; i++) {
                boolean lookup = i % 2 == 0;
                requests.add(executor.submit(() -> lookup
                        ? send("POST", LOOKUP, learner, "{\"word\":\"adapt\"}")
                        : send("POST", PRACTICE, learner, "{\"word\":\"adapt\",\"sentence\":\"We adapt.\"}")));
            }
            var responses = new ArrayList<HttpResponse<String>>();
            for (var request : requests) responses.add(request.get());
            assertThat(responses).filteredOn(response -> response.statusCode() == 200).hasSize(14);
            assertThat(responses).filteredOn(response -> response.statusCode() == 429).singleElement().satisfies(response -> {
                error(response, 429, "AI_RATE_LIMITED");
                assertThat(Integer.parseInt(response.headers().firstValue("Retry-After").orElseThrow())).isBetween(1, 60);
            });
        }
        assertThat(send("POST", LOOKUP, other, "{\"word\":\"adapt\"}").statusCode()).isEqualTo(200);
    }

    @Test
    void mapsProviderErrorsWithoutExposingRawResponse() throws Exception {
        var learner = user("USER");
        checkProviderError(learner, "quota", 503, "AI_PROVIDER_QUOTA_EXHAUSTED");
        checkProviderError(learner, "unavailable", 503, "AI_PROVIDER_UNAVAILABLE");
        checkProviderError(learner, "gateway", 504, "AI_PROVIDER_TIMEOUT");
        checkProviderError(learner, "authfailure", 503, "AI_PROVIDER_AUTH");
        checkProviderError(learner, "malformed", 502, "AI_INVALID_PROVIDER_RESPONSE");
        checkProviderError(learner, "incomplete", 502, "AI_INVALID_PROVIDER_RESPONSE");
    }

    @Test
    void switchesModelsWhenPrimaryIsOverloadedOrSlowForBothRoutes() throws Exception {
        var learner = user("USER");
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var requests = new ArrayList<java.util.concurrent.Future<HttpResponse<String>>>();
            for (String word : List.of("busy", "slowprimary")) {
                requests.add(executor.submit(() -> send("POST", LOOKUP, learner,
                        JSON.writeValueAsString(Map.of("word", word)))));
                requests.add(executor.submit(() -> send("POST", PRACTICE, learner,
                        JSON.writeValueAsString(Map.of("word", word, "sentence", "We adapt.")))));
            }
            for (var request : requests) {
                assertThat(request.get().statusCode()).isEqualTo(200);
            }
        }
    }

    @Test
    void recoversBothLearnerRoutesFromQuotaMissingModelAndBrokenConnection() throws Exception {
        var learner = user("USER");
        for (String failure : List.of("modelquota", "modelmissing", "modelgateway", "brokenconnection")) {
            var lookup = send("POST", LOOKUP, learner, JSON.writeValueAsString(Map.of("word", failure)));
            assertThat(lookup.statusCode()).as("lookup after %s", failure).isEqualTo(200);
            String original = "I recieved " + failure + ".";
            var practice = send("POST", PRACTICE, learner, JSON.writeValueAsString(Map.of("sentence", original)));
            assertThat(practice.statusCode()).as("spelling after %s", failure).isEqualTo(200);
            assertThat(body(practice).path("suggestedSentence").asString()).isEqualTo(original.replace("recieved", "received"));
        }
    }

    @Test
    void usesThePrimaryResultWhenTheAlternateFailsFirst() throws Exception {
        var learner = user("USER");
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var lookup = executor.submit(() -> send("POST", LOOKUP, learner, """
                    {"word":"lateprimary"}
                    """));
            var practice = executor.submit(() -> send("POST", PRACTICE, learner, """
                    {"sentence":"I recieved lateprimary."}
                    """));
            assertThat(lookup.get().statusCode()).isEqualTo(200);
            var spelling = practice.get();
            assertThat(spelling.statusCode()).isEqualTo(200);
            assertThat(body(spelling).path("suggestedSentence").asString()).isEqualTo("I received lateprimary.");
        }
    }

    @Test
    void stopsReadingGeminiAtFifteenSecondsAndLeavesNotebookAvailable() throws Exception {
        var learner = user("USER");
        long start = System.nanoTime();
        var response = send("POST", LOOKUP, learner, "{\"word\":\"slow\"}");
        var elapsed = Duration.ofNanos(System.nanoTime() - start);
        error(response, 504, "AI_PROVIDER_TIMEOUT");
        assertThat(elapsed.toMillis()).isBetween(14_000L, 20_000L);
        System.out.printf("Gemini stalled response returned HTTP 504 in %d ms%n", elapsed.toMillis());
        assertThat(send("GET", "/me/notebook", learner, null).statusCode()).isEqualTo(200);
    }

    @Test
    void savesOneSnapshotPerUserAndProtectsOwnership() throws Exception {
        var owner = user("USER");
        var other = user("USER");
        String word = newWord();
        assertThat(send("PUT", NOTEBOOK + "/" + word, owner, SNAPSHOT).statusCode()).isEqualTo(204);
        assertThat(send("PUT", NOTEBOOK + "/" + word.toUpperCase(Locale.ROOT), owner,
                SNAPSHOT.replace("thích nghi", "thay đổi")).statusCode()).isEqualTo(204);
        assertThat(body(send("GET", NOTEBOOK, owner, null)).size()).isEqualTo(1);
        assertThat(body(send("GET", NOTEBOOK, owner, null)).get(0).path("meaningVi").asString()).isEqualTo("thích nghi");
        assertThat(body(send("GET", NOTEBOOK, other, null)).size()).isZero();
        assertThat(send("DELETE", NOTEBOOK + "/" + word, other, null).statusCode()).isEqualTo(204);
        assertThat(body(send("GET", NOTEBOOK, owner, null)).size()).isEqualTo(1);
        assertThat(send("DELETE", NOTEBOOK + "/" + word.toUpperCase(Locale.ROOT), owner, null).statusCode()).isEqualTo(204);
        assertThat(body(send("GET", NOTEBOOK, owner, null)).size()).isZero();
    }

    @Test
    void handlesConcurrentSavesAndUsesPublishedFallback() throws Exception {
        var learner = user("USER");
        String word = newWord();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> send("PUT", NOTEBOOK + "/" + word, learner, SNAPSHOT));
            var second = executor.submit(() -> send("PUT", NOTEBOOK + "/" + word, learner, SNAPSHOT));
            assertThat(first.get().statusCode()).isEqualTo(204);
            assertThat(second.get().statusCode()).isEqualTo(204);
        }
        vocabulary(word, "PUBLISHED", "PUBLISHED");
        assertThat(send("PUT", NOTEBOOK + "/" + word, learner, SNAPSHOT).statusCode()).isEqualTo(204);
        assertThat(body(send("GET", NOTEBOOK, learner, null)).size()).isEqualTo(1);
        assertThat(body(send("GET", "/me/notebook", learner, null)).size()).isZero();

        String published = newWord();
        long id = vocabulary(published, "PUBLISHED", "PUBLISHED");
        assertThat(send("PUT", NOTEBOOK + "/" + published, learner, SNAPSHOT).statusCode()).isEqualTo(204);
        assertThat(body(send("GET", NOTEBOOK, learner, null)).size()).isEqualTo(1);
        assertThat(body(send("GET", "/me/notebook", learner, null)).get(0).path("id").asLong()).isEqualTo(id);
    }

    private AuthDtos.Session user(String role) {
        String email = UUID.randomUUID() + "@example.test";
        String password = "ai-integration-password";
        auth.register(new AuthDtos.Register("Học thử AI", email, password));
        long id = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
        users.add(id);
        if (!"USER".equals(role)) jdbc.update("UPDATE users SET role = ? WHERE id = ?", role, id);
        return auth.login(new AuthDtos.Login(email, password));
    }

    private long vocabulary(String word, String topicStatus, String wordStatus) {
        long topic = new SimpleJdbcInsert(jdbc).withTableName("topics").usingGeneratedKeyColumns("id")
                .executeAndReturnKey(Map.of("name", "Chủ đề AI kiểm thử", "status", topicStatus)).longValue();
        topics.add(topic);
        return addWord(topic, word, "nghĩa", wordStatus);
    }

    private long quizTopic() {
        long topic = new SimpleJdbcInsert(jdbc).withTableName("topics").usingGeneratedKeyColumns("id")
                .executeAndReturnKey(Map.of("name", "Quiz AI kiểm thử", "status", "PUBLISHED")).longValue();
        topics.add(topic);
        return topic;
    }

    private long addWord(long topic, String word, String meaning, String wordStatus) {
        return new SimpleJdbcInsert(jdbc).withTableName("vocabulary").usingGeneratedKeyColumns("id")
                .executeAndReturnKey(Map.of("topic_id", topic, "word", word, "meaning_vi", meaning,
                        "phonetic", "abc", "example_en", "Example.", "status", wordStatus)).longValue();
    }

    private HttpResponse<String> send(String method, String path, AuthDtos.Session session, String body)
            throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1" + path))
                .timeout(Duration.ofSeconds(25));
        if (session != null) request.header("Authorization", "Bearer " + session.accessToken());
        var publisher = HttpRequest.BodyPublishers.noBody();
        if (body != null) {
            request.header("Content-Type", "application/json");
            publisher = HttpRequest.BodyPublishers.ofString(body);
        }
        return http.send(request.method(method, publisher).build(), HttpResponse.BodyHandlers.ofString());
    }

    private void checkProviderError(AuthDtos.Session user, String word, int status, String code) throws Exception {
        var response = send("POST", LOOKUP, user, JSON.writeValueAsString(Map.of("word", word)));
        error(response, status, code);
        assertThat(response.body()).doesNotContain("raw-provider-details", "test-key");
    }

    private static void error(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as("API status for %s", code).isEqualTo(status);
        assertThat(body(response).path("code").asString()).isEqualTo(code);
    }

    private static JsonNode body(HttpResponse<String> response) {
        return JSON.readTree(response.body());
    }

    private static String newWord() {
        return "aiword" + UUID.randomUUID().toString().replaceAll("[^a-f]", "");
    }

    private static HttpServer stub() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/v1beta/models/test-model:generateContent", AiIntegrationTest::respond);
            server.createContext("/v1beta/models/test-fallback:generateContent", AiIntegrationTest::respond);
            server.createContext("/v1beta/models/test-draft:generateContent", AiIntegrationTest::respond);
            server.setExecutor(Thread::startVirtualThread);
            server.start();
            return server;
        } catch (IOException ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    private static void respond(HttpExchange exchange) throws IOException {
        try (exchange) {
            var request = JSON.readTree(exchange.getRequestBody());
            if (!"test-key".equals(exchange.getRequestHeaders().getFirst("x-goog-api-key"))
                    || !request.path("generationConfig").path("responseJsonSchema").isObject()) {
                write(exchange, 400, "{}");
                return;
            }
            var input = JSON.readTree(request.path("contents").path(0).path("parts").path(0).path("text").asString());
            int expectedBudget = input.has("sentence") ? 768 : 4096;
            if (request.path("generationConfig").path("maxOutputTokens").asInt() != expectedBudget) {
                write(exchange, 400, "{}");
                return;
            }
            String word = input.path("word").asString();
            boolean primary = exchange.getRequestURI().getPath().contains("/test-model:");
            String requestMarker = input.has("sentence") && !input.has("word")
                    ? input.path("sentence").asString().replace("I recieved ", "").replace(".", "") : word;
            if ("lateprimary".equals(requestMarker)) {
                if (!primary) {
                    write(exchange, 503, "{}");
                    return;
                }
                try {
                    Thread.sleep(Duration.ofSeconds(8));
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
            if (primary) {
                int modelFailure = switch (requestMarker) {
                    case "modelquota" -> 429;
                    case "modelmissing" -> 404;
                    case "modelgateway" -> 502;
                    case "authfailure" -> 403;
                    default -> 200;
                };
                if (modelFailure != 200) {
                    write(exchange, modelFailure, "{}");
                    return;
                }
                if ("brokenconnection".equals(requestMarker)) {
                    exchange.sendResponseHeaders(200, 100);
                    exchange.getResponseBody().write('{');
                    return;
                }
            }
            if (input.toString().contains("failovermarker")) {
                String model = exchange.getRequestURI().getPath().split("/")[3].split(":")[0];
                DRAFT_MODELS.add((input.isArray() ? "story:" : "quiz:") + model);
                if (model.equals("test-draft") && (!DRAFT_MODELS.contains("quiz:test-model") || input.isArray())) {
                    write(exchange, input.isArray() ? 503 : 429, "{}");
                    return;
                }
            }
            if (primary && word.equals("busy")) {
                write(exchange, 503, "{}");
                return;
            }
            if (word.equals("slow") || primary && word.equals("slowprimary")) {
                exchange.sendResponseHeaders(200, 0);
                exchange.getResponseBody().write('{');
                exchange.getResponseBody().flush();
                try {
                    Thread.sleep(Duration.ofSeconds(22));
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
                return;
            }
            int status = switch (word) {
                case "quota" -> 429;
                case "unavailable" -> 503;
                case "gateway" -> 504;
                default -> 200;
            };
            if (status != 200) {
                write(exchange, status, "{\"message\":\"raw-provider-details\"}");
                return;
            }
            String output;
            if (input.isArray()) {
                if (input.toString().contains("hiddenmarker")) {
                    write(exchange, 400, "{}");
                    return;
                }
                var sentences = new ArrayList<Map<String, String>>();
                for (var entry : input) {
                    String marker = entry.path("word").asString().equals("invalidmarker")
                            ? "{{999999}}" : entry.path("marker").asString();
                    sentences.add(Map.of("en", "I wrote " + marker + " in my notebook.",
                            "vi", "Tôi viết từ đó vào sổ tay."));
                }
                int count = input.toString().contains("shortmarker") ? 6 : 12;
                while (sentences.size() < count) {
                    sentences.add(Map.of("en", "I read it again.", "vi", "Tôi đọc lại từ đó."));
                }
                output = JSON.writeValueAsString(Map.of("title", "A Travel Notebook", "sentences", sentences));
            } else if (input.has("clozeWordIds")) {
                if (input.path("words").toString().contains("hiddenmarker")) {
                    write(exchange, 400, "{}");
                    return;
                }
                var cloze = new ArrayList<Map<String, Object>>();
                var quizWords = input.path("words").toString();
                boolean invalid = quizWords.contains("invalidmarker")
                        || (primary && quizWords.contains("failovermarker"));
                for (var id : input.path("clozeWordIds")) {
                    long targetId = invalid ? 0 : id.asLong();
                    cloze.add(Map.of("wordId", targetId, "sentence", "Question " + id.asLong() + ": Fill in ___.",
                            "explanationVi", "Giải thích đáp án."));
                }
                output = JSON.writeValueAsString(Map.of("title", "Quiz AI", "cloze", cloze));
            } else if (word.equals("malformed")) {
                output = "{bad-json";
            } else if (word.equals("incomplete")) {
                output = "{\"exampleEn\":123}";
            } else if (input.has("sentence") && !input.has("word")) {
                String sentence = input.path("sentence").asString();
                var issues = sentence.contains("recieved")
                        ? List.of(Map.of("fragment", "recieved", "type", "SPELLING", "explanationVi", "Viết received."))
                        : List.of();
                var feedback = new java.util.HashMap<String, Object>(Map.of("commentVi", "Kết quả chính tả.", "issues", issues,
                        "suggestedSentence", issues.isEmpty() ? "She goes home." : sentence.replace("recieved", "received"),
                        "translationVi", sentence.contains("recieved") ? "Tôi đã nhận được email của bạn." : "Cô ấy về nhà."));
                if (sentence.equals("missingtranslation")) feedback.remove("translationVi");
                if (sentence.equals("blanktranslation")) feedback.put("translationVi", "   ");
                output = JSON.writeValueAsString(feedback);
            } else if (input.has("sentence")) {
                var issues = input.path("sentence").asString().contains("She adapt")
                        ? List.of(Map.of("fragment", "adapt", "type", "GRAMMAR", "explanationVi", "Chia động từ."))
                        : List.of();
                output = JSON.writeValueAsString(Map.of("commentVi", "Nhận xét.", "issues", issues,
                        "suggestedSentence", "She adapts to change.", "translationVi", "Cô ấy thích nghi với thay đổi."));
            } else {
                output = """
                        {"meaningVi":"thích nghi","contextVi":"Khi có thay đổi","nuanceVi":"Khác adjust",
                        "exampleEn":"We adapt.","exampleVi":"Chúng tôi thích nghi."}
                        """;
            }
            write(exchange, 200, JSON.writeValueAsString(Map.of("candidates", List.of(Map.of("finishReason", "STOP",
                    "content", Map.of("parts", List.of(Map.of("text", output))))))));
        }
    }

    private static void write(HttpExchange exchange, int status, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }
}
