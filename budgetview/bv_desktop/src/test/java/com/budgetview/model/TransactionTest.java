package com.budgetview.model;

import com.budgetview.utils.PicsouTestCase;
import com.budgetview.utils.TransactionComparator;
import org.globsframework.model.Glob;
import org.globsframework.model.utils.GlobMatchers;

import static org.globsframework.model.FieldValue.value;

/** Règles statiques de Transaction (docs/tests-unitaires.md, lot M). */
public class TransactionTest extends PicsouTestCase {

  private int nextId = 1;

  // anonymise donne LABEL_FOR_CATEGORISATION, la clé de la catégorisation automatique : deux opérations de même clé
  // sont proposées dans la même enveloppe.
  public void testAnonymiseRemovesWordsWithDigits() throws Exception {
    assertEquals("CB CARREFOUR", Transaction.anonymise("CB CARREFOUR 09/01"));
    assertEquals("PRLV SEPA FREE MOBILE", Transaction.anonymise("PRLV SEPA FREE MOBILE FM12345"));
    assertEquals("VIR DE M DUPONT", Transaction.anonymise("VIR DE M DUPONT REF2024X"));
    assertEquals("CB CARREFOUR", Transaction.anonymise("  CB   CARREFOUR  "));
    assertEquals("", Transaction.anonymise("1234567"));
    assertEquals("", Transaction.anonymise(""));
    assertEquals("CB", Transaction.anonymise("CB CARREFOUR\t0901")); // seul l'espace sépare : "CARREFOUR\t0901" est un mot à chiffres
  }

  public void testAnonymiseUsesNoteForChecksWithdrawalsAndDeposits() throws Exception {
    Integer check = TransactionType.CHECK.getId();
    Integer card = TransactionType.CREDIT_CARD.getId();
    assertEquals("PLOMBIER", Transaction.anonymise("PLOMBIER", "CHEQUE 1234567", check));
    assertNull(Transaction.anonymise(null, "CHEQUE 1234567", check));
    assertEquals("CB CARREFOUR", Transaction.anonymise("PLOMBIER", "CB CARREFOUR 09/01", card));
    assertEquals("RETRAIT DAB", Transaction.anonymise(null, "RETRAIT DAB 09/01", null));
    assertNull(Transaction.anonymise(null, "", card));
    assertEquals("", Transaction.anonymise(null, "1234567", card));
  }

  public void testOpenCloseAccountAndSplit() throws Exception {
    assertTrue(Transaction.isOpenCloseAccount(transaction(TransactionType.OPEN_ACCOUNT_EVENT, 202401)));
    assertTrue(Transaction.isOpenCloseAccount(transaction(TransactionType.CLOSE_ACCOUNT_EVENT, 202401)));
    assertFalse(Transaction.isOpenCloseAccount(transaction(TransactionType.CREDIT_CARD, 202401)));
    Glob noType = transaction(null, 202401);
    assertFalse(Transaction.isOpenCloseAccount(noType));

    Glob source = transaction(TransactionType.CREDIT_CARD, 202401);
    Glob part = transaction(TransactionType.CREDIT_CARD, 202401);
    assertFalse(Transaction.isSplitTransaction(source));
    repository.update(source.getKey(), Transaction.SPLIT, true);
    repository.update(part.getKey(), Transaction.SPLIT_SOURCE, source.get(Transaction.ID));
    assertTrue(Transaction.isSplitSource(source));
    assertFalse(Transaction.isSplitPart(source));
    assertTrue(Transaction.isSplitPart(part));
    assertFalse(Transaction.isSplitSource(part));
    assertTrue(Transaction.isSplitTransaction(source));
    assertTrue(Transaction.isSplitTransaction(part));
  }

  public void testGetAllSortedByPositionDate() throws Exception {
    month(202401);
    month(202402);
    Glob february = transaction(TransactionType.CREDIT_CARD, 202402);
    Glob january = transaction(TransactionType.CREDIT_CARD, 202401);
    Glob march = transaction(TransactionType.CREDIT_CARD, 202403);
    Glob[] sorted = Transaction.getAllSortedByPositionDate(repository, GlobMatchers.ALL,
                                                           TransactionComparator.ASCENDING_ACCOUNT);
    assertEquals(2, sorted.length); // mars n'est pas dans la table des mois : ignoré
    assertSame(january, sorted[0]);
    assertSame(february, sorted[1]);
  }

  private void month(int monthId) {
    repository.create(Month.TYPE, value(Month.ID, monthId));
  }

  private Glob transaction(TransactionType type, int month) {
    return repository.create(Transaction.TYPE,
                             value(Transaction.ID, nextId++),
                             value(Transaction.ACCOUNT, 1),
                             value(Transaction.AMOUNT, -10.0),
                             value(Transaction.LABEL, "A"),
                             value(Transaction.TRANSACTION_TYPE, type != null ? type.getId() : null),
                             value(Transaction.MONTH, month), value(Transaction.DAY, 1),
                             value(Transaction.BANK_MONTH, month), value(Transaction.BANK_DAY, 1),
                             value(Transaction.POSITION_MONTH, month), value(Transaction.POSITION_DAY, 1),
                             value(Transaction.BUDGET_MONTH, month), value(Transaction.BUDGET_DAY, 1),
                             value(Transaction.PLANNED, false));
  }
}
