package com.mfish.erp.commande;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.mfish.erp.client.Client;
import com.mfish.erp.client.ClientRepository;
import com.mfish.erp.produit.Produit;
import com.mfish.erp.produit.ProduitRepository;
import com.mfish.erp.quartier.Quartier;
import com.mfish.erp.quartier.QuartierRepository;
import com.mfish.erp.tournee.TourneeService;
import com.mfish.erp.web.dto.CommandeRapideFormulaire;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CommandeRapideServiceTest {

    @Mock
    private ClientRepository clientRepository;
    @Mock
    private QuartierRepository quartierRepository;
    @Mock
    private ProduitRepository produitRepository;
    @Mock
    private CommandeService commandeService;
    @Mock
    private TourneeService tourneeService;

    @InjectMocks
    private CommandeRapideService service;

    private final Produit produit = new Produit("Poisson silure frais", 2500L, "kg", true,
            "/images/default-produit.svg");

    private CommandeRapideFormulaire formulaire(final String clientId, final String quartierId,
                                                final String clientNom, final String clientTelephone,
                                                final String quartierNom) {
        return new CommandeRapideFormulaire(clientId, clientNom, clientTelephone, null, quartierId,
                quartierNom, LocalDate.of(2026, 12, 4), LocalTime.of(14, 30), 3, 2500L, 1000L);
    }

    @Test
    @DisplayName("enregistre une commande avec un client et un quartier existants")
    void enregistre_commande_client_quartier_existants() {
        final UUID clientId = UUID.randomUUID();
        final UUID quartierId = UUID.randomUUID();
        final Client client = new Client("Awa", "+237690000001");
        final Quartier quartier = new Quartier("Obobogo", null, null, null, 0, true);
        final Commande commande = new Commande(client, StatutCommande.A_PLANIFIER,
                ModePaiement.ESPECES, StatutPaiement.NON_PAYE, SourceCommande.MANUEL);

        given(quartierRepository.findById(quartierId)).willReturn(Optional.of(quartier));
        given(clientRepository.findById(clientId)).willReturn(Optional.of(client));
        given(clientRepository.save(client)).willReturn(client);
        given(produitRepository.findByNomIgnoreCase("Poisson silure frais"))
                .willReturn(Optional.of(produit));
        given(commandeService.creer(eq(client), anyList(), eq(ModePaiement.ESPECES),
                eq(SourceCommande.MANUEL), eq(LocalDate.of(2026, 12, 4)),
                eq(LocalTime.of(14, 30)), eq(1000L), isNull()))
                .willReturn(commande);

        final Commande resultat = service.enregistrer(
                formulaire(clientId.toString(), quartierId.toString(), null, null, null));

        assertThat(resultat).isEqualTo(commande);
        verify(tourneeService).calculer(LocalDate.of(2026, 12, 4));
    }

    @Test
    @DisplayName("cree un nouveau client et un nouveau quartier si necessaire")
    void cree_client_quartier_si_necessaire() {
        final Client client = new Client("Awa", "+237690000001");
        final Quartier quartier = new Quartier("Obobogo", null, null, null, 0, true);
        final Commande commande = new Commande(client, StatutCommande.A_PLANIFIER,
                ModePaiement.ESPECES, StatutPaiement.NON_PAYE, SourceCommande.MANUEL);

        given(quartierRepository.findByNomIgnoreCase("Obobogo")).willReturn(Optional.empty());
        given(quartierRepository.save(any(Quartier.class))).willReturn(quartier);
        given(produitRepository.findByNomIgnoreCase("Poisson silure frais"))
                .willReturn(Optional.of(produit));
        given(clientRepository.save(any(Client.class))).willReturn(client);
        given(commandeService.creer(eq(client), anyList(), eq(ModePaiement.ESPECES),
                eq(SourceCommande.MANUEL), eq(LocalDate.of(2026, 12, 4)),
                eq(LocalTime.of(14, 30)), eq(1000L), isNull()))
                .willReturn(commande);

        service.enregistrer(formulaire(null, null, "Awa", "+237690000001", "Obobogo"));

        verify(quartierRepository).save(any(Quartier.class));
        verify(clientRepository).save(any(Client.class));
        verify(tourneeService).calculer(LocalDate.of(2026, 12, 4));
    }

    @Test
    @DisplayName("refuse un nouveau client sans nom ni telephone")
    void refuse_nouveau_client_incomplet() {
        given(quartierRepository.findByNomIgnoreCase("Obobogo"))
                .willReturn(Optional.of(new Quartier("Obobogo", null, null, null, 0, true)));

        assertThatThrownBy(() -> service.enregistrer(
                formulaire(null, null, null, null, "Obobogo")))
                .isInstanceOf(CommandeInvalideException.class);
    }
}
