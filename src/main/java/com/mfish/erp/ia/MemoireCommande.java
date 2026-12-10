package com.mfish.erp.ia;

import com.mfish.erp.conversation.EtatCommande;
import com.mfish.erp.conversation.EtatCommandeJson;
import com.mfish.erp.conversation.LigneEtatCommande;
import com.mfish.erp.conversation.StatutPropositionLivraison;
import java.text.Normalizer;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalInt;
import org.springframework.stereotype.Component;

/**
 * Memoire de commande d'une conversation : fusionne ce que l'IA vient d'extraire avec l'etat
 * deja connu, sans jamais ecraser une information par du vide.
 *
 * <p>Regles de fusion :
 * <ul>
 *   <li>une valeur absente ou vide ne remplace jamais une valeur connue ;</li>
 *   <li>une valeur differente est une correction du client et remplace l'ancienne ;</li>
 *   <li>« ajoute », « en plus », « encore » ... additionnent la quantite au lieu de la remplacer ;</li>
 *   <li>une annulation remet la memoire a zero.</li>
 * </ul>
 */
@Component
public class MemoireCommande {

    /** Marqueurs d'ajout : la quantite s'additionne au lieu de remplacer la precedente. */
    private static final List<String> MARQUEURS_AJOUT = List.of(
            "ajoute", "ajouter", "rajoute", "rajouter", "en plus", "de plus",
            "encore", "aussi", "supplementaire");

    /** Reponses courtes valant confirmation d'un recapitulatif. */
    private static final List<String> MARQUEURS_CONFIRMATION = List.of(
            "oui", "ok", "d accord", "confirme", "c est bon", "valide", "exact", "parfait",
            "ca marche", "entendu");

    /** Marqueurs de politesse / salutation : reponse breve, sans recapitulatif. */
    private static final List<String> MARQUEURS_SOCIAUX = List.of(
            "merci", "bonjour", "bonsoir", "salut", "au revoir", "a bientot", "a demain",
            "bonne journee", "bonne soiree", "avec plaisir");

    /** Mots (isoles) valant refus d'un creneau propose. */
    private static final List<String> MOTS_REFUS = List.of(
            "non", "refus", "refuse", "impossible", "garde", "garder", "laisse", "laissez");

    /** Expressions valant refus d'un creneau propose. */
    private static final List<String> PHRASES_REFUS = List.of(
            "pas possible", "pas disponible", "ne me convient", "je prefere garder");

    /** Expressions (normalisees) valant demande explicite de parler a un humain. */
    private static final List<String> MARQUEURS_HUMAIN = List.of(
            "parler a un humain", "parler a un agent", "parler a une personne",
            "parler a un responsable", "parler a un commercial", "parler a un conseiller",
            "parler a quelqu un", "je veux un humain", "je veux un agent",
            "un humain", "un agent", "un conseiller", "une vraie personne",
            "un etre humain", "pas un robot");

    /** Emojis de politesse, verifies sur le message brut (non normalise). */
    private static final List<String> EMOJIS_POLITESSE = List.of("👍", "🙏", "❤️", "😊", "🙂", "🥰");

    /** Quantites en toutes lettres (sans chiffre) : a ne pas rejeter comme invention. */
    private static final List<String> MOTS_QUANTITE = List.of(
            "kilo", "kilos", "kg", "kilogramme", "kilogrammes", "gramme", "grammes",
            "un", "une", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf",
            "dix", "onze", "douze", "treize", "quatorze", "quinze", "seize", "vingt",
            "trente", "quarante", "cinquante", "cent");

    /** Au-dela de cette longueur, le message n'est plus une simple confirmation. */
    private static final int LONGUEUR_MAX_CONFIRMATION = 40;

    /** Longueur minimale pour tolerer une faute de frappe (distance de Levenshtein <= 1). */
    private static final int LONGUEUR_MIN_APPROCHANT = 4;

    private final Clock clock;

    /**
     * Horloge injectee pour resoudre les dates relatives (« demain », « apres-demain ») a partir
     * de la date reelle dans le fuseau metier (Yaounde).
     */
    public MemoireCommande(final Clock clock) {
        this.clock = clock;
    }

