# Contributions au dépôt amont

Marc Guiot accepte des PR sur [MarcGuiot/budgetview](https://github.com/MarcGuiot/budgetview) depuis la licence
(PR #2, fusionnée le 2026-11-22), à condition de ne pas tout recevoir d'un coup. On envoie donc le travail du fork
par petites PR, une étape à la fois.

## Suivi

| PR | Contenu | Commits du fork repris | État |
|---|---|---|---|
| [#2](https://github.com/MarcGuiot/budgetview/pull/2) | Licence Apache 2.0 | — | fusionnée le 2026-11-22 |
| [#4](https://github.com/MarcGuiot/budgetview/pull/4) | Clés SSL et fichiers d'IDE retirés, `.gitignore` | `17eb20096` | fusionnée le 2026-11-24 (rebase) |
| [#5](https://github.com/MarcGuiot/budgetview/pull/5) | Build et tests remis en marche sous JDK 8 | `ad31c4e12` … `c6ae5b53e` | fusionnée le 2026-11-24 (rebase) |
| [#6](https://github.com/MarcGuiot/budgetview/pull/6) | Migration vers Java 21 | `31522623b` … `3cddee094` | fermée le 2026-11-25 : Marc y avait poussé un commit de fusion (voir Pièges) |
| [#7](https://github.com/MarcGuiot/budgetview/pull/7) | Migration vers Java 21, renvoi de la #6 | `fcf934c31` … `1041e81d8`, rejoués sur `upstream/master` | fusionnée le 2026-11-29 (rebase) |
| [#8](https://github.com/MarcGuiot/budgetview/pull/8) | `AGENTS.md` et notes par thème dans `agents/`, `CLAUDE.md` réduit à `@AGENTS.md` | — (écrits pour l'amont) | ouverte le 2026-11-26, rebasée sur `upstream/master` le 2026-12-20 (elle portait encore les commits de la #7) |
| [#9](https://github.com/MarcGuiot/budgetview/pull/9) | globs : relecture en cp1252 des chaînes `writeJavaString` écrites sous Windows avant Java 18 (JEP 400) | — (ouverte **par Marc**, faite avec Claude) | ouverte le 2026-12-20 ; correctif absent du fork, à reprendre une fois fusionné |
| [#10](https://github.com/MarcGuiot/budgetview/pull/10) | Usage local seulement : interrupteur `isServerEnabled`, suppression du mobile, du stockage serveur, des envois au support, du bandeau nouvelle version, de la licence et des extensions ; synchro Budgea désactivée, pas supprimée ; note `agents/perimetre-local.md` | `9f3cb391e`, `aa9740caf`, `6a2b98561`, `37f48de6c`, `69a9a539f`, `c98ecdfc6`, `c5c2e9b57`, `b5fe20722`, `f250cc45b` + un commit de notes | fermée le 2026-12-21 : Marc ne pouvait pas la mettre sur `master` (son commit de fusion `3f12f056e` poussé sur la branche, même piège que la #6) ; renvoyée en #11 |
| [#11](https://github.com/MarcGuiot/budgetview/pull/11) | Usage local seulement, renvoi de la #10 | les 10 commits propres de la #10, rejoués sur `upstream/master` (arbre identique, tests non relancés) | fusionnée le 2026-12-21 |
| [#12](https://github.com/MarcGuiot/budgetview/pull/12) | Bascule Globs (**de Marc**) : `globs` interne remplacé par le Globs public 5.17 (`globs-support`, `globs-gui`, `globs-legacy`) | — | fusionnée le 2026-12-21 ; 1 913 fichiers, a changé les paquets et API sous nos commits |
| [#13](https://github.com/MarcGuiot/budgetview/pull/13) | Lot 1 des corrections de comportement : tests et corrections des montants, imports OFX, CSV, QIF | 21 commits rejoués (`919806715` … `cf26e4a88`, sans les lots de dates et de budget) + 1 d'adaptation à Globs 5.17 + 1 de notes | ouverte le 2026-12-22, directement sur `upstream/master` |
| [#14](https://github.com/MarcGuiot/budgetview/pull/14) | Livrable : `slf4j-api` inclus dans `dist/lib`, sans quoi l'application de son `master` ne démarre pas depuis la bascule Globs | 1 commit écrit pour l'amont | ouverte le 2027-01-01 |

[Issue #3](https://github.com/MarcGuiot/budgetview/issues/3) « Continuer BudgetView » : ouverte par Matthieu le 2026-11-21.

Matthieu est **contributeur** du dépôt de Marc (droit d'écriture, constaté le 2026-12-20) : il pourrait fusionner ses
propres PR. Marc a annoncé qu'il ferait une passe sur le code : on continue d'attendre sa relecture, sauf accord
contraire de sa part.

### Réponses de Marc (issue #3, 2026-12-20)

- **Serveur** : le code du contrôle de licence et de l'apprentissage de la catégorisation (commencé côté serveur)
  peut être supprimé.
- **Site** : Marc a réactivé budgetview.fr il y a 2 ou 3 ans et a la main sur le serveur ; il propose les accès
  (échanges par mail). Matthieu a proposé de corriger d'abord les liens morts, puis, avec son accord, d'annoncer
  la relance du projet et d'y publier les nouvelles versions.
- **Formats anciens** : d'accord pour ne garder que la dernière version de sérialisation. Les renommages de types
  dus à l'obfuscation (`"bb"`/`"ab"` → `csvMapping`) peuvent partir aussi (déjà absents du fork).
- **Globs** : Marc veut faire passer BudgetView, avec Claude, à **la version de Globs qu'il maintient**, après les
  nettoyages du fork : il ne veut pas laisser publique une version obsolète de Globs, que les IA prendraient pour
  modèle. L'allègement du `globs` privé fait par l'audit n'est donc que transitoire. À voir avec lui : le sort de
  `splits` et de `saxstack`, fondus dans le `globs` du fork. Matthieu lui a demandé par mail (2026-12-20) s'il
  préfère la bibliothèque complète suivie à jour ou les seules fonctions utiles : réponse en attente.

Envois envisagés ensuite, dans cet ordre (bilan du 2026-11-23) :
1. Corrections de comportement : imports CSV, QIF et OFX, totaux du budget, cartes à débit différé,
   catégorisation. Elles sont posées sur le code nettoyé par l'audit : il faudra peut-être les adapter.
2. Nettoyage de l'audit (environ 85 000 lignes supprimées), par blocs et seulement si Marc en veut.
3. Usage local, suppression du serveur et des licences : accepté par Marc le 2026-12-20 (issue #3), **envoyé en
   #10** le même jour, avant les points 1 et 2 : les commits du 15 et 16 novembre s'appliquaient sans conflit.
   Restent à proposer à part : la suppression de la synchro Budgea, du cloud et du mobile (décidée le 2027-01-01, voir perimetre-local.md) et le nettoyage de
   `bv_server` (licence, apprentissage de la catégorisation).
4. Refus des données d'avant la 5.0 : accepté par Marc le même jour.

Pas envoyés : le `CLAUDE.md` du fork et `docs/`, qui sont des notes de travail propres à ce poste. Depuis la #8,
l'amont a son propre `AGENTS.md` (index court) et des notes par thème dans `agents/` : ils décrivent **l'état du dépôt
de Marc**, pas celui du fork. Chaque PR met à jour ces notes pour ce qu'elle apporte, et un nouveau sujet donne une
nouvelle note ajoutée à l'index plutôt qu'un ajout dans `AGENTS.md`. Le dossier s'appelle `agents/` et non `docs/`,
pour ne pas se mêler aux notes du fork ni tomber sous l'exclusion `':!docs'` du rejeu. Le script `package-mac.sh`
(`dd66c30be`) lui a été proposé dans la description de la #6, à envoyer à part s'il le demande.

### Réponses de Marc sur le site et Globs (reçues le 2027-01-01)

- **Globs** : la partie liée à GlobsFramework utilise maintenant la version publique, et Marc souhaite la garder
  ainsi (référencement, jeux de données de finetuning). Pas d'objection au reste. Marc annonce un autre commit de
  ménage, et demande ce qu'on pense de supprimer le cloud et le mobile (décidé ici, voir perimetre-local.md).
- **Publication du site** : `siteweaver` fonctionne de nouveau chez Marc (module supprimé du fork, présent sur
  `upstream/master`) : la lancer depuis une copie de ce dépôt.
  ```sh
  mvn -q -pl siteweaver compile exec:java -Dexec.mainClass=com.designup.siteweaver.SiteWeaver \
    -Dexec.args="budgetview/bv_website/fr/siteweaver.xml ftp.cluster121.hosting.ovh.net www <utilisateur> <mot de passe>"
  ```
  L'envoi passe par `FTPClient` (FTP non chiffré), et le mot de passe en argument reste dans l'historique du shell.
- **Le site en ligne est en avance sur git** (vérifié le 2027-01-01) : la page
  [À propos](https://www.budgetview.fr/apropos) cite Matthieu, pas `apropos.html` sur `upstream/master`. Avant de
  publier, obtenir que Marc pousse ses modifications, sinon la publication les efface. Marc laisse toute liberté
  pour modifier cette mention.

## Relecture des données par le `master` de Marc (vérifiée le 2027-01-01)

Sur une copie de la sauvegarde du 2026-11-22, relecture comparée champ par champ avec le fork (`93a1fda25` contre
`feb9bc3ee`). Les 26 194 enregistrements du fork sont retrouvés. Écarts : l'URL d'une banque (`BankEntity` V2, correctif
du fork à envoyer), un enregistrement `synchro` que le fork a supprimé, et le type des dates (même jour).
Après recalcul à l'ouverture : opérations réelles, soldes et contenu des budgets identiques ; 15 opérations prévues
changent de jour (cause non vérifiée). **L'écriture n'est pas testée** : relecture par le fork de données enregistrées par l'amont.

Pour suivre le Globs public, on ne rebase pas le fork (environ 460 conflits à la fusion à blanc) : on repart de
`upstream/master` et on y rapporte ce qui manque (notes et scripts, corrections de comportement, suppression du cloud
et du mobile, puis nettoyage de l'audit par blocs).

## Préparer une PR

Les commits du fork mêlent code, `CLAUDE.md` et `docs/` : on ne peut pas les envoyer tels quels. Pour chaque PR :

1. **Une copie de travail à part** (`git worktree add -b pr/<nom> <scratchpad>/wt <base>`). La base est
   `upstream/master` pour la première PR, sinon la branche de la PR précédente.
2. **Rejouer chaque commit sans les notes**, en gardant son auteur et son message :
   ```sh
   git diff --binary $c~1 $c -- . ':!CLAUDE.md' ':!docs' | git apply --3way
   git add -A && git commit -C $c
   ```
   Un commit qui ne touchait que les notes devient vide : on le saute. `--binary` est nécessaire dès qu'un
   commit supprime un fichier binaire (keystores de `ssl/`).
3. **Retirer les renvois aux notes** dans le code : `git grep -n -E 'CLAUDE\.md|docs/[a-z-]+\.md'`. Les
   commentaires de tests renvoyaient à `docs/etat-des-tests.md`, et `run-dev.sh` à `CLAUDE.md`. Ce que Marc
   doit savoir pour construire et tester va dans le README.
4. **Vérifier avec un dépôt Maven à part** : copier `~/.m2/repository` dans le dossier temporaire, et passer
   `-Dmaven.repo.local=<copie>` à chaque commande. Installer uispec4j sous un autre JDK dans `~/.m2` casserait
   les tests du dossier principal (le jar ne marche qu'avec le JDK qui l'a construit). Une seule suite à la
   fois, et rien d'autre qui tourne à côté (voir CLAUDE.md, tests de bv_desktop).
5. **Pousser** sur le remote `budgetview` sous un nom sans `pr/`, puis
   `gh pr create -R MarcGuiot/budgetview --base master --head matthieubrunet:<nom> --body-file <fichier>`.
   Descriptions en français, adressées à Marc, **sans la signature « Generated with Claude Code »** (consigne
   de Matthieu ; oubliée sur #4 à #6, puis retirée).

## Rejouer sur la bascule Globs (2026-12-22)

Depuis la #12, les commits du fork ne s'appliquent plus tels quels au niveau du **code** : l'application textuelle
(`git apply --3way`) passe pour 41 des 47 commits de comportement, mais la compilation casse sur les paquets et API.
- Paquets : `org.globsframework.model.{Glob,Key,FieldValue}` → `org.globsframework.core.model`, `GlobRepository` et
  `GlobRepositoryBuilder` → `org.globsframework.ui.model`, exceptions → `core.utils.exceptions`. `GlobList` et
  `GlobConstants` (`org.globsframework.support`) sont restés.
- API : `getAll` rend une `List<Glob>` (plus de `.sort(champ)`), `Key.create` → `KeyBuilder.create`, les dates
  sont des `LocalDate` (plus de `SimpleDateFormat`), les constantes d'énumération se chargent par
  `GlobConstants.globs(X.values())`.
- Le `sed` de macOS ne connaît pas `\|` : utiliser `-E`.
- Une copie de travail neuve n'a pas les comptes de démo (non versionnés) : `mvn -Pgen-demo install -pl
  budgetview/bv_desktop -DskipTests` avant la suite complète, sinon 5 échecs en mode démo (`LoginTest`,
  `SignpostSequenceTest`).
- **Auditer la PR avant de l'envoyer** (`/audit upstream/master` depuis la copie de travail). Pour la #13, il a trouvé
  une régression que les tests du lot ne voyaient pas : `extractAmount` lisait « 12,50 (EUR) » comme négatif (les
  parenthèses n'étaient testées qu'autour de chiffres). Corrigé dans la PR (`c5eb84873`), avec le séparateur CSV
  face à un guillemet isolé. Un test qui fige un comportement doit aussi couvrir ses cas voisins.
- Reste à envoyer : lots de budget (totaux, soldes, opérations prévues, catégorisation, enveloppes) : 6 commits
  sur 47 entrent en conflit avec la bascule, à reprendre à la main.

## Pièges relevés (2026-11-23)

- **« Update branch » sur une PR empilée** (2026-11-24). Marc fusionne en « Rebase and merge » : les commits des #4 et #5
  ont pris chez lui de nouveaux identifiants. La #6 contenait encore les anciens : il a cliqué « Update branch », ce qui a
  poussé un commit de fusion **sur notre branche** `java-21` (les PR acceptent les modifications du mainteneur). Sa
  résolution remettait en double la section « Développement » du README. Le remède : rejouer les seuls commits de la PR
  sur `upstream/master` (`git cherry-pick <ancienne base>..<ancien sommet>`), vérifier par `git diff` que l'arbre est
  identique à l'ancien sommet (dans ce cas, pas besoin de relancer les tests), puis pousser une nouvelle branche et ouvrir une
  nouvelle PR. **Après chaque fusion chez Marc, rebaser la PR suivante avant qu'il la regarde.**
- **Récidive sur la #10** (2026-12-21). Après la fusion de la #9, la #10 était restée empilée sur l'ancienne base :
  Marc a cliqué « Update branch », son commit de fusion `3f12f056e` est arrivé sur `local-seulement`, et il n'a
  plus pu la mettre sur `master` (« Rebase and merge » ne rejoue pas une fusion). Même remède que pour la #6 :
  rejouer les commits propres sur `upstream/master` (`git cherry-pick <base>..<sommet sans la fusion>`), vérifier
  `git diff` vide contre l'ancien sommet, nouvelle branche, nouvelle PR (#11), fermer l'ancienne. Le seul vrai
  remède est préventif : **dès qu'une PR de l'amont est fusionnée, rebaser les PR encore ouvertes** sans attendre
  que Marc les regarde.
- **« push declined due to email privacy restrictions »** (2026-11-26). Les commits sont signés de l'adresse
  professionnelle de Matthieu. Quand l'option GitHub « Block command line pushes that expose my email » est active,
  le push est refusé et `gh pr create` échoue ensuite (« Head sha can't be blank »). Matthieu l'a désactivée pour la #8.
- **Empiler les PR.** Le dépôt de Marc n'avait pas de `.gitignore`. Les PR #4 et #5 en créaient chacune un : envoyées
  côte à côte, elles se seraient heurtées chez lui (conflit d'ajout). Chaque PR part donc de la précédente,
  et sa description dit laquelle fusionner d'abord. Tant que la précédente n'est pas fusionnée, GitHub affiche ses
  commits dans la suivante.
- **Ce que le fork tapait à la main.** Le 15 novembre, on lançait les tests de `globs` avec les options JVM par
  classe sur la ligne de commande : le `pom` ne les a eues qu'au 19. Rejouée telle quelle, la PR #5 donnait
  2 échecs (`ColorServiceEditorTest`). Il a fallu ajouter ces réglages au `pom` dans la PR. Rejouer un état ancien
  du fork, c'est retrouver ses commandes manuelles : vérifier par la seule commande du README.
- **Génération des démos sous Java 21.** `-Pgen-demo` échouait sous Java 17+ depuis la migration
  (`InaccessibleObjectException` dans uispec4j : la JVM lancée par Ant ne recevait pas les `--add-opens`). Personne
  ne l'avait vu, car les snapshots de démo, non versionnés, dataient du 15 novembre sous JDK 8. Corrigé dans la
  PR #6 et sur le fork (`5a0e3fb39`). Une étape « une fois » du build se revérifie à chaque changement de JDK.
- **Résultats de la vérification**, pour comparer la prochaine fois :
  - #5 sous Zulu 8 : `globs` 873/873. `bv_desktop` : 1 029 tests ; `TimeViewPanelUISpecTest` et
    `SignpostSequenceTest` ont échoué dans la suite complète, puis passé seuls.
  - #6 sous JDK 21 : `globs` 873/873, `bv_desktop` 1 033/1 033, livrable `target/dist` de 12 Mo (18 jars).
  - #13 sous JDK 21 : `bv_shared` 14/14, `bv_desktop` 1 092 tests (5 échecs en mode démo avant génération des snapshots, 0 après).
  - #10 sous JDK 21 : `bv_desktop` 1 028/1 028 (5 tests partis avec leur code), alertes javac 87 → 76,
    `bv_server` compile. `globs` non touché.
