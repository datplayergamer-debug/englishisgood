package stu.edu.vn.improveyoureng.data.remote;

import java.util.Iterator;
import java.util.List;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.Story;
import stu.edu.vn.improveyoureng.data.model.Topic;
import stu.edu.vn.improveyoureng.data.repository.AuthRepository;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;
import stu.edu.vn.improveyoureng.data.repository.TopicRepository;

public final class RemoteTopicRepository implements TopicRepository {
    private final RemoteAuthRepository auth;

    private final RemoteStoryRepository stories;

    public RemoteTopicRepository(RemoteAuthRepository auth) { this(auth, null); }

    public RemoteTopicRepository(RemoteAuthRepository auth, RemoteStoryRepository stories) {
        this.auth = auth;
        this.stories = stories;
    }

    @Override public Request getTopics(Callback<Topic> callback) {
        long owner = auth.currentUserId();
        return auth.learning("/topics", response -> ContentJson.list(response, ContentJson::topic),
                new AuthRepository.Callback<List<Topic>>() {
                    @Override public void onSuccess(List<Topic> topics) {
                        callback.onSuccess(topics);
                        if (stories != null) prefetch(owner, topics.iterator());
                    }

                    @Override public void onError(ApiError error) { callback.onError(error); }
                });
    }

    @Override public Request getVocabulary(long topicId, Callback<Vocabulary> callback) {
        return auth.learning("/topics/" + topicId + "/vocabulary",
                response -> ContentJson.list(response, ContentJson::vocabulary), forward(callback));
    }

    private void prefetch(long owner, Iterator<Topic> topics) {
        if (!topics.hasNext() || !auth.canPrefetchLearning(owner)) return;
        long topic = topics.next().id;
        getVocabulary(topic, new Callback<Vocabulary>() {
            @Override public void onSuccess(List<Vocabulary> words) { prefetchStories(owner, topic, topics); }
            @Override public void onError(ApiError error) { prefetchStories(owner, topic, topics); }
        });
    }

    private void prefetchStories(long owner, long topic, Iterator<Topic> topics) {
        if (!auth.canPrefetchLearning(owner)) return;
        stories.list(topic, new AuthRepository.Callback<List<Story.Summary>>() {
            @Override public void onSuccess(List<Story.Summary> items) {
                prefetchStory(owner, topic, items.iterator(), topics);
            }

            @Override public void onError(ApiError error) { prefetch(owner, topics); }
        });
    }

    private void prefetchStory(long owner, long topic, Iterator<Story.Summary> items, Iterator<Topic> topics) {
        if (!auth.canPrefetchLearning(owner)) return;
        if (!items.hasNext()) {
            prefetch(owner, topics);
            return;
        }
        stories.read(topic, items.next().id, new AuthRepository.Callback<Story.Reading>() {
            @Override public void onSuccess(Story.Reading reading) { prefetchStory(owner, topic, items, topics); }
            @Override public void onError(ApiError error) { prefetchStory(owner, topic, items, topics); }
        });
    }

    private static <T> AuthRepository.Callback<List<T>> forward(Callback<T> callback) {
        return new AuthRepository.Callback<List<T>>() {
            @Override public void onSuccess(List<T> items) { callback.onSuccess(items); }
            @Override public void onError(ApiError error) { callback.onError(error); }
        };
    }
}
