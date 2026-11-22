package com.budgetview.desktop.upgrade.triggers;

import com.budgetview.model.*;
import com.budgetview.shared.model.AccountType;
import com.budgetview.shared.model.BudgetArea;
import org.globsframework.model.*;
import org.globsframework.model.utils.GlobBuilder;
import org.globsframework.model.utils.GlobMatchers;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.globsframework.model.FieldValue.value;

/**
 * Migration 4.0 (données d'un jar < 142, avant avril 2015) : ProjectUpgradeV40, SeriesUpgradeV40,
 * DeferredAccountUpgradeV40, puis SeriesErrorsUpgrade.fixMissingGroups, qui joue pour tout jar plus ancien que le
 * courant. Ne concerne que la restauration d'une ancienne sauvegarde : les données de la 5.01 sont en jar 156.
 * <p>
 * Ancien modèle simulé à la main (GlobBuilder) : un projet avait une enveloppe unique (Project.SERIES) et chaque
 * dépense une sous-enveloppe (ProjectItem.SUB_SERIES) ; un virement d'épargne était une paire de séries miroirs, dont
 * le compte pouvait être l'ensemble des comptes courants (compte de synthèse). La 3.14 (jars 125 à 141) avait déjà
 * donné une enveloppe et un compte à chaque élément de projet.
 * <p>
 * Plusieurs étapes parcourent les globs dans l'ordre du dépôt, qui varie d'une JVM à l'autre (hash des clés tiré du
 * hash d'identité du GlobType) : les tests concernés vérifient ce qui ne dépend pas de cet ordre.
 */
public class UpgradeV40Test extends UpgradeTestCase {

  private static final int MAIN = Account.MAIN_SUMMARY_ACCOUNT_ID;

  // --- Projets (ProjectUpgradeV40) ---

  public void testExpenseItemsGetTheirOwnEnvelopeInAGroupNamedAfterTheProject() throws Exception {
    Glob courant = createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob joint = createAccount("Joint", AccountType.MAIN, 2000, null);
    GlobList data = snapshot(131);
    data.add(series(900, "Rome", BudgetArea.EXTRAS));
    data.add(project(900, "Rome", value(Project.SERIES, 900)));
    data.add(subSeries(901, 900, "Avion"));
    data.add(subSeries(902, 900, "Hotel"));
    data.add(expenseItem(901, 900, "Avion", 202403, -200, value(ProjectItem.SUB_SERIES, 901)));
    data.add(expenseItem(902, 900, "Hotel", 202404, -300, value(ProjectItem.SUB_SERIES, 902)));
    data.add(oldTransaction(910, courant.get(Account.ID), 202403, 5, -150, "AIR FRANCE",
                            value(Transaction.SERIES, 900), value(Transaction.SUB_SERIES, 901)));
    data.add(oldTransaction(911, joint.get(Account.ID), 202403, 6, -50, "AIR FRANCE 2",
                            value(Transaction.SERIES, 900), value(Transaction.SUB_SERIES, 901)));

    restore(data);

    Glob project = find(Project.TYPE, 900);
    assertNull(project.get(Project.SERIES));
    Glob group = repository.findLinkTarget(project, Project.SERIES_GROUP);
    assertEquals("Rome", group.get(SeriesGroup.NAME));
    assertEquals(BudgetArea.EXTRAS.getId(), group.get(SeriesGroup.BUDGET_AREA));
    assertFalse(group.isTrue(SeriesGroup.EXPANDED));
    assertNull(find(Series.TYPE, 900));
    assertTrue(repository.getAll(SubSeries.TYPE, GlobMatchers.fieldEquals(SubSeries.SERIES, 900)).isEmpty());

    Glob avion = find(ProjectItem.TYPE, 901);
    Glob hotel = find(ProjectItem.TYPE, 902);
    for (Glob item : new Glob[]{avion, hotel}) {
      assertNull(item.get(ProjectItem.SUB_SERIES));
      // Tous les comptes courants, même pour une dépense faite sur deux comptes : la 4.0 ne duplique plus l'élément
      // (contrairement à ce qu'annonçait la 3.14, versions/v3_14b_maj.html)
      assertEquals(MAIN, item.get(ProjectItem.ACCOUNT).intValue());
      Glob envelope = repository.findLinkTarget(item, ProjectItem.SERIES);
      assertEquals(item.get(ProjectItem.LABEL), envelope.get(Series.NAME));
      assertEquals(BudgetArea.EXTRAS.getId(), envelope.get(Series.BUDGET_AREA));
      assertEquals(group.get(SeriesGroup.ID), envelope.get(Series.GROUP));
      assertEquals(MAIN, envelope.get(Series.TARGET_ACCOUNT).intValue());
    }
    assertEquals(avion.get(ProjectItem.SERIES), find(Transaction.TYPE, 910).get(Transaction.SERIES));
    assertEquals(avion.get(ProjectItem.SERIES), find(Transaction.TYPE, 911).get(Transaction.SERIES));
    assertNull(find(Transaction.TYPE, 910).get(Transaction.SUB_SERIES));
  }

