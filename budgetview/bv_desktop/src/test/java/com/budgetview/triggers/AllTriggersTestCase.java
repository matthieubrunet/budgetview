package com.budgetview.triggers;

import com.budgetview.desktop.PicsouInit;
import com.budgetview.desktop.description.PicsouDescriptionService;
import com.budgetview.desktop.model.DesktopModel;
import com.budgetview.desktop.time.TimeService;
import com.budgetview.model.*;
import com.budgetview.model.initial.DefaultSeriesFactory;
import com.budgetview.shared.model.AccountType;
import com.budgetview.shared.model.BudgetArea;
import junit.framework.TestCase;
import org.globsframework.model.FieldValue;
import org.globsframework.model.Glob;
import org.globsframework.model.GlobRepository;
import org.globsframework.model.GlobRepositoryBuilder;
import org.globsframework.model.Key;
import org.globsframework.model.format.DescriptionService;
import org.globsframework.model.repository.DefaultGlobIdGenerator;
import org.globsframework.model.utils.GlobMatchers;
import org.globsframework.utils.Dates;
import org.globsframework.utils.directory.DefaultDirectory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static org.globsframework.model.FieldValue.value;

/**
 * Dépôt monté comme celui de l'application : constantes, tous les triggers de {@link PicsouInit#initTriggers},
 * données d'un nouvel utilisateur. Contrairement à {@link PicsouTriggerTestCase}, qui n'en enregistre qu'une partie,
 * les triggers s'y enchaînent comme dans l'appli (ouverture et clôture des comptes, cartes à débit différé…).
 * Aujourd'hui : 2024/04/15. Mois de janvier 2024 à avril 2025 : la création des préférences (12 mois futurs, MonthTrigger)
 * ajoute les mois qui suivent juin 2024.
 */
public abstract class AllTriggersTestCase extends TestCase {
  protected static final int TODAY_MONTH = 202404;
  protected static final int TODAY_DAY = 15;

  protected GlobRepository repository;
  protected DefaultDirectory directory;

  protected void setUp() throws Exception {
    super.setUp();
    TimeService.setCurrentDate(Dates.parse("2024/04/15"));
    repository = GlobRepositoryBuilder.init(new DefaultGlobIdGenerator())
      .add(DesktopModel.get().getConstants())
      .get();
    directory = new DefaultDirectory();
    directory.add(TimeService.class, new TimeService());
    directory.add(DescriptionService.class, new PicsouDescriptionService());
    PicsouInit.initTriggers(null, directory, repository);
    PicsouInit.createTransientDataForNewUser(repository);

    // Comme PicsouInit.createPersistentDataForNewUser
    repository.startChangeSet();
    try {
      repository.findOrCreate(User.KEY);
      repository.findOrCreate(CurrentMonth.KEY,
                              value(CurrentMonth.LAST_TRANSACTION_DAY, 0),
                              value(CurrentMonth.LAST_TRANSACTION_MONTH, 0),
                              value(CurrentMonth.CURRENT_MONTH, TODAY_MONTH),
                              value(CurrentMonth.CURRENT_DAY, TODAY_DAY));
      repository.findOrCreate(AddOns.KEY);
      repository.findOrCreate(Account.MAIN_SUMMARY_KEY,
                              value(Account.ACCOUNT_TYPE, AccountType.MAIN.getId()),
                              value(Account.IS_IMPORTED_ACCOUNT, true));
      repository.findOrCreate(Account.EXTERNAL_KEY, value(Account.IS_IMPORTED_ACCOUNT, false));
      repository.findOrCreate(Account.SAVINGS_SUMMARY_KEY, value(Account.ACCOUNT_TYPE, AccountType.SAVINGS.getId()));
      repository.findOrCreate(Account.ALL_SUMMARY_KEY, value(Account.ACCOUNT_TYPE, AccountType.MAIN.getId()));
      DefaultSeriesFactory.run(repository, directory);
      repository.findOrCreate(UserPreferences.KEY);
      for (int monthId = 202401; monthId <= 202406; monthId++) {
        repository.create(Key.create(Month.TYPE, monthId));
      }
    }
    finally {
      repository.completeChangeSet();
    }
  }

  protected void tearDown() throws Exception {
    repository = null;
    directory = null;
    super.tearDown();
  }

  /** Compte saisi à la main, avec le solde tapé dans le dialogue de création. Dates au format 2024/03/31. */
  protected Glob createAccount(String name, AccountType type, double position, String closedDate) {
    return repository.create(Account.TYPE,
                             value(Account.NAME, name),
                             value(Account.ACCOUNT_TYPE, type.getId()),
                             value(Account.UPDATE_MODE, AccountUpdateMode.MANUAL.getId()),
                             value(Account.POSITION_WITH_PENDING, position),
                             value(Account.CLOSED_DATE, closedDate == null ? null : Dates.parse(closedDate)));
  }

