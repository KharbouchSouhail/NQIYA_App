-- V4: NQIYA pilot — Morocco localisation, timeline, impact, review, badges, organisations.
-- Additive and idempotent where possible so a partially migrated database can be repaired.

-- ---------------------------------------------------------------- cities
CREATE TABLE IF NOT EXISTS city (
    id          BIGSERIAL PRIMARY KEY,
    slug        VARCHAR(40)  NOT NULL UNIQUE,
    name        VARCHAR(80)  NOT NULL,
    country     VARCHAR(2)   NOT NULL DEFAULT 'MA',
    center_lat  DOUBLE PRECISION NOT NULL,
    center_lng  DOUBLE PRECISION NOT NULL,
    zoom        INTEGER      NOT NULL DEFAULT 13 CHECK (zoom BETWEEN 3 AND 19),
    active      BOOLEAN      NOT NULL DEFAULT TRUE
);

INSERT INTO city (slug, name, country, center_lat, center_lng, zoom) VALUES
    ('casablanca', 'Casablanca', 'MA', 33.5731, -7.5898, 13),
    ('rabat',      'Rabat',      'MA', 34.0209, -6.8416, 13),
    ('marrakech',  'Marrakech',  'MA', 31.6295, -7.9811, 13),
    ('tanger',     'Tanger',     'MA', 35.7595, -5.8340, 13),
    ('agadir',     'Agadir',     'MA', 30.4278, -9.5981, 13),
    ('fes',        'Fès',        'MA', 34.0331, -5.0003, 13),
    ('meknes',     'Meknès',     'MA', 33.8935, -5.5473, 13),
    ('oujda',      'Oujda',      'MA', 34.6814, -1.9086, 13),
    ('mohammedia', 'Mohammedia', 'MA', 33.6861, -7.3829, 13)
ON CONFLICT (slug) DO NOTHING;

-- ---------------------------------------------------------------- neighbourhoods
-- Rectangles approximatifs : suffisants pour compter les communautes touchees sans
-- dependre d'un service de geocodage externe. Extensible ville par ville.
CREATE TABLE IF NOT EXISTS neighborhood (
    id       BIGSERIAL PRIMARY KEY,
    city_id  BIGINT NOT NULL REFERENCES city (id) ON DELETE CASCADE,
    name     VARCHAR(80) NOT NULL,
    min_lat  DOUBLE PRECISION NOT NULL,
    max_lat  DOUBLE PRECISION NOT NULL,
    min_lng  DOUBLE PRECISION NOT NULL,
    max_lng  DOUBLE PRECISION NOT NULL,
    CONSTRAINT uq_neighborhood UNIQUE (city_id, name)
);
CREATE INDEX IF NOT EXISTS idx_neighborhood_city ON neighborhood (city_id);

INSERT INTO neighborhood (city_id, name, min_lat, max_lat, min_lng, max_lng)
SELECT c.id, v.name, v.min_lat, v.max_lat, v.min_lng, v.max_lng
FROM city c
JOIN (VALUES
    ('Aïn Diab',        33.5600, 33.6150, -7.7200, -7.6500),
    ('Anfa',            33.5750, 33.6100, -7.6600, -7.6100),
    ('Maarif',          33.5750, 33.5980, -7.6500, -7.6150),
    ('Gauthier',        33.5820, 33.6000, -7.6350, -7.6050),
    ('Sidi Belyout',    33.5880, 33.6120, -7.6280, -7.5850),
    ('Roches Noires',   33.5950, 33.6180, -7.6050, -7.5600),
    ('Hay Mohammadi',   33.5780, 33.6080, -7.5620, -7.5250),
    ('Aïn Sebaâ',       33.6000, 33.6400, -7.5550, -7.5000),
    ('Sidi Moumen',     33.5750, 33.6300, -7.5350, -7.4700),
    ('Hay Hassani',     33.5400, 33.5900, -7.7000, -7.6250),
    ('Oasis',           33.5400, 33.5700, -7.6600, -7.6200),
    ('CIL',             33.5550, 33.5780, -7.6750, -7.6450),
    ('Bourgogne',       33.5780, 33.6000, -7.6400, -7.6150),
    ('Mers Sultan',     33.5650, 33.5880, -7.6300, -7.6000),
    ('Belvédère',       33.5750, 33.6000, -7.6100, -7.5750),
    ('Derb Sultan',     33.5600, 33.5850, -7.6200, -7.5850),
    ('Sidi Maârouf',    33.4950, 33.5550, -7.6800, -7.5950),
    ('Californie',      33.5150, 33.5550, -7.6600, -7.5950),
    ('Aïn Chock',       33.5150, 33.5750, -7.6100, -7.5500),
    ('Ben M''Sik',      33.5400, 33.5850, -7.5850, -7.5250),
    ('Sbata',           33.5400, 33.5700, -7.5950, -7.5500),
    ('Sidi Othmane',    33.5400, 33.5850, -7.5500, -7.5000),
    ('Beauséjour',      33.5600, 33.5850, -7.6650, -7.6350),
    ('Palmier',         33.5650, 33.5900, -7.6550, -7.6200)
) AS v(name, min_lat, max_lat, min_lng, max_lng) ON TRUE
WHERE c.slug = 'casablanca'
ON CONFLICT (city_id, name) DO NOTHING;