  public void testOperationsOfTheProjectEnvelopeItselfGoToAnOtherItem() throws Exception {
    Glob courant = createAccount("Courant", AccountType.MAIN, 1000, null);
    GlobList data = snapshot(131);
    data.add(series(900, "Rome", BudgetArea.EXTRAS));
    data.add(project(900, "Rome", value(Project.SERIES, 900)));
    data.add(series(901, "Ski", BudgetArea.EXTRAS));
    data.add(project(901, "Ski", value(Project.SERIES, 901)));
    // Rome : une opération ; Ski : deux, en février et en avril
    data.add(oldTransaction(910, courant.get(Account.ID), 202403, 7, -30, "DECATHLON", value(Transaction.SERIES, 900)));
    data.add(oldTransaction(911, courant.get(Account.ID), 202402, 7, -40, "FORFAIT", value(Transaction.SERIES, 901)));
    data.add(oldTransaction(912, courant.get(Account.ID), 202404, 7, -60, "LOCATION", value(Transaction.SERIES, 901)));

    restore(data);

    assertEquals(1, itemsOf(900).size());
    Glob rome = itemsOf(900).getFirst();
    assertEquals("Other", rome.get(ProjectItem.LABEL));
    assertEquals(ProjectItemType.EXPENSE.getId(), rome.get(ProjectItem.ITEM_TYPE));
    assertEquals(MAIN, rome.get(ProjectItem.ACCOUNT).intValue());
    assertEquals(202403, rome.get(ProjectItem.FIRST_MONTH).intValue());
    assertEquals(1, rome.get(ProjectItem.MONTH_COUNT).intValue());
    assertTrue(rome.isTrue(ProjectItem.USE_SAME_AMOUNTS));
    assertEquals(0.0, rome.get(ProjectItem.PLANNED_AMOUNT), 0.001);
    assertEquals(rome.get(ProjectItem.SERIES), find(Transaction.TYPE, 910).get(Transaction.SERIES));

    // Sur plusieurs mois : un montant à 0 par mois, de la première à la dernière opération
    Glob ski = itemsOf(901).getFirst();
    assertEquals(202402, ski.get(ProjectItem.FIRST_MONTH).intValue());
    // Défaut soupçonné : la durée vient de ClosedMonthRange.length(), soit Month.distance, qui ne compte pas le
    // dernier mois. L'élément dure 2 mois pour 3 montants mensuels, et le projet finit en mars, avant l'opération
    // d'avril (rattachée quand même à l'enveloppe de l'élément).
    assertEquals(2, ski.get(ProjectItem.MONTH_COUNT).intValue());
    assertEquals("[202402..202403]", Project.getMonthRange(find(Project.TYPE, 901), repository).toString());
    assertFalse(ski.isTrue(ProjectItem.USE_SAME_AMOUNTS));
    GlobList amounts = repository.getAll(ProjectItemAmount.TYPE, GlobMatchers.linkedTo(ski, ProjectItemAmount.PROJECT_ITEM));
    assertEquals(new HashSet<Integer>(Arrays.asList(202402, 202403, 202404)), amounts.getValueSet(ProjectItemAmount.MONTH));
    assertEquals(0.0, amounts.getSum(ProjectItemAmount.PLANNED_AMOUNT), 0.001);
    assertEquals(ski.get(ProjectItem.SERIES), find(Transaction.TYPE, 911).get(Transaction.SERIES));
    assertEquals(ski.get(ProjectItem.SERIES), find(Transaction.TYPE, 912).get(Transaction.SERIES));
  }

