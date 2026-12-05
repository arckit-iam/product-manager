-- Quotas par produit : nombre maximal de comptes (par type de compte et annuaire cible) ou de groupes de securite
-- (par annuaire cible). Un critere NULL rend la regle plus generique ; c'est la regle la plus fine qui s'applique.
CREATE TABLE quota (
    id           BIGSERIAL PRIMARY KEY,
    product_id   BIGINT       NOT NULL REFERENCES product (id) ON DELETE CASCADE,
    kind         VARCHAR(20)  NOT NULL,
    account_type VARCHAR(100),
    directory    VARCHAR(255),
    max_count    INTEGER      NOT NULL CHECK (max_count >= 0)
);

CREATE UNIQUE INDEX uq_quota_scope
    ON quota (product_id, kind, COALESCE(account_type, ''), COALESCE(directory, ''));

-- Valeurs par defaut copiees dans les quotas de chaque nouveau produit.
CREATE TABLE quota_default (
    id           BIGSERIAL PRIMARY KEY,
    kind         VARCHAR(20)  NOT NULL,
    account_type VARCHAR(100),
    directory    VARCHAR(255),
    max_count    INTEGER      NOT NULL CHECK (max_count >= 0)
);

CREATE UNIQUE INDEX uq_quota_default_scope
    ON quota_default (kind, COALESCE(account_type, ''), COALESCE(directory, ''));

-- Demandes d'augmentation de quota, a valider par un administrateur.
CREATE TABLE quota_request (
    id               BIGSERIAL PRIMARY KEY,
    product_id       BIGINT       NOT NULL REFERENCES product (id) ON DELETE CASCADE,
    kind             VARCHAR(20)  NOT NULL,
    account_type     VARCHAR(100),
    directory        VARCHAR(255),
    current_max      INTEGER,
    requested_max    INTEGER      NOT NULL,
    approved_max     INTEGER,
    reason           VARCHAR(500),
    status           VARCHAR(20)  NOT NULL,
    requested_by     VARCHAR(255),
    decided_by       VARCHAR(255),
    decision_comment VARCHAR(500),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    decided_at       TIMESTAMPTZ
);

CREATE INDEX idx_quota_request_product ON quota_request (product_id);
CREATE INDEX idx_quota_request_status ON quota_request (status);

-- Informations a destination du responsable de produit : quota atteint, creation refusee, decision sur une demande.
CREATE TABLE quota_notification (
    id           BIGSERIAL PRIMARY KEY,
    product_id   BIGINT       NOT NULL REFERENCES product (id) ON DELETE CASCADE,
    event_type   VARCHAR(30)  NOT NULL,
    kind         VARCHAR(20)  NOT NULL,
    account_type VARCHAR(100),
    directory    VARCHAR(255),
    max_count    INTEGER,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    read_at      TIMESTAMPTZ
);

CREATE INDEX idx_quota_notification_product ON quota_notification (product_id);
