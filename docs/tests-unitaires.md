# Tests unitaires : sondage et chantier à ouvrir

**État : chantier ouvert le 2026-11-21**, le chantier de simplification ([audit-code.md](audit-code.md)) étant
terminé ; **terminé le 2026-11-22** (bilan en tête de « Chantier proposé »). Ce document consigne le sondage du
2026-11-18, la mesure du lot A et l'avancement des lots (« Chantier proposé »).

## Quand le faire : après l'audit, sauf exception ciblée

Décidé le 2026-11-18.

1. **Étape 1 de l'audit (code mort) : n'ajouter aucun test unitaire.**
   - Ce qui vérifie une suppression, c'est la compilation et les tests fonctionnels ; un test de
     cas limites ne détecte pas une suppression de trop.
   - Les étapes 1c et 1d repèrent le code jamais exécuté par la couverture JaCoCo : un test
     unitaire qui appelle une méthode que l'application n'utilise plus la ferait passer pour vivante.
   - On écrirait des tests pour du code que l'audit va peut-être supprimer.
2. **Étapes 2 à 4 (frameworks forkés, ce que Java 21 fournit, contournements) : tests de
   caractérisation, classe par classe.** Juste avant de réécrire une classe à comportement constant,
   écrire les tests qui figent son comportement actuel, **défauts compris**, sans rien corriger.
   Exemple : compléter `MonthTest` (lot E) avant de remplacer le `Calendar` de `Month` par `java.time`.
3. **Après l'audit : le chantier complet** ci-dessous (mesure de couverture, puis corrections), sur
   le code qui reste. Les corrections changent le comportement : les mêler à l'audit rendrait ses
   vérifications « à comportement constant » illisibles.

Rien ne presse côté QIF : Matthieu n'utilise pas ce format. La boucle infinie attend donc le lot B. Corrigée au lot B (2026-11-22).

## Portée du sondage : étroite

Quatre classes de calcul pur, lues en entier et essayées sur des cas limites, soit environ
1 000 lignes sur ~1 100 classes dans `bv_desktop` :

| Classe | Lignes | Test unitaire existant |
|---|---|---|
| `model/Month` | 424 | `MonthTest` (109 lignes) |
| `io/importer/qif/QifParser` | 262 | aucun |
| `shared/utils/Amounts` (bv_shared) | 168 | `AmountsTest` (72 lignes, dans bv_desktop) |
| `io/importer/csv/CsvReader` | 133 | `CsvReaderTest` (64 lignes) |

Limites à garder en tête avant d'en tirer une conclusion générale :

- **Échantillon biaisé** : classes choisies parce qu'elles se testent isolément. Le résultat ne dit
  rien du code lié à l'IHM ou au repository globs.
- **Couverture non mesurée** : aucun rapport JaCoCo n'était présent, et il n'a pas été relancé.
  « Jamais testé unitairement » ne veut pas dire « jamais exécuté » : les tests fonctionnels
  (~118 classes) passent par beaucoup de ce code.
- **Liste de défauts non exhaustive**, même dans ces quatre classes : seuls les cas suspects à la
  lecture ont été essayés.
- **Non regardés** : les triggers (56 classes, 5 tests unitaires — budgets, soldes, opérations
  prévues), le reste de l'import (OFX, JSON, `ImportSession`, `TransactionFilter` pour les doublons,
  analyseurs de libellés), la persistance, l'IHM, et les modules `globs` (où `saxstack` a été fondu), `prevayler`.

Chiffres de cadrage : une quarantaine de classes de tests unitaires (hors `functests`), environ
5 400 lignes ; `bv_shared` n'avait pas de dossier de tests (créé au lot C).

## Défauts constatés par exécution

Tous reproduits le 2026-11-18 sur le code de `master` (JDK 21). Aucun n'est corrigé.

### Import QIF (`QifParser`)

**Lot B fait le 2026-11-22** : `QifParserTest` (22 tests, fichiers QIF écrits à la main) ; aucun test unitaire avant.
Chaque lecture y tourne dans un thread démon limité à 5 s, pour qu'un fichier qui boucle ne bloque jamais la suite.
Seul `QifImporter` appelle le parseur ; les tests fonctionnels `QifImportTest` (15), `MoneyExportTest` (3, fichiers
`money_export_*.qif`, seuls à contenir des ventilations) et les 7 classes de `specificbanks` (fichiers de banques)
couvrent l'import, 61 tests avec `QifParserTest`, verts avant chaque commit. L'aide (`guides/import.html`,
`faq/general/remplacant_money.html`) ne décrit que l'export QIF de Money, sans détail du format. Le lecteur est tolérant
par choix de l'auteur : lignes inconnues ignorées (`QifImportTest.testReadUnknownTag`), opération sans date ou sans
montant sautée sans message (`testPartialInvalidFormat`) ; les corrections gardent cet esprit.

