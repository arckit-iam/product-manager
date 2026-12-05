-- Annuaire cible : un profil cree son entitlement dans un annuaire, un compte (non utilisateur) est cree dans celui de son type.
-- NULL = annuaire par defaut du publieur (arc.publisher.target-system), pour les donnees anterieures et les comptes decouverts.
ALTER TABLE profile ADD COLUMN directory VARCHAR(255);
ALTER TABLE account ADD COLUMN directory VARCHAR(255);
