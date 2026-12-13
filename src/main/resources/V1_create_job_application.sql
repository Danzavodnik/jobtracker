CREATE TABLE job_application (
    id           BIGSERIAL PRIMARY KEY,
    title        VARCHAR(200)  NOT NULL,
    company      VARCHAR(200)  NOT NULL,
    location     VARCHAR(200),
    url          VARCHAR(1000),
    status       VARCHAR(20)   NOT NULL,
    source       VARCHAR(20)   NOT NULL,
    external_id  VARCHAR(100),
    deadline     DATE,
    notes        TEXT,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at   TIMESTAMP WITH TIME ZONE NOT NULL
);