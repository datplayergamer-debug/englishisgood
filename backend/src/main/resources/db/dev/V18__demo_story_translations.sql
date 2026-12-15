UPDATE stories
SET translation_vi = 'Mai muốn nói tiếng Anh ở câu lạc bộ của trường.
Mục tiêu đầu tiên của cô là tự giới thiệu mà không nhìn vào ghi chú.
Cô tập thói quen đọc một đoạn văn ngắn mỗi sáng.
Sau bữa sáng, cô luyện đọc to các từ mới.
Anh trai cô vừa rửa bát vừa nghe.
Anh chỉ cho cô cách cải thiện phát âm bằng cách nghe một đoạn ghi âm.
Đến thứ Sáu, Mai cảm thấy đủ tự tin để cất ghi chú đi.
Cô hít một hơi thật sâu trước khi nói.
Một thành viên mới hỏi cô về cuốn sách cô yêu thích.
Mai trả lời bằng tiếng Anh và mỉm cười trên đường trở về chỗ ngồi.'
WHERE topic_id = 1 AND title = 'Ten Minutes a Day' AND replaces_story_id IS NULL
  AND body_template LIKE 'Mai wanted to speak English at her school club.%';

UPDATE stories
SET translation_vi = 'Linh bay đến Malaysia cùng người em họ vào sáng thứ Sáu.
Họ để hộ chiếu của cả hai trong một chiếc túi nhỏ do Linh mang.
Tại sân bay, họ đứng cạnh băng chuyền chờ hành lý.
Điểm đến của họ là George Town, ở bên kia cây cầu nối với đất liền.
Họ mua hai vé xe buýt và tìm được chỗ ngồi cạnh cửa sổ.
Chuyến đi mất khoảng một giờ.
Sau khi nhận phòng, họ đi khám phá những con phố gần khách sạn.
Linh dừng lại chụp ảnh một ngôi nhà màu xanh.
Em họ cô hỏi một người bán hàng xem sáng hôm sau có thể ăn sáng ở đâu.
Họ đánh dấu cửa hàng trên bản đồ trước khi đi bộ về khách sạn.'
WHERE topic_id = 3 AND title = 'A Weekend in George Town' AND replaces_story_id IS NULL
  AND body_template LIKE 'Linh flew to Malaysia with her cousin on Friday morning.%';
