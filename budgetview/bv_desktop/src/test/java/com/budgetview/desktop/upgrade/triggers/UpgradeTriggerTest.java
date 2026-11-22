package com.budgetview.desktop.upgrade.triggers;

import com.budgetview.desktop.Application;
import com.budgetview.desktop.model.DesktopModel;
import com.budgetview.desktop.upgrade.UpgradeService;
import com.budgetview.io.importer.analyzer.TransactionAnalyzerFactory;
import com.budgetview.model.*;
import com.budgetview.shared.model.AccountType;
import com.budgetview.shared.model.BudgetArea;
import com.budgetview.triggers.AllTriggersTestCase;
import org.globsframework.metamodel.GlobType;
import org.globsframework.model.*;
import org.globsframework.model.utils.GlobBuilder;

import static org.globsframework.model.FieldValue.value;

/**
 * Mise à niveau des données à la relecture ({@link UpgradeTrigger#globsReset}). Les données d'un jar antérieur à la
 * 5.0 (155) sont refusées avant (DataVersionCheckTest) : il ne reste que les étapes communes à toute montée de jar et
 * la relecture des banques. Chaque test part de données écrites par le jar courant, les retouche comme les écrivait
 * une version plus ancienne (GlobBuilder), puis les relit comme BackupService.restore.
 */
public class UpgradeTriggerTest extends AllTriggersTestCase {

  private static final int MAIN = Account.MAIN_SUMMARY_ACCOUNT_ID;

  protected void setUp() throws Exception {
    super.setUp();
    // Comme le constructeur de PicsouInit et createPersistentDataForNewUser
    repository.findOrCreate(AppVersionInformation.KEY,
                            value(AppVersionInformation.LATEST_AVALAIBLE_JAR_VERSION, Application.JAR_VERSION),
                            value(AppVersionInformation.LATEST_BANK_CONFIG_SOFTWARE_VERSION, Application.BANK_CONFIG_VERSION),
                            value(AppVersionInformation.LATEST_AVALAIBLE_SOFTWARE_VERSION, Application.APPLICATION_VERSION));
    repository.findOrCreate(UserVersionInformation.KEY,
                            value(UserVersionInformation.CURRENT_JAR_VERSION, Application.JAR_VERSION),
                            value(UserVersionInformation.CURRENT_BANK_CONFIG_VERSION, Application.BANK_CONFIG_VERSION),
                            value(UserVersionInformation.CURRENT_SOFTWARE_VERSION, Application.APPLICATION_VERSION));
    // Banques et règles de libellés, comme PicsouInit.initBank : la relecture des banques (UpgradeService) s'en sert
    TransactionAnalyzerFactory analyzerFactory = new TransactionAnalyzerFactory(DesktopModel.get());
    analyzerFactory.load(getClass().getClassLoader(), Application.BANK_CONFIG_VERSION, repository, directory);
    directory.add(TransactionAnalyzerFactory.class, analyzerFactory);
    directory.add(UpgradeService.class, new UpgradeService(directory));
  }

  /** Données du dépôt, recopiées comme si elles étaient relues d'un dossier écrit par le jar donné. */
  private GlobList snapshot(long jarVersion) {
    GlobList data = new GlobList();
    for (Glob glob : repository.getAll(DesktopModel.getUserSpecificTypes())) {
      if (glob.getType() == UserVersionInformation.TYPE) {
        data.add(GlobBuilder.init(UserVersionInformation.TYPE, glob)
                   .set(UserVersionInformation.CURRENT_JAR_VERSION, jarVersion).get());
      }
      else {
        data.add(glob.duplicate());
      }
    }
    return data;
  }

  /** Comme BackupService.restore : remise à zéro avec UpgradeTrigger en premier. */
  private void restore(GlobList data) {
    UpgradeTrigger upgradeTrigger = new UpgradeTrigger(directory);
    try {
      repository.startChangeSet();
      repository.addTriggerAtFirst(upgradeTrigger);
      repository.reset(data, DesktopModel.getUserSpecificTypes());
    }
    finally {
      repository.completeChangeSet();
    }
    repository.removeTrigger(upgradeTrigger);
  }

  private static GlobList edit(GlobList data, Key key, FieldValue... values) {
    GlobList result = new GlobList();
    for (Glob glob : data) {
      if (glob.getKey().equals(key)) {
        GlobBuilder builder = GlobBuilder.init(glob.getType(), glob);
        for (FieldValue value : values) {
          builder.setValue(value.getField(), value.getValue());
        }
        result.add(builder.get());
      }
      else {
        result.add(glob);
      }
    }
    return result;
  }

