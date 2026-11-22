package com.budgetview.desktop.upgrade.triggers;

import com.budgetview.desktop.Application;
import com.budgetview.desktop.PicsouInit;
import com.budgetview.desktop.series.utils.SeriesErrorsUpgrade;
import com.budgetview.desktop.upgrade.UpgradeService;
import com.budgetview.model.*;
import com.budgetview.triggers.AddOnTrigger;
import org.globsframework.metamodel.GlobType;
import org.globsframework.model.ChangeSet;
import org.globsframework.model.ChangeSetListener;
import org.globsframework.model.Glob;
import org.globsframework.model.GlobRepository;
import org.globsframework.utils.directory.Directory;

import java.util.Set;

import static org.globsframework.model.utils.GlobMatchers.and;
import static org.globsframework.model.utils.GlobMatchers.fieldEquals;

/**
 * Mise à niveau des données à la relecture (chargement, restauration). Les données d'un jar antérieur à la 5.0
 * (155) sont refusées avant ({@link com.budgetview.client.http.EncryptToTransportDataAccess#checkJarVersion}) :
 * leurs étapes de migration ont été supprimées. Restent les étapes communes à toute montée de jar, et la relecture
 * des banques quand leur configuration est plus récente que les données.
 */
public class UpgradeTrigger implements ChangeSetListener {
  private Directory directory;

  public UpgradeTrigger(Directory directory) {
    this.directory = directory;
  }

  public void globsChanged(ChangeSet changeSet, GlobRepository repository) {
  }

  public void globsReset(GlobRepository repository, Set<GlobType> changedTypes) {

    PicsouInit.createTransientDataForNewUser(repository);

    Glob userVersion = repository.get(UserVersionInformation.KEY);

    final Long currentJarVersion = userVersion.get(UserVersionInformation.CURRENT_JAR_VERSION);
    if (currentJarVersion.equals(Application.JAR_VERSION)) {
      // Règles de libellés des banques plus récentes que les données : à relire même sans changement de jar
      upgradeBankDataIfNeeded(repository, userVersion);
      return;
    }

    repository.findOrCreate(UserPreferences.KEY);

    // Toutes les extensions activées
    AddOnTrigger.alignWithUser(repository);

    SeriesErrorsUpgrade.fixInvalidTransfers(repository);
    SeriesErrorsUpgrade.fixMissingGroups(repository);

    repository.findOrCreate(AddOns.KEY);
    repository.delete(Transaction.TYPE, and(fieldEquals(Transaction.CREATED_BY_SERIES, true),
                                            fieldEquals(Transaction.AMOUNT, 0.00)));

    upgradeBankDataIfNeeded(repository, userVersion);

    repository.update(UserVersionInformation.KEY, UserVersionInformation.CURRENT_JAR_VERSION, Application.JAR_VERSION);
  }

  private void upgradeBankDataIfNeeded(GlobRepository repository, Glob userVersion) {
    Glob appVersion = repository.get(AppVersionInformation.KEY);
    if (userVersion.get(UserVersionInformation.CURRENT_BANK_CONFIG_VERSION)
        < (appVersion.get(AppVersionInformation.LATEST_BANK_CONFIG_SOFTWARE_VERSION))) {
      directory.get(UpgradeService.class).upgradeBankData(repository, appVersion);
    }
  }
}