| Constat | Suite donnée |
|---|---|
| Ventilation tronquée (ligne `S`, puis fin de fichier) : **boucle infinie** | **corrigé** (`741b72fb8`) : la lecture s'arrête, l'opération mère est gardée |
| Ligne `%` (pourcentage de ventilation, QIF standard) ou ligne vide après `$` : reste du fichier abandonné sans message (2 opérations lues sur 4) | **corrigé** (`4ffacc015`) : lignes sautées |
| Autre ligne après `$` : mémo `E` écrit après le montant, ou `^` oublié avant l'opération suivante ; même abandon | **corrigé** (`8b3b651e9`), décision de Matthieu (« lire au mieux », plutôt qu'ignorer ou refuser le fichier) : `E` rattaché à la ventilation qu'il suit (si elle n'a pas de mémo), `D` ou `T` vaut un `^` oublié, toute autre ligne ignorée |
| Dernière opération sans `^` final : créée sans libellé, sans compte, sans type d'import | **corrigé** (`90f4a5a55`) |
| Après une ventilation, M, N et la date n'étaient pas effacés : l'opération suivante sans M devenait « BOULANGERIE COURSES QUELCONQUES » avec le n° de la précédente ; une opération sans `D` prenait la date au lieu d'être sautée | **corrigé** (`a18c889b9`), décision de Matthieu : même remise à zéro qu'après une opération normale |
| `S` avant `T` : opération créée sans date bancaire (l'import aurait échoué à la validation) | **corrigé** (`77a235624`), décision de Matthieu : ventilation mal placée ignorée, date gardée |
| Ventilation sans aucune part (tronquée, parts sans montant) : opération marquée ventilée | **corrigé** (`67c1fddd5`), décision de Matthieu : marquée à sa première part |
| Part sans montant : fondue dans la suivante, qui perdait sa catégorie | **corrigé** (`cc54e0e24`), décision de Matthieu : part ignorée ; une part sans catégorie ne reprend plus celle d'avant |
| Catégorie de virement `L[Compte]` (Money y range le solde initial, `L[nom du compte]`) : devient une enveloppe « [Compte] » | **gardé et figé** (`cf26e4a88`), décision de Matthieu : voulu par l'auteur, l'écran des catégories importées la propose et l'utilisateur la crée ou la laisse non créée (`MoneyExportTest.testDefaultQifFile`, `SignpostSequenceTest.testImportMoneyWithAllCategorised`, `testImportMoneyWithOneUncategorized`). L'essai de la règle inverse cassait ces 4 tests |
| Montant avec signe en fin (`T12,50-`) : `NumberFormatException` | corrigé au lot C (`Amounts`), figé ici |

Comportement voulu, rappel : le montant de l'opération mère est diminué de chaque ventilation (0 quand elles la couvrent).

Suites complètes de `bv_desktop` : 1 133 tests avant le lot (4 min 40, 2 échecs instables dans `SavingsTest`), 1 155
verts après (2 min 57, lancée seule). Une suite intermédiaire (6 min 34) a eu 2 échecs instables dans
`SeriesGroupPrintingTest` ; classes vertes relancées seules ([etat-des-tests.md](etat-des-tests.md)).

Apprentissages du lot :
- **Ne rien lancer à côté d'une suite complète**, même une sonde compilée par `javac` hors Maven : les deux suites
  ralenties (4 min 40, 6 min 34) ont eu des délais de fenêtre dépassés ; la suite lancée seule a pris 2 min 57.
- `TypedInputStream` passe en « mode Windows » dès qu'il voit un `\r\n` et change alors chaque `\n` isolé en espace : un
  fichier de test qui mêle les deux fins de ligne est illisible. Écrire les cas CRLF dans un fichier à part.
- Sonde du parseur hors Maven, sans bloquer : `QifParser.read` dans un thread démon, `Future.get(5, SECONDS)` (voir
  « Refaire la sonde ») ; le test qui constatait la boucle durait 5 s, la classe dure 0,1 s une fois corrigée.
- Revenir sur une ligne déjà entamée (le `^` oublié) : `BufferedReader.mark(1)` avant `read()`, puis `reset()`.
- Une catégorie QIF `[Compte]` passe par l'écran des catégories importées (`ImportSeriesDialog`) : voir `MoneyExportTest`
  et `SignpostSequenceTest` avant de toucher `addEnveloppe`.

### Montants (`Amounts`)

**Lot C fait le 2026-11-21** : `AmountsTest` déplacé dans `bv_shared` (14 tests), comportement figé puis corrigé.

| Constat du sondage | Suite donnée |
|---|---|
| `"12,50-"`, `"12.50 -"` : `NumberFormatException` | **corrigé** (`9f359ca2a`) : négatif, décision de Matthieu |
| `"(12,50)"` donne +12,50 | **corrigé** : négatif. `"(-12,50)"` et `"-(12,50)"` restent à -12,50 (un seul moins) |
| `"12,50+"` donne **1,25** (trouvé au lot C : le signe final est compté comme une décimale) | **corrigé** : 12,50 |
| `"-"` : `NumberFormatException`, alors que `CsvReader.getTextType` le classe `NUMBER` | **corrigé** : 0, comme une cellule vide |
| `"12-34"` : `NumberFormatException` | gardé : un moins au milieu des chiffres n'est pas un montant |
| `"1e3"` donne 13 | gardé et figé : aucun relevé n'écrit d'exposant |
| `null`, `equal(null, x)`, `max(null, null, …)`, `split(null, n)`, `adjustTotal` avec un `null` : `NullPointerException` | gardé et figé : aucun appelant ne passe `null` |
| `sameSign` et `isSameSign` diffèrent sur zéro | **renommés** (`27b0df330`) `sameSignOrZero` et `strictlySameSign`, sans fusion : les deux sens servent à dessein dans `PlannedTransactionCreationTrigger` et `CarryOverComputer`, fusionner changerait des budgets |
| `adjustTotal({33.33, 33.33, 33.34}, 10)` : `3.3339999999999996` en dernier | gardé et figé : à revoir avec les triggers (F2), seuls juges d'un arrondi au centime |
| `equal`, `max`, `add`, `diff`, `isNearZero`… jamais testées | testées |

`upperOrder` (échelle des graphiques) : `upperOrder(0.5)` et `upperOrder(-50)` donnent 10, figé tel quel.

### Import OFX et doublons (`OfxImporter`, `TransactionFilter`, `ImportSession`)

**Lot F1 fait le 2026-11-21** : `OfxImporterTest` (16 tests, fichiers OFX 1.02 SGML écrits à la main) et
`TransactionFilterTest` (15 scénarios). Aucun défaut sur les fichiers conformes.

Doublons (`TransactionFilter`) : reconnus au réimport, sur chevauchement, avec un libellé retouché par la banque
(`CB CARREFOUR 09/01` → `CB CARREFOUR MARKET 09/01`), avec une ventilation faite par l'utilisateur ; gardés quand la
banque ajoute tard une opération dans la période déjà importée, et pour deux cafés identiques le même jour.

| Constat | Suite donnée |
|---|---|
| Une opération déjà importée **absente** du nouveau fichier est rapprochée d'une nouvelle du même jour et du même montant au libellé voisin (lettres communes) : `CB BOUCHERIE` prise pour `CB BOULANGERIE`, non importée | **limite figée** : c'est la tolérance qui suit les libellés retouchés. Sans effet quand les deux sont dans le nouveau fichier ; le seul préfixe `CB` ne suffit pas (`CB TABAC` / `CB KIOSQUE` distincts) |
| Date bancaire décalée d'un jour entre deux relevés (opération carte en attente) : doublon | **limite figée** : la date bancaire fait partie de l'identité d'une opération |
| `loadTransactions` ajoute deux fois les nouvelles opérations d'un jour commun, et compare tout le fichier à chaque compte | sans effet : `ImportSession` ignore la liste rendue (seules comptent les suppressions dans le dépôt cible) et appelle le filtre compte par compte |
| Date d'opération de moins de 8 caractères : `StringIndexOutOfBoundsException` | **corrigé** (`d7ccf4db8`) : `InvalidFileFormat` |
| Date de solde sans les secondes (`202401311200`) : fichier refusé | **limite figée** : hors norme OFX (8, 14 ou 18 chiffres, plus le fuseau) |
| Solde sans `DTASOF` : ignoré sans message | figé |

`ImportSession` (32 branches non couvertes) : presque tout relève de la synchro Budgea, coupée et gardée sans test
(audit 1b) : compte présélectionné (`loadFile`, `readNext`), qui n'arrive que par `ImportController.importAccounts`,
appelé par `ImportCloudDownloadPanel` et `AutoImporter` ; suppression des opérations d'un fournisseur (`PROVIDER_*`).
Pas de test ajouté.

### Règles du modèle (`Series`, `Account`, `Transaction`)

**Lot M fait le 2026-11-21** : `SeriesTest` (8), `AccountTest` (3), `TransactionTest` (4). Aucun défaut sur des
données valides : mois valides d'une enveloppe, sens des virements, comptes concernés (y compris « tous les comptes
courants »), comptes de synthèse, clé de catégorisation automatique.

| Constat | Suite donnée |
|---|---|
| `Account.adjustMirror` comparait deux `Integer` par référence (`target == from`, faux au-delà de 127) et écrivait une trace de débogage | **supprimé** : aucun appelant. L'audit (1c à 1e) a surtout traité des classes entières à 0 % : une méthode morte dans une classe vivante a pu lui échapper |
| `isTransferToExternal` sans compte cible, `shouldInvertAmounts` sans compte de départ : `NullPointerException` | figé : un virement incomplet ne s'enregistre pas (bouton OK grisé par `Series.isValid`), seules des données corrompues y mènent |
| `anonymise` (clé de catégorisation) : un libellé tout en chiffres donne `""`, la tabulation ne sépare pas les mots | figé |
| `getAllSortedByPositionDate` ignore les opérations d'un mois absent de la table `Month` | figé |

### Soldes (`PositionTrigger`)