  /** Opération telle qu'une ancienne version l'écrivait, toutes dates au même jour. */
  private static Glob oldTransaction(int id, int accountId, int monthId, int day, double amount, String label,
                                     FieldValue... extra) {
    GlobBuilder builder = GlobBuilder.init(Transaction.TYPE,
                                           value(Transaction.ID, id),
                                           value(Transaction.ACCOUNT, accountId),
                                           value(Transaction.ORIGINAL_ACCOUNT, accountId),
                                           value(Transaction.AMOUNT, amount),
                                           value(Transaction.LABEL, label),
                                           value(Transaction.ORIGINAL_LABEL, label),
                                           value(Transaction.MONTH, monthId),
                                           value(Transaction.DAY, day),
                                           value(Transaction.BANK_MONTH, monthId),
                                           value(Transaction.BANK_DAY, day),
                                           value(Transaction.BUDGET_MONTH, monthId),
                                           value(Transaction.BUDGET_DAY, day),
                                           value(Transaction.POSITION_MONTH, monthId),
                                           value(Transaction.POSITION_DAY, day),
                                           value(Transaction.TRANSACTION_TYPE, TransactionType.MANUAL.getId()));
    for (FieldValue value : extra) {
      builder.setValue(value.getField(), value.getValue());
    }
    return builder.get();
  }

  private Glob find(GlobType type, int id) {
    return repository.find(Key.create(type, id));
  }

  private void checkJarVersion(long expected) {
    assertEquals(Long.valueOf(expected),
                 repository.get(UserVersionInformation.KEY).get(UserVersionInformation.CURRENT_JAR_VERSION));
  }

  public void testDataFromTheCurrentJarAreLeftUntouched() throws Exception {
    repository.update(UserPreferences.KEY, UserPreferences.COLOR_THEME, ColorTheme.BLUE.getId());
    repository.update(AddOns.KEY, AddOns.PROJECTS, false);

    restore(snapshot(Application.JAR_VERSION));

    assertEquals(ColorTheme.BLUE.getId(), (int)repository.get(UserPreferences.KEY).get(UserPreferences.COLOR_THEME));
    // Rien n'est réaligné : c'est PicsouInit, après le chargement, qui active toutes les extensions
    assertFalse(repository.get(AddOns.KEY).isTrue(AddOns.PROJECTS));
    checkJarVersion(Application.JAR_VERSION);
  }

  public void testDataFromAnOlderJarGoThroughTheCommonSteps() throws Exception {
    Glob main = createAccount("Courant", AccountType.MAIN, 1000, null);
    repository.update(UserPreferences.KEY, UserPreferences.COLOR_THEME, ColorTheme.BLUE.getId());
    repository.update(AddOns.KEY, AddOns.PROJECTS, false);
    GlobList data = snapshot(155);
    data.add(oldTransaction(900, main.get(Account.ID), 202403, 12, 0, "VIDE", value(Transaction.CREATED_BY_SERIES, true)));
    data.add(oldTransaction(901, main.get(Account.ID), 202403, 13, -20, "MIROIR", value(Transaction.CREATED_BY_SERIES, true)));

    restore(data);

    assertNull(find(Transaction.TYPE, 900)); // opération créée par une série, à 0 : supprimée
    assertNotNull(find(Transaction.TYPE, 901));
    assertTrue(repository.get(AddOns.KEY).isTrue(AddOns.PROJECTS));
    assertEquals(ColorTheme.BLUE.getId(), (int)repository.get(UserPreferences.KEY).get(UserPreferences.COLOR_THEME));
    checkJarVersion(Application.JAR_VERSION);
  }

  public void testInvalidTransfersAreDeletedAndTheirOperationsUncategorized() throws Exception {
    Glob main = createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob savings = createAccount("Livret", AccountType.SAVINGS, 1000, null);
    Glob transfer = createTransfer("Epargne", main, savings, 100);
    int transferId = transfer.get(Series.ID);
    int mirrorId = transfer.get(Series.MIRROR_SERIES);
    Glob operation = createTransaction(main, 202403, 11, -100, "VIR");
    categorize(operation, transfer);
    // Virement d'un compte vers lui-même, que le dialogue refuse (Series.isValid)
    GlobList data = edit(snapshot(155), transfer.getKey(), value(Series.TO_ACCOUNT, main.get(Account.ID)));

    restore(data);

    assertNull(find(Series.TYPE, transferId));
    assertNull(find(Series.TYPE, mirrorId));
    assertEquals(Series.UNCATEGORIZED_SERIES_ID, get(operation).get(Transaction.SERIES));
  }

