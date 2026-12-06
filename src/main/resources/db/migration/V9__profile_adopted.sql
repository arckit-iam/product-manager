-- Profil adopte : groupe qui existait deja dans l'annuaire (cree hors ARC), rattache a un produit.
-- Aucun ordre de creation n'est emis ; supprimer le profil le detache sans supprimer le groupe de l'annuaire.
ALTER TABLE profile ADD COLUMN adopted BOOLEAN NOT NULL DEFAULT FALSE;
