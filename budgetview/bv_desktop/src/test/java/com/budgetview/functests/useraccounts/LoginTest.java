package com.budgetview.functests.useraccounts;

import com.budgetview.functests.checkers.*;
import com.budgetview.functests.checkers.components.TimeViewChecker;
import com.budgetview.functests.utils.OfxBuilder;
import com.budgetview.functests.utils.StartUpFunctionalTestCase;
import com.budgetview.client.http.EncryptToTransportDataAccess;
import com.budgetview.desktop.Application;
import com.budgetview.desktop.startup.components.SingleApplicationInstanceListener;
import com.budgetview.model.Notes;
import com.budgetview.model.TransactionType;
import com.budgetview.model.UserVersionInformation;
import com.budgetview.model.initial.DefaultSeriesFactory;
import com.budgetview.persistence.direct.ReadOnlyAccountDataManager;
import com.budgetview.session.serialization.SerializationManager;
import com.budgetview.session.serialization.SerializedGlob;
import com.budgetview.shared.encryption.MD5PasswordBasedEncryptor;
import com.budgetview.shared.encryption.PasswordBasedEncryptor;
import com.budgetview.shared.utils.GlobSerializer;
import com.budgetview.utils.Lang;
import org.globsframework.model.Glob;
import org.globsframework.model.utils.GlobBuilder;
import org.globsframework.utils.collections.MapOfMaps;
import org.junit.Test;
import org.uispec4j.*;
import org.uispec4j.assertion.UISpecAssert;
import org.uispec4j.interception.WindowHandler;
import org.uispec4j.interception.WindowInterceptor;

import javax.swing.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

public class LoginTest extends StartUpFunctionalTestCase {

  private Window window;
  private LoginChecker login;
  private OperationChecker operations;
  private boolean firstLogin;
  private ApplicationChecker application;

  protected void setUp() throws Exception {
    super.setUp();

    System.setProperty(Application.DELETE_LOCAL_PREVAYLER_PROPERTY, "");
    System.setProperty(Application.IS_DATA_IN_MEMORY, "");
    System.setProperty(Application.LOG_TO_SOUT, "true");
    System.setProperty(SingleApplicationInstanceListener.SINGLE_INSTANCE_DISABLED, "true");

    application = new ApplicationChecker();
    setAdapter(new UISpecAdapter() {
      public Window getMainWindow() {
        if (firstLogin) {
          return application.start();
        }
        else {
          return application.startWithoutSLA();
        }
      }
    });

    openNewLoginWindow(true);
  }

  protected void tearDown() throws Exception {
    super.tearDown();
    window.getAwtComponent().setVisible(false);
    window.dispose();
    window = null;
    login = null;
    application.dispose();
    application = null;
    operations = null;
  }

  private void openNewLoginWindow(final boolean firstLogin) throws Exception {
    this.firstLogin = firstLogin;
    closeWindow();
    window = getMainWindow();

    if (firstLogin) {
      new OperationChecker(window).logout();
    }
    login = new LoginChecker(window);
  }

  private void closeWindow() {
    if (window != null) {
      new OperationChecker(window).exit();
    }
  }

  private void requestExit() {
    if (window != null) {
      new OperationChecker(window).requestExit();
    }
  }

  @Test
  public void testCreatingAUserAndLoggingInAgain() throws Exception {
    String filePath = OfxBuilder
      .init(this)
      .addTransaction("2006/01/10", -1.1, "Menu K")
      .addTransaction("2006/01/11", -12.0, "Cheque 12345")
      .save();

    login.logNewUser("toto", "p4ssw0rd");
    OperationChecker operations = OperationChecker.init(window);
    operations.importOfxFile(filePath);
    operations.checkSetPasswordIsChange();
    getTransactionView()
      .initContent()
      .add("11/01/2006", TransactionType.CHECK, "CHEQUE N°12345", "", -12.00)
      .add("10/01/2006", TransactionType.PRELEVEMENT, "Menu K", "", -1.1)
      .check();

    openNewLoginWindow(false);
    login.logExistingUser("toto", "p4ssw0rd");
    getTransactionView()
      .initContent()
      .add("11/01/2006", TransactionType.CHECK, "CHEQUE N°12345", "", -12.00)
      .add("10/01/2006", TransactionType.PRELEVEMENT, "Menu K", "", -1.1)
      .check();
  }

