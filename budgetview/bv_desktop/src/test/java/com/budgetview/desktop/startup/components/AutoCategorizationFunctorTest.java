package com.budgetview.desktop.startup.components;

import com.budgetview.model.*;
import com.budgetview.shared.model.AccountType;
import com.budgetview.shared.model.BudgetArea;
import com.budgetview.triggers.AllTriggersTestCase;
import org.globsframework.model.Glob;
import org.globsframework.model.Key;
import org.globsframework.model.utils.GlobMatchers;

import static org.globsframework.model.FieldValue.value;

/**
 * Catégorisation automatique d'une opération importée (docs/tests-unitaires-2.md, lot G5), comme
 * ImportController.autocategorize : l'opération reprend l'enveloppe de ses semblables, c'est-à-dire des opérations du
 * même compte au même libellé de catégorisation (DefaultTransactionAnalyzerTest).
 * <p>
 * Règle lue dans le code et figée ici : les semblables sont parcourues de la plus récente à la plus ancienne, sans
 * celles laissées à catégoriser ni celles dont l'enveloppe n'est pas valide le mois de l'opération importée. Toutes
 * celles du dernier mois et du mois précédent (au moins trois, ou toutes s'il y en a moins) doivent être dans la même
 * enveloppe, sans deux sous-enveloppes différentes (la plus récente décide entre avec et sans sous-enveloppe), sinon
 * l'opération reste à catégoriser. Quatre essais successifs, du plus strict
 * au plus large : même libellé et même signe, même libellé, même signe, toutes.
 * <p>
 * L'opération importée est créée ici dans le dépôt de référence, comme dans TransactionCreationPanel ; à l'import, elle
 * est dans le dépôt local de l'import. Sans différence : laissée à catégoriser, elle ne se sert pas de modèle.
 * Aujourd'hui : 2024/04/15 ; opérations semblables de janvier à mars, opération importée en avril.
 */
public class AutoCategorizationFunctorTest extends AllTriggersTestCase {

  private Glob account;
  private Glob otherAccount;
  private AutoCategorizationFunctor functor;

  protected void setUp() throws Exception {
    super.setUp();
    account = createAccount("Courant", AccountType.MAIN, 1000, null);
    otherAccount = createAccount("Joint", AccountType.MAIN, 1000, null);
  }

  public void testTakesTheEnvelopeOfASimilarTransaction() throws Exception {
    Glob groceries = createEnvelope("Courses", 300);
    past(account, 202401, 9, -20, "CB CARREFOUR 09/01", groceries);
    checkCategorized(imported(202404, 12, -25, "CB CARREFOUR 12/04"), "Courses");
    assertEquals(1, functor.getImportedTransactionCount());
    assertEquals(1, functor.getAutocategorizedTransactionCount());
  }

  public void testNoSimilarTransaction() throws Exception {
    Glob groceries = createEnvelope("Courses", 300);
    past(account, 202401, 9, -20, "CB CARREFOUR 09/01", groceries);
    checkToCategorize(imported(202404, 12, -25, "CB AUCHAN 12/04"));
    assertEquals(1, functor.getImportedTransactionCount());
    assertEquals(0, functor.getAutocategorizedTransactionCount());
  }

  public void testSimilarTransactionsOfAnotherAccountAreIgnored() throws Exception {
    Glob groceries = createEnvelope("Courses", 300);
    past(otherAccount, 202401, 9, -20, "CB CARREFOUR 09/01", groceries);
    checkToCategorize(imported(202404, 12, -25, "CB CARREFOUR 12/04"));
  }

  public void testSimilarTransactionsLeftUncategorizedAreSkipped() throws Exception {
    past(account, 202401, 9, -20, "CB CARREFOUR 09/01", null);
    checkToCategorize(imported(202404, 12, -25, "CB CARREFOUR 12/04"));

    Glob groceries = createEnvelope("Courses", 300);
    past(account, 202312, 9, -20, "CB CARREFOUR 09/12", groceries);
    checkCategorized(imported(202404, 13, -25, "CB CARREFOUR 13/04"), "Courses");
  }

  // --- Opérations semblables dans plusieurs enveloppes ---

