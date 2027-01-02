-- Platform-wide common medicine catalogue. Institutions import entries into their own
-- tenant catalogue; prices, reorder thresholds and stock remain institution-specific.
CREATE TABLE common_medication (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(120) NOT NULL,
    strength        VARCHAR(40),
    form            VARCHAR(20) NOT NULL,
    dispensing_unit VARCHAR(20) NOT NULL,
    is_active       BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_common_medication
    ON common_medication (lower(name), lower(coalesce(strength, '')), form);

-- Seed the shared catalogue from the starter medicines already installed by V13.
INSERT INTO common_medication (name, strength, form, dispensing_unit)
SELECT DISTINCT ON (lower(name), lower(coalesce(strength, '')), form)
       name, strength, form, dispensing_unit
FROM medication
ORDER BY lower(name), lower(coalesce(strength, '')), form, id;