  public void testItemsOfJar314AreSetOnAllMainAccounts() throws Exception {
    Glob courant = createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob joint = createAccount("Joint", AccountType.MAIN, 2000, null);
    int c = courant.get(Account.ID);
    int j = joint.get(Account.ID);
    GlobList data = snapshot(139);
    data.add(GlobBuilder.init(SeriesGroup.TYPE, value(SeriesGroup.ID, 900), value(SeriesGroup.NAME, "Rome"),
                              value(SeriesGroup.BUDGET_AREA, BudgetArea.EXTRAS.getId())).get());
    data.add(project(900, "Rome", value(Project.SERIES_GROUP, 900)));
    // Données de la 3.14 : chaque élément a son enveloppe et son compte
    data.add(series(903, "Avion", BudgetArea.EXTRAS, value(Series.GROUP, 900), value(Series.TARGET_ACCOUNT, c)));
    data.add(series(904, "Hotel", BudgetArea.EXTRAS, value(Series.GROUP, 900), value(Series.TARGET_ACCOUNT, j)));
    data.add(series(905, "Sorties", BudgetArea.EXTRAS, value(Series.GROUP, 900), value(Series.TARGET_ACCOUNT, j)));
    data.add(expenseItem(901, 900, "Avion", 202403, -200, value(ProjectItem.SERIES, 903), value(ProjectItem.ACCOUNT, c)));
    data.add(expenseItem(902, 900, "Hotel", 202404, -300, value(ProjectItem.SERIES, 904), value(ProjectItem.ACCOUNT, j)));
    data.add(expenseItem(903, 900, "Sorties", 202404, -100, value(ProjectItem.SERIES, 905), value(ProjectItem.ACCOUNT, j),
                         value(ProjectItem.SEQUENCE_NUMBER, null)));
    data.add(oldTransaction(910, c, 202403, 5, -150, "AIR FRANCE", value(Transaction.SERIES, 903)));

    restore(data);

    // Corrigé (décision de Matthieu, 2026-11-22) : upgradeSeriesForExpensesItems sortait de sa boucle (return au
    // lieu de continue) après le premier élément qui avait déjà son enveloppe. Seul cet élément, le premier dans
    // l'ordre du dépôt, passait sur tous les comptes courants ; les autres gardaient leur compte de la 3.14.
    for (Glob item : itemsOf(900)) {
      assertEquals(item.get(ProjectItem.LABEL), MAIN, item.get(ProjectItem.ACCOUNT).intValue());
      Glob envelope = repository.findLinkTarget(item, ProjectItem.SERIES);
      assertEquals(MAIN, envelope.get(Series.TARGET_ACCOUNT).intValue());
      assertEquals(900, envelope.get(Series.GROUP).intValue());
    }
    assertEquals(3, itemsOf(900).size());
    assertEquals(903, find(Transaction.TYPE, 910).get(Transaction.SERIES).intValue());
    // Un numéro d'ordre manquant : tous renumérotés, par premier mois puis libellé
    assertEquals(0, find(ProjectItem.TYPE, 901).get(ProjectItem.SEQUENCE_NUMBER).intValue());
    assertEquals(1, find(ProjectItem.TYPE, 902).get(ProjectItem.SEQUENCE_NUMBER).intValue());
    assertEquals(2, find(ProjectItem.TYPE, 903).get(ProjectItem.SEQUENCE_NUMBER).intValue());
  }

  public void testItemsWithOwnEnvelopeAndWithSubSeriesInTheSameProject() throws Exception {
    Glob courant = createAccount("Courant", AccountType.MAIN, 1000, null);
    int c = courant.get(Account.ID);
    GlobList data = snapshot(139);
    data.add(series(900, "Rome", BudgetArea.EXTRAS));
    data.add(series(903, "Avion", BudgetArea.EXTRAS, value(Series.TARGET_ACCOUNT, c)));
    data.add(project(900, "Rome", value(Project.SERIES, 900)));
    data.add(subSeries(902, 900, "Hotel"));
    data.add(expenseItem(901, 900, "Avion", 202403, -200, value(ProjectItem.SERIES, 903), value(ProjectItem.ACCOUNT, c)));
    data.add(expenseItem(902, 900, "Hotel", 202404, -300, value(ProjectItem.SUB_SERIES, 902)));
    data.add(oldTransaction(910, c, 202403, 5, -150, "AIR FRANCE", value(Transaction.SERIES, 903)));
    data.add(oldTransaction(911, c, 202403, 6, -80, "IBIS", value(Transaction.SERIES, 900), value(Transaction.SUB_SERIES, 902)));

    restore(data);

    // Avant la correction de D1, selon l'ordre du dépôt, l'élément à sous-enveloppe pouvait ne pas être migré :
    // son opération partait dans un élément « Other », et il gardait une sous-enveloppe disparue
    assertEquals(2, itemsOf(900).size());
    Glob avion = find(ProjectItem.TYPE, 901);
    Glob hotel = find(ProjectItem.TYPE, 902);
    assertNull(hotel.get(ProjectItem.SUB_SERIES));
    for (Glob item : new Glob[]{avion, hotel}) {
      assertEquals(MAIN, item.get(ProjectItem.ACCOUNT).intValue());
      Glob envelope = repository.findLinkTarget(item, ProjectItem.SERIES);
      assertEquals(MAIN, envelope.get(Series.TARGET_ACCOUNT).intValue());
      assertEquals(find(Project.TYPE, 900).get(Project.SERIES_GROUP), envelope.get(Series.GROUP));
    }
    assertEquals(903, find(Transaction.TYPE, 910).get(Transaction.SERIES).intValue());
    assertEquals(hotel.get(ProjectItem.SERIES), find(Transaction.TYPE, 911).get(Transaction.SERIES));
  }

