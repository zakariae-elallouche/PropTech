-- =====================================================================
-- Donnees de DEMONSTRATION (a executer a la main, jamais par Flyway).
-- Executer avec SQL Developer / SQL*Plus connecte en tant que "proptech",
-- APRES un premier demarrage de l'application (Flyway cree les tables).
-- Mot de passe de tous les comptes : Proptech123!
-- Script rejouable : ne cree que ce qui n'existe pas deja.
-- =====================================================================

INSERT INTO utilisateurs (email, password_hash, actif, role_id)
SELECT 'proprietaire@test.ma', '$2a$10$zMDZqJRWYFFJGONl1DtlKOlJK/vKU/b/vzCslsD/NjDNP7jG9gzhW', 1, r.id FROM roles r
WHERE r.nom = 'PROPRIETAIRE'
  AND NOT EXISTS (SELECT 1 FROM utilisateurs u WHERE u.email = 'proprietaire@test.ma');

INSERT INTO utilisateurs (email, password_hash, actif, role_id)
SELECT 'locataire@test.ma', '$2a$10$zMDZqJRWYFFJGONl1DtlKOlJK/vKU/b/vzCslsD/NjDNP7jG9gzhW', 1, r.id FROM roles r
WHERE r.nom = 'LOCATAIRE'
  AND NOT EXISTS (SELECT 1 FROM utilisateurs u WHERE u.email = 'locataire@test.ma');

INSERT INTO utilisateurs (email, password_hash, actif, role_id)
SELECT 'gestionnaire@test.ma', '$2a$10$zMDZqJRWYFFJGONl1DtlKOlJK/vKU/b/vzCslsD/NjDNP7jG9gzhW', 1, r.id FROM roles r
WHERE r.nom = 'GESTIONNAIRE'
  AND NOT EXISTS (SELECT 1 FROM utilisateurs u WHERE u.email = 'gestionnaire@test.ma');

INSERT INTO utilisateurs (email, password_hash, actif, role_id)
SELECT 'prestataire@test.ma', '$2a$10$zMDZqJRWYFFJGONl1DtlKOlJK/vKU/b/vzCslsD/NjDNP7jG9gzhW', 1, r.id FROM roles r
WHERE r.nom = 'PRESTATAIRE'
  AND NOT EXISTS (SELECT 1 FROM utilisateurs u WHERE u.email = 'prestataire@test.ma');

INSERT INTO utilisateurs (email, password_hash, actif, role_id)
SELECT 'prestataire2@test.ma', '$2a$10$zMDZqJRWYFFJGONl1DtlKOlJK/vKU/b/vzCslsD/NjDNP7jG9gzhW', 1, r.id FROM roles r
WHERE r.nom = 'PRESTATAIRE'
  AND NOT EXISTS (SELECT 1 FROM utilisateurs u WHERE u.email = 'prestataire2@test.ma');

INSERT INTO biens (reference, proprietaire_id, adresse, ville, type, surface, actif)
SELECT 'BIEN-DEV-001', u.id, '12 rue Mohammed V', 'El Jadida', 'APPARTEMENT', 75.50, 1
FROM utilisateurs u
WHERE u.email = 'proprietaire@test.ma'
  AND NOT EXISTS (SELECT 1 FROM biens b WHERE b.reference = 'BIEN-DEV-001');

INSERT INTO biens (reference, proprietaire_id, adresse, ville, type, surface, actif)
SELECT 'BIEN-DEV-002', u.id, '5 avenue Hassan II', 'Casablanca', 'STUDIO', 32.00, 1
FROM utilisateurs u
WHERE u.email = 'proprietaire@test.ma'
  AND NOT EXISTS (SELECT 1 FROM biens b WHERE b.reference = 'BIEN-DEV-002');

COMMIT;

-- Verification
SELECT u.email, r.nom AS role FROM utilisateurs u JOIN roles r ON r.id = u.role_id
WHERE u.email LIKE '%@test.ma' ORDER BY u.email;
SELECT id, reference, ville FROM biens WHERE reference LIKE 'BIEN-DEV-%';
