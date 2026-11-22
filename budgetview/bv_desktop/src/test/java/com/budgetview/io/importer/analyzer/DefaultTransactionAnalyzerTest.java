package com.budgetview.io.importer.analyzer;

import com.budgetview.desktop.Application;
import com.budgetview.desktop.model.DesktopModel;
import com.budgetview.model.ImportType;
import com.budgetview.model.Transaction;
import com.budgetview.model.TransactionType;
import junit.framework.TestCase;
import org.globsframework.model.Glob;
import org.globsframework.model.GlobRepository;
import org.globsframework.model.GlobRepositoryBuilder;
import org.globsframework.model.repository.DefaultGlobIdGenerator;
import org.globsframework.utils.directory.DefaultDirectory;

import java.util.Collections;

import static org.globsframework.model.FieldValue.value;

/**
 * Libellés calculés à l'import OFX (docs/tests-unitaires-2.md, lot G5) : libellé affiché, type d'opération et
 * libellé de catégorisation, sur lequel une opération importée retrouve ses semblables (AutoCategorizationFunctor).
 * Les règles sont celles de src/main/resources/banks, chargées comme au démarrage (PicsouInit.initBank).
 * Les opérations sont créées comme ImportSession.createTransactions : textes du fichier passés en majuscules, blancs
 * réduits, libellé vide.
 */
public class DefaultTransactionAnalyzerTest extends TestCase {

  private static final int BNP = 5;
  private static final int OTHER_BANK = -123456; // « Autre », banque des comptes sans banque connue
  private static final int LCL = 8;
  private static final int BANQUE_POSTALE = 3;
  private static final int CREDIT_AGRICOLE = 1;

  private GlobRepository repository;
  private TransactionAnalyzer analyzer;
  private int nextId = 1;

  protected void setUp() throws Exception {
    super.setUp();
    repository = GlobRepositoryBuilder.init(new DefaultGlobIdGenerator())
      .add(DesktopModel.get().getConstants())
      .get();
    TransactionAnalyzerFactory factory = new TransactionAnalyzerFactory(DesktopModel.get());
    factory.load(getClass().getClassLoader(), Application.BANK_CONFIG_VERSION, repository, new DefaultDirectory());
    analyzer = factory.getAnalyzer();
  }

  // --- Libellé par défaut : NAME et MEMO du fichier (aucune règle de la banque ne s'applique) ---

  public void testDatesReferencesAndCardNumbersAreRemovedFromTheCategorizationLabel() throws Exception {
    check(ofx(BNP, "DEBIT", "PRLV SEPA EDF CLIENTS PARTICULIERS", "ECH/150124 ID EMETTEUR/FR12ZZZ123 MDT/123 REF/456", null, -50),
          "PRLV SEPA EDF CLIENTS PARTICULIERS ECH/150124 ID EMETTEUR/FR12ZZZ123 MDT/123 REF/456",
          "PRLV SEPA EDF CLIENTS PARTICULIERS ID", TransactionType.PRELEVEMENT);
    check(ofx(BNP, "DEBIT", "FACTURE CARTE DU 120124 CARREFOUR CITY CARTE 4974XXXXXXXX1234", null, null, -20),
          "FACTURE CARTE DU 120124 CARREFOUR CITY CARTE 4974XXXXXXXX1234",
          "FACTURE CARTE DU CARREFOUR CITY CARTE", TransactionType.PRELEVEMENT);
    check(ofx(BNP, "DEBIT", "CB CARREFOUR 09/01", null, null, -20), "CB CARREFOUR 09/01", "CB CARREFOUR", TransactionType.PRELEVEMENT);
    check(ofx(BNP, "DEBIT", "CB CARREFOUR 09/01/24", null, null, -20), "CB CARREFOUR 09/01/24", "CB CARREFOUR", TransactionType.PRELEVEMENT);
  }

  public void testSameShopOnAnotherDayGivesTheSameCategorizationLabel() throws Exception {
    Glob january = ofx(BNP, "DEBIT", "FACTURE CARTE DU 120124 CARREFOUR CITY CARTE 4974XXXXXXXX1234", null, null, -20);
    Glob march = ofx(BNP, "DEBIT", "FACTURE CARTE DU 030324 CARREFOUR CITY CARTE 4974XXXXXXXX1234", null, null, -35);
    assertEquals(january.get(Transaction.LABEL_FOR_CATEGORISATION), march.get(Transaction.LABEL_FOR_CATEGORISATION));
  }

