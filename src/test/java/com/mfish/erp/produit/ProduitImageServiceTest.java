package com.mfish.erp.produit;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ProduitImageServiceTest {

    private final ProduitImageService service = new ProduitImageService();

    @Test
    @DisplayName("liste_les_trois_images_du_dossier_produit")
    void liste_les_trois_images_du_dossier_produit() {
        assertThat(service.lister()).extracting(ImageProduit::nom)
                .containsExactly("poisson.jpg", "poisson2.jpeg", "poisson3.jpeg");
        assertThat(service.lister()).allSatisfy(image -> {
            assertThat(image.url()).startsWith("/produit/");
            assertThat(image.contenu()).isNotEmpty();
            assertThat(image.typeMime()).startsWith("image/");
        });
    }

    @Test
    @DisplayName("retourne_poisson_jpg_comme_image_d_accueil")
    void retourne_poisson_jpg_comme_image_d_accueil() {
        assertThat(service.imageAccueil()).isPresent();
        assertThat(service.imageAccueil().orElseThrow().nom()).isEqualTo("poisson.jpg");
    }

    @Test
    @DisplayName("detecte_une_demande_d_images")
    void detecte_une_demande_d_images() {
        assertThat(service.demandeImages("Envoie-moi des photos")).isTrue();
        assertThat(service.demandeImages("Je veux voir le catalogue")).isTrue();
        assertThat(service.demandeImages("A quoi ressemble le poisson ?")).isTrue();
        assertThat(service.demandeImages("2 kg de poisson")).isFalse();
    }

    @Test
    @DisplayName("choisit_les_images_a_envoyer_selon_la_demande_et_le_premier_contact")
    void choisit_les_images_a_envoyer() {
        assertThat(service.imagesARepondre("2 kg de poisson", true))
                .extracting(ImageProduit::nom).containsExactly("poisson.jpg");
        assertThat(service.imagesARepondre("Des photos svp", false)).hasSize(3);
        assertThat(service.imagesARepondre("2 kg de poisson", false)).isEmpty();
    }
}