  public void testTransferItemOnSeveralMainAccountsIsSplitPerAccount() throws Exception {
    Glob courant = createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob joint = createAccount("Joint", AccountType.MAIN, 2000, null);
    Glob livret = createAccount("Livret", AccountType.SAVINGS, 5000, null);
    int c = courant.get(Account.ID);
    int j = joint.get(Account.ID);
    int l = livret.get(Account.ID);
    GlobList data = snapshot(131);
    data.add(project(900, "Rome"));
    // Des comptes courants (compte de synthèse) vers le livret ; virements faits depuis Courant et depuis Joint
    savingsPair(data, 920, "Provisions", MAIN, l, l, MAIN, null);
    data.add(transferItem(920, 900, "Provisions", 202403, 200, 920));
    data.add(projectTransfer(920, MAIN, l));
    data.add(oldTransaction(930, c, 202403, 5, -50, "VIR LIVRET", value(Transaction.SERIES, 921)));
    data.add(oldTransaction(931, l, 202403, 5, 50, "DE COURANT", value(Transaction.SERIES, 920)));
    data.add(oldTransaction(932, j, 202403, 8, -30, "VIR LIVRET J", value(Transaction.SERIES, 921)));
    data.add(oldTransaction(933, l, 202403, 9, 30, "DE JOINT", value(Transaction.SERIES, 920)));

    restore(data);

    assertNull(find(ProjectItem.TYPE, 920));
    assertNull(find(Series.TYPE, 920));
    assertNull(find(Series.TYPE, 921));
    assertEquals(2, itemsOf(900).size());
    checkTransferItem("Provisions - Courant", c, l, 100, 930, 931);
    checkTransferItem("Provisions - Joint", j, l, 100, 932, 933);
    // Chaque paire de séries est créée deux fois (createTransferItem, puis ProjectTransferToSeriesTrigger à la
    // création du virement) ; la première reste sans élément ni budget. Figé : invisible dans la catégorisation
    // (vérifié sur upgrade_jar131_projets_multi_comptes) et dans la vue Budget.
    assertEquals(4, repository.getAll(Series.TYPE, GlobMatchers.fieldEquals(Series.NAME, "Provisions - Courant")).size());
  }