  public void testNameAndMemoAreJoinedUnlessOneContainsTheOther() throws Exception {
    check(ofx(BNP, "DEBIT", "FACTURE CARTE", "DU 120124 CARREFOUR CITY CARTE 4974XXXXXXXX1234", null, -20),
          "FACTURE CARTE DU 120124 CARREFOUR CITY CARTE 4974XXXXXXXX1234",
          "FACTURE CARTE DU CARREFOUR CITY CARTE", TransactionType.PRELEVEMENT);
    check(ofx(BNP, "DEBIT", "PRLV SEPA EDF", "PRLV SEPA EDF", null, -20), "PRLV SEPA EDF", "PRLV SEPA EDF", TransactionType.PRELEVEMENT);
    check(ofx(BNP, "DEBIT", "PRLV SEPA EDF", "EDF", null, -20), "PRLV SEPA EDF", "PRLV SEPA EDF", TransactionType.PRELEVEMENT);
    check(ofx(BNP, "DEBIT", "EDF", "PRLV SEPA EDF", null, -20), "PRLV SEPA EDF", "PRLV SEPA EDF", TransactionType.PRELEVEMENT);
  }

  public void testCaseAndBlanksAreNormalizedButNotAccents() throws Exception {
    check(ofx(BNP, "DEBIT", "cb   carrefour\tcity ", null, null, -20), "CB CARREFOUR CITY", "CB CARREFOUR CITY", TransactionType.PRELEVEMENT);
    // Limite : les accents sont gardés, « ÉLECTRICITÉ » et « ELECTRICITE » ne se retrouvent pas. Sans effet tant que
    // la banque écrit toujours le même libellé pour le même créancier.
    check(ofx(BNP, "DEBIT", "PRLV SEPA ÉLECTRICITÉ", null, null, -20), "PRLV SEPA ÉLECTRICITÉ", "PRLV SEPA ÉLECTRICITÉ",
          TransactionType.PRELEVEMENT);
  }

  public void testTypeFollowsTheSignWhenNoRuleApplies() throws Exception {
    check(ofx(BNP, "CREDIT", "VIR SEPA RECU /DE JEAN DUPONT /MOTIF LOYER 01/24", null, null, 500),
          "VIR SEPA RECU /DE JEAN DUPONT /MOTIF LOYER 01/24",
          "VIR SEPA RECU /DE JEAN DUPONT /MOTIF LOYER", TransactionType.VIREMENT);
    check(ofx(BNP, "DEBIT", "VIR CPTE A CPTE EMIS /MOTIF EPARGNE", null, null, -100),
          "VIR CPTE A CPTE EMIS /MOTIF EPARGNE", "VIR CPTE A CPTE EMIS /MOTIF EPARGNE", TransactionType.PRELEVEMENT);
  }

  // Limite : un mot qui varie sans chiffre (mois en lettres) reste dans le libellé de catégorisation ; un virement
  // « SALAIRE JANVIER » ne retrouve pas « SALAIRE FEVRIER ».
  public void testMonthWrittenInLettersIsKept() throws Exception {
    check(ofx(BNP, "CREDIT", "VIR SEPA RECU /DE ACME /MOTIF SALAIRE JANVIER 2024", null, null, 2000),
          "VIR SEPA RECU /DE ACME /MOTIF SALAIRE JANVIER 2024",
          "VIR SEPA RECU /DE ACME /MOTIF SALAIRE JANVIER", TransactionType.VIREMENT);
  }

  public void testEmptyLabel() throws Exception {
    Glob transaction = ofx(BNP, "DEBIT", null, null, null, -20);
    assertEquals("", transaction.get(Transaction.LABEL));
    assertNull(transaction.get(Transaction.ORIGINAL_LABEL));
    assertNull(transaction.get(Transaction.LABEL_FOR_CATEGORISATION));
  }

