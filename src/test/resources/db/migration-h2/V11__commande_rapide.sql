-- =============================================================================
-- V11 (H2) : commande rapide (interface sans authentification).
-- Equivalent H2 de la migration PostgreSQL V11.
-- =============================================================================

ALTER TABLE commandes ADD COLUMN heure_livraison_souhaitee time;
ALTER TABLE commandes ADD COLUMN frais_livraison bigint NOT NULL DEFAULT 0 CHECK (frais_livraison >= 0);