  public void testTransferItemBetweenSavingsAccountsKeepsItsSeries() throws Exception {
    createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob livret = createAccount("Livret", AccountType.SAVINGS, 5000, null);
    Glob livret2 = createAccount("Livret2", AccountType.SAVINGS, 3000, null);
    int l = livret.get(Account.ID);
    int l2 = livret2.get(Account.ID);
    GlobList data = snapshot(141);
    data.add(project(900, "Rome"));
    // Montant prévu de signe incohérent avec le compte de la série (vers Livret2, mais négatif)
    savingsPair(data, 922, "Livrets", l, l2, l2, l, -100.0);
    data.add(transferItem(921, 900, "Livrets", 202404, 100, 922));
    data.add(projectTransfer(921, l, l2));
    data.add(oldTransaction(934, l, 202403, 10, -100, "VERS LIVRET2", value(Transaction.SERIES, 923)));
    // Virement incomplet (pas de compte d'arrivée), donc sans série
    data.add(transferItem(922, 900, "A definir", 202404, 300, null));
    data.add(GlobBuilder.init(ProjectTransfer.TYPE, value(ProjectTransfer.PROJECT_ITEM, 922),
                              value(ProjectTransfer.FROM_ACCOUNT, l)).get());

    restore(data);

    Glob item = find(ProjectItem.TYPE, 921);
    assertEquals(922, item.get(ProjectItem.SERIES).intValue());
    assertEquals(923, find(Transaction.TYPE, 934).get(Transaction.SERIES).intValue());
    // Défaut soupçonné (SeriesUpgradeV40.isSeries1Debit, voir testSavingsSeriesWithoutOperationsMayComeOutInverted) :
    // le sens des deux séries peut sortir inversé (Livret2 vers Livret), selon l'ordre du dépôt, et les montants
    // prévus le suivent : 100 prévus de Livret2 vers Livret. Le virement du projet, lui, garde le bon sens.
    // Dans le bon sens, fixIncoherentFromToInTransferSeries a remis le montant de la série vers Livret2 en positif.
    assertEquals(l2, find(Series.TYPE, 922).get(Series.TARGET_ACCOUNT).intValue());
    checkDirection(l, l2, 922, 100);
    Glob transfer = ProjectTransfer.getTransferFromItem(item, repository);
    assertEquals(l, transfer.get(ProjectTransfer.FROM_ACCOUNT).intValue());
    assertEquals(l2, transfer.get(ProjectTransfer.TO_ACCOUNT).intValue());

    // Le virement incomplet est recréé à l'identique (nouvel identifiant), toujours sans série ni compte
    assertNull(find(ProjectItem.TYPE, 922));
    Glob incomplete = itemsOf(900).filter(GlobMatchers.fieldEquals(ProjectItem.LABEL, "A definir"), repository).getFirst();
    assertNull(incomplete.get(ProjectItem.SERIES));
    assertNull(incomplete.get(ProjectItem.ACCOUNT));
    Glob incompleteTransfer = ProjectTransfer.getTransferFromItem(incomplete, repository);
    assertEquals(l, incompleteTransfer.get(ProjectTransfer.FROM_ACCOUNT).intValue());
    assertNull(incompleteTransfer.get(ProjectTransfer.TO_ACCOUNT));
  }

  // --- Enveloppes et virements (SeriesUpgradeV40) ---

  public void testEnvelopesAreSetOnAllMainAccounts() throws Exception {
    Glob joint = createAccount("Joint", AccountType.MAIN, 2000, null);
    Glob envelope = createEnvelope("Courses", 300);
    GlobList data = edit(snapshot(141), envelope.getKey(), value(Series.TARGET_ACCOUNT, joint.get(Account.ID)));

    restore(data);

    // Comme l'annonce la 4.0 (derniers_changements.html) : enveloppes par défaut sur l'ensemble des comptes courants
    assertEquals(MAIN, get(envelope).get(Series.TARGET_ACCOUNT).intValue());
  }

  public void testSavingsSeriesTakeTheirAccountsFromTheirOperations() throws Exception {
    Glob courant = createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob livret = createAccount("Livret", AccountType.SAVINGS, 5000, null);
    int c = courant.get(Account.ID);
    int l = livret.get(Account.ID);
    GlobList data = snapshot(141);
    savingsPair(data, 940, "Epargne", MAIN, l, l, MAIN, 100.0);
    data.add(oldTransaction(960, c, 202403, 5, -100, "VERS LIVRET", value(Transaction.SERIES, 941)));
    data.add(oldTransaction(961, l, 202403, 5, 100, "DE COURANT", value(Transaction.SERIES, 940)));

    restore(data);

    checkTransfer(940, c, l, l);
    checkTransfer(941, c, l, c);
    assertEquals(941, find(Transaction.TYPE, 960).get(Transaction.SERIES).intValue());
    assertEquals(940, find(Transaction.TYPE, 961).get(Transaction.SERIES).intValue());
    assertTrue(repository.getAll(StandardMessage.TYPE).isEmpty());
  }

  public void testSavingsSeriesWithoutOperationsMayComeOutInverted() throws Exception {
    Glob courant = createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob livret = createAccount("Livret", AccountType.SAVINGS, 5000, null);
    int c = courant.get(Account.ID);
    int l = livret.get(Account.ID);
    GlobList data = snapshot(141);
    savingsPair(data, 942, "Epargne", c, l, l, c, 100.0);

    restore(data);

    // Défaut soupçonné : sans opération, isSeries1Debit déduit le sens des comptes des séries, mais ses deux
    // derniers tests sont inversés (comptes de la seconde série comparés à la cible de la seconde, au lieu de la
    // première). Le sens sort juste si la série tirée en premier est celle du compte de départ, inversé sinon
    // (Livret vers Courant) : au hasard de l'ordre du dépôt. C'est l'instabilité de
    // SeriesUpgradeTest.disabled_testNoMessagesDisplayedWhenConvertingASavingsSeriesWithNoTransactionsAndASingleMainAccount.
    // Les montants prévus suivent le sens : inversé, 100 prévus de Livret vers Courant.
    assertEquals(l, find(Series.TYPE, 942).get(Series.TARGET_ACCOUNT).intValue());
    assertEquals(c, find(Series.TYPE, 943).get(Series.TARGET_ACCOUNT).intValue());
    checkDirection(c, l, 942, 100);
  }

