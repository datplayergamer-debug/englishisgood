package stu.edu.vn.improveyoureng.data.remote;

import androidx.test.platform.app.InstrumentationRegistry;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;
import stu.edu.vn.improveyoureng.BuildConfig;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.AuthSession;
import stu.edu.vn.improveyoureng.data.model.Topic;
import stu.edu.vn.improveyoureng.data.model.UserProfile;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository;
import static org.junit.Assert.*;
import static stu.edu.vn.improveyoureng.data.remote.RemoteAuthFlowTest.await;

public final class RemoteLearningRepositoryTest {
    @Test public void parsesLongIdsAndNullableFieldsAndRejectsMalformedLists() throws Exception {
        String json = "[{\"id\":9223372036854775807,\"topicId\":1,\"word\":\"achieve\","
                + "\"phonetic\":\"/əˈtʃiːv/\",\"meaningVi\":\"đạt được\",\"exampleEn\":\"Achieve a goal.\",\"exampleVi\":null}]";
        List<Vocabulary> words = ContentJson.list(new ApiClient.Response(200, json), ContentJson::vocabulary);
        assertEquals(Long.MAX_VALUE, words.get(0).id);
        assertEquals("đạt được", words.get(0).meaningVi);
        assertNull(words.get(0).exampleVi);
        assertTrue(ContentJson.list(new ApiClient.Response(200, "[]"), ContentJson::topic).isEmpty());
        for (String bad : Arrays.asList("{}", "[null]", json.replace("9223372036854775807", "9223372036854775808"))) {
            try {
                ContentJson.list(new ApiClient.Response(200, bad), ContentJson::vocabulary);
                fail("Accepted an invalid list");
            } catch (ApiClient.Failure error) {
                assertEquals("INVALID_RESPONSE", error.error.code);
            }
        }
    }

