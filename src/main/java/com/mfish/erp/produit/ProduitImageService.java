package com.mfish.erp.produit;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;

/**
 * Catalogue des images presentes dans le dossier {@code classpath:/produit/}.
 *
 * <p>Ces images accompagnent les reponses de l'assistant : l'image d'accueil
 * ({@code poisson.jpg}) est envoyee au premier contact, et les trois images du dossier sont
 * envoyees lorsque le client demande des images.</p>
 */
@Service
public class ProduitImageService {

    private static final Logger LOG = LoggerFactory.getLogger(ProduitImageService.class);
    private static final String EMPLACEMENT = "classpath*:produit/*";
    private static final String IMAGE_ACCUEIL = "poisson.jpg";
    private static final Set<String> EXTENSIONS = Set.of(".jpg", ".jpeg", ".png", ".webp", ".gif");

    private final List<ImageProduit> images;

    public ProduitImageService() {
        this.images = charger();
    }

    /** Les images du dossier produit, triees par nom de fichier. */
    public List<ImageProduit> lister() {
        return List.copyOf(images);
    }

    /** L'image d'accueil envoyee au premier contact ({@code poisson.jpg}). */
    public Optional<ImageProduit> imageAccueil() {
        return images.stream().filter(image -> image.nom().equals(IMAGE_ACCUEIL)).findFirst();
    }

    /**
     * Images a joindre a une reponse : les trois images si le client en demande, sinon l'image
     * d'accueil lors du tout premier message, sinon aucune.
     */
    public List<ImageProduit> imagesARepondre(final String texte, final boolean premiereFois) {
        if (demandeImages(texte)) {
            return lister();
        }
        if (premiereFois) {
            return imageAccueil().stream().toList();
        }
        return List.of();
    }

    /** Vrai si le message du client demande explicitement des images/une photo/un catalogue. */
    public boolean demandeImages(final String texte) {
        if (texte == null || texte.isBlank()) {
            return false;
        }
        final String normalise = normaliser(texte);
        if (contientMot(normalise, "image") || contientMot(normalise, "images")
                || contientMot(normalise, "photo") || contientMot(normalise, "photos")
                || contientMot(normalise, "catalogue") || contientMot(normalise, "catalogues")) {
            return true;
        }
        return normalise.contains("a quoi ressemble")
                || normalise.contains("voir le produit")
                || normalise.contains("voir les produits")
                || normalise.contains("voir tes produits")
                || normalise.contains("montre")
                || normalise.contains("montrez");
    }

    private List<ImageProduit> charger() {
        final List<ImageProduit> resultat = new ArrayList<>();
        try {
            final Resource[] ressources =
                    new PathMatchingResourcePatternResolver().getResources(EMPLACEMENT);
            for (final Resource resource : ressources) {
                final String nom = resource.getFilename();
                if (nom == null || !estImage(nom)) {
                    continue;
                }
                try {
                    resultat.add(new ImageProduit(nom, "/produit/" + nom,
                            resource.getContentAsByteArray(), typeMime(nom)));
                } catch (IOException e) {
                    LOG.warn("Lecture impossible de l'image produit {}", nom, e);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Impossible de lister les images produits", e);
        }
        resultat.sort(Comparator.comparing(ImageProduit::nom));
        return List.copyOf(resultat);
    }

    private static boolean estImage(final String nom) {
        final String minuscule = nom.toLowerCase(Locale.ROOT);
        return EXTENSIONS.stream().anyMatch(minuscule::endsWith);
    }

    private static String typeMime(final String nom) {
        final String minuscule = nom.toLowerCase(Locale.ROOT);
        if (minuscule.endsWith(".png")) {
            return "image/png";
        }
        if (minuscule.endsWith(".webp")) {
            return "image/webp";
        }
        if (minuscule.endsWith(".gif")) {
            return "image/gif";
        }
        return "image/jpeg";
    }

    private static boolean contientMot(final String texte, final String mot) {
        return texte.matches(".*\\b" + Pattern.quote(mot) + "\\b.*");
    }

    private static String normaliser(final String texte) {
        final String sansAccents = Normalizer.normalize(texte, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return sansAccents.toLowerCase(Locale.ROOT);
    }
}
