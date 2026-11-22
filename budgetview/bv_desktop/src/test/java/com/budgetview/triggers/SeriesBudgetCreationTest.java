package com.budgetview.triggers;

import com.budgetview.desktop.series.ProfileTypeSeriesTrigger;
import com.budgetview.desktop.series.SeriesEditionDialog;
import com.budgetview.desktop.time.TimeService;
import com.budgetview.model.*;
import com.budgetview.shared.model.AccountType;
import com.budgetview.shared.model.BudgetArea;
import org.globsframework.metamodel.fields.BooleanField;
import org.globsframework.model.*;
import org.globsframework.model.repository.LocalGlobRepository;
import org.globsframework.model.repository.LocalGlobRepositoryBuilder;
import org.globsframework.model.utils.GlobMatchers;
import org.globsframework.utils.Dates;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import static org.globsframework.model.FieldValue.value;

/**
 * Création des budgets mensuels des enveloppes (lot G3a, docs/tests-unitaires-2.md) : {@link SeriesBudgetTrigger}
 * (création et changement de période ou de mois actifs, dans le dépôt local du dialogue d'enveloppe),
 * {@link MonthsToSeriesBudgetTrigger} (budgets des mois ajoutés), {@link UpdateActiveBudgetTrigger} (catégorisation
 * dans un mois désactivé), {@link IrregularSeriesBudgetCreationTrigger} (« À catégoriser ») et {@link CurrentMonthTrigger}
 * (dernier mois d'opérations, frontière entre réel et prévu). Tests de caractérisation : ils figent le comportement
 * constaté, défauts compris (signalés « DÉFAUT SOUPÇONNÉ »).
 * <p>
 * Aujourd'hui : 15 avril 2024. La création des préférences (12 mois futurs) porte les mois de janvier 2024 à avril 2025.
 * Les enveloppes sont créées et modifiées comme par {@link SeriesEditionDialog} : dépôt local avec ses triggers,
 * montant initial vide, montant tapé propagé aux mois actifs, montants restés vides mis à 0 à la validation
 * ({@code SeriesAmountEditionPanel.completeBeforeCommit}).
 */
public class SeriesBudgetCreationTest extends AllTriggersTestCase {

  // ---------------------------------------------------------------- création

  public void testCreationCoversAllMonthsWithTheTypedAmount() throws Exception {
    Glob courses = createInDialog("Courses", BudgetArea.VARIABLE, -300.);
    checkBudgets(courses, "202401-202504 -300.0");

    // Même résultat par le montant initial de la série (createEnvelope, utilisé par les autres tests de triggers)
    checkBudgets(createEnvelope("Initial", -300), "202401-202504 -300.0");
  }

  public void testCreationWithStartAndEndMonths() throws Exception {
    Glob courses = createInDialog("Courses", BudgetArea.VARIABLE, -300.,
                                  value(Series.FIRST_MONTH, 202402), value(Series.LAST_MONTH, 202404));
    checkBudgets(courses, "202402-202404 -300.0");
  }

  public void testCreationWithoutAmountLeavesThePlannedAmountEmpty() throws Exception {
    Glob courses = createInDialog("Courses", BudgetArea.VARIABLE, null);
    checkBudgets(courses, "202401-202504 null");

    nextMonth();
    checkBudgets(courses, "202401-202505 null");
  }

  public void testStartAfterTheLastMonth() throws Exception {
    Glob courses = createInDialog("Courses", BudgetArea.VARIABLE, -50., value(Series.FIRST_MONTH, 202409));
    checkBudgets(courses, "202409-202504 -50.0");

    nextMonth();
    checkBudgets(courses, "202409-202505 -50.0");
  }

  public void testEveryTwoMonths() throws Exception {
    Glob gaz = createInDialog("Gaz", BudgetArea.RECURRING, -80.);
    editInDialog(gaz, (local, series) -> local.update(series.getKey(), Series.PROFILE_TYPE, ProfileType.TWO_MONTHS.getId()));
    // Les mois désactivés gardent leur montant
    checkBudgets(gaz,
                 "202401 -80.0", "202402 -80.0 inactif", "202403 -80.0", "202404 -80.0 inactif",
                 "202405 -80.0", "202406 -80.0 inactif", "202407 -80.0", "202408 -80.0 inactif",
                 "202409 -80.0", "202410 -80.0 inactif", "202411 -80.0", "202412 -80.0 inactif",
                 "202501 -80.0", "202502 -80.0 inactif", "202503 -80.0", "202504 -80.0 inactif");

    editInDialog(gaz, (local, series) -> local.update(series.getKey(), Series.PROFILE_TYPE, ProfileType.EVERY_MONTH.getId()));
    checkBudgets(gaz, "202401-202504 -80.0");
  }

