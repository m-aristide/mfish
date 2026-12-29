package com.mfish.erp.whatsapp.service;

import com.mfish.erp.client.Client;
import com.mfish.erp.client.ClientRepository;
import com.mfish.erp.conversation.Conversation;
import com.mfish.erp.conversation.ConversationRepository;
import com.mfish.erp.conversation.EtatCommande;
import com.mfish.erp.conversation.EtatCommandeJson;
import com.mfish.erp.conversation.HistoriqueConversation;
import com.mfish.erp.conversation.ModeConversation;
import com.mfish.erp.ia.OrchestrateurIa;
import com.mfish.erp.ia.ResultatIa;
import com.mfish.erp.produit.ImageProduit;
import com.mfish.erp.produit.ProduitImageService;
import com.mfish.erp.whatsapp.Masquage;
import com.mfish.erp.whatsapp.client.WhatsAppPort;
import com.mfish.erp.whatsapp.metrics.WhatsAppMetrics;
import com.mfish.erp.whatsapp.webhook.DirectionMessage;
import com.mfish.erp.whatsapp.webhook.MessageEntrant;
import com.mfish.erp.whatsapp.webhook.StatutMessage;
import com.mfish.erp.whatsapp.webhook.TypeMessage;
import com.mfish.erp.whatsapp.webhook.WhatsAppMessage;
import com.mfish.erp.whatsapp.webhook.WhatsAppMessageRepository;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestration d'une conversation WhatsApp : normalisation E.164, client/conversation,
 * opt-out, mode humain, appel IA et reponse, escalade en cas d'echec.
 */
@Service
@ConditionalOnProperty(name = "whatsapp.enabled", havingValue = "true")
public class WhatsAppConversationService {

    private static final Logger LOG = LoggerFactory.getLogger(WhatsAppConversationService.class);
    private static final String MESSAGE_OPTOUT =
            "Votre demande a bien ete prise en compte. Vous ne recevrez plus de messages de notre part.";

    private final ClientRepository clientRepository;
    private final ConversationRepository conversationRepository;
    private final WhatsAppPort whatsAppPort;
    private final OrchestrateurIa orchestrateurIa;
    private final WhatsAppMessageRepository messageRepository;
    private final HistoriqueConversation historiqueConversation;
    private final WhatsAppMetrics metrics;
    private final ProduitImageService produitImageService;
    private final Clock clock;

    /** Verrous par telephone : traitement sequentiel des messages d'un meme client. */
    private final ConcurrentMap<String, Object> verrousTelephone = new ConcurrentHashMap<>();

    public WhatsAppConversationService(final ClientRepository clientRepository,
                                       final ConversationRepository conversationRepository,
                                       final WhatsAppPort whatsAppPort,
                                       final OrchestrateurIa orchestrateurIa,
                                       final WhatsAppMessageRepository messageRepository,
                                       final HistoriqueConversation historiqueConversation,
                                       final WhatsAppMetrics metrics,
                                       final ProduitImageService produitImageService,
                                       final Clock clock) {
        this.clientRepository = clientRepository;
        this.conversationRepository = conversationRepository;
        this.whatsAppPort = whatsAppPort;
        this.orchestrateurIa = orchestrateurIa;
        this.messageRepository = messageRepository;
        this.historiqueConversation = historiqueConversation;
        this.metrics = metrics;
        this.produitImageService = produitImageService;
        this.clock = clock;
    }

    /**
     * Traite un message entrant sous verrou par telephone.
     *
     * <p>Volontairement <b>non transactionnel</b> :
     * <ul>
     *   <li>chaque ecriture (conversation, message, bascule en mode humain) est validee par son
     *       propre commit, ce qui garantit que l'escalade en mode humain survit a une erreur
     *       anterieure (sinon un rollback global remettrait la conversation en mode IA) ;</li>
     *   <li>le verrou encadre l'ensemble des commits, alors qu'une transaction ouverte par le
     *       proxy Spring se terminerait apres la liberation du verrou : un message concurrent
     *       pouvait relire l'ancien mode et ecraser la bascule en mode humain ;</li>
     *   <li>aucune transaction n'est tenue pendant les appels HTTP (LLM, Cloud API).</li>
     * </ul>
     */
    public void traiter(final MessageEntrant message) {
        final String telephone = NormaliseurTelephone.normaliser(message.telephone());
        if (telephone == null) {
            return;
        }
        final Object verrou = verrousTelephone.computeIfAbsent(telephone, k -> new Object());
        synchronized (verrou) {
            traiterSousVerrou(message, telephone);
        }
    }

    private void traiterSousVerrou(final MessageEntrant message, final String telephone) {
        final String texte = message.texte() == null ? "" : message.texte();
        if (DetecteurOptOut.estOpposition(texte)) {
            desinscrireEtConfirmer(telephone, message.nomContact());
            return;
        }

        final Client client = trouverOuCreerClient(telephone, message.nomContact());
        final boolean premiereFois = conversationRepository.findByTelephone(telephone).isEmpty();
        final Conversation conversation = trouverOuCreer(telephone, client);
        conversation.setDerniereActivite(clock.instant());
        conversationRepository.save(conversation);

        marquerLu(telephone, message.wamid());

        if (conversation.getMode() == ModeConversation.HUMAIN) {
            LOG.info("Conversation en mode humain, pas de reponse IA pour {}",
                    Masquage.telephone(telephone));
            return;
        }
        repondreParIa(client, conversation, telephone, texte, message.wamid(), premiereFois);
    }