  public void testThreeLatestInTheSameEnvelopeWin() throws Exception {
    Glob a = createEnvelope("A", 300);
    Glob b = createEnvelope("B", 300);
    past(account, 202312, 5, -20, "PRLV EDF", a);
    past(account, 202401, 5, -20, "PRLV EDF", b);
    past(account, 202402, 5, -20, "PRLV EDF", b);
    past(account, 202403, 5, -20, "PRLV EDF", b);
    checkCategorized(imported(202404, 5, -20, "PRLV EDF"), "B");
  }

  // Voulu (functests AutoCategorizationTest.testTakesThreeLastTransactions) : après un changement d'enveloppe, il faut
  // trois opérations rangées dans la nouvelle pour que les suivantes y aillent seules.
  public void testEnvelopeChangedRecentlyLeavesTheTransactionToCategorize() throws Exception {
    Glob a = createEnvelope("A", 300);
    Glob b = createEnvelope("B", 300);
    past(account, 202312, 5, -20, "PRLV EDF", a);
    past(account, 202401, 5, -20, "PRLV EDF", a);
    past(account, 202402, 5, -20, "PRLV EDF", b);
    past(account, 202403, 5, -20, "PRLV EDF", b);
    checkToCategorize(imported(202404, 5, -20, "PRLV EDF"));
  }

  public void testFrequentTransactionsWithAnotherEnvelopeInTheSameMonth() throws Exception {
    Glob groceries = createEnvelope("Courses", 300);
    Glob home = createEnvelope("Maison", 300);
    past(account, 202403, 2, -20, "CB CARREFOUR", groceries);
    past(account, 202403, 9, -20, "CB CARREFOUR", groceries);
    past(account, 202403, 16, -80, "CB CARREFOUR", home);
    past(account, 202403, 23, -20, "CB CARREFOUR", groceries);
    past(account, 202403, 25, -20, "CB CARREFOUR", groceries);
    past(account, 202403, 27, -20, "CB CARREFOUR", groceries);
    checkToCategorize(imported(202404, 2, -20, "CB CARREFOUR"));
  }

  public void testFrequentTransactionsWithAnotherEnvelopeTheMonthBefore() throws Exception {
    Glob groceries = createEnvelope("Courses", 300);
    Glob home = createEnvelope("Maison", 300);
    past(account, 202402, 20, -80, "CB CARREFOUR", home);
    past(account, 202403, 2, -20, "CB CARREFOUR", groceries);
    past(account, 202403, 9, -20, "CB CARREFOUR", groceries);
    past(account, 202403, 16, -20, "CB CARREFOUR", groceries);
    past(account, 202403, 23, -20, "CB CARREFOUR", groceries);
    checkToCategorize(imported(202404, 2, -20, "CB CARREFOUR"));
  }

  public void testFrequentTransactionsWithAnotherEnvelopeTwoMonthsBefore() throws Exception {
    Glob groceries = createEnvelope("Courses", 300);
    Glob home = createEnvelope("Maison", 300);
    past(account, 202401, 20, -80, "CB CARREFOUR", home);
    past(account, 202403, 2, -20, "CB CARREFOUR", groceries);
    past(account, 202403, 9, -20, "CB CARREFOUR", groceries);
    past(account, 202403, 16, -20, "CB CARREFOUR", groceries);
    checkCategorized(imported(202404, 2, -20, "CB CARREFOUR"), "Courses");
  }

  // L'ordre est celui des dates, pas celui des imports : une opération plus ancienne que ses semblables suit les plus
  // récentes, même postérieures.
  public void testOlderTransactionImportedLaterFollowsTheLatestOnes() throws Exception {
    Glob a = createEnvelope("A", 300);
    Glob b = createEnvelope("B", 300);
    past(account, 202402, 5, -20, "PRLV EDF", a);
    past(account, 202405, 5, -20, "PRLV EDF", b);
    checkToCategorize(imported(202403, 5, -20, "PRLV EDF"));
  }

  // Functests AutoCategorizationTest.testAutoCategorisationOnSameLabelWithNumber : le libellé complet départage.
  public void testSameFullLabelIsPreferred() throws Exception {
    Glob a = createEnvelope("A", 300);
    Glob b = createEnvelope("B", 300);
    past(account, 202402, 2, -15, "MENU K 1", a);
    past(account, 202403, 2, -20, "MENU K", b);
    checkCategorized(imported(202404, 2, -20, "MENU K 1"), "A");
    checkCategorized(imported(202404, 3, -20, "MENU K"), "B");
    checkToCategorize(imported(202404, 4, -20, "MENU K 2"));
  }