  @Test
  public void testSelectingTheUserInAList() throws Exception {
    String filePath = OfxBuilder
      .init(this)
      .addTransaction("2006/01/10", -1.1, "Menu K")
      .addTransaction("2006/01/11", -12.0, "Cheque 12345")
      .save();

    login.checkUserSelectionHidden();
    login.logNewUser("toto", "p4ssw0rd");
    OperationChecker operations = OperationChecker.init(window);
    operations.importOfxFile(filePath);

    openNewLoginWindow(false);

    login.checkUserName("");
    login.checkUserSelectionAvailable();
    login.openUserSelection()
      .checkNames("toto")
      .checkSelected("toto")
      .validate();
    login.checkUserName("toto");

    login.logNewUser("titi", "p4ssw0rd");
    openNewLoginWindow(false);

    login.checkUserName("");
    login.checkUserSelectionAvailable();
    login.openUserSelection()
      .checkNames("titi", "toto")
      .checkSelected("titi")
      .select("toto")
      .validate();
    login.checkUserName("toto")
      .enterPassword("p4ssw0rd")
      .clickEnter();

    getTransactionView()
      .initContent()
      .add("11/01/2006", TransactionType.CHECK, "CHEQUE N°12345", "", -12.00)
      .add("10/01/2006", TransactionType.PRELEVEMENT, "Menu K", "", -1.1)
      .check();
  }

  @Test
  public void testCreatingAUserWithDefaultUserSeriesModeActivated() throws Exception {
    DefaultSeriesFactory.AUTO_CREATE_DEFAULT_SERIES = true;
    try {
      login.logNewUser("toto", "p4ssw0rd");

      {
        BudgetViewChecker budgetView = new BudgetViewChecker(window);
        budgetView.income.checkSeriesPresent("Income", "Interest");
        budgetView.variable.checkSeriesPresent("Groceries", "Health", "Fuel");
        budgetView.variable.checkPlannedUnset("Groceries");

        operations = new OperationChecker(window);
        String filePath = OfxBuilder
          .init(this)
          .addTransaction("2006/01/10", 1300, "WorldCo")
          .addTransaction("2006/01/11", -12.0, "Cheque 12345")
          .save();
        operations.importOfxFile(filePath);

        TimeViewChecker timeView = new TimeViewChecker(window);
        timeView.selectMonth("2006/01");
        budgetView.variable.checkPlannedUnset("Groceries");
        operations.logout();
      }

      login.logExistingUser("toto", "p4ssw0rd");

      {
        CategorizationChecker categorization = new CategorizationChecker(window);
        categorization.selectTransaction("WorldCo");
        categorization.selectIncome().checkSeriesListEquals("Income", "Interest");
      }
    }
    finally {
      DefaultSeriesFactory.AUTO_CREATE_DEFAULT_SERIES = false;
    }
  }

  @Test
  public void testBanksAreCorrectlyReImported() throws Exception {
    final String filePath = OfxBuilder
      .init(this)
      .addTransaction("2006/01/10", -1.1, "Menu K")
      .addTransaction("2006/01/11", -12.0, "Cheque 12345")
      .save();

    login.logNewUser("toto", "p4ssw0rd");
    OperationChecker.init(window).importOfxFile(filePath);
    checkBankOnImport(filePath);

    openNewLoginWindow(false);
    login.logExistingUser("toto", "p4ssw0rd");
    checkBankOnImport(filePath);
  }

