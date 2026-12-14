-- En sparad sökning, t.ex. "java stockholm", som körs automatiskt varje morgon
CREATE TABLE saved_search (
    id           BIGSERIAL PRIMARY KEY,
    name         VARCHAR(100) NOT NULL,
    query        VARCHAR(200) NOT NULL,
    last_run_at  TIMESTAMP WITH TIME ZONE,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL
);

-- Varje annons som en sparad sökning har hittat
CREATE TABLE saved_search_hit (
    id               BIGSERIAL PRIMARY KEY,
    saved_search_id  BIGINT        NOT NULL REFERENCES saved_search (id) ON DELETE CASCADE,
    ad_id            VARCHAR(100)  NOT NULL,
    title            VARCHAR(200)  NOT NULL,
    employer         VARCHAR(200),
    location         VARCHAR(200),
    deadline         DATE,
    url              VARCHAR(1000),
    seen             BOOLEAN       NOT NULL DEFAULT FALSE,
    found_at         TIMESTAMP WITH TIME ZONE NOT NULL,

    -- Samma annons sparas bara en gång per sökning
    CONSTRAINT uk_saved_search_hit UNIQUE (saved_search_id, ad_id)
);
