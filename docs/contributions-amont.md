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
| [#7](https://github.com/MarcGuiot/budgetview/pull/7) | Migration vers Java 21, renvoi de la #6 | `fcf934c31` … `1041e81d8`, rejoués sur `upstream/master` | ouverte le 2026-11-25 |
| [#8](https://github.com/MarcGuiot/budgetview/pull/8) | `AGENTS.md` et notes par thème dans `agents/`, `CLAUDE.md` réduit à `@AGENTS.md` | — (écrits pour l'amont, empilés sur la #7) | ouverte le 2026-11-26 |

[Issue #3](https://github.com/MarcGuiot/budgetview/issues/3) « Continuer BudgetView » : ouverte par Matthieu le 2026-11-21.

Envois envisagés ensuite, dans cet ordre (bilan du 2026-11-23) :
1. Corrections de comportement : imports CSV, QIF et OFX, totaux du budget, cartes à débit différé,
   catégorisation. Elles sont posées sur le code nettoyé par l'audit : il faudra peut-être les adapter.
2. Nettoyage de l'audit (environ 85 000 lignes supprimées), par blocs et seulement si Marc en veut.
3. Usage local, suppression du serveur et des licences : **à décider par Marc**, il peut vouloir garder ou
   relancer son serveur. Le commit `9f3cb391e` a été écarté de la PR #6 pour cette raison.

Pas envoyés : le `CLAUDE.md` du fork et `docs/`, qui sont des notes de travail propres à ce poste. Depuis la #8,
l'amont a son propre `AGENTS.md` (index court) et des notes par thème dans `agents/` : ils décrivent **l'état du dépôt
de Marc**, pas celui du fork. Chaque PR met à jour ces notes pour ce qu'elle apporte, et un nouveau sujet donne une
nouvelle note ajoutée à l'index plutôt qu'un ajout dans `AGENTS.md`. Le dossier s'appelle `agents/` et non `docs/`,
pour ne pas se mêler aux notes du fork ni tomber sous l'exclusion `':!docs'` du rejeu. Le script `package-mac.sh`
(`dd66c30be`) lui a été proposé dans la description de la #6, à envoyer à part s'il le demande.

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

## Pièges relevés (2026-11-23)

- **« Update branch » sur une PR empilée** (2026-11-24). Marc fusionne en « Rebase and merge » : les commits des #4 et #5
  ont pris chez lui de nouveaux identifiants. La #6 contenait encore les anciens : il a cliqué « Update branch », ce qui a
  poussé un commit de fusion **sur notre branche** `java-21` (les PR acceptent les modifications du mainteneur). Sa
  résolution remettait en double la section « Développement » du README. Le remède : rejouer les seuls commits de la PR
  sur `upstream/master` (`git cherry-pick <ancienne base>..<ancien sommet>`), vérifier par `git diff` que l'arbre est
  identique à l'ancien sommet (dans ce cas, pas besoin de relancer les tests), puis pousser une nouvelle branche et ouvrir une
  nouvelle PR. **Après chaque fusion chez Marc, rebaser la PR suivante avant qu'il la regarde.**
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
