package com.mfish.erp.ia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mfish.erp.client.Client;
import com.mfish.erp.client.ClientRepository;
import com.mfish.erp.commande.CommandeService;
import com.mfish.erp.connaissance.ConnaissanceService;
import com.mfish.erp.conversation.EtatCommande;
import com.mfish.erp.conversation.LigneEtatCommande;
import com.mfish.erp.conversation.StatutEtatCommande;
import com.mfish.erp.conversation.StatutPropositionLivraison;
import com.mfish.erp.produit.Produit;
import com.mfish.erp.produit.ProduitRepository;
import com.mfish.erp.quartier.Quartier;
import com.mfish.erp.quartier.QuartierRepository;
import com.mfish.erp.tournee.Coordonnees;
import com.mfish.erp.tournee.Creneau;
import com.mfish.erp.tournee.GeocodingPort;
import com.mfish.erp.tournee.OptimisationLivraisonService;
import com.mfish.erp.tournee.PropositionCreneaux;
import com.mfish.erp.tournee.PropositionLivraison;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Negociation du creneau de livraison optimise : proposition systematique quand la commande est
 * complete (avec heure), acceptation, relance unique puis refus.
 */
@ExtendWith(MockitoExtension.class)
class ScenarioOptimisationLivraisonTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 7);

    @Mock
    private LlmPort llmPort;

    @Mock
    private ConnaissanceService connaissanceService;

    @Mock
    private ProduitRepository produitRepository;

    @Mock
    private QuartierRepository quartierRepository;

    @Mock
    private GeocodingPort geocodingPort;

    @Mock
    private ClientRepository clientRepository;

    @Mock
    private CommandeService commandeService;

    @Mock
    private OptimisationLivraisonService optimisationLivraisonService;

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-07T10:00:00Z"),
            ZoneId.of("Africa/Douala"));

    private OrchestrateurIa orchestrateur;

    private Client client;

    @BeforeEach
    void preparer() {
        when(connaissanceService.contenuCourant()).thenReturn("BASE");
        when(produitRepository.findByActifTrueOrderByNomAsc())
                .thenReturn(List.of(new Produit("Poisson silure frais", 2500, "kg", true, "")));
        when(quartierRepository.findByActifTrueOrderByOrdreDefautAsc())
                .thenReturn(List.of(new Quartier("Ahala", null, 3.808109, 11.5010636, 0, true)));
        orchestrateur = new OrchestrateurIa(llmPort, new PromptBuilder(connaissanceService),
                new ParseurReponseIa(), new MemoireCommande(clock), new RapprochementProduits(),
                new RapprochementQuartiers(), geocodingPort, produitRepository, quartierRepository,
                clientRepository, commandeService, optimisationLivraisonService, clock);
        client = new Client("Awa", "+237690000001");
    }

    private EtatCommande etatComplet(final String heure) {
        return etatComplet(heure, "Ahala");
    }

    private EtatCommande etatComplet(final String heure, final String quartier) {
        return new EtatCommande(
                List.of(new LigneEtatCommande("Poisson silure frais", 3)), quartier, null,
                DATE, heure, StatutEtatCommande.EN_COURS);
    }

    private PropositionLivraison proposition() {
        return new PropositionLivraison(
                new PropositionCreneaux(
                        new Creneau(LocalTime.of(13, 0), LocalTime.of(13, 30)),
                        new Creneau(LocalTime.of(14, 30), LocalTime.of(15, 0))),
                "Nous pouvons vous livrer vers 13h30 ou vers 15h "
                        + "car nous avons déjà une commande à 14h.");
    }

    private static String commandeNull() {
        return "{\"reponse\":\"\",\"intention\":\"autre\",\"commande\":null,\"escalade\":false}";
    }

    private static String commandeHeure(final String heure) {
        return "{\"reponse\":\"\",\"intention\":\"commande\",\"commande\":{\"produits\":[],"
                + "\"quartier\":null,\"adresse\":null,\"dateSouhaitee\":null,"
                + "\"heureSouhaitee\":\"" + heure + "\",\"complet\":false},\"escalade\":false}";
    }

    @Test
    @DisplayName("propose_un_creneau_optimise_quand_la_commande_est_complete_avec_heure")
    void propose_un_creneau_optimise() {
        when(optimisationLivraisonService.proposer(eq(DATE), any(Coordonnees.class)))
                .thenReturn(Optional.of(proposition()));
        when(llmPort.generer(anyString(), anyList())).thenReturn(commandeNull());

        final ResultatIa resultat =
                orchestrateur.traiter(client, etatComplet("16h"), List.of(), "livraison a 16h");

        assertThat(resultat.commandeCreee()).isFalse();
        assertThat(resultat.escalade()).isFalse();
        assertThat(resultat.etat().statutProposition())
                .isEqualTo(StatutPropositionLivraison.PROPOSEE);
        assertThat(resultat.etat().propositionAvant()).isEqualTo("13:00-13:30");
        assertThat(resultat.etat().propositionApres()).isEqualTo("14:30-15:00");
        assertThat(resultat.reponseAuClient()).contains("vers 13h30").contains("commande à 14h");
    }

    @Test
    @DisplayName("accepte_le_creneau_choisi_et_met_a_jour_l_heure")
    void accepte_le_creneau_choisi() {
        final EtatCommande propose = etatComplet("16h")
                .avecProposition("13:00-13:30", "14:30-15:00");
        when(llmPort.generer(anyString(), anyList())).thenReturn(commandeHeure("13h"));

        final ResultatIa resultat =
                orchestrateur.traiter(client, propose, List.of(), "je choisis 13h");

        assertThat(resultat.etat().statutProposition())
                .isEqualTo(StatutPropositionLivraison.ACCEPTEE);
        assertThat(resultat.etat().heureLivraison()).isEqualTo("13h00");
        assertThat(resultat.etat().estAConfirmer()).isTrue();
        assertThat(resultat.commandeCreee()).isFalse();
    }

    @Test
    @DisplayName("conserve_l_heure_exacte_choisie_dans_le_creneau")
    void conserve_l_heure_exacte_choisie() {
        final EtatCommande propose = etatComplet("16h")
                .avecProposition("13:00-13:30", "14:30-15:00");
        when(llmPort.generer(anyString(), anyList())).thenReturn(commandeHeure("13h20"));

        final ResultatIa resultat =
                orchestrateur.traiter(client, propose, List.of(), "je choisis 13h20");

        assertThat(resultat.etat().statutProposition())
                .isEqualTo(StatutPropositionLivraison.ACCEPTEE);
        assertThat(resultat.etat().heureLivraison()).isEqualTo("13h20");
        assertThat(resultat.etat().estAConfirmer()).isTrue();
        assertThat(resultat.commandeCreee()).isFalse();
    }

    @Test
    @DisplayName("refuse_et_passe_au_recapitulatif_sans_changer_l_heure")
    void refuse_et_passe_au_recapitulatif() {
        final EtatCommande propose = etatComplet("16h")
                .avecProposition("13:00-13:30", "14:30-15:00");
        when(llmPort.generer(anyString(), anyList())).thenReturn(commandeHeure("16h"));

        final ResultatIa resultat =
                orchestrateur.traiter(client, propose, List.of(), "non, gardez 16h");

        assertThat(resultat.etat().statutProposition())
                .isEqualTo(StatutPropositionLivraison.REFUSEE);
        assertThat(resultat.etat().heureLivraison()).isEqualTo("16h");
        assertThat(resultat.etat().estAConfirmer()).isTrue();
    }

    @Test
    @DisplayName("relance_une_seule_fois_sur_reponse_floue")
    void relance_une_seule_fois_sur_reponse_floue() {
        final EtatCommande propose = etatComplet("16h")
                .avecProposition("13:00-13:30", "14:30-15:00");
        when(llmPort.generer(anyString(), anyList())).thenReturn(commandeNull());

        final ResultatIa relance1 =
                orchestrateur.traiter(client, propose, List.of(), "je ne sais pas");

        assertThat(relance1.etat().statutProposition())
                .isEqualTo(StatutPropositionLivraison.PROPOSEE);
        assertThat(relance1.etat().relancesProposition()).isEqualTo(1);
        assertThat(relance1.reponseAuClient()).contains("recommande");

        final ResultatIa relance2 = orchestrateur.traiter(client, relance1.etat(), List.of(),
                "je ne sais toujours pas");

        assertThat(relance2.etat().statutProposition())
                .isEqualTo(StatutPropositionLivraison.REFUSEE);
        assertThat(relance2.etat().estAConfirmer()).isTrue();
    }

    @Test
    @DisplayName("propose un creneau quand le quartier est une variante sans coordonnees")
    void propose_creneau_quand_quartier_est_une_variante() {
        when(quartierRepository.findByActifTrueOrderByOrdreDefautAsc()).thenReturn(List.of(
                new Quartier("Tsinga", null, null, null, 0, true),
                new Quartier("Chefferie Tsinga Village", null, 3.9337227, 11.5538733, 0, true),
                new Quartier("Ancienne Foire de Tsinga", null, 3.896229, 11.4978258, 0, true)));
        when(optimisationLivraisonService.proposer(eq(DATE), any(Coordonnees.class)))
                .thenReturn(Optional.of(proposition()));
        when(llmPort.generer(anyString(), anyList())).thenReturn(commandeNull());

        final ResultatIa resultat = orchestrateur.traiter(client, etatComplet("18h", "Tsinga"),
                List.of(), "livraison a 18h");

        assertThat(resultat.etat().statutProposition())
                .isEqualTo(StatutPropositionLivraison.PROPOSEE);
        final ArgumentCaptor<Coordonnees> captor = ArgumentCaptor.forClass(Coordonnees.class);
        verify(optimisationLivraisonService).proposer(eq(DATE), captor.capture());
        assertThat(captor.getValue().latitude()).isEqualTo(3.9337227);
        assertThat(captor.getValue().longitude()).isEqualTo(11.5538733);
        verify(geocodingPort, never()).geocoder(anyString());
    }
}
