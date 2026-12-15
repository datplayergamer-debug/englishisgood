package stu.edu.vn.improveyoureng.data.repository;

import android.os.Handler;
import android.os.Looper;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import stu.edu.vn.improveyoureng.data.model.ApiError;
import stu.edu.vn.improveyoureng.data.model.Topic;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;

public final class MockTopicRepository implements TopicRepository {
    public enum Scenario { SUCCESS, EMPTY, ERROR_ONCE }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Scenario topicsScenario;
    private Scenario vocabularyScenario;
    private final List<Topic> topics = Collections.unmodifiableList(Arrays.asList(
            new Topic(1, "Đời sống hằng ngày", "Những từ nhỏ, dùng trong mọi cuộc trò chuyện.", 6),
            new Topic(2, "Công nghệ thông tin", "Từ vựng quen thuộc trong thế giới công nghệ.", 6),
            new Topic(3, "Du lịch và khám phá", "Tự tin hơn trên mỗi hành trình.", 6)));
    private final List<Vocabulary> vocabulary = Collections.unmodifiableList(Arrays.asList(
            new Vocabulary(101, 1, "achieve", "/əˈtʃiːv/", "đạt được", "She worked hard to achieve her goal.", "Cô ấy chăm chỉ để đạt mục tiêu."),
            new Vocabulary(102, 1, "confident", "/ˈkɒnfɪdənt/", "tự tin", "I feel confident today.", "Hôm nay tôi thấy tự tin."),
            new Vocabulary(103, 1, "habit", "/ˈhæbɪt/", "thói quen", "Reading is a good habit.", "Đọc sách là một thói quen tốt."),
            new Vocabulary(104, 1, "practice", "/ˈpræktɪs/", "luyện tập", "We practice English every day.", "Chúng tôi luyện tiếng Anh mỗi ngày."),
            new Vocabulary(105, 1, "improve", "/ɪmˈpruːv/", "cải thiện", "I want to improve my English.", "Tôi muốn cải thiện tiếng Anh."),
            new Vocabulary(106, 1, "goal", "/ɡəʊl/", "mục tiêu", "My goal is to read a book in English.", "Mục tiêu của tôi là đọc một cuốn sách tiếng Anh."),
            new Vocabulary(201, 2, "software", "/ˈsɒftweə/", "phần mềm", "This software is easy to use.", "Phần mềm này dễ sử dụng."),
            new Vocabulary(202, 2, "hardware", "/ˈhɑːdweə/", "phần cứng", "We need new hardware.", "Chúng tôi cần phần cứng mới."),
            new Vocabulary(203, 2, "database", "/ˈdeɪtəbeɪs/", "cơ sở dữ liệu", "The database stores vocabulary.", "Cơ sở dữ liệu lưu từ vựng."),
            new Vocabulary(204, 2, "network", "/ˈnetwɜːk/", "mạng", "The network is slow today.", "Hôm nay mạng chậm."),
            new Vocabulary(205, 2, "developer", "/dɪˈveləpə/", "lập trình viên", "She is a software developer.", "Cô ấy là lập trình viên phần mềm."),
            new Vocabulary(206, 2, "device", "/dɪˈvaɪs/", "thiết bị", "Connect your device to the computer.", "Kết nối thiết bị với máy tính."),
            new Vocabulary(301, 3, "journey", "/ˈdʒɜːni/", "hành trình", "Our journey starts tomorrow.", "Hành trình của chúng tôi bắt đầu ngày mai."),
            new Vocabulary(302, 3, "destination", "/ˌdestɪˈneɪʃən/", "điểm đến", "Da Nang is our destination.", "Đà Nẵng là điểm đến của chúng tôi."),
            new Vocabulary(303, 3, "luggage", "/ˈlʌɡɪdʒ/", "hành lý", "Please check your luggage.", "Vui lòng kiểm tra hành lý."),
            new Vocabulary(304, 3, "passport", "/ˈpɑːspɔːt/", "hộ chiếu", "Keep your passport safe.", "Hãy giữ hộ chiếu cẩn thận."),
            new Vocabulary(305, 3, "explore", "/ɪkˈsplɔː/", "khám phá", "We explore the old town.", "Chúng tôi khám phá phố cổ."),
            new Vocabulary(306, 3, "ticket", "/ˈtɪkɪt/", "vé", "I bought a train ticket.", null)));

    public MockTopicRepository() {
        this(Scenario.SUCCESS, Scenario.SUCCESS);
    }

    public MockTopicRepository(Scenario topicsScenario, Scenario vocabularyScenario) {
        this.topicsScenario = topicsScenario;
        this.vocabularyScenario = vocabularyScenario;
    }

    @Override
    public Request getTopics(Callback<Topic> callback) {
        Scenario scenario = topicsScenario;
        if (scenario == Scenario.ERROR_ONCE) topicsScenario = Scenario.SUCCESS;
        return deliver(callback, topics, scenario, null);
    }

    @Override
    public Request getVocabulary(long topicId, Callback<Vocabulary> callback) {
        if (topicId <= 0) {
            return deliver(callback, Collections.emptyList(), Scenario.SUCCESS,
                    new ApiError("VALIDATION_ERROR", "Mã chủ đề không hợp lệ."));
        }
        boolean exists = false;
        for (Topic topic : topics) if (topic.id == topicId) exists = true;
        if (!exists) {
            return deliver(callback, Collections.emptyList(), Scenario.SUCCESS,
                    new ApiError("NOT_FOUND", "Chủ đề không tồn tại hoặc chưa được xuất bản."));
        }
        List<Vocabulary> items = new ArrayList<>();
        for (Vocabulary item : vocabulary) if (item.topicId == topicId) items.add(item);
        Scenario scenario = vocabularyScenario;
        if (scenario == Scenario.ERROR_ONCE) vocabularyScenario = Scenario.SUCCESS;
        return deliver(callback, Collections.unmodifiableList(items), scenario, null);
    }

    private <T> Request deliver(Callback<T> callback, List<T> items, Scenario scenario, ApiError error) {
        Runnable result = () -> {
            if (error != null) callback.onError(error);
            else if (scenario == Scenario.ERROR_ONCE) callback.onError(
                    new ApiError("SERVICE_UNAVAILABLE", "Chưa tải được dữ liệu mẫu. Hãy thử lại."));
            else callback.onSuccess(scenario == Scenario.EMPTY ? Collections.emptyList() : items);
        };
        handler.postDelayed(result, 450);
        return () -> handler.removeCallbacks(result);
    }
}
