-- The baseline's teaching_room.name and tch_course.room use utf8mb4_general_ci.
-- A new database may default to utf8mb4_0900_ai_ci. COALESCE over those two collations
-- in academic_slot otherwise yields a result with no usable collation for equality.
ALTER TABLE lesson_slot
    MODIFY COLUMN room VARCHAR(60) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL;