  /** Carte à débit différé : arrêté le 25, débit le 5 du mois suivant l'arrêté. */
  protected Glob createDeferredCard(String name, Glob targetAccount) {
    return repository.create(Account.TYPE,
                             value(Account.NAME, name),
                             value(Account.ACCOUNT_TYPE, AccountType.MAIN.getId()),
                             value(Account.UPDATE_MODE, AccountUpdateMode.MANUAL.getId()),
                             value(Account.CARD_TYPE, AccountCardType.DEFERRED.getId()),
                             value(Account.DEFERRED_DAY, 25),
                             value(Account.DEFERRED_DEBIT_DAY, 5),
                             value(Account.DEFERRED_MONTH_SHIFT, 1),
                             value(Account.DEFERRED_TARGET_ACCOUNT, targetAccount.get(Account.ID)));
  }

  /** Opération saisie à la main, comme TransactionCreationPanel (case « Mettre à jour le solde » comprise). */
  protected Glob createTransaction(Glob account, int monthId, int day, double amount, String label,
                                   boolean updateAccountPosition) {
    repository.startChangeSet();
    try {
      repository.create(AccountPositionMode.TYPE,
                        value(AccountPositionMode.UPDATE_ACCOUNT_POSITION, updateAccountPosition));
      return repository.create(Transaction.TYPE,
                               value(Transaction.ACCOUNT, account.get(Account.ID)),
                               value(Transaction.ORIGINAL_ACCOUNT, account.get(Account.ID)),
                               value(Transaction.AMOUNT, amount),
                               value(Transaction.LABEL, label),
                               value(Transaction.MONTH, monthId),
                               value(Transaction.DAY, day),
                               value(Transaction.BANK_MONTH, monthId),
                               value(Transaction.BANK_DAY, day),
                               value(Transaction.BUDGET_MONTH, monthId),
                               value(Transaction.BUDGET_DAY, day),
                               value(Transaction.POSITION_MONTH, monthId),
                               value(Transaction.POSITION_DAY, day),
                               value(Transaction.TRANSACTION_TYPE, TransactionType.MANUAL.getId()));
    }
    finally {
      repository.completeChangeSet();
    }
  }

  protected Glob createTransaction(Glob account, int monthId, int day, double amount, String label) {
    return createTransaction(account, monthId, day, amount, label, true);
  }

  /** Suppression comme DeleteTransactionDialog. */
  protected void deleteTransaction(Glob transaction, boolean updateAccountPosition) {
    repository.startChangeSet();
    try {
      repository.create(AccountPositionMode.TYPE,
                        value(AccountPositionMode.UPDATE_ACCOUNT_POSITION, updateAccountPosition));
      repository.delete(transaction.getKey());
    }
    finally {
      repository.completeChangeSet();
    }
  }

  /** Opération importée, à créer dans le change set d'un import (voir {@link #createImport}). */
  protected Glob createImportedTransaction(Glob account, Glob transactionImport,
                                           int monthId, int day, double amount, String label) {
    return repository.create(Transaction.TYPE,
                             value(Transaction.ACCOUNT, account.get(Account.ID)),
                             value(Transaction.ORIGINAL_ACCOUNT, account.get(Account.ID)),
                             value(Transaction.IMPORT, transactionImport.get(TransactionImport.ID)),
                             value(Transaction.AMOUNT, amount),
                             value(Transaction.LABEL, label),
                             value(Transaction.MONTH, monthId),
                             value(Transaction.DAY, day),
                             value(Transaction.BANK_MONTH, monthId),
                             value(Transaction.BANK_DAY, day),
                             value(Transaction.BUDGET_MONTH, monthId),
                             value(Transaction.BUDGET_DAY, day),
                             value(Transaction.POSITION_MONTH, monthId),
                             value(Transaction.POSITION_DAY, day),
                             value(Transaction.TRANSACTION_TYPE, TransactionType.PRELEVEMENT.getId()));
  }

  protected Glob createImport() {
    return repository.create(TransactionImport.TYPE, value(TransactionImport.SOURCE, "releve.ofx"));
  }

  protected Glob get(Glob glob) {
    return repository.get(glob.getKey());
  }

  /**
   * Enveloppe de dépenses sur « tous les comptes courants », comme la crée SeriesEditionDialog : les budgets mensuels
   * (SeriesBudgetTrigger, posé sur le dépôt local du dialogue) arrivent dans le même change set que la série.
   */
  protected Glob createEnvelope(String name, double monthlyAmount) {
    return createSeries(value(Series.NAME, name),
                        value(Series.BUDGET_AREA, BudgetArea.VARIABLE.getId()),
                        value(Series.INITIAL_AMOUNT, monthlyAmount),
                        value(Series.IS_AUTOMATIC, false),
                        value(Series.TARGET_ACCOUNT, Account.MAIN_SUMMARY_ACCOUNT_ID));
  }

