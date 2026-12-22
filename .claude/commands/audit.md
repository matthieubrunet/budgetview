Audite le diff en cours selon trois axes à la fois : qualité, performance et sécurité (OWASP). Cette commande ne porte que sur **ce qui a changé**, pas sur toute l'application. Ne pas la confondre avec le plan d'audit du code (`docs/audit-code.md`, chantiers 1a, 3a…), qui est un chantier de simplification à part.

Étapes :

## 1. Collecter le diff

Le dépôt est unique (réacteur Maven, plusieurs modules). Les constats se citent par module : `globs/…`, `budgetview/bv_desktop/…`.

```bash
git status --short
git diff --stat && git diff --cached --stat
```

### Référence de base facultative : `/audit <ref>`

Référence donnée : `$ARGUMENTS`. Si elle est vide, prendre le diff de l'arbre de travail ci-dessus et sauter cette sous-section.

Avec une référence (ex. `/audit budgetview/master`, `/audit upstream/master`), auditer tout ce que la branche courante ajoute par rapport à elle : commits déjà faits, plus modifications indexées et non indexées. C'est ce que montrera une pull request, ce que le diff de l'arbre de travail rate une fois le travail committé. Comparer au point de fusion, pour ne pas compter ce qui a atterri sur la base entre-temps :

```bash
BASE="$ARGUMENTS"
git rev-parse --verify --quiet "$BASE^{commit}" >/dev/null \
  && git diff --stat "$(git merge-base "$BASE" HEAD)" \
  || { echo "(pas de réf $BASE, diff de l'arbre de travail)"; git diff --stat; git diff --cached --stat; }
```

Dire dans le rapport quel périmètre a été audité (branche depuis `<ref>`, ou arbre de travail). Dans la suite, « le diff » désigne ce périmètre.

**L'arbre est souvent sale, avec du travail d'autres sessions** (développement seul sur `master`, plusieurs sessions ouvertes sur le même dossier). Dire ce que contient `git status` avant de commencer. Si des fichiers modifiés ne semblent pas relever du même sujet (un `…Probe…Test.java` non suivi, par exemple), demander lesquels auditer, ou n'auditer que ce que la conversation a touché. Ne pas deviner.

Lire les fichiers modifiés **en contexte** (pas seulement les hunks). Ne signaler que des problèmes sur des lignes que le diff touche : ignorer l'existant.

S'il n'y a aucun diff, le dire et s'arrêter.

## 2. Axe A : qualité et architecture

Vérifier les changements contre les conventions de `CLAUDE.md` :

