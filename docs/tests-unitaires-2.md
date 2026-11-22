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
(projets : confirmé au lot G0, aucun dans les données ; CSV : 5 correspondances de colonnes enregistrées, à confirmer).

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

Numéros d'origine gardés ; découpage et contenu ajustés au lot G0 (mesure et raisons ci-dessous, « Mesure du lot G0 »).

- [x] **G0. Mesure et découpage.** Fait le 2026-11-22 (« Mesure du lot G0 ») : couverture, lecteurs, usage relevé
  sur une copie de la sauvegarde du jour. Aucun test écrit.
- [ ] **G1. Épargne** : `SavingsBudgetStatTrigger`, `SavingsUpdateSeriesMirrorTrigger` et son visiteur
  `UpdateMirrorSeriesChangeSetVisitor` (ajouté : 23/34 branches, le moins couvert du lot), `SavingsDateActiveBudgetTrigger`
  (virements entre comptes courants et épargne, enveloppes miroirs, mois actifs selon l'ouverture et la clôture du livret).
- [ ] **G2. Cartes à débit différé** : `DeferredAccountTrigger`, `DeferredCardDayTrigger`, `DeferredDayChangeTrigger`,
  `DeferredOperationTrigger`. **Reporté** : aucune carte à débit différé dans les données de Matthieu (à confirmer),
  et F2a, F2b et F2c en ont déjà essayé le cas courant (report au jour de débit, budget du mois de débit).
- [ ] **G3. Budgets des enveloppes**, en deux lots :
  - [x] **G3a. Création des budgets mensuels** (fait le 2026-11-22, « Lot G3a » ci-dessous) : `SeriesBudgetTrigger`, `MonthsToSeriesBudgetTrigger`,
    `UpdateActiveBudgetTrigger`, `IrregularSeriesBudgetCreationTrigger` (ne sert qu'à l'enveloppe « À catégoriser »),
    et `CurrentMonthTrigger` en passant (il fixe `LAST_TRANSACTION_MONTH`, le mois qui sépare réel et prévu partout).
  - [ ] **G3b. Montant automatique** : `AutomaticSeriesBudgetTrigger`, `PastTransactionUpdateSeriesBudgetTrigger`
    (montant prévu recopié du mois précédent, mis à jour quand une opération passée change).
- [ ] **G4. Statistiques et chiffres des écrans**, en deux lots :
  - [ ] **G4a. Statistiques des enveloppes** : `ActualSeriesStatTrigger` (reprendre `ActualSeriesStatTriggerTest`, sur
    l'ancienne base), `PlannedSeriesStatTrigger`, `SeriesStatSummaryTrigger`, `SubSeriesStatTrigger`,
    `SeriesStatForGroupsTrigger` (groupes : en dernier, Matthieu n'en a pas), classes `SeriesStat` et `SeriesShape`.
  - [ ] **G4b. Calculs des écrans** (ajouté, hors IHM et sans test) : `PeriodSeriesStatUpdater` et
    `PeriodBudgetAreaStatUpdater` (jauges de la vue Budget sur la période choisie), `TotalBudgetAreaAmounts`
    (totaux de la vue Budget, **10/28 branches**), `DashboardStatUpdater` (tableau de bord : disponible, reste, météo,
    jours depuis le dernier import) et `AccountWeatherTrigger` (repris de G6).
- [x] **G5. Catégorisation automatique à l'import** (fait le 2026-11-22, « Lot G5 » ci-dessous) :
  `AutoCategorizationFunctor`, et en amont le libellé de
  catégorisation calculé à l'import OFX (`DefaultTransactionAnalyzer`, `OfxTransactionFinalizer`,
  `LabelForCategorizationUpdater`, règles de libellés des banques), sans test unitaire : c'est sur ce libellé que
  l'opération importée retrouve ses semblables.
- [ ] **G6. Comptes et cohérence**, en deux lots :
  - [ ] **G6a. Solde d'ouverture** : `AccountInitialPositionTrigger` (346 lignes, 76/82), `AccountDeletionTrigger`.
  - [ ] **G6b. Cohérence après suppression ou renommage** : `UpdateAccountOnTransactionDelete`, `SeriesDeletionTrigger`,
    `SubSeriesDeletionTrigger`, `DeleteUnusedSeriesGroupTrigger`, `SeriesRenameTrigger`, `DeleteInitialSeriesTrigger`,
    `RealAccountTrigger`. Petits triggers presque entièrement couverts : un lot court, de filet de sécurité.
- [ ] **G7. Projets** (`triggers/projects`, 17 triggers, 82,3 % des branches). **Hors périmètre proposé** : aucun
  projet dans les données de Matthieu. Ils écrivent des enveloppes et des budgets (`ProjectItemToSeriesTrigger`,
  `ProjectItemToSeriesBudgetTrigger`), mais seulement quand un projet existe.
- [ ] **G8. Divers, à trancher par Matthieu** : export (`OfxExporter` 32/38, `TsvExporter` 13/14, un seul test
  unitaire), contrôle des données (`DataCheckingService` et `datacheck.check`, `TransactionCheck` 5/26 et
  `SeriesCheck` 19/36). `UserPreferences` retiré : simplifiée depuis le lot A, 4/8 branches. `globs` retiré : sa propre
  suite le couvre, à mesurer à part si besoin.

**Réponses de Matthieu (2026-11-22)** : comptes courants et épargne, **pas de carte à débit différé** tenue à part ;
montants prévus **surtout fixés** à la main ; CSV plus utilisé ; ni export ni vérification des données.
**Ordre retenu** : G5, G3a, G1, G4a, G4b, G6a, G6b, puis G3b (mode automatique, peu utilisé). **G2, G7 et G8 ne sont
pas traités** dans ce chantier : aucun usage, ils restent couverts par les tests fonctionnels.

**Ordre proposé au lot G0** (avant les réponses) : G5, G3a, G3b, G1, G4a, G4b, G6a, G6b, puis G2, G8 et G7.
- **G5 d'abord** : chaque import OFX passe par là (174 imports, 14 306 opérations), sans aucun test unitaire. Une
  opération rangée dans la mauvaise enveloppe fausse en silence le réel du budget, et Matthieu ne le voit qu'en
  relisant ses opérations.
- **G3a et G3b ensuite** : les budgets mensuels (11 383 chez Matthieu) sont la base de tout le prévu (vue Budget,
  opérations prévues, frise, soldes futurs). F2b et F2c ont testé ce qui les lit, pas ce qui les écrit.
- **G1 après G3** : les enveloppes miroirs recopient les budgets des virements ; mieux vaut avoir caractérisé les
  budgets d'abord. L'épargne fait partie des chiffres consultés tous les jours.
- **G4a puis G4b** : les statistiques alimentent la vue Budget et les analyses ; G4b porte les derniers calculs avant
  l'affichage, dont `TotalBudgetAreaAmounts`, la classe de calcul la moins couverte de ce qui s'affiche chaque jour.
- **G6a, G6b** : le solde d'ouverture ne change qu'à la création ou à la reprise d'un compte (3 comptes) ; G6b est
  un filet de sécurité.
- **G2, G8, G7 en dernier** : aucune trace d'usage dans les données (cartes, projets), ou usage inconnu (export,
  contrôle des données).

Hors périmètre : l'interface (couverte par ~1 000 tests fonctionnels), Budgea et le cloud (coupés,
[perimetre-local.md](perimetre-local.md)), l'import JSON (décision de l'audit 1b).

