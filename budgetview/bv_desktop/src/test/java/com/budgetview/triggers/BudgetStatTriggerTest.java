package com.budgetview.triggers;

import com.budgetview.desktop.model.AccountStat;
import com.budgetview.desktop.model.BudgetStat;
import com.budgetview.model.Account;
import com.budgetview.model.Series;
import com.budgetview.model.SeriesBudget;
import com.budgetview.shared.model.AccountType;
import com.budgetview.shared.model.BudgetArea;
import org.globsframework.model.Glob;
import org.globsframework.model.Key;
import org.globsframework.model.utils.GlobMatchers;

import static org.globsframework.model.FieldValue.value;

/**
 * Totaux du budget ({@link BudgetStatTrigger}) : par mois, montants de chaque type d'enveloppe (BudgetStat, lus par la
 * vue Budget et les analyses) et soldes de chaque compte (AccountStat : début, minimum, fin, lus par la frise des mois,
 * la météo des comptes et la ligne « Comptes courants » des analyses). Tests de caractérisation (lot F2c,
 * docs/tests-unitaires.md) : ils figent le comportement constaté, défauts compris. Aujourd'hui : 15 avril 2024.
 */
public class BudgetStatTriggerTest extends AllTriggersTestCase {

  public void testEnvelopeAmounts() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob courses = createEnvelope("Courses", -300);
    categorize(createTransaction(account, 202403, 10, -250, "LECLERC"), courses);
    categorize(createTransaction(account, 202404, 10, -100, "CARREFOUR"), courses);

    // Reste à dépenser et dépassement sont négatifs pour une dépense. Le total retenu (summary) est le réel avant le mois
    // de la dernière opération, le plus grand du réel et du prévu ensuite.
    checkArea(202402, BudgetArea.VARIABLE, "observed 0.0, planned -300.0, remaining 0.0/-300.0, overrun 0.0/0.0, summary 0.0");
    checkArea(202403, BudgetArea.VARIABLE, "observed -250.0, planned -300.0, remaining 0.0/-50.0, overrun 0.0/0.0, summary -250.0");
    checkArea(202404, BudgetArea.VARIABLE, "observed -100.0, planned -300.0, remaining 0.0/-200.0, overrun 0.0/0.0, summary -300.0");
    checkArea(202405, BudgetArea.VARIABLE, "observed 0.0, planned -300.0, remaining 0.0/-300.0, overrun 0.0/0.0, summary -300.0");
    checkTotals(202403, "expense -250.0 (planned -300.0, summary -250.0), balance -250.0, uncategorized 0.0 (abs 0.0)");
    checkTotals(202404, "expense -100.0 (planned -300.0, summary -300.0), balance -300.0, uncategorized 0.0 (abs 0.0)");

    categorize(createTransaction(account, 202404, 12, -250, "AUCHAN"), courses);
    checkArea(202404, BudgetArea.VARIABLE, "observed -350.0, planned -300.0, remaining 0.0/0.0, overrun 0.0/-50.0, summary -350.0");
    checkTotals(202404, "expense -350.0 (planned -300.0, summary -350.0), balance -350.0, uncategorized 0.0 (abs 0.0)");