  // Limite : un libellé dont chaque mot contient un chiffre donne un libellé de catégorisation vide, commun à tous
  // ces libellés (« 2_AUCHAN », « 7ELEVEN », un chèque réduit à son numéro).
  public void testLabelMadeOfWordsWithDigitsOnlyGivesAnEmptyCategorizationLabel() throws Exception {
    check(ofx(BNP, "DEBIT", "2_AUCHAN", null, null, -20), "2_AUCHAN", "", TransactionType.PRELEVEMENT);
    check(ofx(BNP, "CHECK", null, null, "1234567", -20), "1234567", "", TransactionType.PRELEVEMENT);
    assertEquals("", Transaction.anonymise("7ELEVEN"));
    assertEquals("SWITCH", Transaction.anonymise("O2 SWITCH"));
    assertEquals("AMZN MKTP", Transaction.anonymise("AMZN MKTP FR*2K4L59"));
    assertEquals("PAYPAL *NETFLIX", Transaction.anonymise("PAYPAL *NETFLIX 4029357733"));
  }

  // --- Chèques, retraits, remises : le type vient des règles de la banque ---

  public void testChecksAndWithdrawalsAreRecognizedByTheRulesOfTheGenericBank() throws Exception {
    check(ofx(OTHER_BANK, "CHECK", "CHEQUE 1234567", null, "1234567", -20), "CHEQUE N°1234567", null, TransactionType.CHECK);
    check(ofx(OTHER_BANK, "ATM", "RETRAIT DAB 12/01/24 PARIS", null, null, -40), "RETRAIT DAB 12/01/24 PARIS", null,
          TransactionType.WITHDRAWAL);
    check(ofx(OTHER_BANK, "CREDIT", "VIR SEPA RECU /DE JEAN DUPONT", null, null, 500), "SEPA RECU /DE JEAN DUPONT",
          "SEPA RECU /DE JEAN DUPONT", TransactionType.VIREMENT);
  }

  public void testChecksByNumberAtLcl() throws Exception {
    check(ofx(LCL, "CHECK", null, null, "1234567", -20), "CHEQUE N°1234567", null, TransactionType.CHECK);
    check(ofx(LCL, "CHECK", "CHQ. 1234567", null, "1234567", -20), "CHEQUE N°1234567", null, TransactionType.CHECK);
  }

  public void testChecksByBankTypeAtCreditAgricole() throws Exception {
    check(ofx(CREDIT_AGRICOLE, "CHECK", "CHEQUE 1234567", null, "1234567", -20), "CHEQUE N°1234567", null, TransactionType.CHECK);
    check(ofx(CREDIT_AGRICOLE, "ATM", "RETRAIT DAB 12/01/24 PARIS", null, null, -40), "RETRAIT DAB 12/01/24 PARIS", null,
          TransactionType.WITHDRAWAL);
  }

  /**
   * Défaut soupçonné : les règles de la BNP (banks/fr/bnp.xml, restaurées le 2026-11-15) ne portent que sur le QIF.
   * En OFX, un chèque ou un retrait de la BNP n'est reconnu ni par son type OFX (CHECK, ATM) ni par son libellé :
   * il devient un prélèvement, avec un libellé de catégorisation commun à tous les chèques (« CHEQUE »).
   * AutoCategorizationFunctor ne l'écarte donc pas (voir AutoCategorizationFunctorTest).
   */
  public void testBnpOfxChecksAndWithdrawalsAreNotRecognized() throws Exception {
    check(ofx(BNP, "CHECK", "CHEQUE 1234567", null, "1234567", -20), "CHEQUE 1234567", "CHEQUE", TransactionType.PRELEVEMENT);
    check(ofx(BNP, "CHECK", "CHQ. 1234567", null, "1234567", -20), "CHQ. 1234567", "CHQ.", TransactionType.PRELEVEMENT);
    check(ofx(BNP, "ATM", "RETRAIT DAB 12/01/24 PARIS", null, null, -40), "RETRAIT DAB 12/01/24 PARIS", "RETRAIT DAB PARIS",
          TransactionType.PRELEVEMENT);
    check(ofx(BNP, "CREDIT", "REMISE CHEQUES 1234567", null, null, 500), "REMISE CHEQUES 1234567", "REMISE CHEQUES",
          TransactionType.VIREMENT);
  }

  // --- Règles de carte : libellé réduit au commerçant, date de l'achat reprise du libellé ---

