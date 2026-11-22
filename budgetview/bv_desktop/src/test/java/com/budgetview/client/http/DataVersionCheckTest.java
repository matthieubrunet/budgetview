package com.budgetview.client.http;

import com.budgetview.client.DataAccess;
import com.budgetview.desktop.backup.BackupService;
import com.budgetview.model.*;
import com.budgetview.persistence.direct.ReadOnlyAccountDataManager;
import com.budgetview.session.serialization.SerializationManager;
import com.budgetview.session.serialization.SerializedGlob;
import com.budgetview.session.serialization.UnsupportedDataVersion;
import com.budgetview.shared.encryption.MD5PasswordBasedEncryptor;
import com.budgetview.shared.encryption.PasswordBasedEncryptor;
import com.budgetview.shared.utils.GlobSerializer;
import com.budgetview.utils.Lang;
import com.budgetview.utils.PicsouTestCase;
import org.globsframework.metamodel.GlobType;
import org.globsframework.metamodel.fields.IntegerField;
import org.globsframework.model.utils.GlobBuilder;
import org.globsframework.utils.collections.MapOfMaps;
import org.globsframework.utils.serialization.SerializedByteArrayOutput;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;

/** Contrôle des versions à la lecture : formats d'avant la 5.0 refusés, versions inconnues aussi. */
public class DataVersionCheckTest extends PicsouTestCase {

  public void testOnlyCurrentVersionIsReadByDefault() throws Exception {
    assertReadable(Account.TYPE, 12);
    assertTooOld(Account.TYPE, 11);
    assertTooOld(Account.TYPE, 1);
    assertUnknown(Account.TYPE, 13);

    assertReadable(Series.TYPE, 15);
    assertTooOld(Series.TYPE, 14);
    assertReadable(UserPreferences.TYPE, 21);
    assertTooOld(UserPreferences.TYPE, 20);
    assertReadable(Month.TYPE, 1);
    assertUnknown(Month.TYPE, 2);
  }

  public void testOldVersionsKept() throws Exception {
    assertReadable(RealAccount.TYPE, 5);
    assertReadable(RealAccount.TYPE, 2);
    assertTooOld(RealAccount.TYPE, 4);
    assertTooOld(RealAccount.TYPE, 3);
    assertTooOld(RealAccount.TYPE, 1);
    assertUnknown(RealAccount.TYPE, 6);

    assertReadable(TransactionImport.TYPE, 5);
    assertReadable(TransactionImport.TYPE, 4);
    assertTooOld(TransactionImport.TYPE, 3);

    assertReadable(BankEntity.TYPE, 3);
    assertReadable(BankEntity.TYPE, 2);
    assertTooOld(BankEntity.TYPE, 1);
  }

  public void testDecryptRefusesBeforeDecrypting() throws Exception {
    MapOfMaps<String, Integer, SerializedGlob> data = new MapOfMaps<String, Integer, SerializedGlob>();
    data.put("account", 3, new SerializedGlob("account", 3, 10, new byte[]{1, 2, 3}));
    try {
      decrypt(data);
      fail();
    }
    catch (UnsupportedDataVersion e) {
      assertTrue(e.isTooOld());
      assertEquals("account version 10 (written: 12)", e.getDetail());
      assertEquals(Lang.get("data.load.error.tooOld"), e.getMessage());
      assertTrue(e.getMessage().contains("5.01"));
    }
  }

  public void testDecryptRefusesUnknownType() throws Exception {
    MapOfMaps<String, Integer, SerializedGlob> data = new MapOfMaps<String, Integer, SerializedGlob>();
    data.put("someFutureType", 1, new SerializedGlob("someFutureType", 1, 1, new byte[]{1}));
    try {
      decrypt(data);
      fail();
    }
    catch (UnsupportedDataVersion e) {
      assertFalse(e.isTooOld());
      assertEquals(Lang.get("data.load.error.unknownVersion"), e.getMessage());
    }
  }