  // --- Montants de signe opposé ---

  public void testRefundGoesToTheEnvelopeOfThePurchases() throws Exception {
    Glob sport = createEnvelope("Sport", 100);
    past(account, 202403, 2, -60, "CB DECATHLON 02/03", sport);
    checkCategorized(imported(202404, 2, 60, "CB DECATHLON 02/04"), "Sport");
  }

  public void testSameSignIsPreferred() throws Exception {
    Glob gifts = createEnvelope("Cadeaux", 100);
    Glob refunds = createIncome("Remboursements");
    past(account, 202402, 2, 15, "VIR SEPA JEAN 02/02", refunds);
    past(account, 202403, 2, -20, "VIR SEPA JEAN 02/03", gifts);
    checkCategorized(imported(202404, 2, 20, "VIR SEPA JEAN 02/04"), "Remboursements");
    checkCategorized(imported(202404, 3, -20, "VIR SEPA JEAN 03/04"), "Cadeaux");
  }

  // Limite : le libellé complet passe avant le signe. Un crédit au libellé exactement égal à celui d'un débit suit le
  // débit, même si un crédit semblable (libellé de catégorisation égal) est rangé ailleurs.
  public void testSameFullLabelWinsOverSameSign() throws Exception {
    Glob groceries = createEnvelope("Courses", 300);
    Glob refunds = createIncome("Remboursements");
    past(account, 202402, 2, 15, "PAYPAL EUROPE 1234", refunds);
    past(account, 202403, 2, -20, "PAYPAL EUROPE", groceries);
    checkCategorized(imported(202404, 2, 20, "PAYPAL EUROPE"), "Courses");
  }

  // --- Sous-enveloppes ---

  public void testTakesTheSubEnvelope() throws Exception {
    Glob restaurant = createEnvelope("Restau", 300);
    Glob japanese = createSubEnvelope(restaurant, "Jap");
    past(account, 202403, 2, -20, "CB SUSHI SHOP", restaurant, japanese);
    checkCategorized(imported(202404, 2, -20, "CB SUSHI SHOP"), "Restau / Jap");
  }

  // Functests AutoCategorizationTest.testNoAutoCategorizationIfAmbiguityOnSubSeries.
  public void testTwoSubEnvelopesLeaveTheTransactionToCategorize() throws Exception {
    Glob restaurant = createEnvelope("Restau", 300);
    Glob japanese = createSubEnvelope(restaurant, "Jap");
    Glob greek = createSubEnvelope(restaurant, "Grec");
    past(account, 202402, 2, -20, "CB SUSHI SHOP", restaurant, japanese);
    past(account, 202403, 2, -20, "CB SUSHI SHOP", restaurant, greek);
    checkToCategorize(imported(202404, 2, -20, "CB SUSHI SHOP"));
  }

  // Décision de Matthieu (2026-11-22) : entre une opération avec sous-enveloppe et une sans, la plus récente décide,
  // dans les deux sens. Avant, sous-enveloppe sur la plus récente et aucune avant : à catégoriser ; aucune sur la plus
  // récente et une avant : la sous-enveloppe abandonnée était reprise.
  public void testSubEnvelopeOnTheLatestAndNoneBeforeFollowsTheLatest() throws Exception {
    Glob restaurant = createEnvelope("Restau", 300);
    Glob japanese = createSubEnvelope(restaurant, "Jap");
    past(account, 202402, 2, -20, "CB SUSHI SHOP", restaurant);
    past(account, 202403, 2, -20, "CB SUSHI SHOP", restaurant, japanese);
    checkCategorized(imported(202404, 2, -20, "CB SUSHI SHOP"), "Restau / Jap");
  }

  public void testNoSubEnvelopeOnTheLatestFollowsTheLatest() throws Exception {
    Glob restaurant = createEnvelope("Restau", 300);
    Glob japanese = createSubEnvelope(restaurant, "Jap");
    past(account, 202402, 2, -20, "CB SUSHI SHOP", restaurant, japanese);
    past(account, 202403, 2, -20, "CB SUSHI SHOP", restaurant);
    checkCategorized(imported(202404, 2, -20, "CB SUSHI SHOP"), "Restau");
  }