  public void testSavingsSeriesWithoutOperationsOnAllMainAccountsTakesTheFirstMainAccount() throws Exception {
    Glob courant = createAccount("Courant", AccountType.MAIN, 1000, null);
    createAccount("Joint", AccountType.MAIN, 2000, null);
    Glob livret = createAccount("Livret", AccountType.SAVINGS, 5000, null);
    int c = courant.get(Account.ID);
    int l = livret.get(Account.ID);
    GlobList data = snapshot(141);
    savingsPair(data, 942, "Epargne", MAIN, l, l, MAIN, 100.0);

    restore(data);

    assertEquals(l, find(Series.TYPE, 942).get(Series.TARGET_ACCOUNT).intValue());
    assertEquals(c, find(Series.TYPE, 943).get(Series.TARGET_ACCOUNT).intValue());
    checkDirection(c, l, 942, 100);
    checkMessages("Series 'Epargne' is now using account 'Courant'.");
  }

  public void testSavingsSeriesIsDeletedWhenThereIsNoMainAccount() throws Exception {
    Glob livret = createAccount("Livret", AccountType.SAVINGS, 5000, null);
    GlobList data = snapshot(141);
    savingsPair(data, 940, "Epargne", MAIN, livret.get(Account.ID), livret.get(Account.ID), MAIN, 100.0);

    restore(data);

    assertNull(find(Series.TYPE, 940));
    assertNull(find(Series.TYPE, 941));
    checkMessages("Series 'Epargne' has been deleted because there is no main account.");
  }

  public void testSavingsSeriesOnSeveralMainAccountsIsSplitPerAccount() throws Exception {
    Glob courant = createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob joint = createAccount("Joint", AccountType.MAIN, 2000, null);
    Glob livret = createAccount("Livret", AccountType.SAVINGS, 5000, null);
    int c = courant.get(Account.ID);
    int j = joint.get(Account.ID);
    int l = livret.get(Account.ID);
    GlobList data = snapshot(141);
    savingsPair(data, 944, "Epargne", MAIN, l, l, MAIN, 100.0);
    data.add(oldTransaction(962, c, 202403, 6, -40, "VERS LIVRET C", value(Transaction.SERIES, 945)));
    data.add(oldTransaction(963, j, 202403, 7, -60, "VERS LIVRET J", value(Transaction.SERIES, 945)));
    data.add(oldTransaction(964, l, 202403, 6, 40, "DE C", value(Transaction.SERIES, 944)));
    data.add(oldTransaction(965, l, 202403, 7, 60, "DE J", value(Transaction.SERIES, 944)));

    restore(data);

    assertNull(find(Series.TYPE, 944));
    assertNull(find(Series.TYPE, 945));
    checkMessages("Series 'Epargne' has been splitted because transactions from several main accounts were assigned to it.");
    checkSplitSeries("Epargne (Courant)", c, l, 962, 964);
    checkSplitSeries("Epargne (Joint)", j, l, 963, 965);
  }

  public void testSavingsSeriesOnSeveralAccountsOnBothSidesIsDeleted() throws Exception {
    Glob courant = createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob joint = createAccount("Joint", AccountType.MAIN, 2000, null);
    Glob livret = createAccount("Livret", AccountType.SAVINGS, 5000, null);
    Glob livret2 = createAccount("Livret2", AccountType.SAVINGS, 3000, null);
    GlobList data = snapshot(141);
    savingsPair(data, 946, "Epargne", MAIN, livret.get(Account.ID), livret.get(Account.ID), MAIN, 100.0);
    data.add(oldTransaction(966, courant.get(Account.ID), 202403, 8, -10, "A", value(Transaction.SERIES, 947)));
    data.add(oldTransaction(967, joint.get(Account.ID), 202403, 8, -20, "B", value(Transaction.SERIES, 947)));
    data.add(oldTransaction(968, livret.get(Account.ID), 202403, 8, 10, "C", value(Transaction.SERIES, 946)));
    data.add(oldTransaction(969, livret2.get(Account.ID), 202403, 8, 20, "D", value(Transaction.SERIES, 946)));

    restore(data);

    assertNull(find(Series.TYPE, 946));
    assertNull(find(Series.TYPE, 947));
    for (int id = 966; id <= 969; id++) {
      assertEquals(Series.UNCATEGORIZED_SERIES_ID, find(Transaction.TYPE, id).get(Transaction.SERIES));
    }
    // Message figé : il parle de plusieurs comptes courants, même quand ce sont aussi plusieurs livrets
    checkMessages("Series 'Epargne' has been deleted because transactions from several main accounts were assigned to it.");
  }