    repository.update(SeriesBudget.get(courses.get(Series.ID), 202405, repository).getKey(), SeriesBudget.PLANNED_AMOUNT, -500.);
    checkArea(202405, BudgetArea.VARIABLE, "observed 0.0, planned -500.0, remaining 0.0/-500.0, overrun 0.0/0.0, summary -500.0");
  }

  public void testLastTransactionMonthIsTheReference() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob courses = createEnvelope("Courses", -300);
    categorize(createTransaction(account, 202403, 10, -100, "LECLERC"), courses);

    // Rien en avril : mars, mois de la dernière opération, garde le prévu bien qu'il soit passé (comme SeriesStat.SUMMARY_AMOUNT)
    checkArea(202402, BudgetArea.VARIABLE, "observed 0.0, planned -300.0, remaining 0.0/-300.0, overrun 0.0/0.0, summary 0.0");
    checkArea(202403, BudgetArea.VARIABLE, "observed -100.0, planned -300.0, remaining 0.0/-200.0, overrun 0.0/0.0, summary -300.0");
  }

  public void testIncomeAmounts() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob salaire = createSeries(BudgetArea.INCOME, "Salaire", 2000);
    categorize(createTransaction(account, 202404, 1, 1800, "SALAIRE"), salaire);

    // Pour un revenu, reste et dépassement sont positifs
    checkArea(202404, BudgetArea.INCOME, "observed 1800.0, planned 2000.0, remaining 200.0/0.0, overrun 0.0/0.0, summary 2000.0");
    checkArea(202405, BudgetArea.INCOME, "observed 0.0, planned 2000.0, remaining 2000.0/0.0, overrun 0.0/0.0, summary 2000.0");
    checkTotals(202404, "expense 0.0 (planned 0.0, summary 0.0), balance 2000.0, uncategorized 0.0 (abs 0.0)");

    categorize(createTransaction(account, 202404, 2, 300, "PRIME"), salaire);
    checkArea(202404, BudgetArea.INCOME, "observed 2100.0, planned 2000.0, remaining 0.0/0.0, overrun 100.0/0.0, summary 2100.0");
    checkTotals(202404, "expense 0.0 (planned 0.0, summary 0.0), balance 2100.0, uncategorized 0.0 (abs 0.0)");
  }

  public void testMonthBalance() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob salaire = createSeries(BudgetArea.INCOME, "Salaire", 2000);
    Glob loyer = createSeries(BudgetArea.RECURRING, "Loyer", -700);
    Glob courses = createEnvelope("Courses", -300);
    categorize(createTransaction(account, 202404, 1, 2000, "SALAIRE"), salaire);
    categorize(createTransaction(account, 202404, 3, -700, "LOYER"), loyer);
    categorize(createTransaction(account, 202404, 10, -100, "CARREFOUR"), courses);
    createTransaction(account, 202404, 11, -40, "INCONNU");
    createTransaction(account, 202404, 12, 30, "REMBOURSEMENT");

    checkArea(202404, BudgetArea.RECURRING, "observed -700.0, planned -700.0, remaining 0.0/0.0, overrun 0.0/0.0, summary -700.0");
    // Bilan du mois : totaux retenus des revenus et dépenses (2 000 - 700 - 300), plus ce qui reste à catégoriser
    // (-40 + 30), dont la valeur absolue sert à la ligne « À catégoriser » des analyses
    checkTotals(202404, "expense -800.0 (planned -1000.0, summary -1000.0), balance 990.0, uncategorized -10.0 (abs 70.0)");
    checkTotals(202405, "expense 0.0 (planned -1000.0, summary -1000.0), balance 1000.0, uncategorized 0.0 (abs 0.0)");
    checkTotals(202401, "expense 0.0 (planned -1000.0, summary 0.0), balance 0.0, uncategorized 0.0 (abs 0.0)");
  }

  public void testUncategorizedSavingsOperationsCount() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob livret = createAccount("Livret", AccountType.SAVINGS, 2000., null);
    createTransaction(account, 202404, 10, -40, "INCONNU");
    createTransaction(livret, 202404, 11, -500, "RETRAIT");

    // À SIGNALER : l'opération du livret, non catégorisée, entre dans le bilan des comptes courants (jusqu'à sa catégorisation)
    checkTotals(202404, "expense 0.0 (planned 0.0, summary 0.0), balance -540.0, uncategorized -540.0 (abs 540.0)");
  }

  public void testTransfersCountWhenTheyCrossMainAccounts() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob second = createAccount("Courant 2", AccountType.MAIN, 1000., null);
    Glob livret = createAccount("Livret", AccountType.SAVINGS, 2000., null);
    Glob ldd = createAccount("LDD", AccountType.SAVINGS, 2000., null);
    createTransaction(account, 202404, 1, -1, "AUTRE");
    Glob epargne = get(createTransfer("Epargne", account, livret, -100));
    Glob mirror = repository.get(Key.create(Series.TYPE, epargne.get(Series.MIRROR_SERIES)));
    categorize(createTransaction(account, 202404, 5, -100, "VIR LIVRET"), epargne);
    categorize(createTransaction(livret, 202404, 5, 100, "VIR LIVRET"), mirror);

    // Le virement et sa série miroir ne comptent qu'une fois, du côté du compte courant
    checkArea(202404, BudgetArea.TRANSFER, "observed -100.0, planned -100.0, remaining 0.0/0.0, overrun 0.0/0.0, summary -100.0");
    checkTotals(202404, "expense -100.0 (planned -100.0, summary -100.0), balance -101.0, uncategorized -1.0 (abs 1.0)");

    // Du livret vers le compte courant : +50 ; entre deux livrets, ou entre deux comptes courants : rien
    createTransfer("Retrait", livret, account, -50);
    createTransfer("Livrets", livret, ldd, -30);
    createTransfer("Comptes", account, second, -20);
    checkArea(202405, BudgetArea.TRANSFER, "observed 0.0, planned -50.0, remaining 50.0/-100.0, overrun 0.0/0.0, summary -50.0");
    checkTotals(202405, "expense 0.0 (planned -50.0, summary -50.0), balance -50.0, uncategorized 0.0 (abs 0.0)");

    // À SIGNALER, sans effet (aucun lecteur) : SAVINGS_IN reçoit le montant des virements sortants (BudgetStatTrigger,
    // « values.set(BudgetStat.SAVINGS_IN, savingsOutAmounts.getAmount()) »), son prévu celui des entrants
    Glob stat = repository.get(Key.create(BudgetStat.TYPE, 202405));
    assertEquals(0.0, stat.get(BudgetStat.SAVINGS_IN));
    assertEquals(50.0, stat.get(BudgetStat.SAVINGS_IN_PLANNED));
    assertEquals(-100.0, stat.get(BudgetStat.SAVINGS_OUT_PLANNED));
    // À SIGNALER, sans effet (aucun lecteur) : EXPENSE_REMAINING et EXPENSE_OVERRUN ne gardent que la part positive (ici
    // les +50 du virement entrant), sans la négative, celle des dépenses (-100 restant sur l'épargne)
    assertEquals(50.0, stat.get(BudgetStat.EXPENSE_REMAINING));
    assertEquals(0.0, stat.get(BudgetStat.EXPENSE_OVERRUN));
  }

  public void testDeferredCard() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob card = createDeferredCard("Carte", account);
    Glob courses = createEnvelope("Courses", -300);
    createTransaction(account, 202404, 10, -1, "AUTRE");
    Glob cb = createTransaction(card, 202404, 8, -100, "CB");

    // Non catégorisée : le reste à catégoriser la compte en mai (mois du débit), sa valeur absolue en avril (mois de l'achat)
    checkTotals(202404, "expense 0.0 (planned -300.0, summary -300.0), balance -301.0, uncategorized -1.0 (abs 101.0)");
    checkTotals(202405, "expense 0.0 (planned -300.0, summary -300.0), balance -400.0, uncategorized -100.0 (abs 0.0)");

    // Catégorisée : au budget de mai, mois du débit
    categorize(cb, courses);
    checkArea(202404, BudgetArea.VARIABLE, "observed 0.0, planned -300.0, remaining 0.0/-300.0, overrun 0.0/0.0, summary -300.0");
    checkArea(202405, BudgetArea.VARIABLE, "observed -100.0, planned -300.0, remaining 0.0/-200.0, overrun 0.0/0.0, summary -300.0");

    Glob deferredSeries = repository.getAll(Series.TYPE, GlobMatchers.fieldEquals(Series.FROM_ACCOUNT, card.get(Account.ID)))
      .getFirst();
    categorize(createTransaction(account, 202405, 5, -100, "PRELEVEMENT CARTE"), deferredSeries);
    checkArea(202405, BudgetArea.OTHER, "observed -100.0, planned 0.0, remaining 0.0/0.0, overrun 0.0/-100.0, summary -100.0");
    // DÉFAUT soupçonné : le bilan exclut « Autres » (le prélèvement de la carte, déjà compté par ses opérations), mais pas
    // le total des dépenses (EXPENSE_SUMMARY, barre « Dépenses » du graphique de bilan des analyses) : -400 au lieu de -300.
    // DeferredTest.testDeferredSpecificSeriesNotShownInAnalysisView veut la série de la carte absente des analyses.
    checkTotals(202405, "expense -200.0 (planned -300.0, summary -400.0), balance -300.0, uncategorized 0.0 (abs 0.0)");

    // La carte n'a pas de solde par mois : ses opérations comptent sur le compte courant
    assertNull(repository.find(Key.create(AccountStat.ACCOUNT, card.get(Account.ID), AccountStat.MONTH, 202404)));
  }

  public void testAccountStatsOfOneAccount() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob courses = createEnvelope("Courses", -300);
    createTransaction(account, 202403, 10, -100, "OP1");
    createTransaction(account, 202404, 5, -300, "OP2");
    categorize(createTransaction(account, 202404, 10, -100, "CARREFOUR"), courses);
    createTransaction(account, 202404, 12, 50, "OP3");

    // DÉFAUT soupçonné : janvier n'a que l'opération d'ouverture. La première opération d'un compte ne fixe pas le solde de
    // fin (constructeur de MinAccountPosition) : fin à 0 au lieu de 1 000, pour le compte comme pour le total, jusqu'au
    // mois de l'opération suivante (début et fin de février à 0, début de mars à 0).
    checkAccountStat(account, 202401, "begin 0.0, min 1000.0, futureMin NaN, end 0.0, count 1, totalAtMin 1000.0");
    checkSummary(202401, "begin 0.0, min 1000.0, futureMin null, end 0.0, count 1, totalAtMin 1000.0, minAccount Courant");
    // DÉFAUT soupçonné : mois sans aucune opération sur les comptes courants : minimum du total inconnu (NaN), que la frise
    // affiche tel quel
    checkAccountStat(account, 202402, "begin 0.0, min NaN, futureMin NaN, end 0.0, count 1, totalAtMin NaN");
    checkSummary(202402, "begin 0.0, min NaN, futureMin null, end 0.0, count 1, totalAtMin NaN, minAccount Courant");
    checkAccountStat(account, 202403, "begin 0.0, min 900.0, futureMin NaN, end 900.0, count 1, totalAtMin 900.0");
    checkSummary(202403, "begin 0.0, min 900.0, futureMin null, end 900.0, count 1, totalAtMin 900.0, minAccount Courant");

    // Avril : minimum passé (500, après le 5) et à venir (350, après les 200 de courses prévus le 15). Le total retient le
    // plus bas des deux.
    checkAccountStat(account, 202404, "begin 900.0, min 500.0, futureMin 350.0, end 350.0, count 1, totalAtMin 500.0");
    checkSummary(202404, "begin 900.0, min 350.0, futureMin null, end 350.0, count 1, totalAtMin 350.0, minAccount Courant");
    checkAccountStat(account, 202405, "begin 350.0, min NaN, futureMin 50.0, end 50.0, count 1, totalAtMin NaN");
    checkSummary(202405, "begin 350.0, min 50.0, futureMin null, end 50.0, count 1, totalAtMin 50.0, minAccount Courant");
    checkAccountStat(account, 202406, "begin 50.0, min NaN, futureMin -250.0, end -250.0, count 1, totalAtMin NaN");
  }

  public void testAccountWithTheOpeningOperationOnly() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);

    checkAccountStat(account, 202401, "begin 0.0, min 1000.0, futureMin NaN, end 0.0, count 1, totalAtMin 1000.0");
    checkSummary(202401, "begin 0.0, min 1000.0, futureMin null, end 0.0, count 1, totalAtMin 1000.0, minAccount Courant");
    // Mois suivant la dernière opération : solde de fin recopié (0, voir testAccountStatsOfOneAccount)
    checkAccountStat(account, 202402, "begin 0.0, min 0.0, futureMin 0.0, end 0.0, count 1, totalAtMin 1000.0");
    checkSummary(202402, "begin 0.0, min 0.0, futureMin 0.0, end 0.0, count 1, totalAtMin 0.0");
    // DÉFAUT soupçonné : la recopie ne remplit qu'un mois (BudgetStatTrigger.computeStat, « last = current » remet last à
    // null après une recopie). Au-delà, plus de solde : la frise prend 0 et la ligne « Comptes courants » des analyses est vide.
    checkAccountStat(account, 202403, "none");
    checkSummary(202403, "none");
  }

  public void testSeveralAccounts() throws Exception {
    Glob first = createAccount("Courant 1", AccountType.MAIN, 1000., null);
    Glob second = createAccount("Courant 2", AccountType.MAIN, 200., null);
    Glob livret = createAccount("Livret", AccountType.SAVINGS, 5000., null);
    Glob old = createAccount("Ancien", AccountType.MAIN, 300., "2024/02/10");
    createTransaction(first, 202404, 3, -900, "OP1");
    createTransaction(second, 202404, 4, -100, "OP2");
    createTransaction(first, 202404, 6, 1500, "OP3");
    createTransaction(livret, 202404, 6, -50, "OP4");

    // Le total a pour minimum celui du compte le plus bas, avec le total des comptes courants à cet instant
    checkSummary(202401, "begin 0.0, min 200.0, futureMin null, end 1500.0, count 3, totalAtMin 1000.0, minAccount Courant 2");
    checkSummary(202402, "begin 1500.0, min 0.0, futureMin null, end 1200.0, count 3, totalAtMin 1200.0, minAccount Ancien");
    // Mars sans opération : minimum inconnu, et compte au minimum resté celui de février (voir testAccountStatsOfOneAccount)
    checkSummary(202403, "begin 1200.0, min NaN, futureMin null, end 1200.0, count 2, totalAtMin NaN, minAccount Ancien");
    checkSummary(202404, "begin 1200.0, min 100.0, futureMin null, end 1700.0, count 2, totalAtMin 300.0, minAccount Courant 1");
    // Début d'avril à 0 au lieu de 1 000 et 200 : seule l'ouverture précédait (voir testAccountStatsOfOneAccount)
    checkAccountStat(first, 202404, "begin 0.0, min 100.0, futureMin NaN, end 1600.0, count 2, totalAtMin 300.0");
    checkAccountStat(second, 202404, "begin 0.0, min 100.0, futureMin NaN, end 100.0, count 2, totalAtMin 200.0");

    // Compte clos en février : compté jusqu'à son mois de clôture, recopié le mois suivant (avec l'ancien nombre de comptes)
    checkAccountStat(old, 202402, "begin 0.0, min 0.0, futureMin NaN, end 0.0, count 3, totalAtMin 1200.0");
    checkAccountStat(old, 202403, "begin 0.0, min 0.0, futureMin 0.0, end 0.0, count 3, totalAtMin 1200.0");
    checkAccountStat(old, 202404, "none");

    // Après la dernière opération : un seul mois recopié (voir testAccountWithTheOpeningOperationOnly)
    checkSummary(202405, "begin 1700.0, min 1700.0, futureMin 1700.0, end 1700.0, count 2, totalAtMin 1700.0");
    checkSummary(202406, "none");

    // L'épargne a son propre total
    checkAccountStat(livret, 202404, "begin 0.0, min 4950.0, futureMin NaN, end 4950.0, count 1, totalAtMin 4950.0");
    checkStat(Account.SAVINGS_SUMMARY_ACCOUNT_ID, 202404,
              "begin 0.0, min 4950.0, futureMin null, end 4950.0, count 1, totalAtMin 4950.0, minAccount Livret");
  }

  private Glob createSeries(BudgetArea area, String name, double amount) {
    return createSeries(value(Series.NAME, name),
                        value(Series.BUDGET_AREA, area.getId()),
                        value(Series.INITIAL_AMOUNT, amount),
                        value(Series.IS_AUTOMATIC, false),
                        value(Series.TARGET_ACCOUNT, Account.MAIN_SUMMARY_ACCOUNT_ID));
  }

  /** Montants d'un type d'enveloppe : réel, prévu, reste (part positive/négative), dépassement (idem), total retenu. */
  private void checkArea(int monthId, BudgetArea area, String expected) {
    Glob stat = repository.get(Key.create(BudgetStat.TYPE, monthId));
    assertEquals(expected,
                 "observed " + stat.get(BudgetStat.getObserved(area)) +
                 ", planned " + stat.get(BudgetStat.getPlanned(area)) +
                 ", remaining " + stat.get(BudgetStat.getPositiveRemaining(area)) +
                 "/" + stat.get(BudgetStat.getNegativeRemaining(area)) +
                 ", overrun " + stat.get(BudgetStat.getPositiveOverrun(area)) +
                 "/" + stat.get(BudgetStat.getNegativeOverrun(area)) +
                 ", summary " + stat.get(BudgetStat.getSummary(area)));
  }

  /** Total des dépenses (tout sauf les revenus), bilan du mois, reste à catégoriser. */
  private void checkTotals(int monthId, String expected) {
    Glob stat = repository.get(Key.create(BudgetStat.TYPE, monthId));
    assertEquals(expected,
                 "expense " + stat.get(BudgetStat.EXPENSE) +
                 " (planned " + stat.get(BudgetStat.EXPENSE_PLANNED) +
                 ", summary " + stat.get(BudgetStat.EXPENSE_SUMMARY) +
                 "), balance " + stat.get(BudgetStat.MONTH_BALANCE) +
                 ", uncategorized " + stat.get(BudgetStat.UNCATEGORIZED) +
                 " (abs " + stat.get(BudgetStat.UNCATEGORIZED_ABS) + ")");
  }

  private void checkAccountStat(Glob account, int monthId, String expected) {
    checkStat(account.get(Account.ID), monthId, expected);
  }

  /** Total des comptes courants. */
  private void checkSummary(int monthId, String expected) {
    checkStat(Account.MAIN_SUMMARY_ACCOUNT_ID, monthId, expected);
  }

  /** Soldes du mois : début, minimum passé, minimum à venir, fin, nombre de comptes, total au minimum, compte au minimum. */
  private void checkStat(int accountId, int monthId, String expected) {
    Glob stat = repository.find(Key.create(AccountStat.ACCOUNT, accountId, AccountStat.MONTH, monthId));
    if (stat == null) {
      assertEquals(expected, "none");
      return;
    }
    String actual = "begin " + stat.get(AccountStat.BEGIN_POSITION) +
                    ", min " + stat.get(AccountStat.MIN_POSITION) +
                    ", futureMin " + stat.get(AccountStat.FUTURE_MIN_POSITION) +
                    ", end " + stat.get(AccountStat.END_POSITION) +
                    ", count " + stat.get(AccountStat.ACCOUNT_COUNT) +
                    ", totalAtMin " + stat.get(AccountStat.SUMMARY_POSITION_AT_MIN);
    Integer minAccount = stat.get(AccountStat.MIN_ACCOUNT);
    if (minAccount != null) {
      actual += ", minAccount " + repository.get(Key.create(Account.TYPE, minAccount)).get(Account.NAME);
    }
    assertEquals(expected, actual);
  }
}
