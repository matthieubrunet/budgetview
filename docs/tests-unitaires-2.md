# Tests unitaires, second chantier : triggers restants, catégorisation automatique, statistiques

**État : ouvert le 2026-11-22**, à la suite du premier chantier ([tests-unitaires.md](tests-unitaires.md), terminé le
2026-11-22). Ce document en reprend la méthode et les conventions ; il n'en répète pas les comptes rendus.

## Pourquoi un second chantier

Le premier chantier n'était pas exhaustif. Il portait sur les classes repérées par le sondage du 2026-11-18 (4 classes)
et par la mesure de couverture du lot A (classes de calcul aux branches les moins couvertes). Sur 43 triggers, 3 ont été
testés (F2), plus la migration (F3).

Sa leçon principale décide de la forme de celui-ci : **la couverture des branches ne désigne pas les défauts.** Les
triggers du lot F2 étaient couverts à plus de 90 % par les tests fonctionnels, et ont pourtant donné 5 défauts corrigés.
Les défauts tiennent à des valeurs et à des enchaînements jamais essayés (premier mois d'un compte, mois futurs sans
opération, carte à débit différé…). D'autres triggers en ont donc probablement.

Priorité : ce qui touche les chiffres que Matthieu consulte tous les jours (comptes courants et épargne, import OFX de
ses banques, budget, cartes à débit différé). Matthieu n'utilise ni CSV ni QIF, ni les projets de façon intensive
(à confirmer au lot G0).

## Méthode (reprise du premier chantier)

- Un lot = un sous-agent, lancé depuis la session principale, qui s'arrête avant toute correction de comportement.
- Suite complète de `bv_desktop` avant et après, **lancée seule** (rien d'autre ne tourne, même une sonde `javac`).
- Tests de caractérisation d'abord, verts, défauts compris (signalés en commentaire), dans un commit à part. Sonde
  efficace : classe de test à affichages `PROBE`, lancée par `-Dtest`, puis convertie en assertions.
- Pour les triggers : base commune `AllTriggersTestCase` (voir `PositionTriggerTest`, `PlannedTransactionsTest`,
  `BudgetStatTriggerTest`).
- Avant de qualifier un défaut : l'aide de `bv_website` et les tests fonctionnels de **tous** les lecteurs des données
  concernées (leçon de F2c : le défaut du solde d'ouverture n'était figé que dans un test du tableau de bord).
  Une valeur qui détonne avec les étapes voisines d'un test fonctionnel signale un défaut figé par l'auteur.
- Questions à Matthieu formulées **en termes d'usage** : ce qu'il fait, ce qu'il voit, ce qu'il devrait voir.
- Un commit par correction, qui change l'assertion concernée. Compte rendu du lot ici même, avec chiffres et
  apprentissages.

## Lots

- [ ] **G0. Mesure et découpage.** Couverture JaCoCo sur le code actuel (`mvn -Pcoverage test -pl
  budgetview/bv_desktop && docs/audit/coverage.sh`), le code ayant changé depuis le lot A (nettoyage d'avant la 5.0,
  corrections). Pour chaque trigger non testé et chaque classe ci-dessous : branches couvertes, lecteurs (écrans qui
  affichent ses données), lien avec l'usage de Matthieu. Ajuster et ordonner les lots G1 et suivants ci-dessous, et
  en signaler l'ordre à Matthieu. Aucun test écrit à ce lot.
- [ ] **G1. Épargne** : `SavingsBudgetStatTrigger`, `SavingsDateActiveBudgetTrigger`,
  `SavingsUpdateSeriesMirrorTrigger` (virements entre comptes courants et épargne, enveloppes miroirs).
- [ ] **G2. Cartes à débit différé** : `DeferredAccountTrigger`, `DeferredCardDayTrigger`,
  `DeferredDayChangeTrigger`, `DeferredOperationTrigger` (jour de débit, rattachement des achats au prélèvement).
- [ ] **G3. Budgets des enveloppes** : `AutomaticSeriesBudgetTrigger`, `IrregularSeriesBudgetCreationTrigger`,
  `MonthsToSeriesBudgetTrigger`, `PastTransactionUpdateSeriesBudgetTrigger`, `SeriesBudgetTrigger`,
  `UpdateActiveBudgetTrigger` (montants prévus calculés à partir du passé, mois actifs).
- [ ] **G4. Statistiques des enveloppes et des groupes** : `ActualSeriesStatTrigger`, `PlannedSeriesStatTrigger`,
  `SeriesStatSummaryTrigger`, `SeriesStatForGroupsTrigger`, `SubSeriesStatTrigger`, et les classes `SeriesStat`,
  `SeriesShape` (vue Budget, analyses).
- [ ] **G5. Catégorisation automatique à l'import** : `AutoCategorizationFunctor` et ce qu'il appelle (rattachement
  d'une opération importée à l'enveloppe d'une opération passée de même libellé).
- [ ] **G6. Comptes et cohérence** : `AccountInitialPositionTrigger`, `AccountDeletionTrigger`,
  `UpdateAccountOnTransactionDelete`, `AccountWeatherTrigger`, `SeriesDeletionTrigger`, `SubSeriesDeletionTrigger`,
  `DeleteUnusedSeriesGroupTrigger`, `SeriesRenameTrigger`.
- [ ] **G7. Projets** (`triggers/projects`, 17 triggers), si G0 montre que Matthieu s'en sert ou qu'ils lisent des
  chiffres du budget.
- [ ] **G8. À trancher après G0** : export (`OfxExporter`, `TsvExporter`), `UserPreferences` (17/50 branches au lot A),
  manques de `globs` (`model.impl`, `model.repository`, mesurés par sa propre suite).

Hors périmètre : l'interface (couverte par ~1 000 tests fonctionnels), Budgea et le cloud (coupés,
[perimetre-local.md](perimetre-local.md)), l'import JSON (décision de l'audit 1b).
