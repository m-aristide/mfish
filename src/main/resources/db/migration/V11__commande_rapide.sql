-- =============================================================================
-- V11 : commande rapide (interface sans authentification).
-- - heure_livraison_souhaitee : heure de livraison demandee par le client.
-- - frais_livraison : prix de livraison facture (0 par defaut pour les flux
--   existants : API et WhatsApp IA).
-- =============================================================================

ALTER TABLE commandes ADD COLUMN heure_livraison_souhaitee time;
ALTER TABLE commandes ADD COLUMN frais_livraison bigint NOT NULL DEFAULT 0 CHECK (frais_livraison >= 0);