  // Deux sous-enveloppes différentes restent une ambiguïté, même séparées par une opération sans sous-enveloppe.
  public void testTwoSubEnvelopesAroundOneWithoutAreAmbiguous() throws Exception {
    Glob restaurant = createEnvelope("Restau", 300);
    Glob japanese = createSubEnvelope(restaurant, "Jap");
    Glob greek = createSubEnvelope(restaurant, "Grec");
    past(account, 202402, 2, -20, "CB SUSHI SHOP", restaurant, japanese);
    past(account, 202403, 2, -20, "CB SUSHI SHOP", restaurant);
    past(account, 202403, 9, -20, "CB SUSHI SHOP", restaurant, greek);
    checkToCategorize(imported(202404, 2, -20, "CB SUSHI SHOP"));
  }

  // --- Enveloppe hors période, désactivée ou supprimée ---

  public void testEnvelopeEndedBeforeTheMonth() throws Exception {
    Glob groceries = createEnvelope("Courses", 300);
    past(account, 202402, 9, -20, "CB CARREFOUR", groceries);
    repository.update(groceries.getKey(), Series.LAST_MONTH, 202403);
    checkToCategorize(imported(202404, 12, -25, "CB CARREFOUR"));
  }

  // Functests AutoCategorizationTest.testNoAutomaticCategorisationIfSeriesIsDisabled.
  public void testEnvelopeEndedFallsBackOnAnOlderEnvelope() throws Exception {
    Glob old = createEnvelope("Ancienne", 300);
    Glob groceries = createEnvelope("Courses", 300);
    past(account, 202401, 9, -20, "CB CARREFOUR", old);
    past(account, 202402, 9, -20, "CB CARREFOUR", groceries);
    repository.update(groceries.getKey(), Series.LAST_MONTH, 202403);
    checkCategorized(imported(202404, 12, -25, "CB CARREFOUR"), "Ancienne");
  }

  public void testEnvelopeStartingAfterTheMonth() throws Exception {
    Glob groceries = createEnvelope("Courses", 300);
    past(account, 202402, 9, -20, "CB CARREFOUR", groceries);
    repository.update(groceries.getKey(), Series.FIRST_MONTH, 202402);
    checkToCategorize(imported(202401, 12, -25, "CB CARREFOUR"));
  }

  public void testEnvelopeNotActiveThatMonthOfTheYear() throws Exception {
    Glob groceries = createEnvelope("Courses", 300);
    past(account, 202402, 9, -20, "CB CARREFOUR", groceries);
    repository.update(groceries.getKey(), Series.APRIL, false);
    checkToCategorize(imported(202404, 12, -25, "CB CARREFOUR"));
  }

  // Limite : Series.ACTIVE (élément de projet désactivé, ProjectItemToSeriesTrigger) n'est pas lu. Hors usage de
  // Matthieu (aucun projet, lot G0).
  public void testInactiveProjectEnvelopeIsStillUsed() throws Exception {
    Glob groceries = createEnvelope("Courses", 300);
    past(account, 202402, 9, -20, "CB CARREFOUR", groceries);
    repository.update(groceries.getKey(), Series.ACTIVE, false);
    checkCategorized(imported(202404, 12, -25, "CB CARREFOUR"), "Courses");
  }

  public void testDeletedEnvelope() throws Exception {
    Glob groceries = createEnvelope("Courses", 300);
    Glob transaction = past(account, 202402, 9, -20, "CB CARREFOUR", groceries);
    repository.startChangeSet();
    try {
      // Comme DeleteSeriesAction quand l'utilisateur laisse les opérations à catégoriser
      repository.update(transaction.getKey(), Transaction.SERIES, Series.UNCATEGORIZED_SERIES_ID);
      repository.delete(groceries.getKey());
    }
    finally {
      repository.completeChangeSet();
    }
    checkToCategorize(imported(202404, 12, -25, "CB CARREFOUR"));
  }

  // --- Types écartés, libellés vides ---

  public void testChecksWithdrawalsAndDepositsAreNotCategorized() throws Exception {
    Glob groceries = createEnvelope("Courses", 300);
    past(account, 202402, 9, -20, "CHEQUE 1234", groceries);
    checkToCategorize(imported(account, 202404, 12, -25, "CHEQUE 1235", TransactionType.CHECK));
    checkToCategorize(imported(account, 202404, 14, -25, "CHEQUE 1237", TransactionType.WITHDRAWAL));
    checkToCategorize(imported(account, 202404, 15, 25, "CHEQUE 1238", TransactionType.DEPOSIT));
  }