  public void testOperationAndItsMirrorOnTheSameSeriesAreSeparated() throws Exception {
    Glob courant = createAccount("Courant", AccountType.MAIN, 1000, null);
    Glob livret = createAccount("Livret", AccountType.SAVINGS, 5000, null);
    int c = courant.get(Account.ID);
    int l = livret.get(Account.ID);
    GlobList data = snapshot(141);
    // Ancien défaut : l'opération et son miroir rangés dans la même série, rien dans l'autre
    savingsPair(data, 948, "Epargne", c, l, c, l, 100.0);
    data.add(oldTransaction(970, c, 202403, 9, -70, "VIR", value(Transaction.SERIES, 948)));
    data.add(oldTransaction(971, l, 202403, 9, 70, "VIR MIROIR", value(Transaction.SERIES, 948), value(Transaction.MIRROR, true)));

    restore(data);

    checkTransfer(948, c, l, c);
    checkTransfer(949, c, l, l);
    assertEquals(948, find(Transaction.TYPE, 970).get(Transaction.SERIES).intValue());
    assertEquals(949, find(Transaction.TYPE, 971).get(Transaction.SERIES).intValue());
  }

  // --- Cartes à débit différé (DeferredAccountUpgradeV40) ---

  public void testDeferredCardOperationsMoveToTheMainAccountTheyAreDebitedFrom() throws Exception {
    Glob courant = createAccount("Courant", AccountType.MAIN, 1000, null);
    int c = courant.get(Account.ID);
    int card = createDeferredCard("Carte", courant).get(Account.ID);
    int summaryCard = createDeferredCard("Carte2", courant).get(Account.ID);
    int unboundCard = createDeferredCard("Carte3", courant).get(Account.ID);
    GlobList data = edit(snapshot(141), Key.create(Account.TYPE, summaryCard), value(Account.DEFERRED_TARGET_ACCOUNT, MAIN));
    data = edit(data, Key.create(Account.TYPE, unboundCard), value(Account.DEFERRED_TARGET_ACCOUNT, null));
    data.add(oldTransaction(960, card, 202403, 5, -20, "AUCHAN"));
    data.add(oldTransaction(961, summaryCard, 202403, 6, -30, "FNAC"));
    data.add(oldTransaction(962, unboundCard, 202403, 7, -40, "SNCF"));

    restore(data);

    // Le compte d'origine reste la carte : c'est lui qu'affiche la liste des opérations (DeferredAccountUpgradeTest)
    Glob moved = find(Transaction.TYPE, 960);
    assertEquals(c, moved.get(Transaction.ACCOUNT).intValue());
    assertEquals(card, moved.get(Transaction.ORIGINAL_ACCOUNT).intValue());
    // Carte rattachée au compte de synthèse, ou à aucun compte : opérations laissées sur la carte
    assertEquals(summaryCard, find(Transaction.TYPE, 961).get(Transaction.ACCOUNT).intValue());
    assertEquals(unboundCard, find(Transaction.TYPE, 962).get(Transaction.ACCOUNT).intValue());
  }

  // --- Groupes disparus (SeriesErrorsUpgrade.fixMissingGroups, pour tout jar plus ancien) ---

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

  private void checkTransferItem(String label, int mainAccountId, int savingsAccountId, double planned,
                                 int mainTransactionId, int savingsTransactionId) {
    Glob item = itemsOf(900).filter(GlobMatchers.fieldEquals(ProjectItem.LABEL, label), repository).getFirst();
    assertEquals(label, mainAccountId, item.get(ProjectItem.ACCOUNT).intValue());
    assertEquals(label, planned, item.get(ProjectItem.PLANNED_AMOUNT), 0.001);
    Glob transfer = ProjectTransfer.getTransferFromItem(item, repository);
    assertEquals(label, mainAccountId, transfer.get(ProjectTransfer.FROM_ACCOUNT).intValue());
    assertEquals(label, savingsAccountId, transfer.get(ProjectTransfer.TO_ACCOUNT).intValue());
    Glob series = repository.findLinkTarget(item, ProjectItem.SERIES);
    Glob mirror = repository.findLinkTarget(series, Series.MIRROR_SERIES);
    assertEquals(label, savingsAccountId, series.get(Series.TARGET_ACCOUNT).intValue());
    assertEquals(label, mainAccountId, mirror.get(Series.TARGET_ACCOUNT).intValue());
    assertEquals(label, mirror.get(Series.ID), find(Transaction.TYPE, mainTransactionId).get(Transaction.SERIES));
    assertEquals(label, series.get(Series.ID), find(Transaction.TYPE, savingsTransactionId).get(Transaction.SERIES));
  }

