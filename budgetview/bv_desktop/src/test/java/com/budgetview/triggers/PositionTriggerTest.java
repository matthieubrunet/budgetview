package com.budgetview.triggers;

import com.budgetview.model.Account;
import com.budgetview.model.AccountPositionError;
import com.budgetview.model.Series;
import com.budgetview.model.Transaction;
import com.budgetview.model.AccountUpdateMode;
import com.budgetview.shared.model.AccountType;
import org.globsframework.model.Glob;
import org.globsframework.model.Key;
import org.globsframework.model.utils.GlobMatchers;

import static org.globsframework.model.FieldValue.value;

/**
 * Soldes des comptes ({@link PositionTrigger}), avec tous les triggers de l'application.
 * Tests de caractérisation (lot F2a, docs/tests-unitaires.md) : ils figent le comportement constaté.
 */
public class PositionTriggerTest extends AllTriggersTestCase {

  public void testManualOperationsUpdatePositions() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    checkOperations(account, "202401/1 open account 1000.0 → 1000.0");

    createTransaction(account, 202403, 10, -100, "OP1");
    createTransaction(account, 202404, 5, -50, "OP2");
    createTransaction(account, 202404, 20, -30, "FUTURE");

    checkOperations(account,
                    "202401/1 open account 1000.0 → 1000.0",
                    "202403/10 OP1 -100.0 → 900.0",
                    "202404/5 OP2 -50.0 → 850.0",
                    "202404/20 FUTURE -30.0 → 820.0");
    // Le solde du compte s'arrête à la dernière opération passée : celle du 20 avril est à venir
    checkPosition(account, 850., 850., "2024/04/05");
    checkMainSummary(850.);
  }

  public void testMainSummaryAddsMainAccountsOnly() throws Exception {
    Glob first = createAccount("Courant 1", AccountType.MAIN, 1000., null);
    Glob second = createAccount("Courant 2", AccountType.MAIN, 500., null);
    createAccount("Livret", AccountType.SAVINGS, 2000., null);

    createTransaction(first, 202404, 5, -50, "OPA");
    createTransaction(second, 202404, 6, -20, "OPB");

    checkMainSummary(1430.);
    assertEquals("2024/04/06",
                 org.globsframework.utils.Dates.toString(
                   repository.get(Account.MAIN_SUMMARY_KEY).get(Account.POSITION_DATE)));
  }

  public void testClosedAccountIsExcludedFromMainSummary() throws Exception {
    createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob closed = createAccount("Ancien", AccountType.MAIN, 500., "2024/02/15");

    checkOperations(closed,
                    "202401/1 open account 500.0 → 500.0",
                    "202402/15 close account -500.0 → 0.0");
    checkPosition(closed, 0., 0., "2024/02/15");
    checkMainSummary(1000.);
  }

  public void testClosingOperationFollowsTheOperations() throws Exception {
    Glob account = createAccount("Ancien", AccountType.MAIN, 1000., "2024/03/31");
    createTransaction(account, 202402, 10, -100, "OP1");
    Glob op2 = createTransaction(account, 202403, 5, -50, "OP2");
    checkOperations(account,
                    "202401/1 open account 1000.0 → 1000.0",
                    "202402/10 OP1 -100.0 → 900.0",
                    "202403/5 OP2 -50.0 → 850.0",
                    "202403/31 close account -850.0 → 0.0");
    checkPosition(account, 0., 850., "2024/03/31");

    deleteTransaction(op2, true);
    checkOperations(account,
                    "202401/1 open account 1000.0 → 1000.0",
                    "202402/10 OP1 -100.0 → 900.0",
                    "202403/31 close account -900.0 → 0.0");
    checkPosition(account, 0., 900., "2024/03/31");
  }

  public void testDeletionWithoutUpdatingThePositionChangesTheOpeningAmount() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    createTransaction(account, 202403, 10, -100, "OP1");
    Glob op2 = createTransaction(account, 202404, 5, -50, "OP2");

    deleteTransaction(op2, false);

    // Le solde courant ne bouge pas : c'est le montant d'ouverture qui absorbe l'opération supprimée.
    // Le solde de l'opération d'ouverture passe à 0, au lieu de son montant comme ailleurs.
    checkOperations(account,
                    "202401/1 open account 950.0 → 0.0",
                    "202403/10 OP1 -100.0 → 850.0");
    checkPosition(account, 850., 850., "2024/04/05");
    checkMainSummary(850.);
  }

  public void testDeletionWithoutUpdatingThePositionOfAClosedAccount() throws Exception {
    Glob account = createAccount("Ancien", AccountType.MAIN, 1000., "2024/03/31");
    createTransaction(account, 202402, 10, -100, "OP1");
    Glob op2 = createTransaction(account, 202403, 5, -50, "OP2");

    deleteTransaction(op2, false);

    // DÉFAUT : le calcul part du solde courant du compte, qui vaut 0 après la clôture, au lieu du solde
    // avant clôture (850). Tout l'historique perd 850 : l'ouverture passe de 1000 à 100, et PAST_POSITION
    // garde 850, que plus aucune opération ne porte.
    checkOperations(account,
                    "202401/1 open account 100.0 → 0.0",
                    "202402/10 OP1 -100.0 → 0.0",
                    "202403/31 close account -0.0 → 0.0");
    checkPosition(account, 0., 850., "2024/03/31");
  }

  public void testDeferredCardOperationsAreDebitedOnceWithdrawn() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    repository.startChangeSet();
    Glob card = createDeferredCard("Carte", account);
    repository.completeChangeSet();

    // Arrêté le 25, débit le 5 du mois suivant : le 10 mars passe au 5 avril, le 27 mars au 5 mai.
    // Les opérations de la carte sont rattachées au compte courant.
    createTransaction(card, 202403, 10, -40, "CB1");
    createTransaction(card, 202403, 27, -60, "CB2");
    checkOperations(account,
                    "202401/1 open account 1000.0 → 1000.0",
                    "202404/5 CB1 -40.0 → 960.0",
                    "202405/5 CB2 -60.0 → 900.0");
    // Tant que le prélèvement n'est pas là, le solde du compte n'inclut pas la carte
    checkPosition(account, 1000., 1000., "2024/01/01");

    Glob withdrawal = createTransaction(account, 202404, 5, -40, "PRLV CARTE");
    Glob deferredSeries = repository.getAll(Series.TYPE, GlobMatchers.fieldEquals(Series.FROM_ACCOUNT, card.get(Account.ID)))
      .getFirst();
    repository.update(withdrawal.getKey(), Transaction.SERIES, deferredSeries.get(Series.ID));

    // Prélèvement catégorisé : la CB du mois ne compte plus, le prélèvement la remplace
    checkOperations(account,
                    "202401/1 open account 1000.0 → 1000.0",
                    "202404/5 CB1 -40.0 → 1000.0",
                    "202404/5 PRLV CARTE -40.0 → 960.0",
                    "202405/5 CB2 -60.0 → 900.0");
    checkPosition(account, 960., 960., "2024/04/05");
    // Encours de la carte : ses opérations du mois de la dernière opération
    assertEquals(-40., get(card).get(Account.POSITION_WITH_PENDING), 0.001);
    checkMainSummary(960.);
  }

  public void testDeferredCardOperationWithoutUpdatingThePosition() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob card = createDeferredCard("Carte", account);
    createTransaction(account, 202403, 10, -100, "OP1");

    // Case décochée (visible pour une carte seulement) : la CB est tenue pour déjà débitée
    createTransaction(card, 202403, 10, -40, "CB1", false);

    checkOperations(account,
                    "202401/1 open account 1040.0 → 0.0",
                    "202403/10 OP1 -100.0 → 940.0",
                    "202404/5 CB1 -40.0 → 900.0");
    checkPosition(account, 900., 900., "2024/03/10");
  }

  public void testImportedPositionIsChecked() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);

    importOperations(account, 850., new Object[][]{{202403, 10, -100., "OP1"}, {202404, 5, -50., "OP2"}});
    assertNull(repository.find(Key.create(AccountPositionError.TYPE, account.get(Account.ID))));
    checkPosition(account, 850., 850., "2024/04/05");

    importOperations(account, 800., new Object[][]{{202404, 10, -30., "OP3"}});
    Glob error = repository.get(Key.create(AccountPositionError.TYPE, account.get(Account.ID)));
    assertFalse(error.get(AccountPositionError.CLEARED));
    assertEquals(800., error.get(AccountPositionError.IMPORTED_POSITION), 0.001);
    assertEquals(820., error.get(AccountPositionError.LAST_REAL_OPERATION_POSITION), 0.001);
    // Le solde reste celui des opérations, pas celui du relevé
    checkPosition(account, 820., 820., "2024/04/10");

    // L'écart reste tant qu'un import ne tombe pas juste, et s'efface dès qu'il tombe juste
    importOperations(account, 760., new Object[][]{{202404, 12, -30., "OP4"}});
    assertFalse(repository.get(error.getKey()).get(AccountPositionError.CLEARED));
    importOperations(account, 770., new Object[][]{{202404, 13, -20., "OP5"}});
    assertTrue(repository.get(error.getKey()).get(AccountPositionError.CLEARED));

    // Limite : le contrôle n'a lieu que si le solde importé change. Le même solde importé deux fois de suite
    // n'est pas revérifié, même faux (760 calculé ici).
    importOperations(account, 770., new Object[][]{{202404, 14, -10., "OP6"}});
    assertTrue(repository.get(error.getKey()).get(AccountPositionError.CLEARED));
    checkPosition(account, 760., 760., "2024/04/14");
  }

  public void testAccountCreatedByImportStartsFromTheImportedPosition() throws Exception {
    repository.startChangeSet();
    Glob account = repository.create(Account.TYPE,
                                     value(Account.NAME, "Importé"),
                                     value(Account.ACCOUNT_TYPE, AccountType.MAIN.getId()),
                                     value(Account.UPDATE_MODE, AccountUpdateMode.AUTOMATIC.getId()),
                                     value(Account.LAST_IMPORT_POSITION, 850.));
    Glob transactionImport = createImport();
    createImportedTransaction(account, transactionImport, 202403, 10, -100., "OP1");
    createImportedTransaction(account, transactionImport, 202404, 5, -50., "OP2");
    repository.completeChangeSet();

    checkOperations(account,
                    "202401/1 open account 1000.0 → 1000.0",
                    "202403/10 OP1 -100.0 → 900.0",
                    "202404/5 OP2 -50.0 → 850.0");
    checkPosition(account, 850., 850., "2024/04/05");
    assertEquals(1000., get(account).get(Account.FIRST_POSITION), 0.001);
  }

  private void importOperations(Glob account, double importedPosition, Object[][] operations) {
    repository.startChangeSet();
    try {
      Glob transactionImport = createImport();
      for (Object[] operation : operations) {
        createImportedTransaction(account, transactionImport, (Integer)operation[0], (Integer)operation[1],
                                  (Double)operation[2], (String)operation[3]);
      }
      repository.update(account.getKey(), Account.LAST_IMPORT_POSITION, importedPosition);
    }
    finally {
      repository.completeChangeSet();
    }
  }
}