  @Test
  public void testLoginFailsIfUserNotRegistered() throws Exception {
    login.enterUserAndPassword("toto", "titi")
      .checkNoErrorDisplayed()
      .clickEnter()
      .checkErrorMessage("login.invalid.credentials");

    login.setCreation()
      .confirmPassword("titi")
      .checkNoErrorDisplayed()
      .loginAndSkipSla()
      .waitForApplicationToLoad();
  }

  /** Données d'un format antérieur à la 5.0 : message clair, rien de modifié, retour à l'écran de connexion. */
  @Test
  public void testLoginRefusesDataOlderThan50() throws Exception {
    login.logNewUser("toto", "p4ssw0rd");
    openNewLoginWindow(false);

    // Snapshot plus récent que les autres, avec un compte au format V10 (jar 96) : la version, en clair,
    // suffit au refus, avant tout déchiffrement.
    File userDir = findUserDataDir(new File(getUrl()));
    MapOfMaps<String, Integer, SerializedGlob> data = new MapOfMaps<String, Integer, SerializedGlob>();
    data.put("account", 3, new SerializedGlob("account", 3, 10, new byte[]{1, 2, 3}));
    File oldSnapshot = new File(userDir, "0000000000099999999.snapshot");
    ReadOnlyAccountDataManager.writeSnapshot(data, oldSnapshot, null, Application.JAR_VERSION, System.currentTimeMillis());

    login.enterUserAndPassword("toto", "p4ssw0rd").clickEnter();
    UISpecAssert.waitUntil(window.getTextBox("message").textContains("older than 5.0"), 10000);
    login.checkErrorMessage("data.load.error.tooOld");

    assertTrue(oldSnapshot.delete());
    login.logExistingUser("toto", "p4ssw0rd");
  }

  /** Formats actuels, mais écrits en dernier par le jar 154 (avant la 5.0) : même refus, d'après la version du jar. */
  @Test
  public void testLoginRefusesDataWrittenBeforeJar155() throws Exception {
    login.logNewUser("toto", "p4ssw0rd");
    openNewLoginWindow(false);

    File oldSnapshot = writeLatestSnapshot("p4ssw0rd",
                                           GlobBuilder.init(UserVersionInformation.TYPE)
                                             .set(UserVersionInformation.ID, UserVersionInformation.SINGLETON_ID)
                                             .set(UserVersionInformation.CURRENT_SOFTWARE_VERSION, "4.0")
                                             .set(UserVersionInformation.CURRENT_JAR_VERSION, 154L)
                                             .set(UserVersionInformation.CURRENT_BANK_CONFIG_VERSION, 7L)
                                             .get());

    login.enterUserAndPassword("toto", "p4ssw0rd").clickEnter();
    UISpecAssert.waitUntil(window.getTextBox("message").textContains("older than 5.0"), 10000);
    login.checkErrorMessage("data.load.error.tooOld");

    assertTrue(oldSnapshot.delete());
    login.logExistingUser("toto", "p4ssw0rd");
  }

  /**
   * Échec du chargement après la connexion (PicsouInit.PreLoadData.load) : ici, données sans informations de version.
   * Le message reste affiché sur l'écran de connexion ; logout() l'effaçait aussitôt.
   */
  @Test
  public void testDataLoadFailureMessageStaysOnTheLoginScreen() throws Exception {
    login.logNewUser("toto", "p4ssw0rd");
    openNewLoginWindow(false);

    File brokenSnapshot = writeLatestSnapshot("p4ssw0rd",
                                              GlobBuilder.init(Notes.TYPE)
                                                .set(Notes.ID, Notes.SINGLETON_ID)
                                                .set(Notes.TEXT, "notes")
                                                .get());

    login.enterUserAndPassword("toto", "p4ssw0rd");
    // DataCheckingService signale d'abord l'erreur de chargement
    MessageAndDetailsDialogChecker.init(window.getButton(Lang.get("login.enter")).triggerClick()).close();
    UISpecAssert.waitUntil(window.getTextBox("message").textContains(Lang.get("login.data.load.fail")), 10000);
    login.checkErrorMessage("login.data.load.fail");

    assertTrue(brokenSnapshot.delete());
    login.logExistingUser("toto", "p4ssw0rd");
  }

