package com.mfish.erp.simulateur;

import java.time.Instant;

/**
 * Message sortant (reponse de l'IA) capture par le simulateur et restitue a l'interface.
 * {@code urlImage} est non nul lorsque le message contient une image a afficher.
 */
public record SimulateurMessage(String conversationId, String contenu, String urlImage,
                                Instant horodatage) {

    /** Constructeur de confort pour un message texte sans image. */
    public SimulateurMessage(final String conversationId, final String contenu,
                             final Instant horodatage) {
        this(conversationId, contenu, null, horodatage);
    }
}