-- ---------------------------------------------------------------- spot extensions
ALTER TABLE spot ADD COLUMN IF NOT EXISTS category VARCHAR(16) NOT NULL DEFAULT 'WASTE';
ALTER TABLE spot ADD COLUMN IF NOT EXISTS is_demo BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE spot ADD COLUMN IF NOT EXISTS city VARCHAR(40) NOT NULL DEFAULT 'casablanca';
ALTER TABLE spot ADD COLUMN IF NOT EXISTS neighborhood VARCHAR(80);
ALTER TABLE spot ADD COLUMN IF NOT EXISTS confirmations INTEGER NOT NULL DEFAULT 0;
ALTER TABLE spot ADD COLUMN IF NOT EXISTS last_confirmed_at TIMESTAMPTZ;
ALTER TABLE spot ADD COLUMN IF NOT EXISTS kg_estimate_low DOUBLE PRECISION;
ALTER TABLE spot ADD COLUMN IF NOT EXISTS kg_estimate_high DOUBLE PRECISION;
ALTER TABLE spot ADD COLUMN IF NOT EXISTS review_required BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE spot ADD COLUMN IF NOT EXISTS review_note VARCHAR(300);
ALTER TABLE spot ADD COLUMN IF NOT EXISTS expired_at TIMESTAMPTZ;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'spot_category_check') THEN
        ALTER TABLE spot ADD CONSTRAINT spot_category_check
            CHECK (category IN ('WASTE', 'SCHOOL', 'ACCESSIBILITY', 'OTHER'));
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_spot_category ON spot (category);
CREATE INDEX IF NOT EXISTS idx_spot_city ON spot (city);
CREATE INDEX IF NOT EXISTS idx_spot_demo ON spot (is_demo);
CREATE INDEX IF NOT EXISTS idx_spot_review ON spot (review_required) WHERE review_required = TRUE;

-- Existing Mohammedia spots (before the multi-city columns existed).
UPDATE spot SET city = 'mohammedia'
WHERE city = 'casablanca'
  AND latitude BETWEEN 33.60 AND 33.75
  AND longitude BETWEEN -7.45 AND -7.30;

-- ---------------------------------------------------------------- timeline
CREATE TABLE IF NOT EXISTS spot_event (
    id          BIGSERIAL PRIMARY KEY,
    spot_id     BIGINT NOT NULL REFERENCES spot (id) ON DELETE CASCADE,
    type        VARCHAR(24) NOT NULL,
    actor_id    BIGINT REFERENCES app_user (id) ON DELETE SET NULL,
    actor_label VARCHAR(60),
    payload     JSONB,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_spot_event_spot ON spot_event (spot_id, created_at);

-- ---------------------------------------------------------------- AI review & anomalies
ALTER TABLE photo ADD COLUMN IF NOT EXISTS anomaly_suspected BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE photo ADD COLUMN IF NOT EXISTS anomaly_reason VARCHAR(200);
ALTER TABLE photo ADD COLUMN IF NOT EXISTS anomaly_confidence DOUBLE PRECISION;
ALTER TABLE photo ADD COLUMN IF NOT EXISTS kg_estimate_low INTEGER;
ALTER TABLE photo ADD COLUMN IF NOT EXISTS kg_estimate_high INTEGER;
ALTER TABLE photo ADD COLUMN IF NOT EXISTS review_status VARCHAR(16) NOT NULL DEFAULT 'NONE';
ALTER TABLE photo ADD COLUMN IF NOT EXISTS review_note VARCHAR(300);
ALTER TABLE photo ADD COLUMN IF NOT EXISTS review_requested_at TIMESTAMPTZ;
ALTER TABLE photo ADD COLUMN IF NOT EXISTS reviewed_by BIGINT REFERENCES app_user (id) ON DELETE SET NULL;
ALTER TABLE photo ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMPTZ;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'photo_review_status_check') THEN
        ALTER TABLE photo ADD CONSTRAINT photo_review_status_check
            CHECK (review_status IN ('NONE', 'PENDING', 'APPROVED', 'REJECTED'));
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_photo_review ON photo (review_status) WHERE review_status = 'PENDING';

