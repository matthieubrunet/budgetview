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
import org.globsframework.model.utils.GlobMatchers;

import javax.swing.*;

import static org.globsframework.model.FieldValue.value;

/**
 * Migration des données à la relecture ({@link UpgradeTrigger#globsReset}) : les étapes à appliquer dépendent du jar
 * qui a écrit les données (UserVersionInformation.CURRENT_JAR_VERSION). Chaque test part de données écrites par le jar
 * courant, les retouche comme les écrivait une ancienne version, puis les relit comme BackupService.restore.
 * Les étapes sont cumulatives : des données du jar 93 passent aussi par toutes les étapes suivantes.
 * La migration 4.0 (jar < 142 : ProjectUpgradeV40, SeriesUpgradeV40, DeferredAccountUpgradeV40) relève du lot F3b.
 */
public class UpgradeTriggerTest extends AllTriggersTestCase {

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
    directory.add(JFrame.class, new JFrame()); // FrameSize de resetLayout (jar < 141)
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

  public void testBefore142LayoutColorThemeChartsAndMirrorFlagsAreReset() throws Exception {
    Glob main = createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob savings = createAccount("Livret", AccountType.SAVINGS, 1000, null);
    repository.update(UserPreferences.KEY, UserPreferences.COLOR_THEME, ColorTheme.BLUE.getId());
    GlobList data = edit(snapshot(141), savings.getKey(), value(Account.SHOW_CHART, true));
    data.add(GlobBuilder.init(LayoutConfig.TYPE, value(LayoutConfig.ID, 900),
                              value(LayoutConfig.SCREEN_WIDTH, 1), value(LayoutConfig.SCREEN_HEIGHT, 1)).get());
    data.add(oldTransaction(901, main.get(Account.ID), 202403, 13, -20, "MIROIR",
                            value(Transaction.CREATED_BY_SERIES, true), value(Transaction.MIRROR, true)));

    restore(data);

    assertNull(find(LayoutConfig.TYPE, 900));
    assertTrue(repository.getAll(LayoutConfig.TYPE).isEmpty());
    // Le thème choisi est remis au standard, une fois, au passage à la 4.0
    assertEquals(ColorTheme.STANDARD.getId(), (int)repository.get(UserPreferences.KEY).get(UserPreferences.COLOR_THEME));
    assertFalse(get(savings).isTrue(Account.SHOW_CHART));
    assertTrue(get(main).isTrue(Account.SHOW_CHART));
    Glob mirror = find(Transaction.TYPE, 901);
    assertFalse(mirror.isTrue(Transaction.CREATED_BY_SERIES));
    assertFalse(mirror.isTrue(Transaction.MIRROR));
  }

  public void testBefore141TheBudgetLayoutIsRecreatedWithDefaultProportions() throws Exception {
    restore(snapshot(140));

    GlobList configs = repository.getAll(LayoutConfig.TYPE);
    assertEquals(1, configs.size());
    Glob config = configs.getFirst();
    assertEquals(0.5, config.get(LayoutConfig.BUDGET_HORIZONTAL_1));
    assertEquals(0.2, config.get(LayoutConfig.BUDGET_VERTICAL_LEFT_1));
    assertEquals(0.5, config.get(LayoutConfig.BUDGET_VERTICAL_LEFT_2));
    assertEquals(0.6, config.get(LayoutConfig.BUDGET_VERTICAL_RIGHT_1));
  }

  public void testBefore133PlannedOperationsOfTheMainSummaryAccountAreDeleted() throws Exception {
    createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob envelope = createEnvelope("Courses", 300);
    GlobList data = snapshot(132);
    data.add(oldTransaction(900, Account.MAIN_SUMMARY_ACCOUNT_ID, 202405, 1, -50, "PREVU",
                            value(Transaction.PLANNED, true), value(Transaction.SERIES, envelope.get(Series.ID))));

    restore(data);

    assertNull(find(Transaction.TYPE, 900));
    assertTrue(repository.getAll(Transaction.TYPE,
                                 GlobMatchers.fieldEquals(Transaction.ACCOUNT, Account.MAIN_SUMMARY_ACCOUNT_ID)).isEmpty());
  }