  public void testRetiredTypesAreIgnored() throws Exception {
    MapOfMaps<String, Integer, SerializedGlob> data = new MapOfMaps<String, Integer, SerializedGlob>();
    for (String name : new String[]{"synchro", "category", "seriesToCategory", "accountBalanceLimit", "DeferredCardPeriod"}) {
      data.put(name, 1, new SerializedGlob(name, 1, 1, new byte[]{1}));
    }
    assertTrue(EncryptToTransportDataAccess.decrypt(new DataAccess.IdUpdater() {
      public void update(IntegerField field, Integer lastAllocatedId) {
      }
    }, data, new FailingEncryptor(), model).isEmpty());
  }

  public void testOldTypeNamesAreTooOld() throws Exception {
    for (String name : new String[]{"currenMonth", "ab", "bb", "r"}) {
      MapOfMaps<String, Integer, SerializedGlob> data = new MapOfMaps<String, Integer, SerializedGlob>();
      data.put(name, 1, new SerializedGlob(name, 1, 1, new byte[]{1}));
      try {
        decrypt(data);
        fail(name);
      }
      catch (UnsupportedDataVersion e) {
        assertTrue(name, e.isTooOld());
      }
    }
  }

  public void testOldSnapshotHeadersAreTooOld() throws Exception {
    for (String header : new String[]{"2", "3", "4"}) {
      SerializedByteArrayOutput output = new SerializedByteArrayOutput();
      output.getOutput().writeJavaString(header);
      try {
        ReadOnlyAccountDataManager.readSnapshot(new MapOfMaps<String, Integer, SerializedGlob>(),
                                                new ByteArrayInputStream(output.toByteArray()));
        fail(header);
      }
      catch (UnsupportedDataVersion e) {
        assertTrue(header, e.isTooOld());
      }
    }
  }

  public void testUnknownSnapshotHeader() throws Exception {
    SerializedByteArrayOutput output = new SerializedByteArrayOutput();
    output.getOutput().writeJavaString("6");
    try {
      ReadOnlyAccountDataManager.readSnapshot(new MapOfMaps<String, Integer, SerializedGlob>(),
                                              new ByteArrayInputStream(output.toByteArray()));
      fail();
    }
    catch (UnsupportedDataVersion e) {
      assertFalse(e.isTooOld());
    }
  }

  /** De bout en bout : une sauvegarde du jar 96 (2014) est refusée, sans rien écrire. */
  public void testRestoreOfBackupOlderThan50() throws Exception {
    directory.add(PasswordBasedEncryptor.class, new FailingEncryptor());
    BackupService service = new BackupService(null, directory, null, null, null);
    BackupService.Status status =
      service.restore(getClass().getResourceAsStream("/testbackups/upgrade_jar96_projects.budgetview"), null);
    assertEquals(BackupService.Status.TOO_OLD, status);
  }

  /** Formats encore lus, mais écrits en dernier par un jar d'avant la 5.0 : refusés d'après la version du jar. */
  public void testDecryptRefusesDataWrittenBeforeJar155() throws Exception {
    PasswordBasedEncryptor encryptor = passwordEncryptor("secret");
    try {
      EncryptToTransportDataAccess.decrypt(noIdUpdate(), versionInformation(154, encryptor), encryptor, model);
      fail();
    }
    catch (UnsupportedDataVersion e) {
      assertTrue(e.isTooOld());
      assertEquals("jar version 154", e.getDetail());
      assertEquals(Lang.get("data.load.error.tooOld"), e.getMessage());
    }

    assertEquals(1, EncryptToTransportDataAccess.decrypt(noIdUpdate(), versionInformation(155, encryptor),
                                                         encryptor, model).size());
    assertEquals(1, EncryptToTransportDataAccess.decrypt(noIdUpdate(), versionInformation(156, encryptor),
                                                         encryptor, model).size());
  }

