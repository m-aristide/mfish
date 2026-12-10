package com.mfish.erp.ia;

import static org.assertj.core.api.Assertions.assertThat;

import com.mfish.erp.quartier.Quartier;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RapprochementQuartiersTest {

    private final RapprochementQuartiers rapprochement = new RapprochementQuartiers();

    private static Quartier quartier(final String nom) {
        return new Quartier(nom, "Centre", 3.85, 11.50, 0, true);
    }

    private static Quartier quartierSansCoordonnees(final String nom) {
        return new Quartier(nom, "Centre", null, null, 0, true);
    }

    @Test
    @DisplayName("retourne le quartier exact unique sans ambiguite")
    void retourne_le_quartier_exact() {
        final var resultat = rapprochement.rapprocher("Mvan", List.of(quartier("Mvan")));

        assertThat(resultat).isPresent();
        assertThat(resultat.get().quartier().getNom()).isEqualTo("Mvan");
        assertThat(resultat.get().ambigu()).isFalse();
    }

    @Test
    @DisplayName("retourne le premier et signale l'ambiguite si plusieurs correspondent")
    void retourne_le_premier_si_ambigu() {
        final var resultat = rapprochement.rapprocher("Mvan",
                List.of(quartier("Mvan"), quartier("Mvan")));

        assertThat(resultat).isPresent();
        assertThat(resultat.get().ambigu()).isTrue();
        assertThat(resultat.get().quartier().getNom()).isEqualTo("Mvan");
    }

    @Test
    @DisplayName("tolere une faute de frappe")
    void tolere_une_faute_de_frappe() {
        final var resultat = rapprochement.rapprocher("Mvann", List.of(quartier("Mvan")));

        assertThat(resultat).isPresent();
        assertThat(resultat.get().ambigu()).isFalse();
        assertThat(resultat.get().quartier().getNom()).isEqualTo("Mvan");
    }

    @Test
    @DisplayName("rapproche un nom contenu dans le nom du quartier")
    void rapproche_un_nom_contenu() {
        final var resultat = rapprochement.rapprocher("Obobogo", List.of(quartier("Obobogo Rail")));

        assertThat(resultat).isPresent();
        assertThat(resultat.get().quartier().getNom()).isEqualTo("Obobogo Rail");
        assertThat(resultat.get().ambigu()).isFalse();
    }

    @Test
    @DisplayName("rapproche une expression multi-mots contenue dans le nom du quartier")
    void rapproche_une_expression_multi_mots() {
        final var resultat = rapprochement.rapprocher("Petit Marché Odza",
                List.of(quartier("Carrefour Petit Marché ODZA")));

        assertThat(resultat).isPresent();
        assertThat(resultat.get().quartier().getNom()).isEqualTo("Carrefour Petit Marché ODZA");
        assertThat(resultat.get().ambigu()).isFalse();
    }

    @Test
    @DisplayName("rapproche un nom court complete par un mot supplementaire")
    void rapproche_un_nom_court() {
        final var resultat = rapprochement.rapprocher("Ahala", List.of(quartier("Ahala Centre")));

        assertThat(resultat).isPresent();
        assertThat(resultat.get().quartier().getNom()).isEqualTo("Ahala Centre");
        assertThat(resultat.get().ambigu()).isFalse();
    }

    @Test
    @DisplayName("prefere un quartier geolocalise quand le nom exact n'a pas de coordonnees")
    void prefere_le_quartier_geolocalise() {
        final var resultat = rapprochement.rapprocher("Tsinga", List.of(
                quartierSansCoordonnees("Tsinga"),
                quartier("Chefferie Tsinga Village"),
                quartier("Ancienne Foire de Tsinga")));

        assertThat(resultat).isPresent();
        assertThat(resultat.get().quartier().getNom()).isEqualTo("Chefferie Tsinga Village");
        assertThat(resultat.get().quartier().getLatitude()).isNotNull();
        assertThat(resultat.get().quartier().getLongitude()).isNotNull();
        assertThat(resultat.get().ambigu()).isTrue();
    }

    @Test
    @DisplayName("retourne vide si aucun quartier ne correspond")
    void retourne_vide_si_inconnu() {
        assertThat(rapprochement.rapprocher("Inconnu", List.of(quartier("Mvan")))).isEmpty();
    }

    @Test
    @DisplayName("retourne vide si le nom est vide")
    void retourne_vide_si_nom_vide() {
        assertThat(rapprochement.rapprocher("   ", List.of(quartier("Mvan")))).isEmpty();
    }
}