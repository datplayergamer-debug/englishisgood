INSERT INTO topics (id, name, description, status) VALUES
(1, 'Đời sống hằng ngày', 'Những từ nhỏ, dùng trong mọi cuộc trò chuyện.', 'PUBLISHED'),
(2, 'Công nghệ thông tin', 'Từ vựng quen thuộc trong thế giới công nghệ.', 'PUBLISHED'),
(3, 'Du lịch và khám phá', 'Tự tin hơn trên mỗi hành trình.', 'PUBLISHED');

INSERT INTO vocabulary (id, topic_id, word, phonetic, meaning_vi, example_en, example_vi, status) VALUES
(101, 1, 'achieve', '/əˈtʃiːv/', 'đạt được', 'She worked hard to achieve her goal.', 'Cô ấy chăm chỉ để đạt mục tiêu.', 'PUBLISHED'),
(102, 1, 'confident', '/ˈkɒnfɪdənt/', 'tự tin', 'I feel confident today.', 'Hôm nay tôi thấy tự tin.', 'PUBLISHED'),
(103, 1, 'habit', '/ˈhæbɪt/', 'thói quen', 'Reading is a good habit.', 'Đọc sách là một thói quen tốt.', 'PUBLISHED'),
(104, 1, 'practice', '/ˈpræktɪs/', 'luyện tập', 'We practice English every day.', 'Chúng tôi luyện tiếng Anh mỗi ngày.', 'PUBLISHED'),
(105, 1, 'improve', '/ɪmˈpruːv/', 'cải thiện', 'I want to improve my English.', 'Tôi muốn cải thiện tiếng Anh.', 'PUBLISHED'),
(106, 1, 'goal', '/ɡəʊl/', 'mục tiêu', 'My goal is to read a book in English.', 'Mục tiêu của tôi là đọc một cuốn sách tiếng Anh.', 'PUBLISHED'),
(201, 2, 'software', '/ˈsɒftweə/', 'phần mềm', 'This software is easy to use.', 'Phần mềm này dễ sử dụng.', 'PUBLISHED'),
(202, 2, 'hardware', '/ˈhɑːdweə/', 'phần cứng', 'We need new hardware.', 'Chúng tôi cần phần cứng mới.', 'PUBLISHED'),
(203, 2, 'database', '/ˈdeɪtəbeɪs/', 'cơ sở dữ liệu', 'The database stores vocabulary.', 'Cơ sở dữ liệu lưu từ vựng.', 'PUBLISHED'),
(204, 2, 'network', '/ˈnetwɜːk/', 'mạng', 'The network is slow today.', 'Hôm nay mạng chậm.', 'PUBLISHED'),
(205, 2, 'developer', '/dɪˈveləpə/', 'lập trình viên', 'She is a software developer.', 'Cô ấy là lập trình viên phần mềm.', 'PUBLISHED'),
(206, 2, 'device', '/dɪˈvaɪs/', 'thiết bị', 'Connect your device to the computer.', 'Kết nối thiết bị với máy tính.', 'PUBLISHED'),
(301, 3, 'journey', '/ˈdʒɜːni/', 'hành trình', 'Our journey starts tomorrow.', 'Hành trình của chúng tôi bắt đầu ngày mai.', 'PUBLISHED'),
(302, 3, 'destination', '/ˌdestɪˈneɪʃən/', 'điểm đến', 'Da Nang is our destination.', 'Đà Nẵng là điểm đến của chúng tôi.', 'PUBLISHED'),
(303, 3, 'luggage', '/ˈlʌɡɪdʒ/', 'hành lý', 'Please check your luggage.', 'Vui lòng kiểm tra hành lý.', 'PUBLISHED'),
(304, 3, 'passport', '/ˈpɑːspɔːt/', 'hộ chiếu', 'Keep your passport safe.', 'Hãy giữ hộ chiếu cẩn thận.', 'PUBLISHED'),
(305, 3, 'explore', '/ɪkˈsplɔː/', 'khám phá', 'We explore the old town.', 'Chúng tôi khám phá phố cổ.', 'PUBLISHED'),
(306, 3, 'ticket', '/ˈtɪkɪt/', 'vé', 'I bought a train ticket.', NULL, 'PUBLISHED');

INSERT INTO topics (id, name, description, status) VALUES
(90, 'Chủ đề nháp', NULL, 'DRAFT'), (91, 'Chủ đề đã ẩn', NULL, 'HIDDEN');
INSERT INTO vocabulary (id, topic_id, word, phonetic, meaning_vi, example_en, example_vi, status) VALUES
(901, 1, 'draft', '/drɑːft/', 'bản nháp', 'This is a draft.', NULL, 'DRAFT'),
(902, 1, 'hidden', '/ˈhɪdn/', 'đã ẩn', 'The word is hidden.', NULL, 'HIDDEN');