    @Test public void realApiRefreshesAfter401PersistsAndIsolatesNotebook() throws Exception {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("realLearning")));
        String url = BuildConfig.API_BASE_URL;
        String password = "learning-device-test-123";
        String firstEmail = "learning-device-a-" + UUID.randomUUID() + "@example.test";
        String secondEmail = "learning-device-b-" + UUID.randomUUID() + "@example.test";
        RemoteAuthFlowTest.MemoryStore store = new RemoteAuthFlowTest.MemoryStore();
        RemoteAuthRepository initial = new RemoteAuthRepository(url, store, () -> {});
        RemoteAuthFlowTest.<Void>await(cb -> initial.register("Học viên A", firstEmail, password, cb));
        RemoteAuthFlowTest.<Void>await(cb -> initial.register("Học viên B", secondEmail, password, cb));
        RemoteAuthFlowTest.<UserProfile>await(cb -> initial.login(firstEmail, password, cb));
        AuthSession first = store.value;
        // Trigger a real HTTP 401 while leaving the original refresh token valid.
        store.value = new AuthSession("rejected-test-access", first.expiresAt, first.refreshToken,
                first.refreshExpiresAt, first.user);
        RemoteAuthRepository auth = new RemoteAuthRepository(url, store, () -> {});
        RemoteTopicRepository topics = new RemoteTopicRepository(auth);
        RemoteNotebookRepository notebook = new RemoteNotebookRepository(auth);
        Topic topic = success(topics::getTopics).get(0);
        assertFalse("Refresh token was not rotated", first.refreshToken.equals(store.value.refreshToken));
        List<Vocabulary> words = RemoteLearningRepositoryTest.<Vocabulary>success(cb -> topics.getVocabulary(topic.id, cb));
        assertEquals(topic.wordCount, words.size());
        Vocabulary word = words.get(0);
        assertTrue(success(notebook::getSavedWords).isEmpty());
        for (int attempt = 0; attempt < 2; attempt++) {
            List<Vocabulary> saved = success(cb -> notebook.save(word, cb));
            assertEquals(1, saved.size());
            assertEquals(word.id, saved.get(0).id);
        }

        RemoteAuthRepository offline = new RemoteAuthRepository("http://127.0.0.1:1/api/v1", store, () -> {});
        assertEquals("NETWORK_ERROR", failure(new RemoteNotebookRepository(offline)::getSavedWords).code);
        assertTrue(offline.hasSession());
        assertEquals(1, success(notebook::getSavedWords).size());

        // Hold a completed response while the user leaves A. It must never reach the new screen.
        CountDownLatch received = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch staleCallback = new CountDownLatch(1);
        auth.content(call -> {
            List<Vocabulary> saved = ContentJson.list(call.send("GET", "/me/notebook"), ContentJson::vocabulary);
            received.countDown();
            assertTrue(release.await(10, TimeUnit.SECONDS));
            return saved;
        }, new TopicRepository.Callback<Vocabulary>() {
            @Override public void onSuccess(List<Vocabulary> items) { staleCallback.countDown(); }
            @Override public void onError(ApiError error) { staleCallback.countDown(); }
        });
        assertTrue(received.await(20, TimeUnit.SECONDS));
        String oldRefresh = store.value.refreshToken;
        auth.logout(new AuthRepository.Callback<String>() {
            @Override public void onSuccess(String result) {}
            @Override public void onError(ApiError error) {}
        });
        RemoteAuthFlowTest.<UserProfile>await(cb -> {
            TopicRepository.Request request = auth.login(secondEmail, password, cb);
            release.countDown();
            return request;
        });
        assertEquals(1, staleCallback.getCount());
        try {
            new ApiClient(url).call("POST", "/auth/refresh", new JSONObject().put("refreshToken", oldRefresh), null);
            fail("Queued logout did not revoke the previous account");
        } catch (ApiClient.Failure error) {
            assertEquals(401, error.status);
        }
        assertTrue(success(notebook::getSavedWords).isEmpty());
        assertTrue(RemoteLearningRepositoryTest.<Vocabulary>success(cb -> notebook.remove(word.id, cb)).isEmpty());
        await(auth::logout);
        RemoteAuthFlowTest.<UserProfile>await(cb -> auth.login(firstEmail, password, cb));
        assertEquals(word.id, success(notebook::getSavedWords).get(0).id);
        assertTrue(RemoteLearningRepositoryTest.<Vocabulary>success(cb -> notebook.remove(word.id, cb)).isEmpty());

        revoke(store.value.accessToken);
        assertEquals("AUTH_REQUIRED", failure(notebook::getSavedWords).code);
        assertFalse(auth.hasSession());
        assertNull(store.value);
    }

    public static void revoke(String access) throws Exception {
        new ApiClient(BuildConfig.API_BASE_URL).call("POST", "/auth/logout", null, access);
    }

    private static <T> List<T> success(Function<TopicRepository.Callback<T>, TopicRepository.Request> start) throws Exception {
        Result<T> result = new Result<>();
        start.apply(result);
        assertTrue("Request timed out", result.done.await(25, TimeUnit.SECONDS));
        assertNull(result.error.get() == null ? "" : result.error.get().code, result.error.get());
        return result.value.get();
    }

    private static ApiError failure(Function<TopicRepository.Callback<Vocabulary>, TopicRepository.Request> start) throws Exception {
        Result<Vocabulary> result = new Result<>();
        start.apply(result);
        assertTrue("Request timed out", result.done.await(25, TimeUnit.SECONDS));
        assertNotNull(result.error.get());
        return result.error.get();
    }

    private static final class Result<T> implements TopicRepository.Callback<T> {
        final CountDownLatch done = new CountDownLatch(1);
        final AtomicReference<List<T>> value = new AtomicReference<>();
        final AtomicReference<ApiError> error = new AtomicReference<>();
        @Override public void onSuccess(List<T> items) { value.set(items); done.countDown(); }
        @Override public void onError(ApiError failure) { error.set(failure); done.countDown(); }
    }
}