    /**
     * Fusionne la reponse de l'IA dans l'etat courant.
     */
    public EtatCommande fusionner(final EtatCommande courant, final ReponseIa reponse,
                                  final String message) {
        final EtatCommande etatCourant = courant == null ? EtatCommande.vide() : courant;
        if (reponse == null) {
            return etatCourant;
        }
        final Intention intention = reponse.intentionEnum();
        if (intention == Intention.ANNULATION) {
            return EtatCommande.vide();
        }
        final CommandeIa extrait = reponse.commande();
        if (extrait == null) {
            return etatCourant;
        }

        final LocalDate dateExtraite = dateExtraite(extrait.dateSouhaitee(), message);
        final EtatCommande depart = nouvelleCommande(etatCourant, intention, dateExtraite)
                ? EtatCommande.vide()
                : etatCourant;

        final boolean ajout = contientMarqueur(message, MARQUEURS_AJOUT);
        final boolean quantiteExplicite = messageIndiqueQuantite(message);
        List<LigneEtatCommande> lignes = new ArrayList<>(depart.lignes());
        if (extrait.produits() != null) {
            for (final ProduitIa produit : extrait.produits()) {
                lignes = fusionnerLigne(lignes, produit, ajout, quantiteExplicite);
            }
        }
        final String quartierFinal = valeurOuConservee(extrait.quartier(), depart.quartier());
        final LocalDate dateFinale = dateExtraite == null ? depart.dateLivraison() : dateExtraite;
        final boolean lieuOuDateModifie = (extrait.quartier() != null && !extrait.quartier().isBlank()
                && !SimilariteTexte.normaliser(extrait.quartier())
                        .equals(SimilariteTexte.normaliser(depart.quartier())))
                || (dateFinale != null && !dateFinale.equals(depart.dateLivraison()));
        return new EtatCommande(lignes,
                quartierFinal,
                valeurOuConservee(extrait.adresse(), depart.adresse()),
                dateFinale,
                valeurOuConservee(extrait.heureSouhaitee(), depart.heureLivraison()),
                depart.statut(),
                lieuOuDateModifie ? null : depart.propositionAvant(),
                lieuOuDateModifie ? null : depart.propositionApres(),
                lieuOuDateModifie ? StatutPropositionLivraison.AUCUNE : depart.statutProposition(),
                lieuOuDateModifie ? 0 : depart.relancesProposition());
    }

    /** Recapitulatif d'une commande deja enregistree. */
    public String recapitulatif(final EtatCommande etat) {
        return "Votre commande est enregistree : " + etat.resume() + ".";
    }

    /** Recapitulatif d'une commande complete mais pas encore confirmee par le client. */
    public String recapitulatifAConfirmer(final EtatCommande etat) {
        return "Recapitulatif de votre commande : " + etat.resume()
                + ". Confirmez-vous cette commande ?";
    }

    /**
     * Question portant uniquement sur les informations encore manquantes, precedee d'un rappel
     * de ce qui a deja ete compris (le client ne doit jamais se repeter).
     */
    public String questionSuivante(final EtatCommande etat) {
        final String connu = etat.resume();
        final StringBuilder question = new StringBuilder();
        if (!connu.isBlank()) {
            question.append("J'ai bien note : ").append(connu).append(". ");
        }
        question.append("Il me manque ")
                .append(String.join(", ", etat.champsManquants()))
                .append(" pour enregistrer votre commande.");
        return question.toString();
    }

    /** Traduit l'etat memorise en commande exploitable par {@code OrchestrateurIa}. */
    public CommandeIa versCommandeIa(final EtatCommande etat) {
        final List<ProduitIa> produits = etat.lignes().stream()
                .map(ligne -> new ProduitIa(ligne.nom(), ligne.quantite()))
                .toList();
        return new CommandeIa(produits, etat.quartier(), etat.adresse(),
                etat.dateLivraison() == null ? null : etat.dateLivraison().toString(),
                etat.heureLivraison(), etat.complet());
    }

    /** Vrai si le message est une confirmation courte (« oui », « ok », « c'est bon »...). */
    public boolean estConfirmation(final String message) {
        final String normalise = normaliser(message);
        if (normalise.isBlank() || normalise.length() > LONGUEUR_MAX_CONFIRMATION) {
            return false;
        }
        return MARQUEURS_CONFIRMATION.stream().anyMatch(normalise::contains);
    }

    /** Vrai si le client refuse clairement le creneau propose. */
    public boolean estRefus(final String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        final String normalise = normaliser(message);
        if (Arrays.stream(normalise.split(" ")).anyMatch(MOTS_REFUS::contains)) {
            return true;
        }
        return PHRASES_REFUS.stream().anyMatch(normalise::contains);
    }

    /** Vrai si le client demande explicitement a parler a un humain (filet de securite). */
    public boolean estDemandeHumain(final String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        final String normalise = normaliser(message);
        return MARQUEURS_HUMAIN.stream().anyMatch(normalise::contains);
    }

    /** Vrai si le message est une salutation, un remerciement ou une politesse. */
    public boolean estRemerciementOuSalutation(final String message) {
        if (message == null || message.isBlank() || message.length() > LONGUEUR_MAX_CONFIRMATION) {
            return false;
        }
        if (EMOJIS_POLITESSE.stream().anyMatch(message::contains)) {
            return true;
        }
        final String normalise = normaliser(message);
        return MARQUEURS_SOCIAUX.stream().anyMatch(normalise::contains);
    }

    /** Reponse de politesse apres une commande confirmee : breve, sans recapitulatif. */
    public String reponsePolie() {
        return "Avec plaisir 🐟 Merci pour votre confiance ! L'equipe vous confirme tres vite.";
    }

