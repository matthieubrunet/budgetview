package com.budgetview.model;

import com.budgetview.shared.model.AccountType;
import com.budgetview.shared.model.BudgetArea;
import com.budgetview.utils.PicsouTestCase;
import org.globsframework.model.Glob;
import org.globsframework.model.Key;

import static org.globsframework.model.FieldValue.value;

/** Règles statiques d'Account (docs/tests-unitaires.md, lot M). */
public class AccountTest extends PicsouTestCase {

  public void testAreNoneImported() throws Exception {
    Glob imported = account(10, AccountType.MAIN, true);
    Glob manual = account(11, AccountType.MAIN, false);
    Glob otherManual = account(12, AccountType.SAVINGS, false);
    assertFalse(Account.areNoneImported(null, null));
    assertTrue(Account.areNoneImported(manual, null));
    assertTrue(Account.areNoneImported(null, manual));
    assertFalse(Account.areNoneImported(imported, null));
    assertFalse(Account.areNoneImported(null, imported));
    assertTrue(Account.areNoneImported(manual, otherManual));
    assertFalse(Account.areNoneImported(manual, imported));
    assertFalse(Account.areNoneImported(imported, manual));
  }

  public void testMultiplierForInOrOutputOfTheAccount() throws Exception {
    assertEquals(1.0, Account.getMultiplierForInOrOutputOfTheAccount(transfer(10, 20, null)));
    assertEquals(-1.0, Account.getMultiplierForInOrOutputOfTheAccount(transfer(10, 20, 10)));
    assertEquals(1.0, Account.getMultiplierForInOrOutputOfTheAccount(transfer(10, 20, 20)));
    assertEquals(1.0, Account.getMultiplierForInOrOutputOfTheAccount(transfer(null, 20, 20)));
  }

  public void testUserCreatedAccounts() throws Exception {
    Glob main = account(10, AccountType.MAIN, true);
    Glob savings = account(20, AccountType.SAVINGS, false);
    Glob mainSummary = repository.get(Key.create(Account.TYPE, Account.MAIN_SUMMARY_ACCOUNT_ID));
    Glob savingsSummary = repository.get(Key.create(Account.TYPE, Account.SAVINGS_SUMMARY_ACCOUNT_ID));
    Glob allSummary = repository.get(Key.create(Account.TYPE, Account.ALL_SUMMARY_ACCOUNT_ID));
    Glob external = repository.get(Key.create(Account.TYPE, Account.EXTERNAL_ACCOUNT_ID));

    assertTrue(Account.isUserCreatedAccount(main));
    assertTrue(Account.isUserCreatedAccount(savings));
    assertFalse(Account.isUserCreatedAccount((Glob)null));
    for (Glob summary : new Glob[]{mainSummary, savingsSummary, allSummary, external}) {
      assertFalse(summary.toString(), Account.isUserCreatedAccount(summary));
      assertFalse(summary.toString(), Account.isUserCreatedAccount(summary.get(Account.ID)));
      assertFalse(summary.toString(), Account.isUserCreatedMainAccount(summary));
      assertFalse(summary.toString(), Account.isUserCreatedSavingsAccount(summary));
    }
    assertTrue(Account.isUserCreatedAccount(10));

    assertTrue(Account.isUserCreatedMainAccount(main));
    assertFalse(Account.isUserCreatedMainAccount(savings));
    assertFalse(Account.isUserCreatedMainAccount(null));
    assertTrue(Account.isUserCreatedSavingsAccount(savings));
    assertFalse(Account.isUserCreatedSavingsAccount(main));
    assertFalse(Account.isUserCreatedSavingsAccount(null));

    assertTrue(Account.isUserCreatedAccountOrAll(main));
    assertTrue(Account.isUserCreatedAccountOrAll(allSummary));
    assertFalse(Account.isUserCreatedAccountOrAll(mainSummary));
    assertFalse(Account.isUserCreatedAccountOrAll(null));
  }

  private Glob account(int id, AccountType type, boolean imported) {
    return repository.create(Account.TYPE, value(Account.ID, id), value(Account.NAME, "Compte " + id),
                             value(Account.ACCOUNT_TYPE, type.getId()), value(Account.IS_IMPORTED_ACCOUNT, imported));
  }

  private int nextSeriesId = 100;

  private Glob transfer(Integer from, Integer to, Integer target) {
    return repository.create(Series.TYPE, value(Series.ID, nextSeriesId++), value(Series.NAME, "Virement"),
                             value(Series.BUDGET_AREA, BudgetArea.TRANSFER.getId()),
                             value(Series.FROM_ACCOUNT, from), value(Series.TO_ACCOUNT, to),
                             value(Series.TARGET_ACCOUNT, target));
  }
}