**Lot F2a fait le 2026-11-21** : `PositionTriggerTest` (10 tests), sur `AllTriggersTestCase`, qui monte le dépôt comme
l'application (constantes, **tous** les triggers de `PicsouInit.initTriggers`, données d'un nouvel utilisateur).
`PicsouTriggerTestCase` n'enregistre qu'une partie des triggers : ni ouverture et clôture des comptes, ni cartes à débit
différé, ni soldes. Sans défaut : saisie (le solde s'arrête à la dernière opération passée), total des comptes courants
(épargne et comptes clos exclus), opération de clôture qui suit les opérations, carte à débit différé (opérations
reportées au jour de débit, sans double compte une fois le prélèvement catégorisé), import (écart de solde signalé
puis effacé, compte créé par l'import calé sur le solde importé).

| Constat | Suite donnée |
|---|---|
| Suppression d'une opération d'un **compte clos**, case « Mettre à jour le solde » décochée : l'ouverture passe de 1 000 à 100, tout l'historique perd le solde avant clôture (850), et `PAST_POSITION` garde 850, que plus aucune opération ne porte | **corrigé** : `updateTransactionButNotAccountPosition` partait du solde courant, 0 après la clôture. Il garde désormais le solde avant clôture et l'ouverture absorbe l'opération (1 000 → 950), décision de Matthieu, conforme à l'aide (`faq/import/saisie_manuelle_operations.html` : case à décocher pour des « opérations manquantes dans le passé ») |
| Même case décochée, compte ouvert : le solde de l'opération d'ouverture passe à 0 au lieu de son montant | figé : rétabli au calcul suivant ; seul `AccountInitialPositionTrigger` le lit, quand l'opération d'ouverture manque |
| Saisie : la case n'est visible que pour une carte à débit différé (`TransactionCreationPanel`) ; décochée, la CB est tenue pour déjà débitée | figé |
| Le solde importé n'est contrôlé que s'il change : le même solde deux fois de suite n'est pas revérifié, même faux | **limite figée** |
| Lignes jamais exécutées de `DeferredOperationTrigger` (changement de mois budgétaire d'une opération de carte) | sans objet : le décalage d'opération est interdit pour les cartes (`ShiftTransactionAction`) |

Code mort relevé en lisant `PositionTrigger`, non supprimé : listes `tmp` de `computeTotalPosition`, visiteur
`ExtractDate` dont le résultat n'est pas lu, champs `firstDate`, `lastDate` et `isImport` de `TransactionChangeSetVisitor`.

### Opérations prévues (`PlannedTransactionCreationTrigger`, `SeriesShapeTrigger`)

**Lot F2b fait le 2026-11-21** : `PlannedTransactionsTest` (13 tests), sur `AllTriggersTestCase`, réglages d'un
utilisateur (opérations multiples, 10 périodes par mois, profil appris sur 3 mois). Enveloppes créées comme par
`SeriesEditionDialog` : sur « tous les comptes courants », budgets mensuels de `SeriesBudgetTrigger` dans le même change
set. `PlannedTransactionCreationTriggerTest` (ancienne base) ne visait qu'un compte précis.

Sans défaut : reste du mois prévu le 15 sans historique ; profil appris des mois précédents (deux courses par mois →
deux opérations, la première déjà passée ramenée au jour de la dernière opération) ; dépassement (plus rien de prévu, le
mois en cours entre dans le profil dès 90 % dépensés) ; partage entre comptes courants, à parts égales sans historique,
puis selon les trois derniers mois, avec report sur l'autre compte quand l'un dépasse sa part ; date fixe ; mois
désactivé ; montant changé pour un mois ; virement vers l'épargne prévu des deux côtés.

| Constat | Suite donnée |
|---|---|
| Compte **clos en cours de mois** (le 10 mai) : il reçoit encore sa part du mois (le 15), que l'opération de clôture, repoussée au 15, reprend. Le total des comptes courants exclut le compte clos : la prévision de mai ne voit que 150 des 300 € de l'enveloppe | **défaut figé, gardé**, décision de Matthieu : l'exclure dès son mois de clôture (`AccountMatchers.activeMainAccountsForPlannedTransactions`, qui compare des mois) casse `MultiAccountSeriesTest.testIgnoresInactiveAccounts`, où l'auteur veut qu'un compte clos le 30 garde sa part du mois. Piste : une part seulement si le jour prévu précède la clôture, à faire dans un lot à part |
| Opération **unique par mois absente le dernier mois** (facture payée le 22 février, rien en mars) : prévue le 15 au lieu du 22 | **corrigé**, décision de Matthieu : `SeriesShapeTrigger.updateForSingleOp` recopiait le jour dans le dernier mois sans son total, resté à 0, et le profil était écarté. Il reporte désormais aussi le total ; la branche du 3e mois lisait en outre `amountForMonth2[day3]` au lieu de `amountForMonth3` |
| Dépense payée par **carte à débit différé** (100 le 8 avril sur les courses, débitée le 5 mai, donc au budget de mai) : non déduite, 300 restaient prévus en mai sur le compte courant, soit 400 de courses | **corrigé** : la répartition ne déduisait que ce qu'avaient dépensé les comptes qui la reçoivent. `computeDayAmounts` déduit désormais, avant de partager, ce que les autres comptes ont dépensé, **par mois budgétaire** (comme `SeriesBudget.ACTUAL_AMOUNT`) : pour une carte les deux mois coïncident (celui du débit), mais une opération décalée d'un mois (`ShiftTransactionAction`) n'a pas son solde dans le mois de son budget |
| Avant toute opération, les mois passés ont aussi leurs opérations prévues (dernier mois d'opérations à 0) | figé : elles disparaissent à la première opération (`CurrentMonthTrigger`) |
| Virement : le jour saisi sur la série (`Series.DAY`) n'est pas suivi ; sans historique, prévu le 15 | figé |
| Mode « une seule opération prévue » (`UserPreferences.MULTIPLE_PLANNED` à faux) : vrai par défaut, forcé à vrai par `UpgradeTrigger` (jar < 54), absent des options de dev | **supprimé**, décision de Matthieu : branche `else` de `updatePlannedTransactions` et `createPlannedTransaction(Glob, …)`. Le champ reste (format des données) |

`levelPlannedWhenExceeded` (report entre comptes) garde son test dédié dans `PlannedTransactionCreationTriggerTest`.

### Totaux du budget (`BudgetStatTrigger`)

**Lot F2c fait le 2026-11-22** : `BudgetStatTriggerTest` (10 tests), sur `AllTriggersTestCase` (`createSeries` y est devenu
protégé, pour les revenus et charges fixes). Le trigger calcule deux tables transitoires (`DesktopModel`) :
- `BudgetStat`, par mois : réel, prévu, reste et dépassement (parts positive et négative), total retenu de chaque type
  d'enveloppe, total des dépenses, bilan du mois, reste à catégoriser. Lu par la vue Budget (`TotalBudgetAreaAmounts`) et
  les analyses (graphique de bilan, table, ligne « À catégoriser ») ;
- `AccountStat`, par compte et par mois : début, minimum passé, minimum à venir, fin, nombre de comptes, total au minimum
  et compte au minimum pour le total des comptes courants. Lu par la frise (couleur et infobulle), la météo des comptes et
  le « disponible » du tableau de bord (`AccountWeatherTrigger`, `DashboardStatUpdater`), et la ligne « Comptes courants »
  des analyses.

Sans défaut : reste et dépassement négatifs pour une dépense, positifs pour un revenu ; total retenu égal au réel avant
le mois de la dernière opération, au plus grand du réel et du prévu ensuite (comme `SeriesStat.SUMMARY_AMOUNT`, donc mars
garde son prévu s'il n'y a rien en avril) ; bilan = revenus + dépenses + reste à catégoriser, sans « Autres » ; virement
compté une fois, du côté du compte courant, et ignoré entre deux livrets ou deux comptes courants ; dépense de carte à
débit différé au budget du mois de débit ; minimum du total au compte le plus bas, avec le total à cet instant ; épargne
totalisée à part.

| Constat | Suite donnée |
|---|---|
| Carte à débit différé : le total des dépenses (`EXPENSE_SUMMARY`, barre « Dépenses » du graphique de bilan) comptait « Autres », donc le prélèvement **en plus** des opérations de la carte : -400 pour 300 de courses | **corrigé** (`ca5295cd1`), décision de Matthieu : « Autres » exclu, comme dans le bilan. `DeferredTest.testDeferredSpecificSeriesNotShownInAnalysisView` veut la série de la carte absente des analyses |
| Compte dont le premier mois n'a que l'ouverture : fin de mois à 0 au lieu du solde (le constructeur de `MinAccountPosition` ne fixait la fin que pour une clôture), pour le compte et le total, jusqu'à l'opération suivante | **corrigé** (`065c36918`), décision de Matthieu. `DashboardDatesTest.testDaysSinceLastManualTransactionInput` figeait le défaut (« Available… » à 0 pour un total de +1000, alors que les deux sont égaux partout ailleurs dans le test) : attente passée à +1000 |
| Après la dernière opération, réelle ou prévue, un seul mois recevait des soldes (la boucle de recopie reprenait `current`, nul après une recopie) : au-delà, frise à 0 et ligne « Comptes courants » vide, sans enveloppe à montant prévu (12 mois futurs par défaut) | **corrigé** (`df567ed7c`) : recopie jusqu'au dernier mois. Un compte clos n'est plus recopié après son mois de clôture (il l'était un mois, sans lecteur) |
| Mois sans aucune opération sur les comptes courants, entre deux mois qui en ont : minimum du total à NaN, que la frise affiche (couleur indéterminée, infobulle « NaN ») | **défaut figé, gardé**, décision de Matthieu. La correction précédente n'y change que le début et la fin du mois |
| Champs sans lecteur, plusieurs faux : `SAVINGS_IN` écrasé par le montant des virements sortants, `EXPENSE_REMAINING` et `EXPENSE_OVERRUN` réduits à leur part positive ; `EXPENSE`, `EXPENSE_PLANNED`, `SAVINGS_IN*`, `SAVINGS_OUT*`, `EXPENSE_FIELDS`, `EXPENSE_REMAINING_FIELDS` | **supprimés** (`a10f7a4a7`), décision de Matthieu : `SavingsBudgetStat` a ses propres champs d'épargne |
| Opération non catégorisée d'un livret : comptée dans le bilan des comptes courants jusqu'à sa catégorisation | figé, décision de Matthieu |
| Opération de carte non catégorisée : comptée au reste à catégoriser du mois de débit (mois budgétaire), et dans sa valeur absolue au mois de l'achat (`Uncategorized.getAbsAmount` lit `Transaction.MONTH`) | figé, décision de Matthieu |

Suites complètes de `bv_desktop` : 1 094 tests verts avant le lot, 1 104 verts après les corrections (3 min 17).

Leçon du lot : avant une correction, le `grep` des tests fonctionnels doit suivre **tous les lecteurs** de la table
touchée, pas seulement l'écran visé. Le défaut de fin de mois (frise, analyses) n'était figé que dans un test du tableau
de bord, qui lit `AccountStat` par `AccountWeather`. Un test fonctionnel peut figer un défaut au milieu d'un scénario par
ailleurs cohérent : une valeur qui détonne avec les étapes voisines (0 disponible pour +1000 de total) le trahit.

Méthode de sonde utilisée : la classe de test elle-même, écrite d'abord avec des `System.out.println("PROBE …")` des
valeurs, lancée par `-Dtest`, puis convertie en assertions. Plus rapide que le `main` de « Refaire la sonde » pour du code
qui exige le dépôt monté par `AllTriggersTestCase`.

### Migration des données (`UpgradeTrigger`, migration 4.0, sérialiseurs)

**Depuis le 2026-11-22, le code de migration d'avant la 5.0 est supprimé** (chantier « Formats et migrations d'avant
la 5.0 », [audit-code.md](audit-code.md)) : les données et sauvegardes d'un jar < 155 sont refusées, et
`UpgradeTrigger` ne garde que les étapes communes et la relecture des banques, testées par `UpgradeTriggerTest`
(6 tests). Ce qui suit, F3a et F3b, est l'historique des lots : les étapes par version, la migration 4.0 et leurs
tests (`UpgradeV40Test`, `functests/upgrade`) n'existent plus. Les corrections de F3a (banques relues à jar égal)
et le test des groupes disparus de F3b restent.

**Mesure du 2026-11-22** (rapport JaCoCo du lot A), d'où le découpage en F3a, F3b, F3c :

| Partie | Classes | Couverture (branches) | Tests qui l'exercent |
|---|---|---|---|
| Aiguillage et étapes par version | `UpgradeTrigger` (598 lignes) | 45/168 : seules les étapes des jars ≥ 96 tournent, 13 méthodes sur 24 jamais appelées | `functests/upgrade` (3 classes, 16 sauvegardes des jars 96 à 141) |
| Relecture des banques | `UpgradeService`, `ConfigUpgradeTrigger` | 0/8, 6/10 | aucune version de configuration ancienne dans les tests |
| Migration 4.0 (jar < 142) | `ProjectUpgradeV40` (416), `SeriesUpgradeV40` (316), `DeferredAccountUpgradeV40`, `SeriesErrorsUpgrade` | 63/74, 68/90, 3/4, 9/18 | `ProjectUpgradeTest`, `SeriesUpgradeTest`, `DeferredAccountUpgradeTest` |
| Format des données | 38 sérialiseurs (`deserializeDataV1`… dans les classes du modèle) | 106/356, 1 346 lignes sur 3 501 | lecture des sauvegardes de test ; les anciennes versions de chaque type, presque jamais |
| Import JSON | `JsonImporter` (180) | 0/32 | aucun (`JsonImporterTest` supprimé en audit 5a) |

À savoir avant d'y toucher : `Application.JAR_VERSION` est resté à **156**, celui de la 5.01. Les données de la 5.01
ne passent donc par aucune étape (`globsReset` s'arrête dès que les versions sont égales), et une future migration
de la 6.x devra monter `JAR_VERSION`. Les défauts de la migration ne touchent que la restauration d'une ancienne
sauvegarde (« Fichier → Restaurer une sauvegarde ») : des données migrées autrefois l'ont été par le même code.

**Lot F3a fait le 2026-11-22** : `UpgradeTriggerTest` (16 tests), sur `AllTriggersTestCase` (qui garde désormais son
`directory` en champ), avec les banques chargées comme `PicsouInit.initBank`. Chaque test copie les globs du dépôt
(`duplicate`), les retouche comme les écrivait l'ancien jar (`GlobBuilder`), puis les relit comme
`BackupService.restore` : `reset` avec `UpgradeTrigger` en tête, puis `postProcessing`.

Sans défaut : à jar égal, rien ne bouge ; tout jar plus ancien réaligne les extensions, supprime les virements
invalides (opérations remises à catégoriser) et les opérations à 0 créées par une série ; avant 142, disposition des
écrans effacée, graphiques des livrets masqués, marques de miroir effacées ; avant 141, proportions du budget
recréées ; avant 133, opérations prévues du compte de synthèse supprimées ; avant 117, ouverture et clôture créées
d'après les opérations ; avant 97, banque reprise de l'agence ; avant 65, réglages des opérations prévues ; avant 54,
virements non automatiques ; avant 19, anciens profils passés en « personnalisé » ; avant 16, série « occasionnelle »
supprimée ; avant 10, libellés en majuscules (le libellé affiché aussi).

| Constat | Suite donnée |
|---|---|
| Configuration des banques plus récente que les données, jar inchangé : opérations déjà importées non relues avec les nouvelles règles de libellés. `globsReset` s'arrêtait à jar égal avant de comparer les versions, et `ConfigUpgradeTrigger` ne réagit qu'à un changement de version fait après le chargement | **corrigé** (`06ed6f09a`), décision de Matthieu : comparaison faite aussi à jar égal. `BANK_CONFIG_VERSION` reste à 7, donc rien ne change pour les données actuelles ; les règles BNP restaurées le 2026-11-15 ne s'appliquent qu'aux nouveaux imports |
| Données d'avant le jar 93 (août 2012) : un compte sans aucune opération recevait une ouverture à 0, son solde saisi était perdu | **corrigé** (`943f646d3`), décision de Matthieu : l'ouverture prend le solde enregistré du compte |
| Avant 142 : le thème de couleurs choisi est remis au standard | figé : une seule fois, au passage à la 4.0 |
| Avant 117 : une clôture est créée aussi pour un compte ouvert, puis supprimée par `AccountInitialPositionTrigger`, qui laisse `CLOSED_TRANSACTION` désigner une opération absente | figé : sans effet, une clôture ultérieure en recrée une (comme après la réouverture d'un compte) |
| Avant 94 : le jour de débit d'une carte à débit différé est pris dans le plus ancien mois connu, pas le plus récent | figé : données d'avant août 2012 |
| Étapes non testées : avant 24 (préfixe « Prévu : » des opérations prévues), 34, 59 et 68 (épargne d'avant 2010), 90 (projets, avec F3b) | — |

Suites complètes de `bv_desktop` : 1 104 tests verts avant le lot, 1 120 verts après les tests et les corrections.

Apprentissages du lot :
- Les étapes sont **cumulatives** : partir d'un vieux jar exécute toutes les suivantes, ce qui peut masquer l'étape
  visée. La suppression des opérations à 0 créées par une série ne joue qu'à partir du jar 142 : l'étape « < 142 »
  efface d'abord leur marque `CREATED_BY_SERIES`.
- Après le `reset`, les anciennes instances de globs sont « supprimées » : les relire par leur clé (`get(glob)`)
  avant d'appeler `checkOperations` ou d'en lire un champ.
- Une étape à jar inférieur peut appeler un service du `Directory` absent du dépôt de test (`UpgradeService` dès
  qu'un compte change de banque, `JFrame` pour la disposition) : les ajouter, et donner une banque aux comptes.
- Une nouvelle migration de la 6.x devra monter `JAR_VERSION` (156, celui de la 5.01) ; une nouvelle version des
  règles de banques, `BANK_CONFIG_VERSION` seul suffit désormais.

**Lot F3b fait le 2026-11-22** : `UpgradeV40Test` (16 tests) sur `ProjectUpgradeV40`, `SeriesUpgradeV40`,
`DeferredAccountUpgradeV40` et `SeriesErrorsUpgrade.fixMissingGroups`, sur une base `UpgradeTestCase` extraite de
`UpgradeTriggerTest` (snapshot, edit, restore). L'ancien modèle est construit à la main (`GlobBuilder`) : un projet
avait une enveloppe unique (`Project.SERIES`) et une sous-enveloppe par dépense (`ProjectItem.SUB_SERIES`) ; la 3.14
(jars 125 à 141) avait déjà donné à chaque élément son enveloppe et un compte ; un virement d'épargne était une paire
de séries aux mêmes comptes de départ et d'arrivée, l'un pouvant être le compte de synthèse (-1, « les comptes
courants »). Branches jamais prises par les sauvegardes de test désormais couvertes : aucun compte courant, plusieurs
comptes des deux côtés, opération et miroir dans la même série, montant prévu de signe incohérent, renumérotation des
éléments, groupes disparus.

Sans défaut : dépenses de projet et enveloppes passées sur l'ensemble des comptes courants (règle de la 4.0, qui
remplace celle de la 3.14, `versions/v3_14b_maj.html`) ; opérations du projet lui-même rangées dans un élément
« Other » à 0 ; virement de projet sur plusieurs comptes courants dupliqué par compte, montant partagé ; virement
entre livrets gardé ; virement d'épargne sur plusieurs comptes courants partagé en « Nom (Compte) », supprimé s'il
touche plusieurs comptes des deux côtés ou s'il n'y a aucun compte courant (message) ; opérations d'une carte à débit
différé passées sur le compte débité, la carte restant compte d'origine ; groupe disparu remplacé par celui du projet
pour une dépense, retiré sinon.

| Constat | Suite donnée |
|---|---|
| Éléments de projet de la 3.14 : seul le premier (dans l'ordre du dépôt) passait sur les comptes courants, les autres gardaient leur compte alors que leur enveloppe passait sur tous ; un élément à sous-enveloppe venu après n'était pas migré (opérations envoyées dans « Other »). `return` au lieu de `continue` | **corrigé** (`acf677aa8`), décision de Matthieu ; cas mêlé figé une fois l'ordre sans effet |
| Virement d'épargne sans opération : sens, et montants prévus, inversés selon la série tirée en premier. `isSeries1Debit` comparait les comptes de la seconde série à la mauvaise cible. Cause de l'instabilité de `SeriesUpgradeTest.testNoMessages…` | **corrigé** (`4d021d905`), décision de Matthieu ; test fonctionnel réactivé, vert seul et dans sa classe |
| Élément « Other » sur plusieurs mois : un mois de moins que ses montants mensuels (`ClosedMonthRange.length()` ne compte pas le dernier mois), projet fini avant sa dernière opération | **corrigé** (`734be1f73`), décision de Matthieu |
| `ProjectUpgradeTest` du jar 125 : attente recopiée du test 125→139 (opérations « COURANT > EPARGNE » absentes des données), et contreparties automatiques d'avant 2015 (`MIRROR`, `NOT_IMPORTED_TRANSACTION`) restées non catégorisées, dont une sur « Main accounts » | gardé désactivé, décision de Matthieu : les contreparties sont gardées volontairement, seule trace sur l'autre compte quand un seul côté avait été saisi |
| Chaque paire de séries d'un virement de projet recréé est créée deux fois (`createTransferItem`, puis `ProjectTransferToSeriesTrigger`) ; la première reste sans élément ni budget | figé : invisible dans la catégorisation et la vue Budget |
| Message « plusieurs comptes courants » pour un virement supprimé qui touche aussi plusieurs livrets | figé |

Suites complètes de `bv_desktop` : 1 120 tests verts avant le lot, 1 137 verts après les tests et les corrections (2 min 53).

Apprentissages du lot :
- **L'ordre de `getAll` vient du hash d'identité du `GlobType`** (`SingleFieldKey.hashCode`) : constant pour une même
  séquence d'exécution, il change avec le sous-ensemble de tests lancé. Un test sensible à l'ordre se vérifie lancé
  seul (`-Dtest=Classe#méthode`) et dans sa classe : deux assertions de ce lot ne passaient que dans l'une des deux
  configurations. Une « instabilité » d'un test de migration peut donc être un défaut de l'application.
- **Sonde sur une vraie sauvegarde, sans IHM** : `AppCore.init(…).complete()`, puis `BackupService.restore(flux, mot
  de passe)`, en remplaçant par réflexion le champ `upgradeTrigger` par une sous-classe qui affiche les données avant
  et après `globsReset`. Fixer d'abord `budgetview.data.path` et `budgetview.data.in.memory=true` : sans cela
  `AppPaths` désigne les vraies données.
- Les opérations décatégorisées par `ProjectUpgradeV40` (virement entre livrets) ne sont rebranchées qu'au
  post-traitement : pour `SeriesUpgradeV40`, qui passe entre les deux, la série est sans opération.
- `Glob.toString()` n'affiche que la clé : pour une sonde, parcourir `getType().getFields()`.

**Format des données, 2026-11-22** : traité par le chantier « Formats et migrations d'avant la 5.0 », partie A
([audit-code.md](audit-code.md)), qui absorbe **F3c**. Ce que le relevé préalable a appris :
- **La version de chaque enregistrement est en clair**, à côté de ses données chiffrées (`ChangeSetSerializerVisitor`,
  `SerializedGlob`). On relève donc les versions d'un dossier sans mot de passe : charger snapshot et journaux par
  `DirectAccountDataManager.getUserData` (sur une **copie**), puis lire les `SerializedGlob`.
- **Snapshot, sauvegarde et restauration ne réécrivent jamais un enregistrement** : ils recopient les octets et la
  version d'origine (`DirectAccountDataManager.takeSnapshot`, `BackupService.generate`/`restore`). Seul un
  enregistrement modifié est réécrit en version courante. D'où, dans les données de la 5.01 de Matthieu, 35
  `realAccount` en V2 et 53 `transactionImport` en V4, écrits avant la 5.0, et 1 `synchro`, type retiré. Rouvrir des
  données avec la 5.01 ne les met donc pas au format courant.
- **Une version inconnue était ignorée en silence** par 25 des 35 `deserializeData` : l'enregistrement était créé
  avec son seul identifiant, tous ses champs vides. Corrigé : `EncryptToTransportDataAccess.checkVersion` refuse avant
  tout déchiffrement toute version que le sérialiseur ne déclare pas (`GlobSerializer.canRead`), avec un message à
  l'utilisateur (`UnsupportedDataVersion`).
- Les versions écrites n'ont pas changé entre la 5.0 (jar 155), la 5.01 et la 6.0.1, sauf `BankEntity` (V3 depuis
  `7bc937991`). Une migration de la 6.x qui change un format devra monter la version écrite **et** déclarer l'ancienne
  dans `canRead`.
- `users/` n'est pas concerné : un snapshot y est pris après chaque transaction et à la fermeture
  (`PRootDataManager`), et il réécrit tout `PRootData` en V5 (depuis 2013). Ses anciens lecteurs ne servent qu'à des
  données jamais rouvertes depuis 2013 ; ils sont gardés, car les retirer ferait échouer le démarrage au lieu
  d'afficher le message « trop ancien ».

### Dates (`Month`)

**Lot E fait le 2026-11-22** : `MonthTest` passe de 12 à 35 tests, `ClosedMonthRangeTest` de 1 à 5. Aucun défaut
en usage, rien n'est corrigé : chaque cas suspect a été suivi jusqu'à ses appelants, qui ne l'atteignent pas.

Sans défaut : `offset` dans les deux sens, à cheval sur l'année et sur plusieurs siècles ; `next` et `previous` sur
11 et 12 mois ; dernier jour du mois (février 1900, 2000, 2023, 2024, 2100 ; mois 0 et 13 sur l'année voisine) ; jour
d'une échéance ramené dans le mois par `getDay(jour, mois)` (enveloppe le 31 : le 30 en avril, le 29 en février 2024,
le 28 en février 2023 ; c'est aussi lui qui place le jour de débit d'une carte), jour absent ou nul donnant le dernier ;
`addDays` à travers février et l'année ; distances en mois (288 de 2000 à 2024) et en jours (365, 366, 29 février) ;
plages, `yearRange`, `createMonths` (bornes inversées acceptées), conversions date ↔ mois et jour, formats `toString`
et `toCompactString`, libellés en anglais et en français (minuscules en français quand la casse de la langue est
demandée). `ClosedMonthRange` : liste et itération à cheval sur l'année, bornes inversées refusées.

| Constat | Suite donnée |
|---|---|
| `next(200601, -1)` donne `200600`, `previous(200612, -1)` donne `200613` | **figé, sans effet** : aucun appelant ne passe de négatif (décalage de carte 0 à 3, plages des graphiques et de l'impression positives) ; `offset` les gère |
| `isContinuousSequence` sur un tableau vide : `ArrayIndexOutOfBoundsException` | figé : `MonthListStringifier`, seul appelant, écarte la liste vide avant |
| `toDate(202402, 31)` donne le 2 mars | figé : voulu (« comme le Calendar d'origine »), les appelants passent des jours valides |
| Année courte sans zéro initial : « Feb 5 » pour février 2005 | figé, sans effet aujourd'hui : seul lecteur, l'en-tête des colonnes du budget imprimé, limité à l'année en cours ou aux mois autour du mois courant |
| `ClosedMonthRange.length()` ne compte pas le dernier mois (3 pour 4 mois) | figé : plus d'appelant depuis la suppression de la migration 4.0, qui en avait souffert (F3b, `734be1f73`). Code mort à retirer |
| Intersection de deux plages disjointes : `InvalidParameterException` | figé : seul appelant, l'impression du budget, croise avec la table des mois, qui contient toujours l'année et le mois courants |

Autres utilitaires de dates regardés, non testés ici : `MonthDay`, `Day`, `CurrentMonth`, `DeferredCardDate` sont des
types globs (lecture du dépôt, sans calcul) ; `org.globsframework.utils.Dates` (`globs`, `DatesTest`) ne sert à
l'application qu'à lire et écrire des dates `yyyy/MM/dd`, pas au budget. `ProjectItem.getLastMonth` évalue
`monthCount > 1` avec un `&` simple, qui lèverait une `NullPointerException` sans nombre de mois ; son appelant
`getMonthRange` écarte ce cas avant.

Suites complètes de `bv_desktop` : 1 155 tests avant le lot (4 min 28, 4 échecs par délai dépassé dans
`ProjectSlidingTest` et `MultiAccountSeriesTest`, classes vertes relancées seules, charge moyenne 8), 1 182 verts
après (4 min 08, lancée seule ; charge montée à 14 par une autre activité du Mac).

Apprentissages du lot :
- Un défaut de calcul de dates se juge par ses **appelants** : les trois défauts du sondage étaient réels mais
  inatteignables. Suivre d'où viennent les arguments (combo `{0, 1, 2, 3}` du décalage de carte, constructeurs de
  `ScrollableHistoChartRange`) suffit à le montrer.
- Un mois 13 déborde sur l'année suivante : `202314` est février **2024**, bissextile. Calculer l'attente d'un cas
  hors limites à partir de la date réelle, pas du numéro.
- `Lang.setLocale` change aussi `Locale.getDefault()` : un test de libellés rétablit les deux.

Relevé du sondage (2026-11-18), pour mémoire. Aucun défaut sur les usages normaux (années bissextiles, passage d'année, changement d'heure
essayés). Mais :

- `next(200601, -1)` renvoie `200600` et `previous(200612, -1)` renvoie `200613`, des mois
  invalides. Seul `offset` gère les négatifs.
- `isContinuousSequence` lève `ArrayIndexOutOfBoundsException` sur un tableau vide
  (appelant : `MonthListStringifier`).
- `toDate(202402, 31)` déborde en silence sur le 2 mars.
- Non testés : `offset`, `isContinuousSequence`, `yearRange`, `toString`, et tous les libellés.
  `getLastDayNumber`, `getDay`, `toDate` et `getMonthId` le sont depuis l'audit 3f
  (`testSameResultsAsLenientCalendar`, comparaison au `Calendar` d'origine).

**Revérifié le 2026-11-21** (lot 0), après la réécriture de `Month` en `java.time` (audit 3f) : les quatre points
ci-dessus demeurent à l'identique. Le débordement de `toDate` est désormais délibéré et commenté (« comme le Calendar
d'origine ») : le corriger reviendrait à vérifier qu'aucun appelant ne compte dessus.

### Lecteur CSV (`CsvReader`)

**Lot D fait le 2026-11-22** : `CsvReaderTest` passe de 3 à 18 tests (séparateur, découpage des lignes, type des
colonnes). Seul `CsvImporterDialog` appelle le lecteur ; seul `CsvImportTest` (19 tests) couvre l'import CSV.
Rappel de ce qui compte pour l'utilisateur : le type d'une colonne (date, nombre, texte), déduit de ses deux
premières valeurs non vides, **filtre les choix de sa liste déroulante** (`CsvType.getMappers`). Une date lue comme du
texte ne peut pas être déclarée « Date de banque » : l'import est bloqué, sauf si le titre de la colonne est reconnu
(« Date valeur »…), qui présélectionne le type, mais la liste affiche alors « Ne pas importer ».

| Constat | Suite donnée |
|---|---|
| Jour ou mois sans zéro initial (`5/1/2024`, `2024/1/5`) : texte, voire nombre (`5.1.24`, `2024-1-5`), donc aucun choix de date, alors que le choix du format (`DateFormatAnalyzer`) et la lecture les acceptent | **corrigé** (`5f85b2b03`), décision de Matthieu : jour et mois sur 1 ou 2 chiffres, année sur 2 ou 4. `1/1/1` reste refusé, comme le voulait l'auteur |
| Guillemets doublés du CSV standard : `"Paiement ""CB"" IKEA"` donnait `PAIEMENT "CB"" IKEA"` ; un `;` après un guillemet doublé coupait le champ (`"Magasin ""Bio; Vrac"""` : libellé `MAGASIN "BIO`, montant 0,00, note « -100 », sans message) | **corrigé** (`2689168a6`), décision de Matthieu : `""` vaut `"` entre guillemets. La normalisation `^"(.*)"$`, qui n'agissait que sur ces cas, est retirée |
| Espace avant le guillemet ouvrant (`a; "k;F";b`) : protection perdue, colonnes décalées | **corrigé** (`d5f6e53a4`), décision de Matthieu : espaces ignorés avant un guillemet, gardés sinon |
| Valeurs entre apostrophes (`'IKEA; Paris'`) coupées, apostrophes gardées. L'aide de la 2.34 (`derniers_changements.html`) annonce pourtant guillemets « ou quotes ('...') » : **elle est inexacte**, le code de 2013 n'a jamais géré que les guillemets | **gardé**, décision de Matthieu : aucune banque connue ne les écrit, et un libellé qui commence par une apostrophe serait mal lu. `bv_website` non modifié |
| Montant avec devise (`12,50 €`, `EUR -12,50`), notation comptable (`(12,50)`, négatif depuis le lot C) ou apostrophe suisse des milliers (`13'745.40`) : texte, donc pas de choix « Montant », alors que `Amounts.extractAmount` les lit | **corrigé** (`712dfbcef`), décision de Matthieu : €, EUR, CHF, USD en tête ou en fin. Au moins un chiffre exigé dès qu'une devise, une parenthèse ou une apostrophe est présente ; `CB 12`, `EUR`, `12 GBP` restent du texte (`extractAmount` lirait 12 dans `CB 12`, ce contrôle seul l'en empêche) |
| Séparateurs comptés entre guillemets : `"Date, opération";"Libellé, détaillé";"Montant, €"` donnait la virgule | **corrigé** (`9596f8dfb`), décision de Matthieu : non comptés entre guillemets |
| Virgule dans un titre sans guillemets : `Date valeur;Libellé;Montant (en €, net, TTC)` donne la virgule (3 contre 2) ; à égalité, l'ordre virgule, tabulation, deux-points, point-virgule l'emporte | **limite figée** |
| Au moins deux séparateurs exigés : un fichier à deux colonnes est refusé | voulu : trois colonnes au minimum selon l'aide (`faq/import/import_csv.html`), et une ligne de préambule à un séparateur est sautée (`CsvImportTest.testWithNotFoundSeparator`) |
| Date collée (`20240102`, un nombre), date avec heure (`01.02.24 10:30`, du texte) ; `-`, `,`, `1.2.3` sont des nombres ; `99/99/9999` est une date | **limites figées** : hors des formats de l'aide (AAAA/MM/JJ, MM/JJ/AAAA, JJ/MM/AAAA), ou sans effet |

Suites complètes de `bv_desktop` : 1 118 tests verts avant le lot (2 min 49), 1 133 verts après les corrections (2 min 59), sans instabilité.

Apprentissages du lot :
- **Sonde de l'écran d'import par un test fonctionnel provisoire** : la sortie `System.out` d'un test fonctionnel ne
  va que dans `target/surefire-reports/TEST-<classe>.xml`, caractères échappés (relue par `html.unescape` en Python),
  ni dans le `.txt` ni dans `target/forks`. Le contenu d'une liste de l'écran CSV se lit par réflexion sur la méthode
  privée `CsvImporterChecker.getTypeSelectionCombo`. Après suppression de la sonde, supprimer aussi son `.class` de
  `target/test-classes` : sinon la suite complète la lance.
- Un défaut de `CsvReader` se juge à l'écran, pas à la valeur rendue : un type de colonne faux ne fausse aucune
  donnée, il retire un choix de la liste. La lecture des montants (`extractAmount`) est très tolérante ; c'est le
  type de colonne qui empêche de prendre un libellé pour un montant.

### Frise des mois (`TimeViewPanel`)

Relevé en audit 5a (2026-11-21), en réactivant `TimeViewPanelUISpecTest.testMouseMove`.

- Un glisser qui sort du panneau par la droite, alors que la frise est déjà au bout, n'étend pas la sélection au
  dernier mois : `mouseDragged` cherche le mois sous le pointeur, et il n'y en a aucun hors du panneau.
  `getSelectable(x, y)` semble avoir voulu ramener un `x` hors champ dans le panneau, mais compare `y` à la largeur
  (code de 2008). Le test glisse désormais jusqu'au bord intérieur ; le cas hors du bord n'est pas testé.

## Mesure du lot A

Faite le 2026-11-21 : suite `bv_desktop` sous JaCoCo en **6 min 27** (3 JVM), 1 029 tests. 3 échecs sous la charge de
JaCoCo (`BudgetSummaryViewTest` ×2 par délai dépassé, `ProjectManagementTest` ×1), verts relancés seuls : instables,
sans effet notable sur la mesure.

**Critère « hors IHM »** de `branches.py` : le source n'importe ni `javax.swing` ni `java.awt`, `java.awt.*` ou
`Window` seuls tolérés (`OfxImporter` et `ImportSession` reçoivent la fenêtre parente d'un dialogue). Un filtre par
paquet ne marche pas : `desktop/` contient aussi la migration des données et les étapes d'import.

**Leçon principale : la couverture des branches ne désigne pas les défauts du sondage.** Les classes en défaut sont
presque entièrement couvertes : `CsvReader` 52/52 branches, `Amounts` 71/76, `Month` 52/58, `QifParser` 36/50. Leurs
défauts tiennent à des **valeurs d'entrée** jamais essayées (`"12,50-"`, guillemets doublés, ventilation tronquée), pas
à des branches jamais prises. La mesure sert à trouver les zones jamais essayées ; les cas limites restent à chercher
par sondage, lot par lot.

Classes de calcul aux branches les moins couvertes (`bv_desktop`, `bv_shared`, hors cloud et Budgea gardés sans test) :

| Classe | Branches couvertes | Méthodes en cause |
|---|---|---|
| `model.Series` | 62/131 | `isValidMonth`, `isSeriesForAccounts`, `isValid`, `delete`, `isTransferToExternal` |
| `model.Account` | 95/146 | `areNoneImported` (18 manquées), `getMultiplierForInOrOutputOfTheAccount`, `adjustMirror` |
| `model.Transaction` | 58/106 | `anonymise`, `getAllSortedByPositionDate`, `isOpenCloseAccount`, `isSplitTransaction` |
| `desktop.model.SeriesShape`, `SeriesStat` | 112/158, 64/94 | |
| `model.UserPreferences` | 17/50 | |
| `io.importer.ImportSession` | 74/106 | `loadFile`, `setCurrentImport`, `readNext` |
| `io.importer.ofx.OfxImporter` | 103/116 | |
| `desktop.series.upgrade.SeriesUpgradeV40` | 68/90 | migration des données d'avant la 4.0 |

Triggers : bien couverts par les tests fonctionnels (`com.budgetview.triggers` à 90,7 % des branches ;
`PositionTrigger` 260/292, `PlannedTransactionCreationTrigger` 201/222, `BudgetStatTrigger` 133/146). Ce qui leur
manque est un test unitaire lisible, pas des cas jamais exécutés : lot F2 maintenu, après le lot M.

Hors `bv_desktop` : `globs` `model.impl` (94/423 branches) et `model.repository` (220/350) sont les plus gros manques,
mais `globs` a sa propre suite (813 tests), non mesurée ici : la mesure ne compte que ce qu'exécute `bv_desktop`.

## Chantier proposé

**Chantier terminé le 2026-11-22**, toutes les cases cochées. Bilan d'après les comptes rendus : environ 190 tests
unitaires écrits (C 14, F1 31, M 15, F2 33, F3 32, D 15, B 22, E 27), dont ceux de F3 partis pour la plupart avec la
migration d'avant la 5.0 ; **29 défauts corrigés** (C 4, F1 1, F2 6, F3 5, D 5, B 8), chacun sur décision de Matthieu,
plus du code sans lecteur supprimé (M, F2b, F2c). Restent gardés, par décision : compte clos en cours de mois (F2b),
minimum NaN d'un mois sans opération (F2c), apostrophes du CSV (D), virement `[Compte]` du QIF (B).

**État au 2026-11-21 : ouvert**, l'audit étant terminé. Ordre et décisions arrêtés avec Matthieu ce jour.
À découper en petits lots, comme l'audit. Avant de corriger un comportement, consulter l'aide
utilisateur de `bv_website` (formats d'import acceptés) pour trancher ce qui est voulu.

Méthode par lot : un commit de tests de caractérisation (verts, défauts compris), puis un commit par
correction, qui change l'assertion concernée ; suite complète avant et après.
Avant de proposer une correction, chercher le **test fonctionnel** qui couvre le cas (`grep` dans `functests` sur la
méthode ou le réglage en cause) : comme l'aide de `bv_website`, il dit ce que l'auteur voulait. Au lot F2b, l'exclusion
d'un compte clos dès son mois de clôture, décidée sur la seule lecture du trigger, a cassé
`MultiAccountSeriesTest.testIgnoresInactiveAccounts`, qui veut le contraire pour un compte clos le 30 ; la décision a
été revue.

Décisions du 2026-11-21 :
- **Montants** : `12,50-` (signe en fin) et `(12,50)` (notation comptable) sont **acceptés comme négatifs**.
- **Tests de `bv_shared`** : créer `bv_shared/src/test` et y déplacer `AmountsTest`.
- **Ordre** : celui ci-dessous. OFX et triggers passent avant CSV et QIF, formats que Matthieu n'utilise pas.

- [x] **0. Remise à jour** : refaire la sonde de `Month`, réécrit en `java.time` en audit 3f. Fait le 2026-11-21 :
  rien n'a changé (voir « Dates »).
- [x] **A. Mesurer** : `mvn -Pcoverage test -pl budgetview/bv_desktop` puis `docs/audit/coverage.sh`, qui écrit
  `branches.txt` (`docs/audit/branches.py`) : classes de calcul, hors IHM, par branches non couvertes. Fait le
  2026-11-21, résultats ci-dessous (« Mesure du lot A »). Ordre ajusté : lot M ajouté après F1.
- [x] **C. Montants** : signe en fin, parenthèses, `"-"` ; compléter `AmountsTest` (déplacé dans
  `bv_shared`) ; `sameSign` et `isSameSign` renommés plutôt que fusionnés. Fait le 2026-11-21 (« Montants »).
- [x] **F1. Import OFX et doublons** : sonder puis tester `OfxImporter`, `ImportSession` et `TransactionFilter`.
  Fait le 2026-11-21 (« Import OFX et doublons »).
- [x] **M. Règles du modèle** : méthodes statiques de `Series` (`isValidMonth`, `isSeriesForAccounts`, `isValid`),
  `Account` (`areNoneImported`, `getMultiplierForInOrOutputOfTheAccount`), `Transaction` (`isOpenCloseAccount`,
  `isSplitTransaction`, `getAllSortedByPositionDate`). Ajouté après la mesure du lot A. Fait le 2026-11-21 (« Règles du modèle »).
- [x] **F2. Triggers** : budgets, soldes, opérations prévues. Découpé le 2026-11-21, base commune `AllTriggersTestCase`. Fait le 2026-11-22 :
  - [x] **F2a. Soldes** (`PositionTrigger`, cartes à débit différé). Fait le 2026-11-21 (« Soldes »).
  - [x] **F2b. Opérations prévues** (`PlannedTransactionCreationTrigger`, `SeriesShapeTrigger`). Fait le 2026-11-21 (« Opérations prévues ») : deux défauts corrigés, un gardé (compte clos en cours de mois), mode à opération unique supprimé.
  - [x] **F2c. Budgets** (`BudgetStatTrigger`). Fait le 2026-11-22 (« Totaux du budget ») : trois défauts corrigés, un gardé (minimum NaN d'un mois sans opération), champs sans lecteur supprimés.
- [x] **D. CSV** : tests de `findSeparator`, guillemets doublés, dates sans zéro initial. Fait le 2026-11-22
  (« Lecteur CSV ») : cinq défauts corrigés (dates sans zéro, guillemets doublés, espace avant un guillemet, montants
  avec devise ou parenthèses, séparateurs entre guillemets), apostrophes gardées.
- [x] **B. Import QIF** : écrire `QifParserTest`, puis corriger la boucle infinie, l'abandon
  silencieux et l'opération finale sans `^`. Fait le 2026-11-22 (« Import QIF ») : huit défauts corrigés (dont cinq
  trouvés en chemin, autour des ventilations), virement `[Compte]` gardé comme enveloppe.
- [x] **E. Dates** : compléter `MonthTest` (filet de sécurité, pas de défaut connu en usage normal). Fait le
  2026-11-22 (« Dates ») : 27 tests (`MonthTest`, `ClosedMonthRangeTest`), aucun défaut en usage, rien de corrigé.
- [x] **F3. Migration des données** (`model/upgrade`), et import JSON. Découpé le 2026-11-22 après mesure (voir
  « Migration des données ») ; fait le 2026-11-22. Le code testé par F3a (étapes par version) et F3b (migration
  4.0) a été supprimé le même jour avec les données d'avant la 5.0 ([audit-code.md](audit-code.md)) :
  - [x] **F3a. Aiguillage et étapes de `UpgradeTrigger`** hors migration 4.0 : version du jar, étapes communes,
    étapes des jars 9 à 141, relecture des banques (`UpgradeService`, `ConfigUpgradeTrigger`). Fait le 2026-11-22
    (« Migration des données ») : deux défauts corrigés. Étapes par version supprimées ensuite (partie B) ; restent
    les étapes communes et les banques.
  - [x] **F3b. Migration 4.0** (jar < 142) : `ProjectUpgradeV40`, `SeriesUpgradeV40`, `DeferredAccountUpgradeV40`,
    `SeriesErrorsUpgrade.fixMissingGroups` ; y reprendre `ProjectUpgradeTest.disabled_testProjectsWithVariousTranferItemsFromJar125`
    et l'instable `SeriesUpgradeTest`. Fait le 2026-11-22 (« Migration des données ») : trois défauts corrigés,
    `SeriesUpgradeTest` réactivé, test du jar 125 gardé désactivé. Migration 4.0 et ces tests supprimés ensuite
    (partie B) ; reste le test de `fixMissingGroups`, dans `UpgradeTriggerTest`.
  - [x] **F3c. Format des données** : les 38 sérialiseurs versionnés (`deserializeDataV…`), relecture des anciennes
    versions, non-régression sur une copie de la sauvegarde de la 5.01. Absorbé le 2026-11-22 par le chantier
    « Formats et migrations d'avant la 5.0 », partie A ([audit-code.md](audit-code.md)) : `SerializersFormatTest`.
  - Import JSON (`JsonImporter`) : pas de test. Il ne lit que les relevés de la synchro Budgea, coupée, et rejette
    tout fichier sans compte venu de la synchro (décision de l'audit 1b, « garder sans test » ; audit 5a).

## Refaire la sonde

La sonde était un simple `main` Java, non conservé, appelant les méthodes sur des cas limites et
affichant résultat ou exception. Pour la refaire sans passer par Maven, depuis
`budgetview/bv_desktop`, après un build :

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
CP="$PWD/target/classes:$PWD/target/dist/lib/*"     # chemins absolus : en relatif, javac ne trouve rien
$JAVA_HOME/bin/javac -cp "$CP" -d /tmp/probe Probe.java
$JAVA_HOME/bin/java -Djava.awt.headless=true -cp "/tmp/probe:$CP" Probe
```

- `QifParser.read` se nourrit d'un `TypedInputStream(new ByteArrayInputStream(…), "a.qif")` et d'un
  `GlobRepositoryBuilder.createEmpty()` passé deux fois (dépôt initial et dépôt cible).
- Lancer chaque appel du parseur dans un thread démon avec un délai (`Future.get(5, SECONDS)`) :
  sans cela, la boucle infinie bloque la sonde.
