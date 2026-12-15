INSERT INTO stories (topic_id, title, body_template, status, sentence_count) VALUES
(1, 'Ten Minutes a Day', 'Mai wanted to speak English at her school club.
Her first {{1}} was to introduce herself without reading from her notes.
She built a {{2}} of reading one short paragraph every morning.
After breakfast, she {{3}} saying the new words aloud.
Her brother listened while he washed the dishes.
He showed her how to {{4}} her pronunciation by listening to a recording.
On Friday, Mai felt {{5}} enough to put her notes away.
She took a deep breath before she spoke.
A new member asked her a question about her favorite book.
Mai answered in English and smiled on her way back to her seat.', 'PUBLISHED', 10);

SET @demo_story_id = LAST_INSERT_ID();
INSERT INTO story_keywords (story_id, topic_id, vocabulary_id, blank_number, answer_form) VALUES
(@demo_story_id, 1, 106, 1, 'goal'),
(@demo_story_id, 1, 103, 2, 'habit'),
(@demo_story_id, 1, 104, 3, 'practiced'),
(@demo_story_id, 1, 105, 4, 'improve'),
(@demo_story_id, 1, 102, 5, 'confident');

INSERT INTO stories (topic_id, title, body_template, status, sentence_count) VALUES
(3, 'A Weekend in George Town', 'Linh flew to Malaysia with her cousin on Friday morning.
They kept each {{1}} in a small bag that Linh carried.
At the airport, they waited for their {{2}} by the belt.
Their {{3}} was George Town, across the bridge from the mainland.
They bought two bus {{4}} and found seats by the window.
The {{5}} took about an hour.
After checking in, they {{6}} the streets near their hotel.
Linh stopped to take a picture of a blue house.
Her cousin asked a shopkeeper where to find breakfast the next morning.
They marked the shop on their map before walking back to the hotel.', 'PUBLISHED', 10);

SET @demo_story_id = LAST_INSERT_ID();
INSERT INTO story_keywords (story_id, topic_id, vocabulary_id, blank_number, answer_form) VALUES
(@demo_story_id, 3, 304, 1, 'passport'),
(@demo_story_id, 3, 303, 2, 'luggage'),
(@demo_story_id, 3, 302, 3, 'destination'),
(@demo_story_id, 3, 306, 4, 'tickets'),
(@demo_story_id, 3, 301, 5, 'journey'),
(@demo_story_id, 3, 305, 6, 'explored');
