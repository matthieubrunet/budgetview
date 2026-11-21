package com.budgetview.model;

import com.budgetview.shared.model.AccountType;
import com.budgetview.shared.model.BudgetArea;
import com.budgetview.utils.PicsouTestCase;
import org.globsframework.model.Glob;

import java.util.Set;

import static org.globsframework.model.FieldValue.value;

/** Règles statiques de Series (docs/tests-unitaires.md, lot M). */
public class SeriesTest extends PicsouTestCase {

  private static final int MAIN = 10;
  private static final int OTHER_MAIN = 11;
  private static final int SAVINGS = 20;
  private int nextId = 100;

  protected void setUp() throws Exception {
    super.setUp();
    account(MAIN, AccountType.MAIN);
    account(OTHER_MAIN, AccountType.MAIN);
    account(SAVINGS, AccountType.SAVINGS);
  }

  public void testIsValidMonthWithinPeriodAndActiveMonths() throws Exception {
    Glob series = series(BudgetArea.VARIABLE, null, null, null);
    repository.update(series.getKey(), value(Series.FIRST_MONTH, 202403), value(Series.LAST_MONTH, 202406),
                      value(Series.MAY, false));
    assertFalse(Series.isValidMonth(202402, series));
    assertTrue(Series.isValidMonth(202403, series));
    assertTrue(Series.isValidMonth(202404, series));
    assertFalse(Series.isValidMonth(202405, series)); // mois désactivé
    assertTrue(Series.isValidMonth(202406, series));
    assertFalse(Series.isValidMonth(202407, series));
  }

  public void testIsValidMonthWithoutBounds() throws Exception {
    Glob series = series(BudgetArea.VARIABLE, null, null, null);
    assertTrue(Series.isValidMonth(199001, series));
    assertTrue(Series.isValidMonth(209912, series));
    repository.update(series.getKey(), Series.FIRST_MONTH, 202403);
    assertFalse(Series.isValidMonth(202402, series));
    assertTrue(Series.isValidMonth(209912, series));
  }

  public void testIsValid() throws Exception {
    assertTrue(Series.isValid(series(BudgetArea.VARIABLE, null, null, null)));
    assertTrue(Series.isValid(series(BudgetArea.TRANSFER, MAIN, SAVINGS, MAIN)));
    assertFalse(Series.isValid(series(BudgetArea.TRANSFER, MAIN, MAIN, MAIN)));
    assertFalse(Series.isValid(series(BudgetArea.TRANSFER, null, SAVINGS, SAVINGS)));
    assertFalse(Series.isValid(series(BudgetArea.TRANSFER, MAIN, null, MAIN)));
  }

  public void testIsTransferToExternal() throws Exception {
    assertTrue(Series.isTransferToExternal(series(BudgetArea.TRANSFER, MAIN, Account.EXTERNAL_ACCOUNT_ID,
                                                  Account.EXTERNAL_ACCOUNT_ID)));
    assertFalse(Series.isTransferToExternal(series(BudgetArea.TRANSFER, MAIN, SAVINGS, MAIN)));
    assertFalse(Series.isTransferToExternal(series(BudgetArea.VARIABLE, null, null, Account.EXTERNAL_ACCOUNT_ID)));
  }

  public void testShouldInvertAmounts() throws Exception {
    Glob fromIsTarget = series(BudgetArea.TRANSFER, MAIN, SAVINGS, MAIN);
    assertTrue(Series.shouldInvertAmounts(fromIsTarget, SAVINGS, repository));
    assertFalse(Series.shouldInvertAmounts(fromIsTarget, MAIN, repository));
    Glob toIsTarget = series(BudgetArea.TRANSFER, MAIN, SAVINGS, SAVINGS);
    assertTrue(Series.shouldInvertAmounts(toIsTarget, MAIN, repository));
    assertFalse(Series.shouldInvertAmounts(toIsTarget, SAVINGS, repository));
    assertFalse(Series.shouldInvertAmounts(fromIsTarget, null, repository));
    assertFalse(Series.shouldInvertAmounts(fromIsTarget, 999, repository)); // compte inconnu
    assertFalse(Series.shouldInvertAmounts(series(BudgetArea.VARIABLE, null, null, MAIN), MAIN, repository));
  }

  // Virement incomplet (en cours d'édition, que isValid refuse) : NullPointerException.
  public void testIncompleteTransfer() throws Exception {
    try {
      Series.isTransferToExternal(series(BudgetArea.TRANSFER, MAIN, SAVINGS, null));
      fail();
    }
    catch (NullPointerException e) {
      // attendu
    }
    try {
      Series.shouldInvertAmounts(series(BudgetArea.TRANSFER, null, SAVINGS, SAVINGS), MAIN, repository);
      fail();
    }
    catch (NullPointerException e) {
      // attendu
    }
  }

  public void testIsSeriesForAccounts() throws Exception {
    Glob onMain = series(BudgetArea.VARIABLE, null, null, MAIN);
    assertTrue(Series.isSeriesForAccounts(onMain, Set.of(MAIN), repository));
    assertFalse(Series.isSeriesForAccounts(onMain, Set.of(OTHER_MAIN), repository));
    Glob onAllMain = series(BudgetArea.VARIABLE, null, null, Account.MAIN_SUMMARY_ACCOUNT_ID);
    assertTrue(Series.isSeriesForAccounts(onAllMain, Set.of(OTHER_MAIN), repository));
    assertTrue(Series.isSeriesForAccounts(onAllMain, Set.of(SAVINGS, MAIN), repository));
    assertFalse(Series.isSeriesForAccounts(onAllMain, Set.of(SAVINGS), repository));
    assertFalse(Series.isSeriesForAccounts(onAllMain, Set.of(999), repository));
    assertTrue(Series.isSeriesForAccounts(onAllMain, Set.of(Account.MAIN_SUMMARY_ACCOUNT_ID), repository));
  }

  public void testIsSeriesInGroupForAccount() throws Exception {
    Glob group = repository.create(SeriesGroup.TYPE, value(SeriesGroup.ID, 1), value(SeriesGroup.NAME, "Maison"),
                                   value(SeriesGroup.BUDGET_AREA, BudgetArea.VARIABLE.getId()));
    Glob series = series(BudgetArea.VARIABLE, null, null, MAIN);
    assertFalse(Series.isSeriesInGroupForAccount(group, Set.of(MAIN), repository));
    repository.update(series.getKey(), Series.GROUP, 1);
    assertTrue(Series.isSeriesInGroupForAccount(group, Set.of(MAIN), repository));
    assertFalse(Series.isSeriesInGroupForAccount(group, Set.of(SAVINGS), repository));
  }

  private void account(int id, AccountType type) {
    repository.create(Account.TYPE, value(Account.ID, id), value(Account.NAME, "Compte " + id),
                      value(Account.ACCOUNT_TYPE, type.getId()));
  }

  private Glob series(BudgetArea area, Integer from, Integer to, Integer target) {
    return repository.create(Series.TYPE,
                             value(Series.ID, nextId++),
                             value(Series.NAME, "Série"),
                             value(Series.BUDGET_AREA, area.getId()),
                             value(Series.FROM_ACCOUNT, from),
                             value(Series.TO_ACCOUNT, to),
                             value(Series.TARGET_ACCOUNT, target));
  }
}
