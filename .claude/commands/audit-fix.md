Applique les constats du rapport `/audit` (ou `/review`) le plus récent de cette conversation. S'il n'y en a pas, lancer d'abord `/audit`, montrer le rapport, puis poursuivre.

## 1. Tri

Passer chaque constat en revue et le classer :

- **BLOQUANT** et **IMPORTANT** : appliquer, toujours.
- **SUGGESTION** : appliquer seulement si qualité, coût et risque de régression sont tous clairement favorables à la fois :
  - un gain réel et nommable (justesse, robustesse, lisibilité qu'un relecteur remarquerait), pas une affaire de goût ;
  - un changement petit et local (quelques lignes, un ou deux fichiers, aucune dépendance nouvelle, aucun changement de modèle ni de format) ;
  - aucun changement de comportement qu'un test ou une vérification manuelle ne confirmerait en une minute.
  Écarter un remaniement pour lui-même, tout ce qui touche du code partagé hors du diff, et tout ce dont le bénéfice est spéculatif. Mieux vaut durcir que remanier, et ne pas généraliser par précaution : une branche manquante, protégée par un garde-fou bruyant, vaut mieux qu'une branche écrite pour un cas qui n'existe pas encore.
- Notes **OK** : rien à faire.

Avant de modifier quoi que ce soit, afficher le tri en liste courte : chaque constat, son module, son verdict (appliquer / écarter) et, pour un écart, la raison en une ligne.

## 2. Contrôle de propriété, avant toute édition

Le développement se fait seul sur `master`, avec **plusieurs sessions ouvertes en parallèle sur le même dossier**. Lancer `git status --porcelain` et le comparer à ce que *cette* conversation a modifié :

- Fichier modifié par cette conversation : le vôtre, l'éditer librement.
- Fichier déjà sale dans l'arbre que cette conversation n'a jamais touché : **une autre session en est propriétaire**. Ne pas l'éditer. Signaler le constat comme non appliqué, avec la raison.
- Fichier propre : modifiable, mais seulement si le constat tombe vraiment dessus.
- Dans le doute sur l'appartenance d'un fichier, demander.

## 3. Application

Modifier le code pour chaque élément à appliquer, en respectant les conventions de `CLAUDE.md` comme pour toute autre modification :

- Suivre le style du fichier touché ; ne pas changer la langue des identifiants ni des commentaires existants.
- Tout texte visible : `lang_fr.properties` **et** `lang_en.properties` ensemble.
- Commenter seulement où une contrainte cachée l'exige, pas pour raconter le changement.
- Ne pas élargir le périmètre : aucun nettoyage sans rapport, aucune fonctionnalité nouvelle, aucun remaniement au passage de code que le constat ne nommait pas.
- Aucune `@SuppressWarnings` sans commentaire qui la justifie ; le build doit rester sans `[WARNING]`.

Pièges propres à ce projet :

- **Un `GlobType` ou un format persisté change ?** Les données des utilisateurs sont concernées : vérifier le trigger d'upgrade et la version de l'enregistrement. Les comptes de démo (`demo-{fr,en}.snapshot`, non versionnés) sont à régénérer (`mvn -Pgen-demo install -pl budgetview/bv_desktop -DskipTests`). **Un changement de schéma de base de données (`bv_server`) se confirme avant d'être écrit** : l'annoncer plutôt que de le faire.
- **Données réelles** : ne jamais faire pointer l'appli de dev sur les données de l'application officielle (`~/Library/Application Support/BudgetView`, ou le dossier de son `redirect.txt` dans Dropbox). Toujours `-Dbudgetview.data.path`, ou `run-dev.sh`.
- **Changement de persistance** (`prevayler`, `persistence/`) : non-régression par `Dump` sur une copie de la sauvegarde la plus récente de `~/BudgetView-sauvegardes` (procédure dans `CLAUDE.md`).

## 4. Vérification

Lancer les contrôles des modules réellement touchés, limités aux chemins modifiés, et **capturer la sortie une fois** plutôt que de relancer pour la relire. Ne pas lancer deux `mvn` en même temps (ils écrivent dans le même `target/`), et rien d'autre à côté d'une suite complète.

| Module | Contrôle |
|---|---|
| `globs/` | `mvn -o clean test -pl globs` (~1 min), puis `mvn -o install -pl globs -DskipTests` avant de tester bv_desktop |
| `budgetview/bv_shared` | `mvn -o install -pl budgetview/bv_shared` (`install` : bv_desktop le prend dans `~/.m2`) |
| `budgetview/bv_desktop` | `mvn test -pl budgetview/bv_desktop -Dtest=Classe` ; suite complète : `caffeinate -i mvn test -pl budgetview/bv_desktop` (~3-4 min) |
| `budgetview/bv_server` (hors build) | `mvn -f budgetview/bv_server/pom.xml compile` |
| Build complet | `mvn clean install -DskipTests` : aucun `[WARNING]` (fermer l'appli de dev avant, `clean` efface le jar de `run-dev.sh`) |

Puis prouver la correction, ne pas la plaider :

- Une correction de comportement (validation, transformation de données, autorisation, décodage) demande un test ou une sonde concrète qui échoue avant et passe après.
- Une correction qui **ajoute un garde-fou** (un nouveau test, une assertion, un log sur une branche impossible) ne vaut rien tant qu'on ne l'a pas vue se déclencher. Casser l'invariant exprès, confirmer que le garde-fou échoue, restaurer le fichier, confirmer que le diff dessus est vide.
- Ce qu'aucun test n'atteint (rendu d'un écran, couleurs d'un thème, focus) : le dire franchement, sans laisser croire que cela a été vérifié. Une capture de fenêtre ou un clic de Matthieu peuvent être nécessaires.
- Un test qui échoue après la correction : le rapporter avec sa sortie, ne pas le contourner.

## 5. Rapport

Une courte section markdown : ce qui a été appliqué, avec `module/fichier:ligne` ; ce qui a été écarté et pourquoi, y compris ce que la propriété d'une autre session a bloqué ; ce que la vérification a montré, échecs compris.

**Ne jamais committer ni pousser.** Si la proposition de commit est demandée, stager par chemins explicites (jamais `git add -A`), sans toucher aux fichiers des autres sessions.