  /** Sauvegarde du jar 154 aux formats actuels : refusée sans rien écrire (pas de DataAccess). */
  public void testRestoreOfBackupWrittenBeforeJar155() throws Exception {
    char[] autoLogPassword = "autologUser".toCharArray();
    File file = File.createTempFile("jar154", ".budgetview");
    file.deleteOnExit();
    ReadOnlyAccountDataManager.writeSnapshot(versionInformation(154, passwordEncryptor("autologUser")), file,
                                             autoLogPassword, 154L, System.currentTimeMillis());

    directory.add(PasswordBasedEncryptor.class, new FailingEncryptor());
    BackupService service = new BackupService(null, directory, null, null, null);
    try (InputStream stream = new FileInputStream(file)) {
      assertEquals(BackupService.Status.TOO_OLD, service.restore(stream, null));
    }
  }

  private static PasswordBasedEncryptor passwordEncryptor(String password) {
    return new MD5PasswordBasedEncryptor(EncryptToTransportDataAccess.salt, password.toCharArray(),
                                         EncryptToTransportDataAccess.count);
  }

  private static MapOfMaps<String, Integer, SerializedGlob> versionInformation(long jarVersion,
                                                                            PasswordBasedEncryptor encryptor) {
    GlobSerializer serializer = UserVersionInformation.TYPE.getProperty(SerializationManager.SERIALIZATION_PROPERTY);
    byte[] bytes = serializer.serializeData(
      GlobBuilder.init(UserVersionInformation.TYPE)
        .set(UserVersionInformation.ID, UserVersionInformation.SINGLETON_ID)
        .set(UserVersionInformation.CURRENT_SOFTWARE_VERSION, "4.0")
        .set(UserVersionInformation.CURRENT_JAR_VERSION, jarVersion)
        .set(UserVersionInformation.CURRENT_BANK_CONFIG_VERSION, 7L)
        .get());
    MapOfMaps<String, Integer, SerializedGlob> data = new MapOfMaps<String, Integer, SerializedGlob>();
    String name = UserVersionInformation.TYPE.getName();
    data.put(name, UserVersionInformation.SINGLETON_ID,
             new SerializedGlob(name, UserVersionInformation.SINGLETON_ID, serializer.getWriteVersion(),
                                encryptor.encrypt(bytes)));
    return data;
  }

  private static DataAccess.IdUpdater noIdUpdate() {
    return new DataAccess.IdUpdater() {
      public void update(IntegerField field, Integer lastAllocatedId) {
      }
    };
  }

  private void decrypt(MapOfMaps<String, Integer, SerializedGlob> data) {
    EncryptToTransportDataAccess.decrypt(new DataAccess.IdUpdater() {
      public void update(IntegerField field, Integer lastAllocatedId) {
      }
    }, data, new FailingEncryptor(), model);
  }

  private void assertReadable(GlobType type, int version) {
    EncryptToTransportDataAccess.checkVersion(type, serializer(type), version);
  }

  private void assertTooOld(GlobType type, int version) {
    try {
      EncryptToTransportDataAccess.checkVersion(type, serializer(type), version);
      fail(type.getName() + " V" + version);
    }
    catch (UnsupportedDataVersion e) {
      assertTrue(type.getName() + " V" + version, e.isTooOld());
    }
  }

  private void assertUnknown(GlobType type, int version) {
    try {
      EncryptToTransportDataAccess.checkVersion(type, serializer(type), version);
      fail(type.getName() + " V" + version);
    }
    catch (UnsupportedDataVersion e) {
      assertFalse(type.getName() + " V" + version, e.isTooOld());
    }
  }

  private GlobSerializer serializer(GlobType type) {
    return type.getProperty(SerializationManager.SERIALIZATION_PROPERTY);
  }

  /** Le contrôle se fait avant tout déchiffrement. */
  private static class FailingEncryptor implements PasswordBasedEncryptor {
    public byte[] encrypt(byte[] data) {
      throw new AssertionError("encrypt");
    }

    public byte[] decrypt(byte[] data) {
      throw new AssertionError("decrypt");
    }
  }
}