  // ---------------------------------------------------------------- mois actifs

  public void testUncheckedMonthsKeepTheirAmount() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob courses = createInDialog("Courses", BudgetArea.VARIABLE, -300.);
    categorize(createTransaction(account, 202402, 10, -40, "AUCHAN"), courses);
    createTransaction(account, 202404, 10, -1, "AUTRE");

    editInDialog(courses, (local, series) -> {
      local.update(series.getKey(), Series.PROFILE_TYPE, ProfileType.CUSTOM.getId());
      local.update(series.getKey(), Series.FEBRUARY, false);
      local.update(series.getKey(), Series.MARCH, false);
      local.update(series.getKey(), Series.MAY, false);
    });
    // Février, passé et avec une opération, reste actif ; mars, passé sans opération, est désactivé
    checkBudgets(courses,
                 "202401 -300.0",
                 "202402 -300.0 réel -40.0",
                 "202403 -300.0 inactif",
                 "202404 -300.0",
                 "202405 -300.0 inactif",
                 "202406-202501 -300.0",
                 "202502-202503 -300.0 inactif",
                 "202504 -300.0");

    editInDialog(courses, (local, series) -> {
      local.update(series.getKey(), Series.MARCH, true);
      local.update(series.getKey(), Series.MAY, true);
    });
    checkBudgets(courses,
                 "202401 -300.0",
                 "202402 -300.0 réel -40.0",
                 "202403-202501 -300.0",
                 "202502 -300.0 inactif",
                 "202503-202504 -300.0");
  }

  public void testMonthUncheckedAtCreationIsAtZeroWhenChecked() throws Exception {
    Glob courses = createInDialog("Courses", BudgetArea.VARIABLE, -30.,
                                  value(Series.PROFILE_TYPE, ProfileType.CUSTOM.getId()), value(Series.JULY, false));
    // Le montant tapé ne va qu'aux mois actifs : juillet reste vide, mis à 0 à la validation
    checkBudgets(courses, "202401-202406 -30.0", "202407 0.0 inactif", "202408-202504 -30.0");

    // Recoché, juillet prend le montant du mois actif précédent (il restait à 0 jusqu'au lot G3a, décision de Matthieu)
    setAmount(courses, 202406, -35.);
    editInDialog(courses, (local, series) -> local.update(series.getKey(), Series.JULY, true));
    checkBudgets(courses, "202401-202405 -30.0", "202406-202407 -35.0", "202408-202504 -30.0");
  }

  /** Le décalage vers un mois désactivé est refusé (ShiftTransactionAction, Series.isValidMonth) : seule la catégorisation y mène. */
  public void testCategorizingInAnInactiveMonthActivatesItAtZero() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob courses = createInDialog("Courses", BudgetArea.VARIABLE, -300.,
                                  value(Series.PROFILE_TYPE, ProfileType.CUSTOM.getId()), value(Series.MARCH, false));
    checkBudgets(courses, "202401-202402 -300.0", "202403 0.0 inactif", "202404-202502 -300.0", "202503 0.0 inactif",
                 "202504 -300.0");

    // Vue Budget de mars : 40 dépensés pour 0 prévu (SeriesEditionTest.testCategorizeOutOfThePeriod)
    categorize(createTransaction(account, 202403, 10, -40, "AUCHAN"), courses);
    checkBudgets(courses, "202401-202402 -300.0", "202403 0.0 réel -40.0", "202404-202502 -300.0", "202503 0.0 inactif",
                 "202504 -300.0");
  }

  // ---------------------------------------------------------------- période changée après coup

  public void testShorteningThenExtendingThePeriod() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob courses = createInDialog("Courses", BudgetArea.VARIABLE, -300.);
    categorize(createTransaction(account, 202404, 10, -100, "AUCHAN"), courses);
    setAmount(courses, 202406, -500.);
    checkBudgets(courses, "202401-202403 -300.0", "202404 -300.0 réel -100.0", "202405 -300.0", "202406 -500.0",
                 "202407-202504 -300.0");

    // Les budgets hors période sont supprimés
    editInDialog(courses, (local, series) -> local.update(series.getKey(), Series.LAST_MONTH, 202404));
    checkBudgets(courses, "202401-202403 -300.0", "202404 -300.0 réel -100.0");

    // Les mois rendus à l'enveloppe prennent le montant du mois actif précédent, comme au passage du mois suivant
    // (ils étaient à 0 jusqu'au lot G3a, décision de Matthieu). Celui de juin, supprimé avec son budget, est perdu.
    editInDialog(courses, (local, series) -> local.update(series.getKey(), Series.LAST_MONTH, null));
    checkBudgets(courses, "202401-202403 -300.0", "202404 -300.0 réel -100.0", "202405-202504 -300.0");

    // Date de début avancée : montant du premier mois actif qui suit (le dialogue ne propose pas de date de début
    // après le premier mois d'opérations)
    editInDialog(courses, (local, series) -> local.update(series.getKey(), Series.FIRST_MONTH, 202403));
    setAmount(courses, 202403, -250.);
    editInDialog(courses, (local, series) -> local.update(series.getKey(), Series.FIRST_MONTH, null));
    checkBudgets(courses, "202401-202403 -250.0", "202404 -300.0 réel -100.0", "202405-202504 -300.0");
  }

  public void testEndDateChangedAndRestoredInTheSameEditionKeepsTheAmounts() throws Exception {
    Glob courses = createInDialog("Courses", BudgetArea.VARIABLE, -300.);
    editInDialog(courses, (local, series) -> {
      local.update(series.getKey(), Series.LAST_MONTH, 202404);
      local.update(series.getKey(), Series.LAST_MONTH, null);
    });
    checkBudgets(courses, "202401-202504 -300.0");
  }

  // ---------------------------------------------------------------- mois ajoutés

  public void testNextMonthCopiesTheLastActiveAmount() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    Glob courses = createInDialog("Courses", BudgetArea.VARIABLE, -300.);
    setAmount(courses, 202504, -400.);
    Glob ending = createInDialog("Fin", BudgetArea.VARIABLE, -20., value(Series.LAST_MONTH, 202406));
    Glob noMay = createInDialog("SansMai", BudgetArea.VARIABLE, -30.,
                                value(Series.PROFILE_TYPE, ProfileType.CUSTOM.getId()), value(Series.MAY, false));
    Glob gaz = createInDialog("Gaz", BudgetArea.RECURRING, -80.);
    editInDialog(gaz, (local, series) -> local.update(series.getKey(), Series.PROFILE_TYPE, ProfileType.TWO_MONTHS.getId()));
    categorize(createTransaction(account, 202404, 10, -100, "AUCHAN"), courses);

    nextMonth();
    checkMonths(202401, 202505);
    checkBudgets(courses, "202401-202403 -300.0", "202404 -300.0 réel -100.0", "202405-202503 -300.0",
                 "202504-202505 -400.0");
    checkBudgets(ending, "202401-202406 -20.0");
    // Mois décoché : inactif, au montant du dernier mois actif
    checkBudgets(noMay, "202401-202404 -30.0", "202405 0.0 inactif", "202406-202504 -30.0", "202505 -30.0 inactif");
    checkBudget(gaz, 202505, "-80.0");
  }

  public void testExtraEnvelopeGetsAnEmptyActiveBudget() throws Exception {
    Glob voyage = createInDialog("Voyage", BudgetArea.EXTRAS, null,
                                 value(Series.PROFILE_TYPE, ProfileType.IRREGULAR.getId()), value(Series.IS_AUTOMATIC, false));
    setAmount(voyage, 202406, -900.);
    checkBudgets(voyage, "202401-202405 0.0", "202406 -900.0", "202407-202504 0.0");

    // Profil irrégulier : budget actif et vide, quels que soient les mois cochés
    nextMonth();
    checkBudget(voyage, 202505, "null");
  }

  public void testFutureMonthCountPreference() throws Exception {
    Glob courses = createInDialog("Courses", BudgetArea.VARIABLE, -300.);
    assertEquals(12, repository.get(UserPreferences.KEY).get(UserPreferences.FUTURE_MONTH_COUNT).intValue());

    repository.update(UserPreferences.KEY, UserPreferences.FUTURE_MONTH_COUNT, 4);
    checkMonths(202401, 202408);
    checkBudgets(courses, "202401-202408 -300.0");

    // Les mois retirés emportent leurs budgets ; rendus, ils reprennent le dernier montant, pas celui qu'ils avaient
    setAmount(courses, 202408, -500.);
    repository.update(UserPreferences.KEY, UserPreferences.FUTURE_MONTH_COUNT, 2);
    checkMonths(202401, 202406);
    checkBudgets(courses, "202401-202406 -300.0");
    repository.update(UserPreferences.KEY, UserPreferences.FUTURE_MONTH_COUNT, 4);
    checkBudgets(courses, "202401-202408 -300.0");
  }

  /** Mois antérieurs, comme les crée un import de relevés plus anciens (ImportController). */
  public void testPastMonthsTakeTheAmountOfTheFirstLaterMonth() throws Exception {
    Glob courses = createInDialog("Courses", BudgetArea.VARIABLE, -300.);
    setAmount(courses, 202401, -100.);
    Glob june = createInDialog("Juin", BudgetArea.VARIABLE, -60., value(Series.FIRST_MONTH, 202406));

    repository.startChangeSet();
    try {
      repository.create(Key.create(Month.TYPE, 202311));
      repository.create(Key.create(Month.TYPE, 202312));
    }
    finally {
      repository.completeChangeSet();
    }
    checkBudgets(courses, "202311-202401 -100.0", "202402-202504 -300.0");
    checkBudgets(june, "202406-202504 -60.0");
  }

  // ---------------------------------------------------------------- « À catégoriser »

  public void testUncategorizedBudgets() throws Exception {
    Glob uncategorized = repository.get(Series.UNCATEGORIZED_SERIES);
    // Série et mois créés ensemble (nouvel utilisateur) : MonthsToSeriesBudgetTrigger, enregistré avant
    // IrregularSeriesBudgetCreationTrigger, crée les budgets sans montant ; celui-ci n'a plus rien à faire
    checkBudgets(uncategorized, "202401-202504 null");
    nextMonth();
    checkBudgets(uncategorized, "202401-202505 null");

    // Série recréée sur des mois existants : IrregularSeriesBudgetCreationTrigger, budgets actifs à 0
    repository.startChangeSet();
    try {
      repository.delete(repository.getAll(SeriesBudget.TYPE,
                                          GlobMatchers.fieldEquals(SeriesBudget.SERIES, Series.UNCATEGORIZED_SERIES_ID)));
      repository.delete(Series.UNCATEGORIZED_SERIES);
    }
    finally {
      repository.completeChangeSet();
    }
    repository.create(Series.UNCATEGORIZED_SERIES,
                      value(Series.BUDGET_AREA, BudgetArea.UNCATEGORIZED.getId()),
                      value(Series.PROFILE_TYPE, ProfileType.IRREGULAR.getId()),
                      value(Series.IS_AUTOMATIC, false),
                      value(Series.DAY, 1),
                      value(Series.NAME, Series.getUncategorizedName()));
    checkBudgets(repository.get(Series.UNCATEGORIZED_SERIES), "202401-202505 0.0");
  }

  // ---------------------------------------------------------------- dernier mois d'opérations

  public void testLastTransactionMonth() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    // L'opération d'ouverture du compte ne compte pas
    checkLastTransaction(0, 0);

    createTransaction(account, 202403, 20, -10, "A");
    checkLastTransaction(202403, 20);

    // Une opération datée après aujourd'hui ne compte pas
    createTransaction(account, 202405, 2, -10, "FUTURE");
    checkLastTransaction(202403, 20);

    Glob april = createTransaction(account, 202404, 10, -10, "B");
    checkLastTransaction(202404, 10);

    // Seules la date bancaire et sa modification comptent
    repository.update(april.getKey(), value(Transaction.BANK_DAY, 12));
    checkLastTransaction(202404, 12);
    repository.update(april.getKey(), value(Transaction.DAY, 14), value(Transaction.POSITION_DAY, 14));
    checkLastTransaction(202404, 12);

    for (Glob transaction : repository.getAll(Transaction.TYPE, GlobMatchers.isFalse(Transaction.PLANNED))) {
      if (!Transaction.isOpenCloseAccount(transaction)) {
        deleteTransaction(transaction, true);
      }
    }
    checkLastTransaction(0, 0);
  }

  public void testNextMonthDoesNotRecomputeTheLastTransactionMonth() throws Exception {
    Glob account = createAccount("Courant", AccountType.MAIN, 1000., null);
    createTransaction(account, 202404, 10, -10, "B");
    createTransaction(account, 202405, 2, -10, "PRELEVEMENT DU 2 MAI");
    checkLastTransaction(202404, 10);

    // Au démarrage le 10 mai (MainWindow, PicsouInit), seul le mois courant change.
    // DÉFAUT SOUPÇONNÉ : l'opération du 2 mai, passée désormais, n'est pas reprise
    TimeService.setCurrentDate(Dates.parse("2024/05/10"));
    goToMonth(202405, 10);
    checkLastTransaction(202404, 10);

    // Elle l'est à la prochaine opération
    createTransaction(account, 202405, 5, -1, "C");
    checkLastTransaction(202405, 5);
  }

  // ---------------------------------------------------------------- outils

  /** Dépôt local monté comme celui de SeriesEditionDialog (types copiés, triggers, séries chargées). */
  private LocalGlobRepository openDialog() {
    LocalGlobRepository local = LocalGlobRepositoryBuilder.init(repository)
      .copy(BudgetArea.TYPE, Month.TYPE, CurrentMonth.TYPE,
            ProfileType.TYPE, Account.TYPE, SubSeries.TYPE,
            Bank.TYPE, BankEntity.TYPE, AccountUpdateMode.TYPE, DayOfMonth.TYPE)
      .get();
    SeriesEditionDialog.addSeriesCreationTriggers(local, ProfileTypeSeriesTrigger.NULL, repository);
    local.startChangeSet();
    try {
      SeriesEditionDialog.loadSeries(local, repository);
    }
    finally {
      local.completeChangeSet();
    }
    return local;
  }

  /** Bouton OK : montants vides mis à 0 (SeriesAmountEditionPanel.completeBeforeCommit), puis commit. */
  private void validate(LocalGlobRepository local, Key seriesKey) {
    if (local.contains(SeriesBudget.TYPE, GlobMatchers.and(GlobMatchers.isNotNull(SeriesBudget.PLANNED_AMOUNT),
                                                           GlobMatchers.linkedTo(seriesKey, SeriesBudget.SERIES)))) {
      local.startChangeSet();
      try {
        for (Glob budget : local.getAll(SeriesBudget.TYPE,
                                        GlobMatchers.and(GlobMatchers.isNull(SeriesBudget.PLANNED_AMOUNT),
                                                         GlobMatchers.linkedTo(seriesKey, SeriesBudget.SERIES)))) {
          local.update(budget.getKey(), SeriesBudget.PLANNED_AMOUNT, 0.00);
        }
      }
      finally {
        local.completeChangeSet();
      }
    }
    local.commitChanges(false);
  }

  /** Création comme SeriesEditionDialog.createSeries : montant initial vide, tous les mois cochés. */
  private Glob createInDialog(String name, BudgetArea area, Double amount, FieldValue... forced) {
    LocalGlobRepository local = openDialog();
    Glob series;
    local.startChangeSet();
    try {
      FieldValuesBuilder values =
        FieldValuesBuilder.init(value(Series.BUDGET_AREA, area.getId()),
                                value(Series.INITIAL_AMOUNT, null),
                                value(Series.NAME, name),
                                value(Series.DAY, 1),
                                value(Series.IS_AUTOMATIC, area.isAutomatic()),
                                value(Series.TARGET_ACCOUNT, Account.MAIN_SUMMARY_ACCOUNT_ID));
      for (BooleanField month : Series.getMonths()) {
        values.set(month, true);
      }
      values.set(forced);
      series = local.create(Series.TYPE, values.toArray());
    }
    finally {
      local.completeChangeSet();
    }
    if (amount != null) {
      // Montant tapé, case « propager » cochée d'office pour une nouvelle enveloppe (SeriesAmountEditionPanel.propagateValue)
      local.startChangeSet();
      try {
        local.update(series.getKey(), Series.IS_AUTOMATIC, false);
        for (Glob budget : local.getAll(SeriesBudget.TYPE,
                                        GlobMatchers.and(GlobMatchers.fieldEquals(SeriesBudget.SERIES, series.get(Series.ID)),
                                                         GlobMatchers.isTrue(SeriesBudget.ACTIVE)))) {
          local.update(budget.getKey(), SeriesBudget.PLANNED_AMOUNT, amount);
        }
      }
      finally {
        local.completeChangeSet();
      }
    }
    validate(local, series.getKey());
    return repository.get(series.getKey());
  }

  private void editInDialog(Glob series, BiConsumer<GlobRepository, Glob> edit) {
    LocalGlobRepository local = openDialog();
    Glob localSeries = local.get(series.getKey());
    local.startChangeSet();
    try {
      edit.accept(local, localSeries);
    }
    finally {
      local.completeChangeSet();
    }
    validate(local, series.getKey());
  }

  /** Montant d'un seul mois changé dans le dialogue (case « propager » décochée). */
  private void setAmount(Glob series, int monthId, double amount) {
    editInDialog(series, (local, localSeries) ->
      local.update(SeriesBudget.get(localSeries.get(Series.ID), monthId, local).getKey(),
                   SeriesBudget.PLANNED_AMOUNT, amount));
  }

  /** Passage au mois suivant, comme au démarrage (MainWindow) : seul le mois courant change. */
  private void nextMonth() {
    goToMonth(202405, 2);
  }

  private void goToMonth(int monthId, int day) {
    repository.update(CurrentMonth.KEY,
                      value(CurrentMonth.CURRENT_MONTH, monthId),
                      value(CurrentMonth.CURRENT_DAY, day));
  }

  private void checkMonths(int first, int last) {
    assertEquals(first + "-" + last,
                 span(repository.getAll(Month.TYPE).getSortedArray(Month.ID)));
  }

  private static String span(Integer[] months) {
    return months[0] + "-" + months[months.length - 1] + (months.length == Month.distance(months[0], months[months.length - 1]) + 1 ? "" : " (trous)");
  }

  private void checkLastTransaction(int monthId, int day) {
    Glob current = repository.get(CurrentMonth.KEY);
    assertEquals(monthId + "/" + day,
                 current.get(CurrentMonth.LAST_TRANSACTION_MONTH) + "/" + current.get(CurrentMonth.LAST_TRANSACTION_DAY));
  }

  private void checkBudget(Glob series, int monthId, String planned) {
    Glob budget = SeriesBudget.get(series.get(Series.ID), monthId, repository);
    assertNotNull(budget);
    assertTrue(budget.isTrue(SeriesBudget.ACTIVE));
    assertEquals(planned, String.valueOf(budget.get(SeriesBudget.PLANNED_AMOUNT)));
  }

  /**
   * Budgets de la série par mois, les mois consécutifs identiques regroupés : « 202401-202504 -300.0 »,
   * « 202403 0.0 inactif », « 202404 -300.0 réel -100.0 » (montant prévu, puis SeriesBudget.ACTUAL_AMOUNT).
   */
  private void checkBudgets(Glob series, String... expected) {
    List<String> lines = new ArrayList<String>();
    Integer runStart = null;
    Integer runEnd = null;
    String runText = null;
    for (Glob budget : repository.getAll(SeriesBudget.TYPE,
                                         GlobMatchers.fieldEquals(SeriesBudget.SERIES, series.get(Series.ID)))
      .sort(SeriesBudget.MONTH)) {
      int monthId = budget.get(SeriesBudget.MONTH);
      String text = String.valueOf(budget.get(SeriesBudget.PLANNED_AMOUNT))
                    + (budget.isTrue(SeriesBudget.ACTIVE) ? "" : " inactif")
                    + (budget.get(SeriesBudget.ACTUAL_AMOUNT) == null ? "" : " réel " + budget.get(SeriesBudget.ACTUAL_AMOUNT));
      if (runText != null && text.equals(runText) && monthId == Month.next(runEnd)) {
        runEnd = monthId;
        continue;
      }
      if (runText != null) {
        lines.add(range(runStart, runEnd) + " " + runText);
      }
      runStart = monthId;
      runEnd = monthId;
      runText = text;
    }
    if (runText != null) {
      lines.add(range(runStart, runEnd) + " " + runText);
    }
    assertEquals(String.join("\n", expected), String.join("\n", lines));
  }

  private static String range(int start, int end) {
    return start == end ? String.valueOf(start) : start + "-" + end;
  }
}
