package com.mfish.erp.conversation;

import com.mfish.erp.produit.ImageProduit;

/**
 * Port de messagerie (boite partagee) : envoyer des messages et etiqueter des conversations.
 * Implemente par l'adaptateur Chatwoot.
 */
public interface MessagingPort {

    void envoyerMessage(String chatwootConversationId, String contenu);

    /** Envoie une image produit dans la conversation (avec une legende optionnelle). */
    void envoyerImage(String chatwootConversationId, ImageProduit image, String legende);

    void etiqueterConversation(String chatwootConversationId, String etiquette);
}