- **Modèle globs** : un type métier est une classe à champs `public static` (`TYPE`, `ID`…) initialisés par réflexion, jamais instanciée. Liens, clés (`@Key`), cibles (`@Target`) cohérents.
- **IHM** : écrans décrits en `.splits`, liés au code par nom de composant. Tout texte visible passe par `lang_fr.properties` **et** `lang_en.properties`, tenus à jour ensemble. Un nom de composant renommé d'un seul côté casse l'écran sans erreur de compilation.
- **Triggers** (`triggers/`) : logique réactive recalculée à chaque changement du repository. Pas d'effet de bord hors du repository, pas de dépendance à l'ordre d'exécution non voulue.
- **Sorties de l'application** : `AppExit.exit(code)`, jamais `System.exit`.
- **Serveur** : tout ce qui contacte un serveur passe par `Application.isServerEnabled()` (périmètre local, `docs/perimetre-local.md`).
- **Code réservé au dev** : seulement derrière `Application.isDevMode()` (le shrinker qui le retirait n'existe plus).
- **Checklist d'une nouvelle fonctionnalité** (`budgetview/howto/checklist_nouvelle_feature.txt`) : interactions avec décalage (shift) et découpage (split) de transactions, avec les séries d'épargne ; **upgrade des données utilisateur** ; couleurs pour tous les thèmes ; traduction EN ; focus (composant initial, séquence) ; cas d'erreur (saisie vide, doublons) ; Entrée pour valider.
- **Formats persistés** : un champ ajouté, supprimé ou changé de type dans un `GlobType` touche le format des données. Y a-t-il une version, un trigger d'upgrade, et les données d'avant la 5.0 restent-elles refusées avec message ? Un lecteur ne se supprime qu'après relevé des versions présentes.
- **Build** : le build doit rester sans aucun `[WARNING]` ; une alerte nouvelle se corrige ou se justifie par un `@SuppressWarnings` commenté.
- Gestion d'erreur manquante ou inadaptée.
- Doublon avec du code existant (réutiliser avant de réinventer : métier, pas seulement style).
- Tests manquants ou cassés pour le comportement modifié. Les tests fonctionnels pilotent l'IHM par uispec4j ; un réglage d'IHM modifié par un test doit être rétabli avant la fin (fenêtre partagée).
- Style du code : suivre ce que fait déjà le fichier touché (le code existant mêle français et anglais) ; ne pas signaler la langue d'un identifiant existant.

## 3. Axe B : performance

Heuristiques statiques seulement (pas de profilage). À signaler :

- **Swing** : travail lourd ou bloquant sur l'EDT (disque, import, calcul sur tout le repository) ; modification de composants hors EDT ; renouvellement de modèle de tableau ou de liste plus large que nécessaire.
- **Globs / triggers** : un trigger qui parcourt tout un type à chaque changement au lieu du seul changeset ; recalculs en cascade ; `getAll` répété dans une boucle ; changements groupés qui ne le sont pas.
- **Fuites** : listeners (repository, sélection, composants) jamais retirés ; fenêtres, dialogues ou threads laissés ouverts (les tests fonctionnels en laissent déjà fuir 700+ : ne pas en ajouter) ; `Timer`, `ExecutorService` non arrêtés.
- **Imports et gros volumes** : lecture de fichier entière en mémoire, complexité quadratique sur des milliers de transactions (le compte de Matthieu en compte 26 000+ enregistrements).
- **Persistance** : écritures Prevayler en rafale au lieu d'une transaction groupée ; snapshots forcés.
- **`bv_server`** (hors build, à auditer s'il est touché) : requêtes SQL répétées (N+1), index manquant, travail à mettre en file.

Dire clairement que ce sont des heuristiques statiques : seul le profilage mesure.

## 4. Axe C : sécurité (OWASP Top 10)

L'application est un client lourd à usage **local** : tout ce que l'OWASP dit des endpoints web ne s'applique pas. Évaluer les changements contre les points qui ont ici un sens :

- **Entrées de fichiers** (importeurs OFX, QIF, CSV, JSON ; ouverture de fichier par l'utilisateur) : analyse XML sans entités externes (XXE) ni DTD, tailles et profondeurs bornées, encodages, aucun chemin construit depuis le contenu du fichier (traversée de chemin, zip slip pour les sauvegardes).
- **Données et secrets** : les données utilisateur sont chiffrées par le mot de passe. Pas de mot de passe, de clé ni de donnée de compte dans les logs (`<data.path>/logs/log.txt`), les messages d'erreur ou les exceptions affichées ; pas de secret en dur. Les clés de `ssl/` et de `LicenseGenerator` sont compromises (publiques) : ne jamais les réutiliser.
- **Cryptographie** : algorithmes, modes, dérivation de clé, aléa (`SecureRandom`) ; rien d'inventé.
- **Réseau** : un nouvel appel sortant doit passer par `Application.isServerEnabled()` ; TLS vérifié (aucun `TrustManager` permissif) ; URL construites depuis une entrée utilisateur validées (SSRF). Synchro Budgea : jetons non journalisés.
- **Injection** : SQL paramétré uniquement (`bv_server`, couche `sqlstreams`) ; pas de commande système construite depuis une entrée ; pas de désérialisation d'objets Java non fiables.
- **Instance unique** : l'écoute sur 127.0.0.1 (ports 5454, 3474, 14457, 9381) ne doit pas accepter plus qu'un transfert de fichier à ouvrir.
- **Contrôle d'accès côté serveur** (`bv_server`, si touché) : authentification et autorisation sur chaque point d'entrée protégé.
- **Dépendances** : une dépendance ajoutée ou montée de version (`pom.xml`) est justifiée, de source connue.

Si aucun point n'est touché, l'écrire plutôt que d'en inventer.

## 5. Discipline (éviter le bruit)

Écarter les faux positifs probables : problèmes existants, ce qu'un compilateur, un linter ou le build attrape déjà (types, imports, alertes `javac` déjà affichées), pinaillages qu'un ingénieur chevronné ne soulèverait pas, changements voulus liés au chantier plus large. Ne remonter que ce qu'on peut justifier.

## 6. Sortie

Un seul rapport markdown, groupé par axe (**A. Qualité**, **B. Performance**, **C. Sécurité OWASP**), chaque constat avec sa sévérité et une citation `module/fichier:ligne` :

- **BLOQUANT** : à corriger avant fusion.
- **IMPORTANT** : à corriger, crée de la dette sinon.
- **SUGGESTION** : agréable, non bloquant.
- **OK** : courte note sur ce qui paraît solide.

Terminer par un verdict d'une ligne par axe (ex. « Sécurité : OK, aucun point OWASP touché »).
