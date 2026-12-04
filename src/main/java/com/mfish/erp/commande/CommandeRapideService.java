package com.mfish.erp.commande;

import com.mfish.erp.client.Client;
import com.mfish.erp.client.ClientRepository;
import com.mfish.erp.commun.NotFoundException;
import com.mfish.erp.produit.Produit;
import com.mfish.erp.produit.ProduitRepository;
import com.mfish.erp.quartier.Quartier;
import com.mfish.erp.quartier.QuartierRepository;
import com.mfish.erp.tournee.TourneeService;
import com.mfish.erp.web.dto.CommandeRapideFormulaire;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestration de la commande rapide (interface sans authentification) : resolution ou
 * creation du client, du quartier et du produit, enregistrement de la commande puis
 * recalcul de la tournee du jour de livraison.
 */
@Service
public class CommandeRapideService {

    private static final String NOM_PRODUIT_UNIQUE = "Poisson silure frais";
    private static final long PRIX_PRODUIT_PAR_DEFAUT = 2500L;
    private static final String IMAGE_PRODUIT_PAR_DEFAUT = "/images/default-produit.svg";

    private final ClientRepository clientRepository;
    private final QuartierRepository quartierRepository;
    private final ProduitRepository produitRepository;
    private final CommandeService commandeService;
    private final TourneeService tourneeService;

    public CommandeRapideService(final ClientRepository clientRepository,
                                 final QuartierRepository quartierRepository,
                                 final ProduitRepository produitRepository,
                                 final CommandeService commandeService,
                                 final TourneeService tourneeService) {
        this.clientRepository = clientRepository;
        this.quartierRepository = quartierRepository;
        this.produitRepository = produitRepository;
        this.commandeService = commandeService;
        this.tourneeService = tourneeService;
    }

    @Transactional
    public Commande enregistrer(final CommandeRapideFormulaire formulaire) {
        final Quartier quartier = resoudreQuartier(formulaire.quartierId(), formulaire.quartierNom());
        final Client client = resoudreClient(formulaire.clientId(), formulaire.clientNom(),
                formulaire.clientTelephone(), formulaire.clientAdresse(), quartier);
        final Produit produit = resoudreProduit();

        final LigneCommande ligne = new LigneCommande(produit, formulaire.quantite(),
                formulaire.prixUnitaire());
        final Commande commande = commandeService.creer(client, List.of(ligne),
                ModePaiement.ESPECES, SourceCommande.MANUEL, formulaire.dateLivraison(),
                formulaire.heureLivraison(), formulaire.prixLivraison(), null);

        tourneeService.calculer(formulaire.dateLivraison());
        return commande;
    }

    private Quartier resoudreQuartier(final String quartierId, final String nom) {
        final UUID id = uuid(quartierId);
        if (id != null) {
            return quartierRepository.findById(id)
                    .orElseThrow(() -> new NotFoundException("Quartier introuvable : " + id));
        }
        final String nomNettoye = texteNettoye(nom);
        if (nomNettoye == null) {
            throw new CommandeInvalideException("Le nom du nouveau quartier est obligatoire");
        }
        return quartierRepository.findByNomIgnoreCase(nomNettoye)
                .orElseGet(() -> quartierRepository.save(
                        new Quartier(nomNettoye, null, null, null, 0, true)));
    }

    private Client resoudreClient(final String clientId, final String nom, final String telephone,
                                  final String adresse, final Quartier quartier) {
        final UUID id = uuid(clientId);
        if (id != null) {
            final Client client = clientRepository.findById(id)
                    .orElseThrow(() -> new NotFoundException("Client introuvable : " + id));
            client.setQuartier(quartier);
            appliquerAdresse(client, adresse);
            return clientRepository.save(client);
        }
        final String nomNettoye = texteNettoye(nom);
        final String telephoneNettoye = texteNettoye(telephone);
        if (nomNettoye == null || telephoneNettoye == null) {
            throw new CommandeInvalideException(
                    "Le nom et le telephone du nouveau client sont obligatoires");
        }
        final Client client = new Client(nomNettoye, telephoneNettoye);
        client.setQuartier(quartier);
        appliquerAdresse(client, adresse);
        return clientRepository.save(client);
    }

    private Produit resoudreProduit() {
        return produitRepository.findByNomIgnoreCase(NOM_PRODUIT_UNIQUE)
                .orElseGet(() -> produitRepository.save(new Produit(NOM_PRODUIT_UNIQUE,
                        PRIX_PRODUIT_PAR_DEFAUT, "kg", true, IMAGE_PRODUIT_PAR_DEFAUT)));
    }

    private static void appliquerAdresse(final Client client, final String adresse) {
        final String adresseNettoyee = texteNettoye(adresse);
        if (adresseNettoyee != null) {
            client.setAdresse(adresseNettoyee);
        }
    }

    private static UUID uuid(final String valeur) {
        return (valeur == null || valeur.isBlank()) ? null : UUID.fromString(valeur);
    }

    private static String texteNettoye(final String valeur) {
        return (valeur == null || valeur.isBlank()) ? null : valeur.trim();
    }
}
