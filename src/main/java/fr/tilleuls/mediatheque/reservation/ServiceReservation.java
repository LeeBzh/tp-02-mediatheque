package fr.tilleuls.mediatheque.reservation;

import fr.tilleuls.mediatheque.emprunt.ServiceEmprunt;
import fr.tilleuls.mediatheque.emprunt.EmpruntRepository;
import fr.tilleuls.mediatheque.model.Adherent;
import fr.tilleuls.mediatheque.model.Document;
import fr.tilleuls.mediatheque.model.Reservation;
import fr.tilleuls.mediatheque.model.Categorie;
import fr.tilleuls.mediatheque.model.StatutReservation;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Réservations de documents. Règles métier : docs/SPEC_RESERVATION.md
 */
public class ServiceReservation {

    private final ReservationRepository reservations;
    private final EmpruntRepository emprunts;
    private final Clock horloge;

    public ServiceReservation(ReservationRepository reservations, EmpruntRepository emprunts, Clock horloge) {
        this.reservations = reservations;
        this.emprunts = emprunts;
        this.horloge = horloge;
    }

    /**
     * US 1 : un adhérent réserve un document.
     *
     * @throws ReservationRefuseeException si la réservation n'est pas possible
     */
    public Reservation reserver(Adherent adherent, Document document) {
        if (!emprunts.estEmprunte(document.code())) {
            throw new ReservationRefuseeException(
                    "Le document " + document.code() + " n'est pas actuellement emprunté");
        }

        boolean dejaReserve = reservations.deLAdherent(adherent.numero()).stream()
                .anyMatch(reservation -> reservation.document().code().equals(document.code())
                        && reservation.statut() != StatutReservation.EXPIREE);
        if (dejaReserve) {
            throw new ReservationRefuseeException(
                    "L'adhérent " + adherent.numero()
                            + " a déjà une réservation en cours sur le document " + document.code());
        }

        int quota = adherent.categorie() == Categorie.ENFANT ? 1 : 3;
        long reservationsEnCours = reservations.deLAdherent(adherent.numero()).stream()
                .filter(reservation -> reservation.statut() == StatutReservation.EN_ATTENTE
                        || reservation.statut() == StatutReservation.DISPONIBLE)
                .count();
        if (reservationsEnCours >= quota) {
            throw new ReservationRefuseeException(
                    "Quota atteint pour l'adhérent " + adherent.numero()
                            + " (" + quota + " réservation"
                            + (quota > 1 ? "s" : "") + " maximum)");
        }

        Reservation reservation = new Reservation(adherent, document, LocalDate.now(horloge));
        reservations.enregistrer(reservation);
        return reservation;
    }

    /**
     * US 2 : le document vient d'être rendu à l'accueil.
     *
     * @return la réservation mise à disposition, ou vide si personne n'attendait ce document
     */
    public Optional<Reservation> documentRendu(Document document) {
        Optional<Reservation> suivante = reservations.duDocument(document.code()).stream()
                .filter(reservation -> reservation.statut() == StatutReservation.EN_ATTENTE)
                .findFirst();
        if (suivante.isEmpty()) {
            return Optional.empty();
        }

        LocalDate limite = ServiceEmprunt.premierJourDOuverture(LocalDate.now(horloge).plusDays(3));
        suivante.get().mettreADisposition(limite);
        return suivante;
    }

    /**
     * US 3 : traitement lancé chaque matin par l'accueil.
     *
     * @return les réservations qui viennent d'expirer
     */
    public List<Reservation> expirerReservations() {
        LocalDate aujourdhui = LocalDate.now(horloge);
        List<Reservation> expirees = reservations.toutes().stream()
                .filter(reservation -> reservation.statut() == StatutReservation.DISPONIBLE)
                .filter(reservation -> reservation.dateLimiteRetrait() != null)
                .filter(reservation -> reservation.dateLimiteRetrait().isBefore(aujourdhui))
                .toList();

        java.util.Set<String> documentsPromus = new java.util.HashSet<>();
        for (Reservation reservation : expirees) {
            reservation.expirer();
            String codeDocument = reservation.document().code();
            if (!documentsPromus.contains(codeDocument)
                    && reservations.duDocument(codeDocument).stream()
                    .noneMatch(r -> r.statut() == StatutReservation.DISPONIBLE)) {
                reservations.duDocument(codeDocument).stream()
                        .filter(r -> r.statut() == StatutReservation.EN_ATTENTE)
                        .findFirst()
                        .ifPresent(r -> r.mettreADisposition(
                                ServiceEmprunt.premierJourDOuverture(aujourdhui.plusDays(3))));
                documentsPromus.add(codeDocument);
            }
        }
        return expirees;
    }

}