  // Limite : seul le type écarte un chèque. Un chèque que ni le type OFX (CHECK) ni une règle de la banque ne
  // reconnaît est un prélèvement de libellé de catégorisation « CHEQUE », et prend l'enveloppe des derniers chèques
  // (voir DefaultTransactionAnalyzerTest.testOfxChecksAndWithdrawalsAreRecognizedWhenNoBankRuleApplies).
  public void testCheckNotRecognizedAsSuchTakesTheEnvelopeOfThePreviousChecks() throws Exception {
    Glob doctor = createEnvelope("Santé", 100);
    past(account, 202402, 9, -20, "CHEQUE 1234", doctor);
    past(account, 202403, 9, -20, "CHEQUE 1235", doctor);
    checkCategorized(imported(account, 202404, 13, -150, "CHEQUE 1236", TransactionType.PRELEVEMENT), "Santé");
  }

  // Limite : les libellés dont chaque mot contient un chiffre partagent le libellé de catégorisation vide.
  public void testLabelsWithDigitsOnlyAreSimilar() throws Exception {
    Glob groceries = createEnvelope("Courses", 300);
    past(account, 202402, 9, -20, "2_AUCHAN", groceries);
    checkCategorized(imported(202404, 12, -25, "7ELEVEN"), "Courses");
  }

  /**
   * Limite figée (décision de Matthieu du 2026-11-22, cas rare) : une opération importée sans aucun libellé (ni NAME
   * ni MEMO dans le fichier : libellé vide, libellé de catégorisation absent) retrouve toutes les opérations sans libellé de catégorisation, dont les
   * opérations prévues et les parts de ventilation (SplitTransactionDialog ne le remplit pas). Ici, elle prend
   * l'enveloppe des opérations prévues du compte. ValidTransactionFunctor.isValid teste PLANNED sur l'opération
   * importée au lieu de l'opération semblable. Sans effet probable : avec plusieurs enveloppes prévues sur le compte,
   * elles se contredisent et l'opération reste à catégoriser.
   */
  public void testTransactionWithoutLabelTakesTheEnvelopeOfPlannedTransactions() throws Exception {
    Glob groceries = createEnvelope("Courses", 300);
    past(account, 202402, 9, -20, "CB CARREFOUR", groceries);
    assertFalse(repository.getAll(Transaction.TYPE, GlobMatchers.and(GlobMatchers.isTrue(Transaction.PLANNED),
                                                                     GlobMatchers.fieldEquals(Transaction.ACCOUNT, account.get(Account.ID))))
                  .isEmpty());
    checkCategorized(imported(account, 202404, 12, -25, "", null, TransactionType.PRELEVEMENT), "Courses");
  }

  // Les parts d'une ventilation n'ont pas de libellé de catégorisation : seule l'opération ventilée (le reste) sert de
  // modèle.
  public void testSplitTransactionGivesTheEnvelopeOfTheRemainder() throws Exception {
    Glob groceries = createEnvelope("Courses", 300);
    Glob home = createEnvelope("Maison", 300);
    Glob source = past(account, 202403, 9, -60, "CB CARREFOUR", groceries);
    Glob part = past(account, 202403, 9, -40, "CB CARREFOUR", home);
    repository.update(part.getKey(),
                      value(Transaction.LABEL_FOR_CATEGORISATION, null),
                      value(Transaction.SPLIT_SOURCE, source.get(Transaction.ID)));
    repository.update(source.getKey(), Transaction.SPLIT, true);
    checkCategorized(imported(202404, 12, -100, "CB CARREFOUR"), "Courses");
  }

  // Sans effet (l'import n'apporte une enveloppe qu'avec la synchro, coupée) : une opération déjà rangée compte parmi
  // les catégorisées automatiquement dans le message de fin d'import.
  public void testTransactionAlreadyCategorizedIsCounted() throws Exception {
    Glob groceries = createEnvelope("Courses", 300);
    Glob transaction = imported(202404, 12, -25, "CB CARREFOUR");
    categorize(transaction, groceries);
    checkCategorized(transaction, "Courses");
    assertEquals(1, functor.getAutocategorizedTransactionCount());
  }

