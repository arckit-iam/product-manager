-- Criticite d'un profil au sein de son produit : C0 (le plus critique) a C3. NULL : profil non classe.
ALTER TABLE profile ADD COLUMN criticality VARCHAR(2);
ALTER TABLE profile ADD CONSTRAINT profile_criticality_check CHECK (criticality IN ('C0', 'C1', 'C2', 'C3'));
