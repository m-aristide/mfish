package com.mfish.erp.tournee;

import static org.assertj.core.api.Assertions.assertThat;

import com.mfish.erp.client.Client;
import com.mfish.erp.quartier.Quartier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CalculateurTrajetTest {

    @Test
    @DisplayName("doit_retourner_zero_pour_le_meme_point")
    void doit_retourner_zero_pour_le_meme_point() {
        assertThat(CalculateurTrajet.dureeMinutes(
                new Coordonnees(3.80, 11.50), new Coordonnees(3.80, 11.50))).isZero();
    }

    @Test
    @DisplayName("doit_etre_symetrique")
    void doit_etre_symetrique() {
        final Coordonnees a = new Coordonnees(3.826, 11.509);
        final Coordonnees b = new Coordonnees(3.808, 11.501);
        assertThat(CalculateurTrajet.dureeMinutes(a, b))
                .isEqualTo(CalculateurTrajet.dureeMinutes(b, a));
    }

    @Test
    @DisplayName("doit_preferer_les_coordonnees_propres_du_client")
    void doit_preferer_les_coordonnees_propres_du_client() {
        final Client client = new Client("John", "+237690000001");
        client.setLatitude(3.826);
        client.setLongitude(11.509);
        client.setQuartier(new Quartier("Efoulan", null, 3.80, 11.50, 0, true));

        assertThat(CalculateurTrajet.coordonnees(client)).contains(new Coordonnees(3.826, 11.509));
    }

    @Test
    @DisplayName("doit_replier_sur_le_quartier_sans_coordonnees_propres")
    void doit_replier_sur_le_quartier_sans_coordonnees_propres() {
        final Client client = new Client("John", "+237690000001");
        client.setQuartier(new Quartier("Efoulan", null, 3.826, 11.509, 0, true));

        assertThat(CalculateurTrajet.coordonnees(client)).contains(new Coordonnees(3.826, 11.509));
    }

    @Test
    @DisplayName("doit_retourner_vide_sans_aucune_coordonnee")
    void doit_retourner_vide_sans_aucune_coordonnee() {
        final Client client = new Client("John", "+237690000001");

        assertThat(CalculateurTrajet.coordonnees(client)).isEmpty();
    }
}
