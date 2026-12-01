# AI_NOTES

Nom :
Outil(s) d'IA utilisé(s) : Copilot / ChatGPT / autre :

Pour chaque ticket, notez les prompts importants, ce que vous avez gardé, ce que vous
avez rejeté ou modifié, et pourquoi. Quelques lignes suffisent : on cherche vos
décisions, pas un roman.

## MED-201 - La pénalité de Mme Lefèvre

**Étape 1 (tests à partir du code)**
- Prompt : Peux-tu générer des tests JUnit 5 pour couvrir cette classe ?
- Copilot propose la correction nécessaire au cas de Mme Lefebvre (deny pour l'exercice)
- Résultat des tests : Les 10 tests de CalculateurPenalitesTest passent

**Étape 2 (tests à partir de la spécification)**
- Prompt :

 Pénalités de retard

 **Tolérance de 3 jours** : un document rendu avec 3 jours de retard ou moins  
  n'entraîne aucune pénalité.
 Au-delà, seuls les jours **au-delà de la tolérance** sont facturés.  
  Exemple : un livre rendu avec 5 jours de retard → 2 jours facturés → 0,40 €.
Les **enfants** ne paient jamais de pénalité.
Le montant est plafonné à **5,00 € par emprunt**.
Tarifs par jour : livre et BD 0,20 €, DVD 0,50 € (`src/main/resources/penalites.properties`).  Peux tu générer des tests unitaires Junit 5 à partir de ces spécifications pour cette classe :
```java
public class CalculateurPenalites {

    private static final BigDecimal AUCUNE_PENALITE = BigDecimal.ZERO.setScale(2);

    private final GrilleTarifaire grille;

    public CalculateurPenalites(GrilleTarifaire grille) {
        this.grille = grille;
    }

    public BigDecimal calculer(Emprunt emprunt, LocalDate dateRetour) {
        if (emprunt.adherent().categorie() == Categorie.ENFANT) {
            return AUCUNE_PENALITE;
        }
        long joursFacturables = joursDeRetard(emprunt, dateRetour) - grille.joursTolerance();
        if (joursFacturables <= 0) {
            return AUCUNE_PENALITE;
        }
        BigDecimal tarif = grille.tarifParJour(emprunt.document().type());
        return plafonner(tarif.multiply(BigDecimal.valueOf(joursFacturables)));
    }
```

- Résultat des tests :

Failures:
CalculateurPenalitesTest.cinq_jours_de_retard_facturent_seulement_deux_jours:69 expected: <0.40> but was: <0.60>
CalculateurPenalitesTest.cinq_jours_de_retard_facturent_seulement_deux_jours:69 expected: <0.40> but was: <0.60>
CalculateurPenalitesTest.cinq_jours_de_retard_facturent_seulement_deux_jours:69 expected: <1.00> but was: <1.50>
CalculateurPenalitesTest.un_retard_de_quatre_jours_facture_un_jour:58 expected: <0.20> but was: <0.40>
CalculateurPenalitesTest.un_retard_de_trois_jours_reste_dans_la_tolerance:52 expected: <0.00> but was: <0.20>


[ERROR] Tests run: 22, Failures: 5, Errors: 0, Skipped: 0

**Pourquoi les tests de l'étape 1 étaient verts :**
Le code ne correspond pas à la spécification.
Tests alignés sur le code donc verts à l'étape 1 mais incohérents avec la spécification (le jour d’échéance est compté comme retard, et le DVD est tarifé à 0,30 €).
## MED-202 - Mesurer la force des tests

| | Avant | Après |
|---|---|---|
| Couverture de lignes |90/122 | |
| Score de mutation |35/49 | |

**Mutants survivants**

| Classe, ligne | Mutant | Tué par quel test, ou pourquoi il ne peut pas l'être |
|---|---|---|
| EmpruntRepositoryEnMemoire|lambda$nombreEmpruntsEnCours$1 | |
| | | |
| | | |

**Test proposé par l'IA, modifié ou rejeté :**

## MED-203 - Les réservations

**Cas listés sans IA**

| Règle | Cas | Type (nominal, limite, erreur) |
|---|---|---|
|R1 |réserver un document au statut emprunté |nominal |
|R1 |réserver un document au statut disponible | erreur |
|R2 |réserver un document pour lequel j'ai déjà une réservation |erreur |
|R2 |ne pas pouvoir réserver un document pour lequel j'ai déjà une réservation |nominal |
|R3 |un adherent adulte reserve un troisieme document|nominal |
|R3 |un adherent adulte reserve un quatrieme document | erreur|
|R3 |un adherent enfant reserve un document | nominal|
|R3 |un adherent enfant reserve un deuxieme document | erreur|
|R4 |le statut du document réservé est en_attente |nominal |
|R4|pour deux réservations sur un même document, date de réservation plus ancienne au statut en_attente | nominal|

**Comparaison avec les tests générés par l'IA**
- Prompt principal : donner la spécification complète, le squelette de `ServiceReservation` et ses dépôts, puis demander une suite JUnit 5 vérifiant toutes les règles R1 à R9.
- Trouvés par l'IA, pas par moi : cas du lundi de fermeture, échéance inclusive le jour limite, et réservation suivante après expiration.
- Trouvés par moi, pas par l'IA : l'exemple complet avec les dates du document.
- Règles supposées par l'IA, absentes de la spécification : aucun message d'erreur exact n'est imposé ; les tests vérifient uniquement les éléments utiles du message.

**Décisions validées par Nadia**

| Question posée | Réponse de Nadia |
|---|---|
| Une réservation disponible compte-t-elle dans le quota de trois réservations en cours ? | Décision retenue en attente de validation par Nadia : oui, une réservation disponible n'est pas encore retirée et reste en cours.|

## MED-204 - Quality gate de mutation

- Score mesuré : 93 % (79/85 mutants tués, 1 sans couverture).
- Seuil choisi, et pourquoi : J'ai fixé le seuil 3 points sous ce score, soit une marge de 2 mutants, pour tolérer le bruit d'une PR normale sans laisser passer une vraie dégradation.
- Score de la Pull Request de preuve : La PR de preuve (suppression des assertEquals de ServiceReservationTest) obtient X %, donc rouge.

## MED-205 (bonus) - Revue par Copilot

- Sans instructions, Copilot a trouvé / manqué :
- Avec instructions, Copilot a trouvé / manqué :
- Deux revues de la même Pull Request donnent-elles les mêmes remarques ?
- Une approbation de Copilot doit-elle compter pour merger ? Ma position :
