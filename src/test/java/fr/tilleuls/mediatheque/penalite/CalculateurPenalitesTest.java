package fr.tilleuls.mediatheque.penalite;

import fr.tilleuls.mediatheque.model.Adherent;
import fr.tilleuls.mediatheque.model.Categorie;
import fr.tilleuls.mediatheque.model.Document;
import fr.tilleuls.mediatheque.model.Emprunt;
import fr.tilleuls.mediatheque.model.TypeDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CalculateurPenalitesTest {

    private static final LocalDate RETOUR_PREVU = LocalDate.of(2026, 3, 10);

    private final GrilleTarifaire grille = new GrilleTarifaire(
            Map.of(TypeDocument.LIVRE, new BigDecimal("0.20"),
                   TypeDocument.BD, new BigDecimal("0.20"),
                   TypeDocument.DVD, new BigDecimal("0.50")),
            new BigDecimal("5.00"),
            3);

    private final CalculateurPenalites calculateur = new CalculateurPenalites(grille);

    private final Adherent adulte = new Adherent("A-0042", "Jeanne Martin", Categorie.ADULTE);

    private Emprunt empruntDe(TypeDocument type) {
        Document document = new Document("D-0001", "Un document", type);
        return new Emprunt(adulte, document, RETOUR_PREVU.minusDays(type.dureeEmpruntJours()), RETOUR_PREVU);
    }

    @Test
    void pas_de_penalite_si_le_document_est_rendu_a_temps() {
        assertEquals(new BigDecimal("0.00"),
                calculateur.calculer(empruntDe(TypeDocument.LIVRE), RETOUR_PREVU));
    }

    @Test
    void pas_de_penalite_si_le_document_est_rendu_en_avance() {
        assertEquals(new BigDecimal("0.00"),
                calculateur.calculer(empruntDe(TypeDocument.LIVRE), RETOUR_PREVU.minusDays(4)));
    }

    @Test
    void un_retard_de_trois_jours_reste_dans_la_tolerance() {
        assertEquals(new BigDecimal("0.00"),
                calculateur.calculer(empruntDe(TypeDocument.LIVRE), RETOUR_PREVU.plusDays(3)));
    }

    @Test
    void aucun_tarif_n_est_requis_si_le_retard_est_dans_la_tolerance() {
        GrilleTarifaire grilleSansTarifDvd = new GrilleTarifaire(
                Map.of(TypeDocument.LIVRE, new BigDecimal("0.20")),
                new BigDecimal("5.00"),
                3);
        CalculateurPenalites calculateurSansTarifDvd = new CalculateurPenalites(grilleSansTarifDvd);
        Document dvd = new Document("V-0001", "Le Voyage de Chihiro", TypeDocument.DVD);
        Emprunt emprunt = new Emprunt(adulte, dvd, RETOUR_PREVU.minusDays(7), RETOUR_PREVU);

        assertEquals(new BigDecimal("0.00"),
                calculateurSansTarifDvd.calculer(emprunt, RETOUR_PREVU.plusDays(3)));
    }

    @Test
    void un_retard_de_quatre_jours_facture_un_jour() {
        assertEquals(new BigDecimal("0.20"),
                calculateur.calculer(empruntDe(TypeDocument.LIVRE), RETOUR_PREVU.plusDays(4)));
    }

    @ParameterizedTest
    @CsvSource({
            "LIVRE, 0.40",
            "BD, 0.40",
            "DVD, 1.00"
    })
    void cinq_jours_de_retard_facturent_seulement_deux_jours(TypeDocument type, BigDecimal montantAttendu) {
        assertEquals(montantAttendu,
                calculateur.calculer(empruntDe(type), RETOUR_PREVU.plusDays(5)));
    }

    @Test
    void un_enfant_ne_paie_jamais_de_penalite() {
        Adherent enfant = new Adherent("E-0007", "Léo Martin", Categorie.ENFANT);
        Document livre = new Document("L-0001", "Le Petit Prince", TypeDocument.LIVRE);
        Emprunt emprunt = new Emprunt(enfant, livre, RETOUR_PREVU.minusDays(21), RETOUR_PREVU);

        assertEquals(new BigDecimal("0.00"), calculateur.calculer(emprunt, RETOUR_PREVU.plusDays(20)));
    }

    @Test
    void la_penalite_est_plafonnee() {
        assertEquals(new BigDecimal("5.00"),
                calculateur.calculer(empruntDe(TypeDocument.DVD), RETOUR_PREVU.plusDays(60)));
    }
}