-- ---------------------------------------------------------------- badges
CREATE TABLE IF NOT EXISTS badge (
    code        VARCHAR(40) PRIMARY KEY,
    name        VARCHAR(60) NOT NULL,
    description VARCHAR(200) NOT NULL,
    icon        VARCHAR(30) NOT NULL DEFAULT 'star'
);

INSERT INTO badge (code, name, description, icon) VALUES
    ('FIRST_CLEANUP',   'Premier pas',        'Terminer sa première mission vérifiée.',            'sprout'),
    ('TEN_CLEANUPS',    'Éco-Guerrier',       'Terminer 10 missions vérifiées.',                    'leaf'),
    ('FIFTY_CLEANUPS',  'Légende du quartier','Terminer 50 missions vérifiées.',                   'trophy'),
    ('ORGANIZER_5',     'Chef de chantier',   'Organiser 5 cleanups vérifiés.',                     'star'),
    ('COMMUNITY_VOICE', 'Voix du quartier',   'Confirmer 10 signalements de voisins.',              'users'),
    ('SPONSORED_HERO',  'Héros sponsorisé',   'Terminer une mission sponsorisée par une organisation.','gift')
ON CONFLICT (code) DO NOTHING;

CREATE TABLE IF NOT EXISTS user_badge (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    badge_code VARCHAR(40) NOT NULL REFERENCES badge (code) ON DELETE CASCADE,
    awarded_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_user_badge UNIQUE (user_id, badge_code)
);
CREATE INDEX IF NOT EXISTS idx_user_badge_user ON user_badge (user_id);

-- ---------------------------------------------------------------- organisations
CREATE TABLE IF NOT EXISTS organization (
    id            BIGSERIAL PRIMARY KEY,
    name          VARCHAR(80)  NOT NULL,
    slug          VARCHAR(80)  NOT NULL UNIQUE,
    kind          VARCHAR(16)  NOT NULL,
    city          VARCHAR(40)  NOT NULL DEFAULT 'casablanca',
    description   VARCHAR(400),
    contact_email VARCHAR(254),
    is_demo       BOOLEAN      NOT NULL DEFAULT FALSE,
    created_by    BIGINT REFERENCES app_user (id) ON DELETE SET NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'organization_kind_check') THEN
        ALTER TABLE organization ADD CONSTRAINT organization_kind_check
            CHECK (kind IN ('NGO', 'CLUB', 'COMPANY'));
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS organization_member (
    id              BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organization (id) ON DELETE CASCADE,
    user_id         BIGINT NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    role            VARCHAR(16) NOT NULL DEFAULT 'MEMBER',
    joined_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_org_member UNIQUE (organization_id, user_id)
);
CREATE INDEX IF NOT EXISTS idx_org_member_user ON organization_member (user_id);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'org_member_role_check') THEN
        ALTER TABLE organization_member ADD CONSTRAINT org_member_role_check
            CHECK (role IN ('OWNER', 'MANAGER', 'MEMBER'));
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS sponsored_mission (
    id                  BIGSERIAL PRIMARY KEY,
    organization_id     BIGINT NOT NULL REFERENCES organization (id) ON DELETE CASCADE,
    spot_id             BIGINT REFERENCES spot (id) ON DELETE SET NULL,
    zone                VARCHAR(80),
    title               VARCHAR(120) NOT NULL,
    description         VARCHAR(400),
    reward_description  VARCHAR(200),
    budget_mad          NUMERIC(10,2),
    equipment_provided  VARCHAR(200),
    starts_at           TIMESTAMPTZ,
    ends_at             TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_sponsored_org ON sponsored_mission (organization_id, starts_at DESC);
CREATE INDEX IF NOT EXISTS idx_sponsored_spot ON sponsored_mission (spot_id);

-- ---------------------------------------------------------------- demo support
CREATE INDEX IF NOT EXISTS idx_user_demo ON app_user (email) WHERE email LIKE '%@demo.nqiya.ma';