  public void testBankDataAreReanalyzedWhenTheBankConfigurationIsNewer() throws Exception {
    Glob main = createAccount("Courant", AccountType.MAIN, 1000, null);
    repository.update(main.getKey(), Account.BANK, Bank.GENERIC_BANK_ID);
    GlobList data = edit(snapshot(155), UserVersionInformation.KEY,
                         value(UserVersionInformation.CURRENT_BANK_CONFIG_VERSION, Application.BANK_CONFIG_VERSION - 1));

    restore(data);

    assertEquals(Application.BANK_CONFIG_VERSION,
                 repository.get(UserVersionInformation.KEY).get(UserVersionInformation.CURRENT_BANK_CONFIG_VERSION));
  }

  public void testBankConfigurationIsReanalyzedEvenWhenTheJarVersionIsCurrent() throws Exception {
    Glob main = createAccount("Courant", AccountType.MAIN, 1000, null);
    repository.update(main.getKey(), Account.BANK, Bank.GENERIC_BANK_ID);
    GlobList data = edit(snapshot(Application.JAR_VERSION), UserVersionInformation.KEY,
                         value(UserVersionInformation.CURRENT_BANK_CONFIG_VERSION, Application.BANK_CONFIG_VERSION - 1));

    restore(data);

    // Corrigé (décision de Matthieu, 2026-11-22) : globsReset s'arrêtait dès que le jar était le même, avant la
    // comparaison des versions de la configuration des banques, et ConfigUpgradeTrigger ne la refait que si les
    // versions changent après le chargement. Monter BANK_CONFIG_VERSION seul ne relisait pas les opérations déjà
    // importées avec les nouvelles règles de libellés.
    assertEquals(Application.BANK_CONFIG_VERSION,
                 repository.get(UserVersionInformation.KEY).get(UserVersionInformation.CURRENT_BANK_CONFIG_VERSION));
  }

  /** Groupes disparus (SeriesErrorsUpgrade.fixMissingGroups), pour tout jar plus ancien que le courant. */
  public void testSeriesPointingToAMissingGroupAreRepaired() throws Exception {
    Glob livret = createAccount("Livret", AccountType.SAVINGS, 5000, null);
    Glob livret2 = createAccount("Livret2", AccountType.SAVINGS, 3000, null);
    int l = livret.get(Account.ID);
    int l2 = livret2.get(Account.ID);
    GlobList data = snapshot(155);
    data.add(GlobBuilder.init(SeriesGroup.TYPE, value(SeriesGroup.ID, 900), value(SeriesGroup.NAME, "Rome"),
                              value(SeriesGroup.BUDGET_AREA, BudgetArea.EXTRAS.getId())).get());
    data.add(project(900, "Rome", value(Project.SERIES_GROUP, 900)));
    data.add(series(903, "Avion", BudgetArea.EXTRAS, value(Series.GROUP, 999), value(Series.TARGET_ACCOUNT, MAIN)));
    data.add(expenseItem(901, 900, "Avion", 202403, -200, value(ProjectItem.SERIES, 903), value(ProjectItem.ACCOUNT, MAIN)));
    savingsPair(data, 906, "Livrets", l, l2, l2, l, 100.0);
    data = edit(data, Key.create(Series.TYPE, 906), value(Series.GROUP, 997));
    data.add(transferItem(902, 900, "Livrets", 202403, 100, 906));
    data.add(projectTransfer(902, l, l2));
    data.add(series(904, "Loisirs", BudgetArea.VARIABLE, value(Series.GROUP, 998), value(Series.TARGET_ACCOUNT, MAIN)));
    data.add(series(905, "Musees", BudgetArea.EXTRAS, value(Series.GROUP, 900), value(Series.TARGET_ACCOUNT, MAIN)));

    restore(data);

    assertEquals(900, find(Series.TYPE, 903).get(Series.GROUP).intValue()); // dépense de projet : groupe du projet
    assertNull(find(Series.TYPE, 906).get(Series.GROUP));                     // virement de projet : aucun groupe
    assertNull(find(Series.TYPE, 904).get(Series.GROUP));                     // hors projet : aucun groupe
    assertEquals(900, find(Series.TYPE, 905).get(Series.GROUP).intValue());   // groupe existant : inchangé
  }

  // --- Utilitaires ---

