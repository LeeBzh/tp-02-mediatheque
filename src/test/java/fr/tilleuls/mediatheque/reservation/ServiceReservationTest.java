package fr.tilleuls.mediatheque.reservation;

import fr.tilleuls.mediatheque.emprunt.EmpruntRepositoryEnMemoire;
import fr.tilleuls.mediatheque.model.Adherent;
import fr.tilleuls.mediatheque.model.Categorie;
import fr.tilleuls.mediatheque.model.Document;
import fr.tilleuls.mediatheque.model.Emprunt;
import fr.tilleuls.mediatheque.model.Reservation;
import fr.tilleuls.mediatheque.model.StatutReservation;
import fr.tilleuls.mediatheque.model.TypeDocument;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceReservationTest {

    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");
    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 11, 25);

    private final ReservationRepositoryEnMemoire reservations = new ReservationRepositoryEnMemoire();
    private final EmpruntRepositoryEnMemoire emprunts = new EmpruntRepositoryEnMemoire();
    private final ServiceReservation service = new ServiceReservation(reservations, emprunts, horlogeAu(AUJOURDHUI));

    private final Adherent adulte = new Adherent("A-0042", "Jeanne Martin", Categorie.ADULTE);
    private final Document livre = livre("L-0001");

    @Test
    void R1_un_document_emprunte_peut_etre_reserve() {
        emprunter(adulte, livre, AUJOURDHUI);

        Reservation reservation = service.reserver(adulte, livre);

        assertEquals(adulte, reservation.adherent());
        assertEquals(livre, reservation.document());
        assertEquals(AUJOURDHUI, reservation.dateReservation());
        assertEquals(StatutReservation.EN_ATTENTE, reservation.statut());
    }

    @Test
    void R1_un_document_disponible_n_est_pas_reservable() {
        ReservationRefuseeException refus = assertThrows(ReservationRefuseeException.class,
                () -> service.reserver(adulte, livre));

        assertTrue(refus.getMessage().contains(livre.code()));
        assertTrue(reservations.toutes().isEmpty());
    }

    @Test
    void R2_un_adherent_ne_peut_pas_reserver_deux_fois_le_meme_document() {
        emprunter(adulte, livre, AUJOURDHUI);
        service.reserver(adulte, livre);

        ReservationRefuseeException refus = assertThrows(ReservationRefuseeException.class,
                () -> service.reserver(adulte, livre));

        assertTrue(refus.getMessage().contains("déjà"));
        assertEquals(1, reservations.deLAdherent(adulte.numero()).size());
    }

    @Test
    void R3_un_adulte_peut_avoir_trois_reservations_en_cours() {
        for (int i = 1; i <= 3; i++) {
            Document document = livre("L-010" + i);
            emprunter(adulte, document, AUJOURDHUI);
            service.reserver(adulte, document);
        }

        assertEquals(3, reservations.deLAdherent(adulte.numero()).size());
    }

    @Test
    void R3_un_adulte_au_quota_est_refuse_a_la_quatrieme_reservation() {
        for (int i = 1; i <= 3; i++) {
            Document document = livre("L-020" + i);
            emprunter(adulte, document, AUJOURDHUI);
            service.reserver(adulte, document);
        }

        Document dernier = livre("L-0204");
        emprunter(adulte, dernier, AUJOURDHUI);
        ReservationRefuseeException refus = assertThrows(ReservationRefuseeException.class,
                () -> service.reserver(adulte, dernier));

        assertTrue(refus.getMessage().contains("3 réservations maximum"));
    }

    @Test
    void R3_un_enfant_peut_avoir_une_reservation_et_est_refuse_a_la_seconde() {
        Adherent enfant = new Adherent("E-0007", "Léo Martin", Categorie.ENFANT);
        emprunter(enfant, livre("L-0301"), AUJOURDHUI);
        emprunter(enfant, livre("L-0302"), AUJOURDHUI);
        service.reserver(enfant, livre("L-0301"));

        ReservationRefuseeException refus = assertThrows(ReservationRefuseeException.class,
                () -> service.reserver(enfant, livre("L-0302")));

        assertTrue(refus.getMessage().contains("1 réservation maximum"));
    }

    @Test
    void R4_une_reservation_acceptee_est_en_attente() {
        emprunter(adulte, livre, AUJOURDHUI);

        Reservation reservation = service.reserver(adulte, livre);

        assertEquals(StatutReservation.EN_ATTENTE, reservation.statut());
    }

    @Test
    void R5_un_document_rendu_met_a_disposition_la_plus_ancienne_reservation() {
        Adherent premier = new Adherent("A-0001", "Premier", Categorie.ADULTE);
        Adherent suivant = new Adherent("A-0002", "Suivant", Categorie.ADULTE);
        emprunter(premier, livre, AUJOURDHUI.minusDays(10));
        emprunter(suivant, livre, AUJOURDHUI.minusDays(10));

        ServiceReservation serviceHier = new ServiceReservation(reservations, emprunts, horlogeAu(AUJOURDHUI.minusDays(2)));
        Reservation premiere = serviceHier.reserver(premier, livre);
        Reservation seconde = serviceHier.reserver(suivant, livre);

        Optional<Reservation> disponible = service.documentRendu(livre);

        assertTrue(disponible.isPresent());
        assertEquals(premiere, disponible.get());
        assertEquals(StatutReservation.DISPONIBLE, premiere.statut());
        assertEquals(StatutReservation.EN_ATTENTE, seconde.statut());
    }

    @Test
    void R6_la_limite_dimanche_est_reportee_au_mardi() {
        emprunter(adulte, livre, AUJOURDHUI.minusDays(10));
        service.reserver(adulte, livre);
        ServiceReservation jeudi19 = new ServiceReservation(reservations, emprunts, horlogeAu(LocalDate.of(2026, 11, 19)));

        Reservation disponible = jeudi19.documentRendu(livre).orElseThrow();

        assertEquals(LocalDate.of(2026, 11, 24), disponible.dateLimiteRetrait());
    }

    @Test
    void R6_le_lundi_de_fermeture_est_aussi_reporte_au_mardi() {
        emprunter(adulte, livre, AUJOURDHUI.minusDays(10));
        service.reserver(adulte, livre);

        Reservation disponible = new ServiceReservation(reservations, emprunts,
                horlogeAu(LocalDate.of(2026, 11, 20))).documentRendu(livre).orElseThrow();

        assertEquals(LocalDate.of(2026, 11, 24), disponible.dateLimiteRetrait());
    }

    @Test
    void R7_le_retour_sans_reservation_ne_change_rien() {
        emprunter(adulte, livre, AUJOURDHUI);

        Optional<Reservation> disponible = service.documentRendu(livre);

        assertTrue(disponible.isEmpty());
        assertTrue(emprunts.estEmprunte(livre.code()));
    }

    @Test
    void R8_une_reservation_disponible_est_valable_inclusivement_jusqu_a_sa_limite() {
        emprunter(adulte, livre, AUJOURDHUI.minusDays(10));
        Reservation reservation = service.reserver(adulte, livre);
        reservation.mettreADisposition(LocalDate.of(2026, 11, 25));

        List<Reservation> expirees = service.expirerReservations();

        assertTrue(expirees.isEmpty());
        assertEquals(StatutReservation.DISPONIBLE, reservation.statut());
    }

    @Test
    void R8_une_reservation_disponible_expire_le_lendemain_de_sa_limite() {
        emprunter(adulte, livre, AUJOURDHUI.minusDays(10));
        Reservation reservation = service.reserver(adulte, livre);
        reservation.mettreADisposition(LocalDate.of(2026, 11, 24));

        List<Reservation> expirees = service.expirerReservations();

        assertEquals(List.of(reservation), expirees);
        assertEquals(StatutReservation.EXPIREE, reservation.statut());
    }

    @Test
    void R9_l_expiration_met_la_reservation_suivante_a_disposition() {
        Adherent premier = new Adherent("A-0001", "Premier", Categorie.ADULTE);
        Adherent suivant = new Adherent("A-0002", "Suivant", Categorie.ADULTE);
        emprunter(premier, livre, AUJOURDHUI.minusDays(10));
        emprunter(suivant, livre, AUJOURDHUI.minusDays(10));
        Reservation premiere = service.reserver(premier, livre);
        Reservation seconde = service.reserver(suivant, livre);
        premiere.mettreADisposition(LocalDate.of(2026, 11, 24));

        List<Reservation> expirees = service.expirerReservations();

        assertEquals(List.of(premiere), expirees);
        assertEquals(StatutReservation.EXPIREE, premiere.statut());
        assertEquals(StatutReservation.DISPONIBLE, seconde.statut());
        assertEquals(LocalDate.of(2026, 11, 28), seconde.dateLimiteRetrait());
    }

    @Test
    void exemple_complet_les_miserables() {
        Adherent petit = new Adherent("A-0001", "M. Petit", Categorie.ADULTE);
        Adherent leroy = new Adherent("A-0002", "Mme Leroy", Categorie.ADULTE);
        emprunter(petit, livre, LocalDate.of(2026, 11, 19));

        ServiceReservation mardi10 = new ServiceReservation(reservations, emprunts,
                horlogeAu(LocalDate.of(2026, 11, 10)));
        Reservation reservationPetit = mardi10.reserver(petit, livre);

        ServiceReservation jeudi12 = new ServiceReservation(reservations, emprunts,
                horlogeAu(LocalDate.of(2026, 11, 12)));
        Reservation reservationLeroy = jeudi12.reserver(leroy, livre);

        ServiceReservation jeudi19 = new ServiceReservation(reservations, emprunts,
                horlogeAu(LocalDate.of(2026, 11, 19)));
        Reservation miseDeCote = jeudi19.documentRendu(livre).orElseThrow();
        assertEquals(reservationPetit, miseDeCote);
        assertEquals(LocalDate.of(2026, 11, 24), miseDeCote.dateLimiteRetrait());

        ServiceReservation mercredi25 = new ServiceReservation(reservations, emprunts,
                horlogeAu(LocalDate.of(2026, 11, 25)));
        List<Reservation> expirees = mercredi25.expirerReservations();

        assertEquals(List.of(reservationPetit), expirees);
        assertEquals(StatutReservation.EXPIREE, reservationPetit.statut());
        assertEquals(StatutReservation.DISPONIBLE, reservationLeroy.statut());
        assertEquals(LocalDate.of(2026, 11, 28), reservationLeroy.dateLimiteRetrait());
    }

    private void emprunter(Adherent adherent, Document document, LocalDate date) {
        emprunts.enregistrer(new Emprunt(adherent, document, date, date.plusDays(21)));
    }

    private static Clock horlogeAu(LocalDate jour) {
        return Clock.fixed(jour.atStartOfDay(PARIS).toInstant(), PARIS);
    }

    private static Document livre(String code) {
        return new Document(code, "Livre " + code, TypeDocument.LIVRE);
    }
}
