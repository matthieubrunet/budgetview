package com.budgetview.desktop.upgrade.triggers;

import com.budgetview.desktop.Application;
import com.budgetview.desktop.model.DesktopModel;
import com.budgetview.desktop.upgrade.UpgradeService;
import com.budgetview.io.importer.analyzer.TransactionAnalyzerFactory;
import com.budgetview.model.*;
import com.budgetview.triggers.AllTriggersTestCase;
import org.globsframework.metamodel.GlobType;
import org.globsframework.model.*;
import org.globsframework.model.utils.GlobBuilder;

import javax.swing.*;

import static org.globsframework.model.FieldValue.value;

/**
 * Base des tests de la migration des données ({@link UpgradeTrigger}) : données du dépôt recopiées comme si un ancien
 * jar les avait écrites ({@link #snapshot}), retouchées ({@link #edit}, GlobBuilder), puis relues comme
 * BackupService.restore ({@link #restore}).
 */
public abstract class UpgradeTestCase extends AllTriggersTestCase {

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

  /** Données du dépôt, recopiées comme si elles étaient relues d'un dossier écrit par le jar donné. */
  protected GlobList snapshot(long jarVersion) {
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
  protected void restore(GlobList data) {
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

  protected static GlobList edit(GlobList data, Key key, FieldValue... values) {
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
  protected static Glob oldTransaction(int id, int accountId, int monthId, int day, double amount, String label,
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

  protected Glob find(GlobType type, int id) {
    return repository.find(Key.create(type, id));
  }

  protected void checkJarVersion(long expected) {
    assertEquals(Long.valueOf(expected),
                 repository.get(UserVersionInformation.KEY).get(UserVersionInformation.CURRENT_JAR_VERSION));
  }
}