  /** Paire de virements d'épargne miroirs, mêmes comptes de départ et d'arrivée, montant prévu en avril. */
  private static void savingsPair(GlobList data, int id, String name, int from, int to, int target, int mirrorTarget,
                                  Double planned) {
    data.add(series(id, name, BudgetArea.TRANSFER, value(Series.FROM_ACCOUNT, from), value(Series.TO_ACCOUNT, to),
                    value(Series.TARGET_ACCOUNT, target), value(Series.MIRROR_SERIES, id + 1)));
    data.add(series(id + 1, name, BudgetArea.TRANSFER, value(Series.FROM_ACCOUNT, from), value(Series.TO_ACCOUNT, to),
                    value(Series.TARGET_ACCOUNT, mirrorTarget), value(Series.MIRROR_SERIES, id), value(Series.IS_MIRROR, true)));
    if (planned != null) {
      data.add(GlobBuilder.init(SeriesBudget.TYPE, value(SeriesBudget.ID, id), value(SeriesBudget.SERIES, id),
                                value(SeriesBudget.MONTH, 202404), value(SeriesBudget.PLANNED_AMOUNT, planned),
                                value(SeriesBudget.ACTIVE, true)).get());
      data.add(GlobBuilder.init(SeriesBudget.TYPE, value(SeriesBudget.ID, id + 1), value(SeriesBudget.SERIES, id + 1),
                                value(SeriesBudget.MONTH, 202404), value(SeriesBudget.PLANNED_AMOUNT, -planned),
                                value(SeriesBudget.ACTIVE, true)).get());
    }
  }

  private static Glob series(int id, String name, BudgetArea area, FieldValue... extra) {
    GlobBuilder builder = GlobBuilder.init(Series.TYPE, value(Series.ID, id), value(Series.NAME, name),
                                           value(Series.BUDGET_AREA, area.getId()), value(Series.ACTIVE, true),
                                           value(Series.IS_AUTOMATIC, false));
    for (FieldValue value : extra) {
      builder.setValue(value.getField(), value.getValue());
    }
    return builder.get();
  }

  private static Glob project(int id, String name, FieldValue... extra) {
    GlobBuilder builder = GlobBuilder.init(Project.TYPE, value(Project.ID, id), value(Project.NAME, name),
                                           value(Project.ACTIVE, true));
    for (FieldValue value : extra) {
      builder.setValue(value.getField(), value.getValue());
    }
    return builder.get();
  }

  private static Glob expenseItem(int id, int projectId, String label, int firstMonth, double planned, FieldValue... extra) {
    GlobBuilder builder = GlobBuilder.init(ProjectItem.TYPE, value(ProjectItem.ID, id), value(ProjectItem.PROJECT, projectId),
                                           value(ProjectItem.ITEM_TYPE, ProjectItemType.EXPENSE.getId()),
                                           value(ProjectItem.LABEL, label), value(ProjectItem.FIRST_MONTH, firstMonth),
                                           value(ProjectItem.MONTH_COUNT, 1), value(ProjectItem.USE_SAME_AMOUNTS, true),
                                           value(ProjectItem.PLANNED_AMOUNT, planned), value(ProjectItem.ACTIVE, true),
                                           value(ProjectItem.SEQUENCE_NUMBER, id - 900));
    for (FieldValue value : extra) {
      builder.setValue(value.getField(), value.getValue());
    }
    return builder.get();
  }

  private static Glob transferItem(int id, int projectId, String label, int firstMonth, double planned, Integer seriesId) {
    return GlobBuilder.init(ProjectItem.TYPE, value(ProjectItem.ID, id), value(ProjectItem.PROJECT, projectId),
                            value(ProjectItem.ITEM_TYPE, ProjectItemType.TRANSFER.getId()),
                            value(ProjectItem.LABEL, label), value(ProjectItem.FIRST_MONTH, firstMonth),
                            value(ProjectItem.MONTH_COUNT, 1), value(ProjectItem.USE_SAME_AMOUNTS, true),
                            value(ProjectItem.PLANNED_AMOUNT, planned), value(ProjectItem.ACTIVE, true),
                            value(ProjectItem.SERIES, seriesId), value(ProjectItem.SEQUENCE_NUMBER, id - 900)).get();
  }

  private static Glob projectTransfer(int itemId, int from, int to) {
    return GlobBuilder.init(ProjectTransfer.TYPE, value(ProjectTransfer.PROJECT_ITEM, itemId),
                            value(ProjectTransfer.FROM_ACCOUNT, from), value(ProjectTransfer.TO_ACCOUNT, to)).get();
  }
}