  /** Snapshot plus récent que ceux de l'utilisateur qui vient d'écrire, avec ce seul enregistrement. */
  private File writeLatestSnapshot(String password, Glob glob) throws IOException {
    File userDir = findUserDataDir(new File(getUrl()));
    PasswordBasedEncryptor encryptor =
      new MD5PasswordBasedEncryptor(EncryptToTransportDataAccess.salt, password.toCharArray(),
                                    EncryptToTransportDataAccess.count);
    GlobSerializer serializer = glob.getType().getProperty(SerializationManager.SERIALIZATION_PROPERTY);
    String name = glob.getType().getName();
    MapOfMaps<String, Integer, SerializedGlob> data = new MapOfMaps<String, Integer, SerializedGlob>();
    data.put(name, 0, new SerializedGlob(name, 0, serializer.getWriteVersion(),
                                         encryptor.encrypt(serializer.serializeData(glob))));
    File snapshot = new File(userDir, "0000000000099999999.snapshot");
    ReadOnlyAccountDataManager.writeSnapshot(data, snapshot, null, Application.JAR_VERSION, System.currentTimeMillis());
    return snapshot;
  }

  /** Dossier de l'utilisateur qui vient d'écrire : d'autres tests peuvent avoir laissé les leurs. */
  private static File findUserDataDir(File root) throws IOException {
    try (Stream<Path> paths = java.nio.file.Files.walk(root.toPath())) {
      return paths.filter(p -> p.getFileName().toString().matches("[0-9]+\\.(snapshot|journal)"))
        .filter(p -> p.getParent().getFileName().toString().matches("[0-9]+"))
        .max(Comparator.comparingLong(p -> p.toFile().lastModified()))
        .map(p -> p.getParent().toFile())
        .orElseThrow(() -> new AssertionError("no user data in " + root));
    }
  }

  @Test
  public void testCannotUseTheSameLoginTwice() throws Exception {
    String path = OfxBuilder
      .init(this)
      .addTransaction("2006/01/10", -1.1, "Menu K")
      .save();

    login.logNewUser("toto", "p4ssw0rd");
    OperationChecker.init(window).importOfxFile(path);

    openNewLoginWindow(false);

    login.enterUserName("toto")
      .setCreation()
      .enterPassword("an0th3rPwd")
      .confirmPassword("an0th3rPwd")
      .loginAndSkipSla();

    login.checkErrorMessage("login.user.exists");
  }

  @Test
  public void testUserAndPasswordRules() throws Exception {
    login.setCreation();

    login.clickEnter()
      .checkErrorMessage("login.user.required");

    login.enterUserName("t")
      .checkNoErrorDisplayed()
      .clickEnter()
      .checkErrorMessage("login.user.too.short");

    login.enterUserName("toto")
      .checkNoErrorDisplayed()
      .clickEnter()
      .checkErrorMessage("login.password.required");

    login.enterPassword("pwd")
      .checkNoErrorDisplayed()
      .clickEnter()
      .checkErrorMessage("login.password.too.short");
  }

  @Test
  public void testPasswordMustBeConfirmedWhenCreatingAnAccount() throws Exception {
    login.enterUserAndPassword("toto", "p4ssw0rd");
    login.checkConfirmPasswordVisible(false);

    login.setCreation();
    login.checkConfirmPasswordVisible(true);

    login.clickEnter();
    login.checkErrorMessage("login.confirm.required");

    login.confirmPassword("somethingElse");
    login.clickEnter();
    login.checkErrorMessage("login.confirm.error");
  }