    /** Vrai si le message indique explicitement une quantite (chiffre ou mot de quantite). */
    private static boolean messageIndiqueQuantite(final String message) {
        final String normalise = normaliser(message);
        if (normalise.matches(".*\\d.*")) {
            return true;
        }
        return Arrays.stream(normalise.split(" "))
                .anyMatch(MOTS_QUANTITE::contains);
    }

    private static boolean nouvelleCommande(final EtatCommande etat, final Intention intention,
                                            final LocalDate dateExtraite) {
        return etat.estEnregistree()
                && intention == Intention.COMMANDE
                && dateExtraite != null
                && !dateExtraite.equals(etat.dateLivraison());
    }

    /**
     * Date extraite par l'IA, completee par une resolution deterministe des expressions relatives
     * (« aujourd'hui », « demain », « apres-demain ») lorsque le modele n'a pas fourni de date.
     * La reference est la date reelle dans le fuseau metier.
     */
    private LocalDate dateExtraite(final String dateSouhaitee, final String message) {
        final LocalDate extraite = EtatCommandeJson.analyserDate(dateSouhaitee);
        if (extraite != null) {
            return extraite;
        }
        final String normalise = normaliser(message);
        if (normalise.isBlank()) {
            return null;
        }
        final LocalDate aujourdhui = LocalDate.now(clock);
        if (normalise.contains("apres demain")) {
            return aujourdhui.plusDays(2);
        }
        if (normalise.contains("demain")) {
            return aujourdhui.plusDays(1);
        }
        if (normalise.contains("aujourd hui") || normalise.contains("aujourdhui")) {
            return aujourdhui;
        }
        return null;
    }

    /**
     * Message honnete en cas d'echec de l'enregistrement : il conserve et rappelle les
     * informations deja collectees sans pretendre que la commande a reussi.
     */
    public String messageEchecEnregistrement(final EtatCommande etat) {
        final String resume = etat == null || etat.resume().isBlank()
                ? ""
                : " J'ai bien conserve les informations de votre commande : " + etat.resume() + ".";
        return "Desole, je rencontre un probleme technique pour finaliser votre demande 🙏"
                + resume
                + " Je transmets le probleme a notre equipe afin qu'elle puisse vous aider.";
    }

    private static List<LigneEtatCommande> fusionnerLigne(final List<LigneEtatCommande> lignes,
                                                          final ProduitIa produit,
                                                          final boolean ajout,
                                                          final boolean quantiteExplicite) {
        if (produit == null) {
            return lignes;
        }
        final int quantite = Math.max(produit.quantite(), 0);
        final OptionalInt position = position(lignes, produit.nom());
        if (position.isEmpty()) {
            if (normaliser(produit.nom()).isBlank() || quantite <= 0 || !quantiteExplicite) {
                return lignes;
            }
            final List<LigneEtatCommande> completees = new ArrayList<>(lignes);
            completees.add(new LigneEtatCommande(produit.nom(), quantite));
            return completees;
        }
        final int index = position.getAsInt();
        final LigneEtatCommande existante = lignes.get(index);
        final int nouvelleQuantite;
        if (quantite <= 0) {
            nouvelleQuantite = existante.quantite();
        } else if (ajout && existante.quantite() > 0) {
            nouvelleQuantite = existante.quantite() + quantite;
        } else {
            nouvelleQuantite = quantite;
        }
        final List<LigneEtatCommande> misesAJour = new ArrayList<>(lignes);
        misesAJour.set(index, new LigneEtatCommande(existante.nom(), nouvelleQuantite));
        return misesAJour;
    }

    /**
     * Position de la ligne correspondant au produit cite. Un nom vide designe l'unique ligne
     * existante (« ajoute 1 kilo » sans repriser le produit).
     */
    private static OptionalInt position(final List<LigneEtatCommande> lignes, final String nom) {
        final String recherche = normaliser(nom);
        if (recherche.isBlank()) {
            return lignes.size() == 1 ? OptionalInt.of(0) : OptionalInt.empty();
        }
        for (int i = 0; i < lignes.size(); i++) {
            final String candidat = normaliser(lignes.get(i).nom());
            if (candidat.equals(recherche)) {
                return OptionalInt.of(i);
            }
            final int longueurMin = Math.min(candidat.length(), recherche.length());
            if (longueurMin >= LONGUEUR_MIN_APPROCHANT
                    && SimilariteTexte.levenshtein(candidat, recherche) <= 1) {
                return OptionalInt.of(i);
            }
        }
        return OptionalInt.empty();
    }

    private static boolean contientMarqueur(final String message, final List<String> marqueurs) {
        final String normalise = normaliser(message);
        return marqueurs.stream().anyMatch(normalise::contains);
    }

    private static String valeurOuConservee(final String nouvelle, final String existante) {
        return nouvelle == null || nouvelle.isBlank() ? existante : nouvelle.trim();
    }

    /** Minuscules, sans accents, sans ponctuation et a espaces uniques. */
    private static String normaliser(final String valeur) {
        if (valeur == null) {
            return "";
        }
        return Normalizer.normalize(valeur.toLowerCase(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
