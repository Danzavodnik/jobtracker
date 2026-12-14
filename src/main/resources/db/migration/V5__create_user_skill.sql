-- Användarens färdigheter, t.ex. "Java", "SQL", "Spring"
CREATE TABLE user_skill (
    id       BIGSERIAL PRIMARY KEY,
    user_id  BIGINT      NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    name     VARCHAR(50) NOT NULL
);

-- Samma färdighet bara en gång per användare, oavsett stora/små bokstäver ("Java" = "java").
-- Ett index på ett uttryck, lower(name), i stället för direkt på kolumnen.
CREATE UNIQUE INDEX uk_user_skill_user_name ON user_skill (user_id, lower(name));
