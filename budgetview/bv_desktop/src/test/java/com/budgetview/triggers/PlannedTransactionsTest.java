package com.budgetview.triggers;

import com.budgetview.model.Account;
import com.budgetview.model.Series;
import com.budgetview.model.SeriesBudget;
import com.budgetview.shared.model.AccountType;
import org.globsframework.model.Glob;
import org.globsframework.model.Key;

import static org.globsframework.model.FieldValue.value;

/**
 * Opérations prévues ({@link PlannedTransactionCreationTrigger}, profil des dépenses de {@link SeriesShapeTrigger}),
 * avec tous les triggers de l'application et les réglages d'un utilisateur (opérations multiples, 10 périodes par mois,
 * profil appris sur 3 mois). Tests de caractérisation (lot F2b, docs/tests-unitaires.md) : ils figent le comportement
 * constaté, défauts compris. Aujourd'hui : 15 avril 2024.
 */
public class PlannedTransactionsTest extends AllTriggersTestCase {

  public void testWithoutHistoryTheRemainderIsPlannedOnTheFifteenth() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob courses = createEnvelope("Courses", -300);
    categorize(createTransaction(account, 202404, 10, -100, "CARREFOUR"), courses);

    // Profil par défaut (5e période sur 10, le 15) ; les mois passés n'ont plus d'opération prévue
    checkPlanned(courses, 202406,
                 "202404/15 Courant -200.0",
                 "202405/15 Courant -300.0",
                 "202406/15 Courant -300.0");
  }

  public void testBeforeAnyOperationPastMonthsArePlannedToo() throws Exception {
    createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob courses = createEnvelope("Courses", -300);

    // Sans aucune opération, le dernier mois d'opérations vaut 0 : rien n'est « passé »
    checkPlanned(courses, 202403,
                 "202401/15 Courant -300.0",
                 "202402/15 Courant -300.0",
                 "202403/15 Courant -300.0");
  }

  public void testShapeIsLearnedFromPreviousMonths() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob courses = createEnvelope("Courses", -300);
    categorize(createTransaction(account, 202403, 5, -150, "LECLERC"), courses);
    categorize(createTransaction(account, 202403, 20, -150, "LECLERC"), courses);
    categorize(createTransaction(account, 202404, 10, -100, "CARREFOUR"), courses);

    // Deux courses par mois, au milieu de leur période (le 4 et le 19). En avril, la première, déjà passée, est
    // ramenée au jour de la dernière opération et absorbe ce qui a été dépensé.
    checkPlanned(courses, 202405,
                 "202404/10 Courant -50.0",
                 "202404/19 Courant -150.0",
                 "202405/4 Courant -150.0",
                 "202405/19 Courant -150.0");
  }

  public void testOverrunRemovesThePlannedOperationsOfTheMonth() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob courses = createEnvelope("Courses", -300);
    categorize(createTransaction(account, 202403, 5, -150, "LECLERC"), courses);
    categorize(createTransaction(account, 202403, 20, -150, "LECLERC"), courses);
    categorize(createTransaction(account, 202404, 10, -100, "CARREFOUR"), courses);
    categorize(createTransaction(account, 202404, 12, -250, "AUCHAN"), courses);

    // Plus rien en avril. Dépensé à plus de 90 %, le mois en cours entre dans le profil : mars (50 % le 4, 50 % le 19)
    // et avril (100 % autour du 12) en moyenne.
    checkPlanned(courses, 202405,
                 "202405/4 Courant -75.0",
                 "202405/12 Courant -150.0",
                 "202405/19 Courant -75.0");
  }

  public void testWithoutHistoryTheAmountIsSplitEquallyBetweenMainAccounts() throws Exception {
    Glob first = createAccount("Courant 1", AccountType.MAIN, 1000., null);
    createAccount("Courant 2", AccountType.MAIN, 1000., null);
    createAccount("Livret", AccountType.SAVINGS, 1000., null);
    Glob courses = createEnvelope("Courses", -300);
    createTransaction(first, 202404, 10, -1, "AUTRE");

    checkPlanned(courses, 202404,
                 "202404/15 Courant 1 -150.0",
                 "202404/15 Courant 2 -150.0");
  }

  public void testSplitFollowsWhereTheMoneyWasSpent() throws Exception {
    Glob first = createAccount("Courant 1", AccountType.MAIN, 1000., null);
    Glob second = createAccount("Courant 2", AccountType.MAIN, 1000., null);
    Glob courses = createEnvelope("Courses", -300);
    createTransaction(first, 202404, 10, -1, "AUTRE");
    categorize(createTransaction(second, 202403, 8, -200, "LECLERC"), courses);

    checkPlanned(courses, 202405,
                 "202404/10 Courant 2 -300.0",
                 "202405/8 Courant 2 -300.0");

    // Le compte 1, qui n'avait rien de prévu, dépense 280 en avril : le compte 2 garde le reste du mois.
    // Les mois suivants suivent les trois derniers mois (280 sur le compte 1, 200 sur le compte 2).
    categorize(createTransaction(first, 202404, 11, -280, "CARREFOUR"), courses);
    checkPlanned(courses, 202405,
                 "202404/11 Courant 2 -20.0",
                 "202405/8 Courant 1 -175.0",
                 "202405/8 Courant 2 -125.0");
  }

  public void testFixedDate() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob loyer = createEnvelope("Loyer", -700);
    createTransaction(account, 202404, 10, -1, "AUTRE");
    repository.update(loyer.getKey(),
                      value(Series.FORCE_SINGLE_OPERATION, true),
                      value(Series.FORCE_SINGLE_OPERATION_DAY, 3));

    // Le 3 d'avril est passé : l'opération est ramenée au jour de la dernière opération
    checkPlanned(loyer, 202405,
                 "202404/10 Courant -700.0",
                 "202405/3 Courant -700.0");
  }

  public void testInactiveMonthAndChangedAmount() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob courses = createEnvelope("Courses", -300);
    createTransaction(account, 202404, 10, -1, "AUTRE");

    repository.update(SeriesBudget.get(courses.get(Series.ID), 202405, repository).getKey(), SeriesBudget.ACTIVE, false);
    repository.update(SeriesBudget.get(courses.get(Series.ID), 202406, repository).getKey(), SeriesBudget.PLANNED_AMOUNT, -500.);

    checkPlanned(courses, 202406,
                 "202404/15 Courant -300.0",
                 "202406/15 Courant -500.0");
  }

  public void testTransferIsPlannedOnBothAccounts() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob livret = createAccount("Livret", AccountType.SAVINGS, 2000., null);
    createTransaction(account, 202404, 10, -1, "AUTRE");
    Glob transfer = get(createTransfer("Epargne", account, livret, -100));
    Glob mirror = repository.get(Key.create(Series.TYPE, transfer.get(Series.MIRROR_SERIES)));

    checkPlanned(transfer, 202405,
                 "202404/15 Courant -100.0",
                 "202405/15 Courant -100.0");
    checkPlanned(mirror, 202405,
                 "202404/15 Livret 100.0",
                 "202405/15 Livret 100.0");
    checkOperations(livret,
                    "202401/1 open account 2000.0 → 2000.0",
                    "202404/15 Epargne 100.0 → 2100.0",
                    "202405/15 Epargne 100.0 → 2200.0",
                    "202406/15 Epargne 100.0 → 2300.0",
                    "202407/15 Epargne 100.0 → 2400.0",
                    "202408/15 Epargne 100.0 → 2500.0",
                    "202409/15 Epargne 100.0 → 2600.0",
                    "202410/15 Epargne 100.0 → 2700.0",
                    "202411/15 Epargne 100.0 → 2800.0",
                    "202412/15 Epargne 100.0 → 2900.0",
                    "202501/15 Epargne 100.0 → 3000.0",
                    "202502/15 Epargne 100.0 → 3100.0",
                    "202503/15 Epargne 100.0 → 3200.0",
                    "202504/15 Epargne 100.0 → 3300.0");
  }

  public void testAccountClosedDuringTheMonthStillGetsItsShare() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob old = createAccount("Ancien", AccountType.MAIN, 1000., "2024/05/10");
    Glob courses = createEnvelope("Courses", -300);
    createTransaction(account, 202404, 10, -1, "AUTRE");

    // DÉFAUT figé, gardé (décision de Matthieu) : MultiAccountSeriesTest.testIgnoresInactiveAccounts veut qu'un compte
    // clos le 30 reçoive sa part du mois. Clos le 10 mai, le compte reçoit encore la moitié de mai, le 15. L'opération de clôture suit et
    // la reprend : le total des comptes courants, qui exclut le compte clos, ne voit que 150 de dépenses en mai.
    checkPlanned(courses, 202406,
                 "202404/15 Courant -150.0",
                 "202404/15 Ancien -150.0",
                 "202405/15 Courant -150.0",
                 "202405/15 Ancien -150.0",
                 "202406/15 Courant -300.0");
    checkOperations(old,
                    "202401/1 open account 1000.0 → 1000.0",
                    "202404/15 Courses -150.0 → 850.0",
                    // Même jour : affichée avant (identifiant plus petit), la clôture est calculée après
                    "202405/15 close account -700.0 → 0.0",
                    "202405/15 Courses -150.0 → 700.0");
  }

  public void testDeferredCardSpendingIsDeductedInItsBudgetMonth() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob card = createDeferredCard("Carte", account);
    Glob courses = createEnvelope("Courses", -300);
    createTransaction(account, 202404, 10, -1, "AUTRE");
    categorize(createTransaction(card, 202404, 8, -100, "CB"), courses);

    // Payée le 8 avril, débitée le 5 mai : la dépense compte dans le budget de mai, où elle est déduite bien que la carte
    // ne reçoive pas de part (jusqu'au 2026-11-21, mai gardait 300 de prévus : 400 de courses)
    checkPlanned(courses, 202405,
                 "202404/15 Courant -300.0",
                 "202405/15 Courant -200.0");
  }

  public void testAccountClosedAtTheEndOfTheMonthKeepsWhatRemains() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob old = createAccount("Ancien", AccountType.MAIN, 1000., "2024/04/30");
    Glob courses = createEnvelope("Courses", -300);
    categorize(createTransaction(old, 202404, 8, -100, "CB"), courses);
    createTransaction(account, 202404, 10, -1, "AUTRE");

    // Le partage suit la dépense du mois : tout le reste au compte qui ferme le 30
    checkPlanned(courses, 202404,
                 "202404/15 Ancien -200.0");
  }

  public void testSingleOperationMissingLastMonthKeepsItsDay() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob facture = createEnvelope("Facture", -60);
    createTransaction(account, 202404, 10, -1, "AUTRE");
    categorize(createTransaction(account, 202402, 22, -60, "EDF"), facture);

    // Payée le 22 février, rien en mars : le jour appris est gardé (jusqu'au 2026-11-21, retour au 15)
    checkPlanned(facture, 202405,
                 "202404/22 Courant -60.0",
                 "202405/22 Courant -60.0");

    categorize(createTransaction(account, 202403, 22, -60, "EDF"), facture);
    checkPlanned(facture, 202405,
                 "202404/22 Courant -60.0",
                 "202405/22 Courant -60.0");
  }
}
