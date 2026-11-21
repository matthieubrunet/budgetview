# Classes de calcul classées par branches non couvertes, d'après les CSV de JaCoCo (appelé par coverage.sh).
#
# Usage : python3 -I docs/audit/branches.py <module>.csv …
#
# Sert au chantier des tests unitaires (docs/tests-unitaires.md, lot A) : désigner où la suite laisse
# le plus de cas non essayés. L'IHM est écartée : elle relève des tests fonctionnels. Une classe compte comme IHM
# quand son source importe javax.swing ou java.awt, sauf si java.awt ne lui sert qu'à recevoir la Window parente
# d'un dialogue (OfxImporter, ImportSession). Un filtre par paquet écarterait à tort desktop.upgrade, la
# migration des données. Les classes internes sont regroupées sous leur classe de premier niveau.
# À lancer depuis la racine du dépôt : les sources sont cherchées dans <module>/src/main/java.
#
# Sortie : un résumé par paquet, puis les classes triées par branches manquées décroissantes, avec la part
# de branches et de lignes couvertes. Une classe sans branche n'apparaît pas.
import sys, csv, os, re, collections

MODULE_DIRS = {'bv_desktop': 'budgetview/bv_desktop', 'bv_shared': 'budgetview/bv_shared',
               'globs': 'globs', 'prevayler': 'prevayler'}
SWING_IMPORT = re.compile(r'^import (static )?javax\.swing\.', re.M)
AWT_IMPORT = re.compile(r'^import (static )?java\.awt\.([\w.*]+);', re.M)
AWT_DRAWING = re.compile(r'\b(Graphics2?D?|Color|Font|Dimension|Rectangle|Point|Insets|Component|Container|Image|Cursor|Toolkit)\b')


def gui_source(text):
    if SWING_IMPORT.search(text):
        return True
    awt = [m.group(2) for m in AWT_IMPORT.finditer(text)]
    if any(name not in ('*', 'Window') for name in awt):
        return True
    return '*' in awt and bool(AWT_DRAWING.search(text))

_gui = {}


def is_gui(module, package, cls):
    key = (module, package, cls)
    if key not in _gui:
        src = os.path.join(MODULE_DIRS.get(module, module), 'src/main/java', package.replace('.', '/'), cls + '.java')
        try:
            _gui[key] = gui_source(open(src, encoding='utf-8', errors='replace').read())
        except FileNotFoundError:
            _gui[key] = False
    return _gui[key]

MIN_BRANCHES = int(os.environ.get('MIN_BRANCHES', '1'))

classes = collections.OrderedDict()   # (module, paquet, classe) -> [br. manquées, br. couvertes, l. manquées, l. couvertes]
for path in sys.argv[1:]:
    module = os.path.splitext(os.path.basename(path))[0]
    for row in csv.DictReader(open(path, encoding='utf-8')):
        top = row['CLASS'].split('.')[0]
        if is_gui(module, row['PACKAGE'], top):
            continue
        c = classes.setdefault((module, row['PACKAGE'], top), [0, 0, 0, 0])
        c[0] += int(row['BRANCH_MISSED'])
        c[1] += int(row['BRANCH_COVERED'])
        c[2] += int(row['LINE_MISSED'])
        c[3] += int(row['LINE_COVERED'])


def pct(covered, total):
    return f'{100 * covered / total:5.1f} %' if total else '    -  '


packages = collections.OrderedDict()
for (module, package, _), (bm, bc, lm, lc) in classes.items():
    p = packages.setdefault((module, package), [0, 0, 0])
    p[0] += bm
    p[1] += bc
    p[2] += 1

print('Par paquet (branches manquées décroissantes)')
print(f'{"module":<12} {"paquet":<55} {"classes":>7} {"br. manq.":>9} {"couv.":>8}')
for (module, package), (bm, bc, n) in sorted(packages.items(), key=lambda kv: -kv[1][0]):
    if bm + bc == 0:
        continue
    print(f'{module:<12} {package:<55} {n:7} {bm:9} {pct(bc, bm + bc):>8}')

print()
print('Par classe (branches manquées décroissantes)')
print(f'{"br. manq.":>9} {"br. tot.":>8} {"couv. br.":>9} {"couv. l.":>8}  classe')
for (module, package, cls), (bm, bc, lm, lc) in sorted(classes.items(), key=lambda kv: (-kv[1][0], kv[0])):
    if bm + bc < MIN_BRANCHES or bm == 0:
        continue
    print(f'{bm:9} {bm + bc:8} {pct(bc, bm + bc):>9} {pct(lc, lm + lc):>8}  {module}:{package}.{cls}')