  // --- Outils ---

  private Glob createIncome(String name) {
    return createSeries(value(Series.NAME, name),
                        value(Series.BUDGET_AREA, BudgetArea.INCOME.getId()),
                        value(Series.INITIAL_AMOUNT, 0.0),
                        value(Series.IS_AUTOMATIC, false),
                        value(Series.TARGET_ACCOUNT, Account.MAIN_SUMMARY_ACCOUNT_ID));
  }

  private Glob createSubEnvelope(Glob series, String name) {
    return repository.create(SubSeries.TYPE, value(SubSeries.SERIES, series.get(Series.ID)), value(SubSeries.NAME, name));
  }

  /** Opération déjà importée et rangée (ou laissée à catégoriser si l'enveloppe est nulle). */
  private Glob past(Glob account, int monthId, int day, double amount, String label, Glob series) {
    return past(account, monthId, day, amount, label, series, null);
  }

  private Glob past(Glob account, int monthId, int day, double amount, String label, Glob series, Glob subSeries) {
    Glob transaction = createTransaction(account, monthId, day, amount, label);
    repository.update(transaction.getKey(),
                      value(Transaction.LABEL_FOR_CATEGORISATION, Transaction.anonymise(label)),
                      value(Transaction.TRANSACTION_TYPE, TransactionType.PRELEVEMENT.getId()));
    if (series != null) {
      categorize(transaction, series);
    }
    if (subSeries != null) {
      repository.update(transaction.getKey(), Transaction.SUB_SERIES, subSeries.get(SubSeries.ID));
    }
    return get(transaction);
  }

  private Glob imported(int monthId, int day, double amount, String label) {
    return imported(account, monthId, day, amount, label, TransactionType.PRELEVEMENT);
  }

  private Glob imported(Glob account, int monthId, int day, double amount, String label, TransactionType type) {
    return imported(account, monthId, day, amount, label, Transaction.anonymise(label), type);
  }

  /** Opération du nouveau relevé, libellés calculés (DefaultTransactionAnalyzer), pas encore rangée. */
  private Glob imported(Glob account, int monthId, int day, double amount, String label, String labelForCategorization,
                        TransactionType type) {
    repository.startChangeSet();
    try {
      return repository.create(Transaction.TYPE,
                               value(Transaction.ACCOUNT, account.get(Account.ID)),
                               value(Transaction.ORIGINAL_ACCOUNT, account.get(Account.ID)),
                               value(Transaction.AMOUNT, amount),
                               value(Transaction.LABEL, label),
                               value(Transaction.ORIGINAL_LABEL, label),
                               value(Transaction.LABEL_FOR_CATEGORISATION, labelForCategorization),
                               value(Transaction.MONTH, monthId),
                               value(Transaction.DAY, day),
                               value(Transaction.BANK_MONTH, monthId),
                               value(Transaction.BANK_DAY, day),
                               value(Transaction.BUDGET_MONTH, monthId),
                               value(Transaction.BUDGET_DAY, day),
                               value(Transaction.POSITION_MONTH, monthId),
                               value(Transaction.POSITION_DAY, day),
                               value(Transaction.IMPORT_TYPE, ImportType.OFX.getId()),
                               value(Transaction.TRANSACTION_TYPE, type.getId()));
    }
    finally {
      repository.completeChangeSet();
    }
  }

  private String autocategorize(Glob transaction) throws Exception {
    functor = new AutoCategorizationFunctor(repository);
    repository.startChangeSet();
    try {
      functor.run(get(transaction), repository);
    }
    finally {
      repository.completeChangeSet();
    }
    Glob result = get(transaction);
    String series = repository.get(Key.create(Series.TYPE, result.get(Transaction.SERIES))).get(Series.NAME);
    Integer subSeriesId = result.get(Transaction.SUB_SERIES);
    return subSeriesId == null ? series :
           series + " / " + repository.get(Key.create(SubSeries.TYPE, subSeriesId)).get(SubSeries.NAME);
  }

  private void checkCategorized(Glob transaction, String expected) throws Exception {
    assertEquals(expected, autocategorize(transaction));
  }

  private void checkToCategorize(Glob transaction) throws Exception {
    assertEquals("To categorize", autocategorize(transaction));
  }
}