## Mesure du lot G0

Faite le 2026-11-22 : suite `bv_desktop` sous JaCoCo en **3 min 36** (3 JVM), **1 182 tests, aucun échec** (pas
d'échec par délai dépassé cette fois). Rapports dans `budgetview/bv_desktop/target/coverage/` (`branches.txt`).
Paquet `com.budgetview.triggers` : 90,8 % des branches (171 manquées sur 39 classes) ; `triggers.projects` : 82,3 %
(59 manquées). Comme au lot A, les triggers sont presque entièrement exécutés par les tests fonctionnels : ce qui
leur manque est un test unitaire lisible et des valeurs jamais essayées, pas des branches jamais prises.

### Classes des lots

Branches couvertes / total. « Tests unitaires » : tests existants hors `functests`.

| Lot | Classe | Branches | Lecteurs (écrans et calculs) | Tests unitaires | Usage de Matthieu |
|---|---|---|---|---|---|
| G1 | `SavingsBudgetStatTrigger` | 96/106 | `SavingsBudgetStat` : vue Comptes (`AccountViewPanel`), totaux de la vue Budget (`TotalBudgetAreaAmounts`, `BudgetAreaSummaryComputer`), analyses (graphiques, table) | aucun | épargne |
| G1 | `SavingsUpdateSeriesMirrorTrigger` | 28/34 | budgets de l'enveloppe miroir d'un virement, donc tout ce qui lit `SeriesBudget` | aucun | virements vers l'épargne |
| G1 | `UpdateMirrorSeriesChangeSetVisitor` | 23/34 | idem (création et mise à jour du miroir) | aucun | idem |
| G1 | `SavingsDateActiveBudgetTrigger` | 16/16 | mois actifs des virements d'un livret ouvert ou clos | aucun | idem |
| G2 | `DeferredAccountTrigger` | 32/38 | enveloppe du prélèvement de la carte, compte débité | aucun (cas courant vu en F2a) | aucune carte |
| G2 | `DeferredCardDayTrigger` | 26/30 | `DeferredCardDate` : import (`ImportSession`), édition du compte, décalage d'opération | aucun | aucune carte |
| G2 | `DeferredDayChangeTrigger` | 3/4 | jour de débit des opérations de la carte | aucun | aucune carte |
| G2 | `DeferredOperationTrigger` | 33/52 | idem ; lignes manquées sans objet (décalage interdit, F2a) | aucun | aucune carte |
| G3a | `SeriesBudgetTrigger` | 37/40 | `SeriesBudget` : vue Budget, opérations prévues, statistiques, frise | `SeriesUpdateTriggerTest` (1), `SeriesBudgetBindTransactionsToItemTriggerTest` (4), ancienne base | 11 383 budgets mensuels |
| G3a | `MonthsToSeriesBudgetTrigger` | 59/64 | idem (budgets des nouveaux mois) | aucun | idem |
| G3a | `UpdateActiveBudgetTrigger` | 10/10 | réactive un mois quand on y catégorise une opération | aucun | catégorisation |
| G3a | `IrregularSeriesBudgetCreationTrigger` | 5/6 | budgets de l'enveloppe « À catégoriser » seulement | aucun | — |
| G3a | `CurrentMonthTrigger` | 45/46 | `CurrentMonth.LAST_TRANSACTION_MONTH` : frontière réel / prévu de tous les calculs | aucun | — |
| G3b | `AutomaticSeriesBudgetTrigger` | 24/26 | montant prévu des enveloppes en mode automatique | aucun | inconnu (chiffré) |
| G3b | `PastTransactionUpdateSeriesBudgetTrigger` | 107/114 | idem, à chaque opération passée changée | aucun | idem |
| G4a | `ActualSeriesStatTrigger` | 49/58 | `SeriesStat` : vue Budget (`PeriodSeriesStatUpdater`), analyses, impression, projets | `ActualSeriesStatTriggerTest` (7, ancienne base) | budget |
| G4a | `PlannedSeriesStatTrigger` | 31/32 | idem (prévu) | aucun | budget |
| G4a | `SeriesStatSummaryTrigger` | 19/20 | `SeriesStat.SUMMARY_AMOUNT` : totaux retenus (vue Budget, analyses) | aucun | budget |
| G4a | `SubSeriesStatTrigger` | 29/34 | `SubSeriesStat` : analyses (graphiques, table) | aucun | 9 sous-enveloppes |
| G4a | `SeriesStatForGroupsTrigger` | 24/24 | statistiques des groupes d'enveloppes | aucun | aucun groupe |
| G4a | `desktop.model.SeriesStat` | 64/86 | méthodes de lecture des statistiques | aucun | budget |
| G4a | `desktop.model.SeriesShape` | 112/158 | profil des opérations prévues (`PlannedTransactionCreationTrigger`) | via `PlannedTransactionsTest` (F2b) | budget |
| G4b | `PeriodSeriesStatUpdater` | 97/100 | jauges de la vue Budget sur la période choisie | aucun | quotidien |
| G4b | `PeriodBudgetAreaStatUpdater` | 8/8 | totaux par type d'enveloppe de la période | aucun | quotidien |
| G4b | `TotalBudgetAreaAmounts` | **10/28** | en-têtes de la vue Budget (réel, prévu, reste, dépassement) | via `BudgetAreaSummaryComputerTest` | quotidien |
| G4b | `DashboardStatUpdater` | 73/84 | tableau de bord : disponible, reste, météo, non catégorisées, dernier import | aucun | quotidien |
| G4b | `AccountWeatherTrigger` | 20/22 | météo des comptes (tableau de bord, bouton des comptes) | aucun | quotidien |
| G5 | `AutoCategorizationFunctor` | 63/70 | catégorisation à l'import (`ImportController`) et à la saisie (`TransactionCreationPanel`) | aucun | chaque import |
| G5 | `DefaultTransactionAnalyzer` | 67/76 | libellé et libellé de catégorisation des opérations importées | aucun (tests fonctionnels de banques) | chaque import |
| G5 | `OfxTransactionFinalizer` | 38/42 | idem, propre à l'OFX | aucun | chaque import |
| G6a | `AccountInitialPositionTrigger` | 76/82 | opération et solde d'ouverture, donc tous les soldes | aucun | 3 comptes |
| G6a | `AccountDeletionTrigger` | 21/22 | nettoyage à la suppression d'un compte | aucun | rare |
| G6b | `UpdateAccountOnTransactionDelete`, `SeriesRenameTrigger` | 8/8, 6/6 | dernière opération du compte ; libellés des opérations prévues | aucun | rare |
| G6b | `SeriesDeletionTrigger`, `SubSeriesDeletionTrigger` | 5/6, 5/6 | statistiques et opérations à la suppression | aucun | rare |
| G6b | `DeleteUnusedSeriesGroupTrigger`, `DeleteInitialSeriesTrigger`, `RealAccountTrigger` | 13/14, 13/16, 13/16 | groupes vides ; enveloppes initiales à l'import ; comptes importés d'un compte supprimé | aucun | rare |
| G7 | `triggers/projects` (17 classes) | 82,3 % ; `ProjectTransferToSeriesTrigger` 12/24 | vue Projets ; enveloppes et budgets des projets | aucun | aucun projet |
| G8 | `OfxExporter`, `TsvExporter` | 32/38, 13/14 | export (menu Fichier) | `OfxExporterTest` (1) | inconnu |
| G8 | `datacheck.check.TransactionCheck`, `SeriesCheck` | 5/26, 19/36 | contrôle et réparation des données | `DataCheckingServiceTest` | inconnu |

Autres triggers, hors lots : `MonthTrigger` (24/26, `FutureMonthTriggerTest`), `DayTrigger`, `DateFormatTrigger`,
`AccountGraphTrigger`, `AccountSequenceTrigger`, `AddOnTrigger`, `SameAccountChecker` : entièrement ou presque couverts,
sans calcul de montant. `CloudAccountTrigger` (11/20) : cloud, coupé. Parmi les classes de calcul les moins couvertes
de `branches.txt` restent aussi `ImportSession` (74/106, vue en F1), `AppPaths` (démarrage) et `SeriesWrapper`
(43/64, liste des enveloppes de la vue Budget, à voir en G4b si le temps le permet).

### Usage de Matthieu

Relevé sur une copie de `~/BudgetView-sauvegardes/2026-11-22-dropbox-BudgetView`, supprimée ensuite, sans rien
déchiffrer : dans un snapshot, chaque type est écrit en clair sous la forme longueur, nom, **nombre
d'enregistrements**, puis les enregistrements (identifiant, version, longueur, contenu chiffré). Un type sans
enregistrement n'est pas écrit. Un seul utilisateur. Dernier snapshot (`10119`) :

| Type | Nombre | Lecture |
|---|---|---|
| `account` | 7 | 3 comptes réels (100, 103, 105) et les 4 comptes de synthèse (-1 à -4) ; types chiffrés |
| `transaction` | 14 306 | sur 168 mois (`month`), soit 14 ans d'historique |
| `transactionImport` | 174 | imports de fichiers |
| `realAccount` | 42 | comptes lus dans les fichiers importés |
| `series` | 70 | enveloppes, y compris celles du système |
| `seriesBudget` | 11 383 | budgets mensuels |
| `subSeries` | 9 | sous-enveloppes |
| `accountPositionError` | 2 | écart de solde signalé à l'import, comptes 100 et 103 |
| `csvMapping` | 5 | correspondances de colonnes du dialogue d'import CSV : **un import CSV au moins a eu lieu** |
| `projectAccountGraph` | 7 | un par compte, créé d'office (`ProjectAccountGraphTrigger`) : pas un signe d'usage des projets |
| `synchro`, `bank`, `bankEntity`, `notes`, `userPreferences`… | 1 | |

**Absents**, donc sans aucun enregistrement : `deferredCardDate`, `project`, `projectItem`, `projectTransfer`,
`projectItemAmount`, `seriesGroup`, `picture`. `DeferredCardDayTrigger` crée une date de débit par mois pour chaque
compte déclaré « carte à débit différé » : leur absence indique qu'aucun des 3 comptes ne l'est. Les 10 snapshots de
la copie (depuis `9719`, 13 467 opérations) donnent les mêmes types, et aucun journal ne cite ces noms.

Questions à Matthieu, en termes d'usage :
- Vos cartes à débit différé : apparaissent-elles dans BudgetView comme un compte à part (avec un jour de débit),
  ou seulement par le prélèvement mensuel sur le compte courant ? Les données n'ont aucun compte de carte.
- Les 3 comptes : combien de comptes courants, combien d'épargne ?
- Avez-vous importé des relevés CSV (5 correspondances de colonnes enregistrées), et le faites-vous encore ?
- Vos enveloppes ont-elles un montant prévu fixe, ou en « automatique » (recopié du mois précédent) ?
- Vous servez-vous de l'export (OFX, tableur) ou de la vérification des données ?

## Lot G5 : catégorisation automatique à l'import

**Fait le 2026-11-22** : `DefaultTransactionAnalyzerTest` (17 tests) sur les libellés calculés à l'import OFX, avec les
vraies règles de `banks/` (« Autre », LCL, Banque Postale, Crédit Agricole, et la BNP comme banque sans règle OFX), et
`AutoCategorizationFunctorTest` (31 tests, base `AllTriggersTestCase`) sur le choix de l'enveloppe. Matthieu n'est pas
client de la BNP et n'importe pas de chèques : les cas BNP et chèques valent pour toute banque sans règle OFX.

Ce qu'il faut savoir pour lire les tests :
- **Libellé de catégorisation** (`Transaction.anonymise`, posé par `LabelForCategorizationUpdater` après les règles
  de la banque) : le libellé sans les mots qui contiennent un chiffre. `CB CARREFOUR 09/01` et `CB CARREFOUR 12/04`
  donnent `CB CARREFOUR`. Pour un chèque, un retrait ou une remise, il vient de la note (vide à l'import) : ces types
  sont de toute façon écartés de la catégorisation automatique.
- **Libellé par défaut** (aucune règle ne s'applique) : NAME et MEMO du fichier joints, ou l'un seul s'il contient
  l'autre ; le numéro de chèque remplace un NAME absent. Les règles de `banks/fr/bnp.xml`, restaurées le 2026-11-15,
  ne portent que sur le **QIF** : un relevé OFX de la BNP passe par ce libellé par défaut.
- **Choix de l'enveloppe** (`AutoCategorizationFunctor`) : semblables du même compte, de la plus récente à la plus
  ancienne, sans celles laissées à catégoriser ni celles dont l'enveloppe n'est pas valide le mois de l'opération
  (dates de début et de fin, mois désactivés). Toutes celles du dernier mois et du mois précédent, trois au moins,
  doivent être dans la même enveloppe, sinon l'opération reste à catégoriser. Quatre essais, du plus strict au plus
  large : même libellé complet et même signe, même libellé complet, même signe, toutes.

| Constat | Suite donnée |
|---|---|
| Chèque ou retrait OFX qu'aucune règle de la banque ne reconnaît (BNP, et toute banque sans règle OFX) : prélèvement au libellé de catégorisation commun `CHEQUE`, rangé d'office dans l'enveloppe des derniers chèques ; retrait rangé d'après les retraits au même endroit | **corrigé** (`621008520`), décision de Matthieu : règle commune à toutes les banques, type OFX `CHECK` → chèque, `ATM` → retrait, laissés à catégoriser. Les règles des banques gardent la priorité, un relevé de carte garde son type ; nouveaux imports seulement (`BANK_CONFIG_VERSION` inchangé). Les 36 tests de `specificbanks` restent verts |
| Semblables avec et sans sous-enveloppe : la sous-enveloppe abandonnée était reprise (sans sous-enveloppe sur la plus récente), ou l'opération restait à catégoriser (sous-enveloppe sur la plus récente seulement) | **corrigé** (`cdbe444bf`), décision de Matthieu : la plus récente décide, dans les deux sens. Deux sous-enveloppes différentes restent une ambiguïté (`testNoAutoCategorizationIfAmbiguityOnSubSeries`) |
| Opération importée sans aucun libellé : retrouve les opérations prévues et les parts de ventilation (sans libellé de catégorisation), et peut prendre l'enveloppe des opérations prévues du compte ; `isValid` teste `PLANNED` sur l'opération importée au lieu de la semblable | **figé**, décision de Matthieu : rare, et sans effet probable (plusieurs enveloppes prévues sur un compte se contredisent) |
| Après un changement d'enveloppe, il faut en ranger trois à la main ; une seule semblable dans une autre enveloppe, le mois même ou le précédent, bloque | voulu (`testTakesThreeLastTransactions`) : une ambiguïté laisse à catégoriser |
| Le libellé complet passe avant le signe : un crédit au libellé identique à un débit suit le débit | **limite figée** |
| Un mois écrit en lettres reste dans le libellé de catégorisation : `SALAIRE JANVIER` ne retrouve pas `SALAIRE FEVRIER` | **limite figée**, piste notée dans [idees-ameliorations.md](idees-ameliorations.md) |
| Les libellés dont chaque mot contient un chiffre (`2_AUCHAN`, `7ELEVEN`) ont tous le libellé de catégorisation vide, donc sont semblables ; accents gardés (`ÉLECTRICITÉ` ≠ `ELECTRICITE`) | **limites figées** |
| `Series.ACTIVE` (élément de projet désactivé) n'est pas lu | **limite figée** : aucun projet chez Matthieu |
| Une opération déjà rangée à l'import compte parmi les « catégorisées automatiquement » du message de fin | sans effet : seule la synchro, coupée, apporte une enveloppe à l'import |

L'aide de `bv_website` ne décrit pas la règle (la 3.0 annonce seulement que la saisie « classe automatiquement les
opérations sur la base des opérations existantes »). Les tests fonctionnels (`AutoCategorizationTest`, 9 tests) passent
tous par la banque « Autre ».

Suites complètes de `bv_desktop` : 1 182 tests verts avant le lot (3 min 43) ; 1 230 après les corrections (2 min 55),
avec une erreur instable déjà connue, `ProjectManagementTest` (`createFirstProject` introuvable), verte deux fois sur
deux relancée seule.

Apprentissages du lot :
- **Les imports OFX des tests fonctionnels passent tous par la banque « Autre »** (`OfxBuilder` : banque générique sauf
  `BANKID` connu), dont les règles reconnaissent chèques et retraits. Les règles OFX propres à une banque ne sont
  exercées que par `specificbanks`, sur des fichiers d'exemple anciens ; une banque sans règle OFX, aucune.
- Le libellé de catégorisation est fixé une fois pour toutes à l'import : renommer une opération ne le change pas
  (`TransactionEditionTest.testRenamingTransactionsPreservesAutoCategorization`), et les parts de ventilation et les
  opérations prévues n'en ont pas (`SplitTransactionDialog` ne le copie pas).
- Pour tester les libellés sans IHM : dépôt avec les constantes (`DesktopModel.get().getConstants()`),
  `TransactionAnalyzerFactory.load(classLoader, BANK_CONFIG_VERSION, …)`, puis `processTransactions(idBanque, …)` sur
  des opérations créées comme `ImportSession.createTransactions` (textes en majuscules, `IMPORT_TYPE` OFX). L'id de
  banque se lit dans `banks/**/*.xml` (`<bank … id=…>`).
- Le choix d'enveloppe se teste sur le dépôt d'`AllTriggersTestCase`, qui crée les opérations prévues : elles comptent
  (cas du libellé vide).

## Lot G3a : création des budgets mensuels

**Fait le 2026-11-22** : `SeriesBudgetCreationTest` (17 tests, base `AllTriggersTestCase`). Les enveloppes y sont créées
et modifiées comme par `SeriesEditionDialog` : dépôt local avec ses triggers, montant initial vide, montant tapé
propagé aux mois actifs, montants restés vides mis à 0 au bouton OK (`SeriesAmountEditionPanel.completeBeforeCommit`).
Couvert : création (période, sans montant, début au-delà des mois existants, tous les deux mois), mois décochés et
recochés, catégorisation dans un mois désactivé, période raccourcie puis prolongée, passage au mois suivant, préférence
du nombre de mois futurs, mois antérieurs d'un import, « À catégoriser », dernier mois d'opérations.

Ce qu'il faut savoir pour lire les tests :
- **Qui crée les budgets** : `SeriesBudgetTrigger` n'est **pas** un trigger du dépôt principal. Il tourne dans le dépôt
  local du dialogue d'enveloppe (et de l'import, et de `DeferredAccountTrigger`) : création, période, mois cochés.
  `MonthsToSeriesBudgetTrigger` crée, dans le dépôt principal, les budgets des mois ajoutés (mois suivant, préférence,
  import de relevés plus anciens) au montant du dernier mois actif, à défaut du premier mois actif suivant.
- **Mois désactivé** : le budget reste, inactif, avec son montant. Un mois passé qui a des opérations reste actif même
  décoché. Catégoriser dans un mois désactivé l'active à 0 (`UpdateActiveBudgetTrigger`) ; le décalage d'opération
  vers un tel mois est refusé (`ShiftTransactionAction`).
- **Dernier mois d'opérations** (`CurrentMonth.LAST_TRANSACTION_MONTH`, `CurrentMonthTrigger`) : date bancaire de la
  dernière opération non prévue jusqu'à aujourd'hui, sans opération d'ouverture ou de clôture ni opération à rapprocher.
  Enregistré avec les données, recalculé seulement quand une opération change.

| Constat | Suite donnée |
|---|---|
| Enveloppe prolongée (date de fin retirée ou repoussée, date de début avancée) : les mois rendus étaient prévus à 0 €, alors qu'un mois apparu au passage du mois suivant reprend le dernier montant | **corrigé** (`3ed1f9f52`), décision de Matthieu : montant du mois actif précédent, à défaut du suivant. `SeriesEditionTest.testDateAndBudgetSeries` figeait un février à 0 entre deux mois à 30 |
| Mois décoché (à la création, ou par un changement de répétition) puis recoché : prévu à 0 €, le montant tapé ne lui étant pas allé | **corrigé** (`714359175`), décision de Matthieu : même règle, pour un mois recoché sans montant. `BalanceTest.testBalanceWithMissingOperationInFuture` figeait le défaut (« Courses » affichée en janvier et en mai sans que le solde bouge) : soldes recalculés, -500 au lieu de -200 en juin 2009 |
| Opération datée après aujourd'hui (prélèvement connu à l'avance) : une fois la date passée, le dernier mois d'opérations n'avance qu'à la prochaine opération importée ou saisie, pas au démarrage | **figé**, décision de Matthieu (`testNextMonthDoesNotRecomputeTheLastTransactionMonth`) |
| Moins de mois futurs dans les préférences : les budgets des mois retirés sont supprimés ; rendus, ils reprennent le dernier montant, pas celui qu'ils avaient | voulu (`SeriesBudgetTest.testAddMonthWithDifferentValueInSerireBudget`) |
| « À catégoriser » : budgets sans montant ; `IrregularSeriesBudgetCreationTrigger` n'agit que si la série est recréée sur des mois existants (`MonthsToSeriesBudgetTrigger`, enregistré avant lui, a déjà créé les budgets d'un nouvel utilisateur) | sans effet |
| Enveloppe « extra » (profil irrégulier) : chaque mois ajouté reçoit un budget actif sans montant | sans effet |