  public void testBefore117OpenAndCloseOperationsAreCreatedFromTheExistingOperations() throws Exception {
    Glob main = createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob closed = createAccount("Ancien", AccountType.MAIN, 500, "2024/03/20");
    Glob savings = createAccount("Livret", AccountType.SAVINGS, 5000, null);
    createTransaction(main, 202403, 10, -100, "OP1");
    createTransaction(closed, 202403, 5, -50, "OP2");
    // Avant le jar 93 (août 2012), ni opération d'ouverture ni opération de clôture
    GlobList data = new GlobList();
    for (Glob glob : snapshot(116)) {
      if (glob.getType() == Transaction.TYPE && Transaction.isOpenCloseAccount(glob)) {
        continue;
      }
      if (glob.getType() == Account.TYPE) {
        glob = GlobBuilder.init(Account.TYPE, glob)
          .set(Account.OPEN_TRANSACTION, (Integer)null)
          .set(Account.CLOSED_TRANSACTION, (Integer)null).get();
      }
      data.add(glob);
    }

    restore(data);

    // Ouverture = solde de la première opération moins son montant, au plus tôt de ses dates
    checkOperations(get(main),
                    "202401/1 open account 1000.0 → 1000.0",
                    "202403/10 OP1 -100.0 → 900.0");
    checkOperations(get(closed),
                    "202401/1 open account 500.0 → 500.0",
                    "202403/5 OP2 -50.0 → 450.0",
                    "202403/20 close account -450.0 → 0.0");
    // Une clôture est aussi créée pour un compte ouvert, puis supprimée par AccountInitialPositionTrigger, qui laisse
    // le lien : CLOSED_TRANSACTION désigne une opération qui n'existe plus. Sans effet : findLinkTarget renvoie null,
    // et une clôture ultérieure en recrée une (comme après la réouverture d'un compte).
    assertNotNull(get(main).get(Account.CLOSED_TRANSACTION));
    assertNull(repository.findLinkTarget(get(main), Account.CLOSED_TRANSACTION));
    // Compte sans aucune opération : l'ouverture prend son solde enregistré. Corrigé (décision de Matthieu,
    // 2026-11-22) : elle était à 0, et le solde de 5 000 était perdu
    checkOperations(get(savings), "202401/1 open account 5000.0 → 5000.0");
    assertEquals(5000.0, get(savings).get(Account.POSITION_WITH_PENDING), 0.001);
  }

  public void testBefore97TheBankIsTakenFromTheBankEntity() throws Exception {
    Glob main = createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob bankEntity = repository.getAll(BankEntity.TYPE, GlobMatchers.isNotNull(BankEntity.BANK)).getFirst();
    GlobList data = edit(snapshot(96), main.getKey(),
                         value(Account.BANK_ENTITY, bankEntity.get(BankEntity.ID)),
                         value(Account.BANK, Bank.GENERIC_BANK_ID));

    restore(data);

    assertEquals(BankEntity.getBank(get(bankEntity), repository).get(Bank.ID), get(main).get(Account.BANK));
  }

  public void testBefore94DeferredCardDaysAreTakenFromTheOldestMonth() throws Exception {
    Glob main = createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob card = createDeferredCard("Carte", main);
    createTransaction(main, 202403, 10, -100, "OP1"); // dernier mois d'opérations : mars
    GlobList data = snapshot(93);
    for (Glob date : repository.getAll(DeferredCardDate.TYPE)) {
      // Jour de débit propre à chaque mois : 11 en janvier 2024, 12 en février…
      data = edit(data, date.getKey(), value(DeferredCardDate.DAY, date.get(DeferredCardDate.MONTH) % 100 + 10));
    }
    data = edit(data, card.getKey(),
                value(Account.DEFERRED_DAY, 31), value(Account.DEFERRED_DEBIT_DAY, 31), value(Account.DEFERRED_MONTH_SHIFT, 1));

    restore(data);

    // Le jour retenu est celui du plus ancien mois connu (janvier), le premier qui précède le dernier mois
    // d'opérations, et non le plus récent (février). Figé : données d'avant août 2012.
    Glob actual = get(card);
    assertEquals(11, actual.get(Account.DEFERRED_DAY).intValue());
    assertEquals(11, actual.get(Account.DEFERRED_DEBIT_DAY).intValue());
    assertEquals(0, actual.get(Account.DEFERRED_MONTH_SHIFT).intValue());
  }