  private void checkSplitSeries(String name, int mainAccountId, int savingsAccountId, int mainTransactionId,
                                int savingsTransactionId) {
    GlobList pair = repository.getAll(Series.TYPE, GlobMatchers.fieldEquals(Series.NAME, name));
    assertEquals(name, 2, pair.size());
    for (Glob series : pair) {
      assertEquals(name, mainAccountId, series.get(Series.FROM_ACCOUNT).intValue());
      assertEquals(name, savingsAccountId, series.get(Series.TO_ACCOUNT).intValue());
      // Montant prévu partagé à parts égales entre les comptes, de signe donné par le compte de la série
      boolean savingsSide = series.get(Series.TARGET_ACCOUNT) == savingsAccountId;
      assertEquals(name, savingsSide ? 50.0 : -50.0, budget(series.get(Series.ID), 202404), 0.001);
      int transactionId = savingsSide ? savingsTransactionId : mainTransactionId;
      assertEquals(name, series.get(Series.ID), find(Transaction.TYPE, transactionId).get(Transaction.SERIES));
    }
  }

  private void checkTransfer(int seriesId, int from, int to, int target) {
    Glob series = find(Series.TYPE, seriesId);
    assertEquals("from", from, series.get(Series.FROM_ACCOUNT).intValue());
    assertEquals("to", to, series.get(Series.TO_ACCOUNT).intValue());
    assertEquals("target", target, series.get(Series.TARGET_ACCOUNT).intValue());
  }

  /**
   * Paire dont le sens dépend de l'ordre du dépôt : les deux séries vont d'un des deux comptes à l'autre, et le
   * montant prévu en avril est positif pour la série du compte d'arrivée, négatif pour l'autre.
   */
  private void checkDirection(int account1, int account2, int seriesId, double amount) {
    Glob series = find(Series.TYPE, seriesId);
    Glob mirror = repository.findLinkTarget(series, Series.MIRROR_SERIES);
    Set<Integer> expected = new HashSet<Integer>(Arrays.asList(account1, account2));
    assertEquals(expected, new HashSet<Integer>(Arrays.asList(series.get(Series.FROM_ACCOUNT), series.get(Series.TO_ACCOUNT))));
    assertEquals(series.get(Series.FROM_ACCOUNT), mirror.get(Series.FROM_ACCOUNT));
    assertEquals(series.get(Series.TO_ACCOUNT), mirror.get(Series.TO_ACCOUNT));
    for (Glob glob : new Glob[]{series, mirror}) {
      boolean arrival = glob.get(Series.TARGET_ACCOUNT).equals(glob.get(Series.TO_ACCOUNT));
      assertEquals(glob.get(Series.NAME), arrival ? amount : -amount, budget(glob.get(Series.ID), 202404), 0.001);
    }
  }

  private void checkMessages(String... expected) {
    Set<String> actual = repository.getAll(StandardMessage.TYPE).getValueSet(StandardMessage.MESSAGE);
    assertEquals(new HashSet<String>(Arrays.asList(expected)), actual);
  }

  private double budget(int seriesId, int monthId) {
    for (Glob budget : repository.getAll(SeriesBudget.TYPE, GlobMatchers.fieldEquals(SeriesBudget.SERIES, seriesId))) {
      if (budget.get(SeriesBudget.MONTH) == monthId) {
        return budget.get(SeriesBudget.PLANNED_AMOUNT);
      }
    }
    throw new AssertionError("No budget for series " + seriesId + " in " + monthId);
  }

  private GlobList itemsOf(int projectId) {
    return repository.getAll(ProjectItem.TYPE, GlobMatchers.fieldEquals(ProjectItem.PROJECT, projectId));
  }

  /** Paire de virements d'épargne de l'ancien modèle, mêmes comptes de départ et d'arrivée, montant prévu en avril. */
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

  private static Glob subSeries(int id, int seriesId, String name) {
    return GlobBuilder.init(SubSeries.TYPE, value(SubSeries.ID, id), value(SubSeries.SERIES, seriesId),
                            value(SubSeries.NAME, name)).get();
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