  /** Virement mensuel d'un compte vers un autre ; la série miroir naît de SavingsUpdateSeriesMirrorTrigger. */
  protected Glob createTransfer(String name, Glob from, Glob to, double monthlyAmount) {
    return createSeries(value(Series.NAME, name),
                        value(Series.BUDGET_AREA, BudgetArea.TRANSFER.getId()),
                        value(Series.INITIAL_AMOUNT, monthlyAmount),
                        value(Series.IS_AUTOMATIC, false),
                        value(Series.FROM_ACCOUNT, from.get(Account.ID)),
                        value(Series.TO_ACCOUNT, to.get(Account.ID)),
                        value(Series.TARGET_ACCOUNT, from.get(Account.ID)));
  }

  /** Série quelconque, budgets mensuels compris (comme {@link #createEnvelope}). */
  protected Glob createSeries(FieldValue... values) {
    repository.startChangeSet();
    try {
      Glob series = repository.create(Series.TYPE, values);
      new SeriesBudgetTrigger(repository).updateSeriesBudget(series, repository);
      return series;
    }
    finally {
      repository.completeChangeSet();
    }
  }

  protected void categorize(Glob transaction, Glob series) {
    repository.update(transaction.getKey(), Transaction.SERIES, series.get(Series.ID));
  }

  /**
   * Opérations prévues de la série jusqu'au mois donné, une ligne chacune : « 202404/15 Courant -200.0 »
   * (date de solde, nom du compte, montant).
   */
  protected void checkPlanned(Glob series, int lastMonthId, String... expected) {
    List<Glob> planned =
      new ArrayList<Glob>(repository.getAll(Transaction.TYPE,
                                            GlobMatchers.and(GlobMatchers.isTrue(Transaction.PLANNED),
                                                             GlobMatchers.fieldEquals(Transaction.SERIES, series.get(Series.ID)),
                                                             GlobMatchers.fieldLessOrEqual(Transaction.POSITION_MONTH, lastMonthId))));
    planned.sort(Comparator.comparingInt(Transaction::fullPositionDate)
                   .thenComparing(transaction -> transaction.get(Transaction.ACCOUNT)));
    StringBuilder actual = new StringBuilder();
    for (Glob transaction : planned) {
      Glob account = repository.get(Key.create(Account.TYPE, transaction.get(Transaction.ACCOUNT)));
      actual.append(transaction.get(Transaction.POSITION_MONTH)).append('/')
        .append(transaction.get(Transaction.POSITION_DAY)).append(' ')
        .append(account.get(Account.NAME)).append(' ')
        .append(transaction.get(Transaction.AMOUNT)).append('\n');
    }
    assertEquals(expected.length == 0 ? "" : String.join("\n", expected) + "\n", actual.toString());
  }

  /**
   * Opérations du compte (Transaction.ACCOUNT) par date de solde, une ligne chacune :
   * « 202403/10 OP1 -100.0 → 900.0 » (montant, puis solde après l'opération).
   */
  protected void checkOperations(Glob account, String... expected) {
    List<Glob> transactions =
      new ArrayList<Glob>(repository.getAll(Transaction.TYPE,
                                            GlobMatchers.fieldEquals(Transaction.ACCOUNT, account.get(Account.ID))));
    transactions.sort(Comparator.comparingInt(Transaction::fullPositionDate)
                        .thenComparing(transaction -> transaction.get(Transaction.ID)));
    StringBuilder actual = new StringBuilder();
    for (Glob transaction : transactions) {
      actual.append(transaction.get(Transaction.POSITION_MONTH)).append('/')
        .append(transaction.get(Transaction.POSITION_DAY)).append(' ')
        .append(transaction.get(Transaction.LABEL)).append(' ')
        .append(transaction.get(Transaction.AMOUNT)).append(" → ")
        .append(transaction.get(Transaction.ACCOUNT_POSITION)).append('\n');
    }
    assertEquals(String.join("\n", expected) + "\n", actual.toString());
  }

  protected void checkPosition(Glob account, double pending, double past, String date) {
    Glob actual = get(account);
    assertEquals("pending", pending, actual.get(Account.POSITION_WITH_PENDING), 0.001);
    assertEquals("past", past, actual.get(Account.PAST_POSITION), 0.001);
    assertEquals("date", date, Dates.toString(actual.get(Account.POSITION_DATE)));
  }

  protected void checkMainSummary(double position) {
    assertEquals(position, repository.get(Account.MAIN_SUMMARY_KEY).get(Account.POSITION_WITH_PENDING), 0.001);
  }
}