    /** Envoie un template proactif uniquement si le client est joignable et n'a pas fait opposition. */
    @Transactional
    public boolean envoyerTemplateSiContactable(final Client client, final String nom,
                                                final String langue, final List<String> variables) {
        if (!client.isContactable()) {
            return false;
        }
        final String wamid = whatsAppPort.envoyerTemplate(client.getTelephone(), nom, langue, variables);
        messageRepository.save(messageSortant(client.getTelephone(), wamid, nom, TypeMessage.TEXTE, nom));
        return true;
    }

    private void desinscrireEtConfirmer(final String telephone, final String nom) {
        final Client client = trouverOuCreerClient(telephone, nom);
        client.setContactable(false);
        clientRepository.save(client);
        try {
            final String wamid = whatsAppPort.envoyerTexte(telephone, MESSAGE_OPTOUT);
            messageRepository.save(messageSortant(telephone, wamid, MESSAGE_OPTOUT, TypeMessage.TEXTE, null));
        } catch (Exception e) {
            LOG.warn("Echec de la confirmation d'opt-out pour {} : {} - {}",
                    Masquage.telephone(telephone), e.getClass().getSimpleName(), e.getMessage());
        }
    }

    private void repondreParIa(final Client client, final Conversation conversation,
                               final String telephone, final String texte,
                               final String wamidEntrant, final boolean premiereFois) {
        try {
            final EtatCommande etatCourant =
                    EtatCommandeJson.depuisJson(conversation.getEtatCommandeJson());
            final List<String> historique =
                    historiqueConversation.charger(telephone, wamidEntrant);
            final ResultatIa resultat =
                    orchestrateurIa.traiter(client, etatCourant, historique, texte);
            conversation.setEtatCommandeJson(EtatCommandeJson.versJson(resultat.etat()));
            conversationRepository.save(conversation);
            if (!client.isContactable()) {
                return;
            }
            final String wamid = whatsAppPort.envoyerTexte(telephone, resultat.reponseAuClient());
            messageRepository.save(messageSortant(telephone, wamid, resultat.reponseAuClient(),
                    TypeMessage.TEXTE, null));
            envoyerImages(client, telephone, texte, premiereFois);
            if (resultat.escalade()) {
                basculerHumain(conversation);
            }
        } catch (Exception e) {
            LOG.warn("Echec de la reponse IA, escalade pour {} : {} - {}",
                    Masquage.telephone(telephone), e.getClass().getSimpleName(), e.getMessage(), e);
            metrics.incrementerEchecs();
            basculerHumain(conversation);
        }
    }

    /** Envoie les images produit accompagnees a la reponse (best-effort, sans escalade). */
    private void envoyerImages(final Client client, final String telephone, final String texte,
                               final boolean premiereFois) {
        if (!client.isContactable()) {
            return;
        }
        for (final ImageProduit image : produitImageService.imagesARepondre(texte, premiereFois)) {
            try {
                final String wamid = whatsAppPort.envoyerImage(telephone, image, null);
                messageRepository.save(messageImage(telephone, wamid));
            } catch (Exception e) {
                LOG.warn("Echec de l'envoi de l'image produit {} pour {} : {} - {}",
                        image.nom(), Masquage.telephone(telephone),
                        e.getClass().getSimpleName(), e.getMessage());
            }
        }
    }

    private WhatsAppMessage messageImage(final String telephone, final String wamid) {
        return new WhatsAppMessage(wamid, DirectionMessage.SORTANT, telephone, TypeMessage.IMAGE,
                null, StatutMessage.ENVOYE, null, null);
    }

    private void marquerLu(final String telephone, final String wamid) {
        if (wamid == null || wamid.isBlank()) {
            LOG.warn("Marquage comme lu ignore pour {} : identifiant du message entrant absent",
                    Masquage.telephone(telephone));
            return;
        }
        try {
            whatsAppPort.marquerLu(telephone, wamid);
        } catch (Exception e) {
            LOG.warn("Impossible de marquer comme lu pour {} (wamid={}) : {} - {}",
                    Masquage.telephone(telephone), wamid, e.getClass().getSimpleName(),
                    e.getMessage());
        }
    }

    private Client trouverOuCreerClient(final String telephone, final String nom) {
        return clientRepository.findByTelephone(telephone)
                .orElseGet(() -> clientRepository.save(new Client(
                        nom == null || nom.isBlank() ? "Client WhatsApp" : nom, telephone)));
    }

    private Conversation trouverOuCreer(final String telephone, final Client client) {
        return conversationRepository.findByTelephone(telephone)
                .orElseGet(() -> {
                    final Conversation conversation = new Conversation(null, ModeConversation.IA);
                    conversation.setTelephone(telephone);
                    conversation.setClient(client);
                    return conversationRepository.save(conversation);
                });
    }

    private void basculerHumain(final Conversation conversation) {
        conversation.setMode(ModeConversation.HUMAIN);
        conversationRepository.save(conversation);
    }

    private WhatsAppMessage messageSortant(final String telephone, final String wamid,
                                           final String contenu, final TypeMessage type,
                                           final String templateNom) {
        return new WhatsAppMessage(wamid, DirectionMessage.SORTANT, telephone, type, contenu,
                StatutMessage.ENVOYE, null, templateNom);
    }
}