  public void testBefore65PlannedOperationsSettingsAreReset() throws Exception {
    GlobList data = edit(snapshot(64), UserPreferences.KEY,
                         value(UserPreferences.MONTH_FOR_PLANNED, 1),
                         value(UserPreferences.PERIOD_COUNT_FOR_PLANNED, 2));

    restore(data);

    Glob preferences = repository.get(UserPreferences.KEY);
    assertEquals(3, preferences.get(UserPreferences.MONTH_FOR_PLANNED).intValue());
    assertEquals(10, preferences.get(UserPreferences.PERIOD_COUNT_FOR_PLANNED).intValue());
  }

  public void testBefore54TransfersAreNoLongerAutomaticAndPlannedOperationsAreMultiple() throws Exception {
    Glob main = createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob savings = createAccount("Livret", AccountType.SAVINGS, 1000, null);
    Glob transfer = createTransfer("Epargne", main, savings, 100);
    GlobList data = edit(snapshot(53), transfer.getKey(), value(Series.IS_AUTOMATIC, true));
    data = edit(data, UserPreferences.KEY, value(UserPreferences.MULTIPLE_PLANNED, false));

    restore(data);

    assertFalse(get(transfer).isTrue(Series.IS_AUTOMATIC));
    assertTrue(repository.get(UserPreferences.KEY).isTrue(UserPreferences.MULTIPLE_PLANNED));
  }

  public void testBefore19OldProfileTypesBecomeCustom() throws Exception {
    Glob envelope1 = createEnvelope("Courses", 300);
    Glob envelope2 = createEnvelope("Loisirs", 100);
    Glob envelope3 = createEnvelope("Divers", 50);
    GlobList data = edit(snapshot(18), envelope1.getKey(), value(Series.PROFILE_TYPE, 4)); // THREE_MONTHS
    data = edit(data, envelope2.getKey(), value(Series.PROFILE_TYPE, 5));                  // FOUR_MONTHS
    data = edit(data, envelope3.getKey(), value(Series.PROFILE_TYPE, null));

    restore(data);

    assertEquals(ProfileType.CUSTOM.getId(), get(envelope1).get(Series.PROFILE_TYPE));
    assertEquals(ProfileType.CUSTOM.getId(), get(envelope2).get(Series.PROFILE_TYPE));
    assertEquals(ProfileType.CUSTOM.getId(), get(envelope3).get(Series.PROFILE_TYPE));
  }

  public void testBefore16TheOccasionalSeriesIsRemoved() throws Exception {
    Glob main = createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob operation = createTransaction(main, 202403, 12, -30, "DIVERS");
    GlobList data = snapshot(15);
    data.add(GlobBuilder.init(Series.TYPE, value(Series.ID, Series.OCCASIONAL_SERIES_ID), value(Series.NAME, "Occasionnel"),
                              value(Series.BUDGET_AREA, BudgetArea.VARIABLE.getId())).get());
    data = edit(data, operation.getKey(), value(Transaction.SERIES, Series.OCCASIONAL_SERIES_ID));

    restore(data);

    assertNull(find(Series.TYPE, Series.OCCASIONAL_SERIES_ID));
    assertEquals(Series.UNCATEGORIZED_SERIES_ID, get(operation).get(Transaction.SERIES));
  }

  public void testBefore10LabelsAreUppercasedWithoutRepeatedBlanks() throws Exception {
    Glob main = createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob operation = createTransaction(main, 202403, 10, -100, "cb  carrefour market ");
    GlobList data = edit(snapshot(9), operation.getKey(), value(Transaction.ORIGINAL_LABEL, " cb  carrefour"));

    restore(data);

    // Le libellé affiché aussi, pas seulement le libellé d'origine
    assertEquals("CB CARREFOUR MARKET", get(operation).get(Transaction.LABEL));
    assertEquals("CB CARREFOUR", get(operation).get(Transaction.ORIGINAL_LABEL));
    // Étape suivante (jar < 21) : un compte sans agence passe à la banque générique
    assertEquals(Bank.GENERIC_BANK_ID, get(main).get(Account.BANK).intValue());
    checkJarVersion(Application.JAR_VERSION);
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

  /** Comme BackupService.restore : remise à zéro avec UpgradeTrigger en premier, puis postProcessing. */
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
    repository.startChangeSet();
    try {
      upgradeTrigger.postProcessing(repository);
    }
    finally {
      repository.completeChangeSet();
    }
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
}