  public void testCardRuleKeepsTheShopAndTakesThePurchaseDate() throws Exception {
    Glob lcl = ofx(LCL, "DEBIT", "CB CARREFOUR 09/01/24", null, null, -20);
    check(lcl, "CARREFOUR", "CARREFOUR", TransactionType.CREDIT_CARD);
    assertEquals("CB CARREFOUR 09/01/24", lcl.get(Transaction.ORIGINAL_LABEL));
    assertEquals(202401, lcl.get(Transaction.MONTH).intValue());
    assertEquals(9, lcl.get(Transaction.DAY).intValue());
    assertEquals(9, lcl.get(Transaction.BUDGET_DAY).intValue());
    assertEquals(20, lcl.get(Transaction.BANK_DAY).intValue());

    Glob banquePostale = ofx(BANQUE_POSTALE, "DEBIT", "ACHAT CB CARREFOUR 09.01.24", null, null, -20);
    check(banquePostale, "CARREFOUR", "CARREFOUR", TransactionType.CREDIT_CARD);
    assertEquals(9, banquePostale.get(Transaction.DAY).intValue());
  }

  public void testCardRuleOfAnotherBankDoesNotApply() throws Exception {
    check(ofx(BANQUE_POSTALE, "DEBIT", "CB CARREFOUR 09/01/24", null, null, -20), "CB CARREFOUR 09/01/24", "CB CARREFOUR",
          TransactionType.PRELEVEMENT);
    check(ofx(LCL, "DEBIT", "ACHAT CB CARREFOUR 09.01.24", null, null, -20), "ACHAT CB CARREFOUR 09.01.24", "ACHAT CB CARREFOUR",
          TransactionType.PRELEVEMENT);
  }

  public void testCreditAgricoleCardRuleNeedsThePaymentType() throws Exception {
    check(ofx(CREDIT_AGRICOLE, "DEBIT", "PAIEMENT CARTE 090124 CARREFOUR", null, null, -20), "PAIEMENT CARTE 090124 CARREFOUR",
          "PAIEMENT CARTE CARREFOUR", TransactionType.PRELEVEMENT);
    check(ofx(CREDIT_AGRICOLE, "PAYMENT", "PAIEMENT CARTE 090124 CARREFOUR", null, null, -20), "CARREFOUR", "CARREFOUR",
          TransactionType.CREDIT_CARD);
  }

  private Glob ofx(int bankId, String bankType, String name, String memo, String checkNum, double amount) {
    Glob transaction =
      repository.create(Transaction.TYPE,
                        value(Transaction.ID, nextId++),
                        value(Transaction.IMPORT_TYPE, ImportType.OFX.getId()),
                        value(Transaction.ACCOUNT, 10),
                        value(Transaction.ORIGINAL_ACCOUNT, 10),
                        value(Transaction.AMOUNT, amount),
                        value(Transaction.BANK_TRANSACTION_TYPE, TransactionAnalyzerFactory.removeBlankAndToUppercase(bankType)),
                        value(Transaction.OFX_NAME, TransactionAnalyzerFactory.removeBlankAndToUppercase(name)),
                        value(Transaction.OFX_MEMO, TransactionAnalyzerFactory.removeBlankAndToUppercase(memo)),
                        value(Transaction.OFX_CHECK_NUM, TransactionAnalyzerFactory.removeBlankAndToUppercase(checkNum)),
                        value(Transaction.MONTH, 202401), value(Transaction.DAY, 20),
                        value(Transaction.BANK_MONTH, 202401), value(Transaction.BANK_DAY, 20),
                        value(Transaction.BUDGET_MONTH, 202401), value(Transaction.BUDGET_DAY, 20),
                        value(Transaction.POSITION_MONTH, 202401), value(Transaction.POSITION_DAY, 20));
    analyzer.processTransactions(bankId, Collections.singletonList(transaction), repository);
    return repository.get(transaction.getKey());
  }

  private void check(Glob transaction, String label, String labelForCategorization, TransactionType type) {
    assertEquals(label, transaction.get(Transaction.LABEL));
    assertEquals(labelForCategorization, transaction.get(Transaction.LABEL_FOR_CATEGORISATION));
    assertEquals(Integer.valueOf(type.getId()), transaction.get(Transaction.TRANSACTION_TYPE));
  }
}