L'aide de `bv_website` (`guides/budget.html`) ne parle que du réglage des montants et de la périodicité, pas des
changements de période. Le dialogue montre les mois ajoutés et la case « propager » les remplit (`SeriesGroupTest`,
`BudgetViewTest`) : ces tests restent verts après les corrections.

Suites complètes de `bv_desktop` : 1 230 tests verts avant le lot (3 min 12) ; 1 247 verts après les corrections (2 min 50), sans échec instable.

Apprentissages du lot :
- **Pour tester `SeriesBudgetTrigger`, monter le dépôt local du dialogue** : `LocalGlobRepositoryBuilder` avec les types
  copiés par `SeriesEditionDialog`, `SeriesEditionDialog.addSeriesCreationTriggers(local, ProfileTypeSeriesTrigger.NULL,
  repository)`, `SeriesEditionDialog.loadSeries(local, repository)`, puis la mise à 0 des montants vides et
  `commitChanges(false)`. Une mise à jour directe de la série dans le dépôt principal ne recrée aucun budget.
- Une enveloppe créée dans le dialogue a un montant initial vide : ses montants viennent du montant tapé et propagé.
  Les 0 des mois rendus ou recochés venaient de la mise à 0 au bouton OK. `createEnvelope` d'`AllTriggersTestCase`
  (montant initial) donne les mêmes budgets à la création.
- Dans `AllTriggersTestCase`, la création des préférences (12 mois futurs, `MonthTrigger`) porte les mois jusqu'à avril
  2025 (commentaire corrigé).
- Un mois recoché qui garde un montant non nul le conserve ; seul un montant vide ou nul est remplacé. Un 0 tapé exprès
  puis décoché et recoché est donc remplacé par le montant voisin.
