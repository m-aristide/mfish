package com.mfish.erp.tournee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.mfish.erp.client.Client;
import com.mfish.erp.commande.Commande;
import com.mfish.erp.commande.CommandeRepository;
import com.mfish.erp.commande.ModePaiement;
import com.mfish.erp.commande.SourceCommande;
import com.mfish.erp.commande.StatutCommande;
import com.mfish.erp.commande.StatutPaiement;
import com.mfish.erp.quartier.Quartier;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OptimisationLivraisonServiceTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 7);

    @Mock
    private CommandeRepository commandeRepository;

    private OptimisationLivraisonService service() {
        return new OptimisationLivraisonService(commandeRepository);
    }

    private Commande commande(final Quartier quartier, final LocalTime heure) {
        final Client client = new Client("John", "+237690000001");
        client.setQuartier(quartier);
        final Commande commande = new Commande(client, StatutCommande.A_PLANIFIER,
                ModePaiement.ESPECES, StatutPaiement.NON_PAYE, SourceCommande.WHATSAPP_IA);
        commande.setDateLivraisonSouhaitee(DATE);
        commande.setHeureLivraisonSouhaitee(heure);
        return commande;
    }

    @Test
    @DisplayName("doit_retourner_vide_sans_commande_ce_jour_la")
    void doit_retourner_vide_sans_commande_ce_jour_la() {
        when(commandeRepository.findByDateLivraisonSouhaitee(DATE)).thenReturn(List.of());

        assertThat(service().proposer(DATE, new Coordonnees(3.808, 11.501))).isEmpty();
    }

    @Test
    @DisplayName("doit_ignorer_une_commande_sans_heure")
    void doit_ignorer_une_commande_sans_heure() {
        when(commandeRepository.findByDateLivraisonSouhaitee(DATE)).thenReturn(List.of(
                commande(new Quartier("Ahala", null, 3.808, 11.501, 0, true), null)));

        assertThat(service().proposer(DATE, new Coordonnees(3.808, 11.501))).isEmpty();
    }

    @Test
    @DisplayName("doit_choisir_la_commande_la_plus_proche")
    void doit_choisir_la_commande_la_plus_proche() {
        final Quartier loin = new Quartier("Loin", null, 3.90, 11.50, 0, true);
        final Quartier proche = new Quartier("Ahala", null, 3.808, 11.501, 0, true);
        when(commandeRepository.findByDateLivraisonSouhaitee(DATE)).thenReturn(List.of(
                commande(loin, LocalTime.of(10, 0)),
                commande(proche, LocalTime.of(14, 0))));

        final Optional<PropositionLivraison> resultat =
                service().proposer(DATE, new Coordonnees(3.808, 11.501));

        assertThat(resultat).isPresent();
        // trajet nul (meme point) -> avant [13h30, 14h00], apres [14h00, 14h30]
        assertThat(resultat.get().creneaux().avant().debut()).isEqualTo(LocalTime.of(13, 30));
        assertThat(resultat.get().creneaux().apres().debut()).isEqualTo(LocalTime.of(14, 0));
        assertThat(resultat.get().texteProposition())
                .contains("vers 14h")
                .contains("vers 14h30")
                .contains("commande à 14h");
    }

    @Test
    @DisplayName("doit_retourner_vide_quand_les_creneaux_traversent_minuit")
    void doit_retourner_vide_quand_les_creneaux_traversent_minuit() {
        final Quartier ahala = new Quartier("Ahala", null, 3.808, 11.501, 0, true);
        when(commandeRepository.findByDateLivraisonSouhaitee(DATE)).thenReturn(List.of(
                commande(ahala, LocalTime.of(23, 26))));

        assertThat(service().proposer(DATE, new Coordonnees(3.808, 11.501))).isEmpty();
    }
}
