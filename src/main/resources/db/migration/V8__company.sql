-- Entreprises (document 18 d'arc-docs) : chaque ligne appartient a une entreprise. Les donnees existantes
-- passent dans l'entreprise 'default', celle d'un deploiement mono-entreprise (claim company absent du jeton).
-- Les cles metier ne sont plus uniques que par entreprise.
ALTER TABLE product         ADD COLUMN company VARCHAR(40) NOT NULL DEFAULT 'default';
ALTER TABLE profile         ADD COLUMN company VARCHAR(40) NOT NULL DEFAULT 'default';
ALTER TABLE resource_type   ADD COLUMN company VARCHAR(40) NOT NULL DEFAULT 'default';
ALTER TABLE ressource       ADD COLUMN company VARCHAR(40) NOT NULL DEFAULT 'default';
ALTER TABLE permission_type ADD COLUMN company VARCHAR(40) NOT NULL DEFAULT 'default';
ALTER TABLE permission      ADD COLUMN company VARCHAR(40) NOT NULL DEFAULT 'default';
ALTER TABLE account         ADD COLUMN company VARCHAR(40) NOT NULL DEFAULT 'default';
ALTER TABLE quota           ADD COLUMN company VARCHAR(40) NOT NULL DEFAULT 'default';
ALTER TABLE quota_default   ADD COLUMN company VARCHAR(40) NOT NULL DEFAULT 'default';
ALTER TABLE quota_request   ADD COLUMN company VARCHAR(40) NOT NULL DEFAULT 'default';
ALTER TABLE quota_notification ADD COLUMN company VARCHAR(40) NOT NULL DEFAULT 'default';

ALTER TABLE product DROP CONSTRAINT uq_product_name;
ALTER TABLE product ADD CONSTRAINT uq_product_company_name UNIQUE (company, name);

ALTER TABLE account DROP CONSTRAINT account_identifier_key;
ALTER TABLE account ADD CONSTRAINT uq_account_company_identifier UNIQUE (company, identifier);

-- Les quotas par defaut sont propres a chaque entreprise ; ceux d'un produit le sont deja par le produit.
DROP INDEX uq_quota_default_scope;
CREATE UNIQUE INDEX uq_quota_default_scope
    ON quota_default (company, kind, COALESCE(account_type, ''), COALESCE(directory, ''));

CREATE INDEX idx_profile_company        ON profile (company);
CREATE INDEX idx_ressource_company      ON ressource (company);
CREATE INDEX idx_quota_request_company  ON quota_request (company);
