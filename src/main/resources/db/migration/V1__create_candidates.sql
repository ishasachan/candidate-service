CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE TABLE candidates (
    id                  uuid         PRIMARY KEY,
    full_name           varchar(200) NOT NULL,
    email               varchar(254) NOT NULL,
    phone               varchar(20),
    location            varchar(200),
    current_title       varchar(200),
    years_of_experience integer      NOT NULL,
    status              varchar(20)  NOT NULL,
    version             integer      NOT NULL,
    created_at          timestamptz  NOT NULL,
    updated_at          timestamptz  NOT NULL,
    CONSTRAINT uq_candidates_email UNIQUE (email),
    CONSTRAINT ck_candidates_email_lowercase CHECK (email = lower(email)),
    CONSTRAINT ck_candidates_experience CHECK (years_of_experience BETWEEN 0 AND 70),
    CONSTRAINT ck_candidates_status CHECK
        (status IN ('NEW', 'SCREENING', 'INTERVIEWING', 'OFFERED', 'HIRED', 'REJECTED'))
);

CREATE TABLE candidate_skills (
    candidate_id uuid        NOT NULL REFERENCES candidates (id) ON DELETE CASCADE,
    skill        varchar(50) NOT NULL,
    PRIMARY KEY (candidate_id, skill)
);

-- Trigram indexes let PostgreSQL use an index for "contains" searches (LIKE '%term%').
CREATE INDEX ix_candidates_name_trgm     ON candidates USING gin (lower(full_name) gin_trgm_ops);
CREATE INDEX ix_candidates_email_trgm    ON candidates USING gin (lower(email) gin_trgm_ops);
CREATE INDEX ix_candidates_title_trgm    ON candidates USING gin (lower(current_title) gin_trgm_ops);
CREATE INDEX ix_candidates_location_trgm ON candidates USING gin (lower(location) gin_trgm_ops);

-- Default sort order, newest first.
CREATE INDEX ix_candidates_created_at ON candidates (created_at DESC, id);
CREATE INDEX ix_candidate_skills_skill ON candidate_skills (skill, candidate_id);