  @Test
  public void testValidatingTheLicenseAgreement() throws Exception {
    login.enterUserAndPassword("toto", "p4assw0rd")
      .setCreation()
      .confirmPassword("p4assw0rd");

    login.clickEnterAndGetSlaDialog()
      .checkTitle("End-User License Agreement")
      .cancel();

    login.checkComponentsVisible();
    login.checkNotLoggedIn();
    login.clickEnterAndGetSlaDialog()
      .checkTitle("End-User License Agreement")
      .checkNoErrorMessage()
      .checkValidationFailed()
      .checkErrorMessage("You must agree with these terms")
      .acceptTerms()
      .checkNoErrorMessage()
      .validate();

    login.checkLoggedIn();
  }

  @Test
  public void testDoubleExitProtection() throws Exception {
    login.logNewUser("toto", "p4ssw0rd");

    requestExit();
    requestExit();

    UISpecAssert.assertFalse(window.isVisible());
  }

  @Test
  public void testTransactionAndCategorisationWorkAfterReload() throws Exception {
    String path = OfxBuilder
      .init(this)
      .addTransaction("2006/01/10", -1.1, "Menu K")
      .save();

    login.logNewUser("toto", "p4ssw0rd");
    OperationChecker.init(window).importOfxFile(path);
    getTransactionView()
      .initContent()
      .add("10/01/2006", TransactionType.PRELEVEMENT, "Menu K", "", -1.1)
      .check();

    getCategorizationView().setNewVariable("Menu K", "Food");

    openNewLoginWindow(false);
    login.logExistingUser("toto", "p4ssw0rd");

    login.checkLoggedIn();
    OfxBuilder
      .init(this, new OperationChecker(window))
      .addTransaction("2006/01/12", -2, "Menu A")
      .load();

    getTransactionView().initContent()
      .add("12/01/2006", TransactionType.PRELEVEMENT, "Menu A", "", -2)
      .add("10/01/2006", TransactionType.PRELEVEMENT, "Menu K", "", -1.1, "Food")
      .check();

    getCategorizationView().setVariable("Menu A", "Food");

    getTransactionView().initContent()
      .add("12/01/2006", TransactionType.PRELEVEMENT, "Menu A", "", -2, "Food")
      .add("10/01/2006", TransactionType.PRELEVEMENT, "Menu K", "", -1.1, "Food")
      .check();
  }

  @Test
  public void testLoginInDemoMode() throws Exception {
    login.clickDemoLink();
    checkDemoMode().exit();
    login.checkComponentsVisible();
  }

  @Test
  public void testActivatingTheDemoModeSkipsAccountCreation() throws Exception {
    login.enterUserAndPassword("username", "pwd")
      .setCreation()
      .clickDemoLink();
    checkDemoMode();
  }

  @Test
  public void testCannotImportInDemoMode() throws Exception {
    login.clickDemoLink();
    OperationChecker operations = new OperationChecker(window);
    MessageDialogChecker dialogChecker = MessageDialogChecker.open(operations.getImportTrigger());
    dialogChecker.checkInfoMessageContains("You cannot import operations in the demo account");
    dialogChecker.close();
  }

  @Test
  public void testCannotCreateOperationsInDemoMode() throws Exception {
    login.clickDemoLink();

    ViewSelectionChecker views = new ViewSelectionChecker(window);
    views.selectCategorization();

    TransactionCreationChecker transactionCreation = new TransactionCreationChecker(window);
    transactionCreation.checkDemoMessage();
  }

  @Test
  public void testAutoLogin() throws Exception {
    login.clickAutoLogin();
    String path = OfxBuilder
      .init(this)
      .addTransaction("2006/01/10", -1.1, "Menu K")
      .save();
    operations = new OperationChecker(window);
    operations.checkSetPasswordIsProtect();
    operations.importOfxFile(path);
    operations.logout();
    firstLogin = false;
    login.clickAutoLogin();
    closeWindow();
    window = getMainWindow();
    getTransactionView()
      .initContent()
      .add("10/01/2006", TransactionType.PRELEVEMENT, "Menu K", "", -1.1)
      .check();
  }

