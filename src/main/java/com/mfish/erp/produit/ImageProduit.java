package com.mfish.erp.produit;

/**
 * Image du dossier {@code produit} embarquee dans le classpath. Elle est a la fois servie
 * publiquement ({@link #url()}) et envoyable par messagerie ({@link #contenu()} + {@link #typeMime()}).
 *
 * @param nom      nom du fichier (ex. {@code poisson.jpg})
 * @param url      chemin public relatif (ex. {@code /produit/poisson.jpg})
 * @param contenu  octets de l'image
 * @param typeMime type MIME de l'image
 */
public record ImageProduit(String nom, String url, byte[] contenu, String typeMime) {
}
