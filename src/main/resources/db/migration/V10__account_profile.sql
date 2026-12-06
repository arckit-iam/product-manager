-- Droits d'un compte applicatif : profils de son produit que le responsable du produit lui affecte directement,
-- sans passer par les roles ni les activites (qui concernent les personnes). L'affectation est datee : un ordre
-- d'ajout au groupe (order_id) et, si une date de fin est fixee, un ordre de retrait (end_order_id), annulables.
CREATE TABLE account_profile (
    id           BIGSERIAL PRIMARY KEY,
    company      VARCHAR(40)  NOT NULL DEFAULT 'default',
    account_id   BIGINT       NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    profile_id   BIGINT       NOT NULL REFERENCES profile (id) ON DELETE CASCADE,
    start_date   DATE,
    end_date     DATE,
    order_id     UUID,
    end_order_id UUID,
    assigned_by  VARCHAR(255),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_account_profile UNIQUE (account_id, profile_id)
);

CREATE INDEX idx_account_profile_account ON account_profile (account_id);
CREATE INDEX idx_account_profile_company ON account_profile (company);