  @Test
  public void testAutoLoginAndImportInNewUser() throws Exception {
    login.clickAutoLogin();

    operations = new OperationChecker(window);
    String path = OfxBuilder
      .init(this)
      .addTransaction("2006/01/10", -1.1, "Menu K")
      .save();

    operations.importOfxFile(path);
    String fileName = operations.backup(this);
    operations.deleteAutoLoginUser();
    login.logNewUser("Alfred", "Alfred");
    operations.hideSignposts();
    operations.restore(fileName);
    getTransactionView()
      .initContent()
      .add("10/01/2006", TransactionType.PRELEVEMENT, "Menu K", "", -1.1)
      .check();
    operations.logout();
    login.clickFirstAutoLogin();
    TimeViewChecker timeViewChecker = new TimeViewChecker(window);
    timeViewChecker.selectAll();
    getTransactionView()
      .initContent()
      .check();
    operations.deleteAutoLoginUser();
    login.clickFirstAutoLogin();
    operations.deleteAutoLoginUser();
    login.checkFirstAutoLogin();
  }

  @Test
  public void testDeleteWithBadPwd() throws Exception {
    login.logNewUser("toto", "p4ssw0rd");
    operations = new OperationChecker(window);
    MenuItem subMenu = window.getMenuBar().getMenu("File").getSubMenu("Delete");
    PasswordDialogChecker dialogChecker =
      new PasswordDialogChecker(WindowInterceptor.getModalDialog(subMenu.triggerClick()));
    dialogChecker.setPassword("otherpwd");
    WindowInterceptor.init(dialogChecker.getOkTrigger())
      .process(new WindowHandler() {
        public Trigger process(Window window) throws Exception {
          MessageDialogChecker checker = new MessageDialogChecker(window);
          checker.checkErrorMessageContains("Bad password");
          return checker.triggerClose();
        }
      })
      .run();
    UISpecAssert.waitUntil(window.containsSwingComponent(JPasswordField.class, "password"), 2000);
  }

  @Test
  public void testLoginWithPasswordAndAutologin() throws Exception {
    login.clickAutoLogin();
    operations = new OperationChecker(window);
    operations.logout();
    login.logNewUser("Alfred", "Alfred");
    openNewLoginWindow(false);
    login.clickAutoLogin();
  }

  @Test
  public void testLoginWithBadPasswdAndAutoLog() throws Exception {
    login.logNewUser("Alfred", "Alfred");
    openNewLoginWindow(false);
    login.enterUserAndPassword("Alfred", "toto")
      .clickEnter()
      .checkNotLoggedIn()
      .checkErrorMessage("login.invalid.credentials");
    login.clickAutoLogin();
  }

  private DemoMessageChecker checkDemoMode() {
    login.checkLoggedIn();
    getTransactionView().checkNotEmpty();
    DemoMessageChecker demo = new DemoMessageChecker(window);
    demo.checkVisible();
    return demo;
  }

  private TransactionChecker getTransactionView() {
    UISpecAssert.waitUntil(window.containsUIComponent(ToggleButton.class, "dataCardToggle"), 10000);
    ViewSelectionChecker views = new ViewSelectionChecker(window);
    views.selectData();
    return new TransactionChecker(window);
  }

  private CategorizationChecker getCategorizationView() {
    ViewSelectionChecker views = new ViewSelectionChecker(window);
    views.selectCategorization();
    return new CategorizationChecker(window);
  }


  private void checkBankOnImport(final String path) {
    UISpecAssert.waitUntil(window.containsMenuBar(), 2000);
    OperationChecker operations = new OperationChecker(window);
    Trigger trigger = operations.getImportTrigger();
    WindowInterceptor.init(trigger)
      .process(new WindowHandler() {
        public Trigger process(Window window) throws Exception {
          ImportDialogChecker importDialog = new ImportDialogChecker(window);

          // Depuis 2017, ignorer le fichier se choisit dans la liste des comptes cibles, puis "Next".
          importDialog.setFilePath(path)
            .importFileAndPreview()
            .selectSkipFile();

          window.getButton("Next").click();
          return window.getButton("OK").triggerClick();
        }
      })
      .run();
  }
}
