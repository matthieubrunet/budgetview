package com.budgetview.persistence.direct;

import com.budgetview.client.serialization.GlobCollectionSerializer;
import com.budgetview.session.serialization.SerializedGlob;
import com.budgetview.session.serialization.UnsupportedDataVersion;
import junit.framework.TestCase;
import com.budgetview.client.serialization.SerializableDeltaGlobSerializer;
import com.budgetview.session.serialization.SerializedDelta;
import com.budgetview.session.serialization.SerializedDeltaState;
import org.globsframework.utils.Files;
import org.globsframework.utils.collections.MapOfMaps;
import org.globsframework.utils.collections.MultiMap;
import org.globsframework.utils.TestUtils;
import org.globsframework.utils.serialization.SerializedByteArrayOutput;
import org.globsframework.utils.serialization.SerializedInputOutputFactory;
import org.globsframework.utils.serialization.SerializedOutput;
import org.prevayler.implementation.PrevaylerDirectory;
import com.budgetview.persistence.prevayler.AccountDataManager;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.List;

public class DirectAccountDataManagerTest extends TestCase {
  private static final String PATH = "tmp/test_prevayler_direct";
  private DirectAccountDataManager directAccountDataManager;

  protected void setUp() throws Exception {
    super.setUp();
    Files.deleteWithSubtree(new File(PATH));
  }

  protected void tearDown() throws Exception {
    super.tearDown();
    directAccountDataManager.close();
  }

  public void testDeltaOnUserData() throws Exception {
    directAccountDataManager = new DirectAccountDataManager(PATH, false);
    Integer userId = 123;
    SerializedOutput initialOutput = SerializedInputOutputFactory.init(new ByteArrayOutputStream());
    directAccountDataManager.getUserData(initialOutput, userId);
    SerializedByteArrayOutput output = new SerializedByteArrayOutput();
    MultiMap<String, SerializedDelta> globMultiMap = new MultiMap<String, SerializedDelta>();
    createDelta(globMultiMap, 1, "A", SerializedDeltaState.CREATED);
    SerializableDeltaGlobSerializer.serialize(output.getOutput(), globMultiMap);
    directAccountDataManager.updateUserData(output.getInput(), userId);

    SerializedByteArrayOutput actualOutput = new SerializedByteArrayOutput();
    directAccountDataManager.getUserData(actualOutput.getOutput(), userId);
    GlobCollectionSerializer globCollectionSerializer = new GlobCollectionSerializer();
    MapOfMaps<String, Integer, SerializedGlob> data = new MapOfMaps<String, Integer, SerializedGlob>();
    GlobCollectionSerializer.deserialize(actualOutput.getInput(), data);
    assertEquals(1, data.get("A").size());
    assertEquals(1, data.get("A").get(1).getVersion());
  }

  public void testTakeSnapshot() throws Exception {
    directAccountDataManager = new DirectAccountDataManager(PATH, false);
    directAccountDataManager.setCountFileNotToDelete(1);
    Integer userId = 123;
    SerializedOutput initialOutput = SerializedInputOutputFactory.init(new ByteArrayOutputStream());
    directAccountDataManager.getUserData(initialOutput, userId);
    SerializedByteArrayOutput output = new SerializedByteArrayOutput();
    MultiMap<String, SerializedDelta> globMultiMap = new MultiMap<String, SerializedDelta>();
    createDelta(globMultiMap, 1, "A", SerializedDeltaState.CREATED);
    createDelta(globMultiMap, 2, "A", SerializedDeltaState.CREATED);
    SerializableDeltaGlobSerializer.serialize(output.getOutput(), globMultiMap);
    directAccountDataManager.updateUserData(output.getInput(), userId);
    directAccountDataManager.close();

    directAccountDataManager = new DirectAccountDataManager(PATH, false);
    directAccountDataManager.setCountFileNotToDelete(2);
    initialOutput = SerializedInputOutputFactory.init(new ByteArrayOutputStream());
    directAccountDataManager.getUserData(initialOutput, userId);
    createDelta(globMultiMap, 3, "A", SerializedDeltaState.UPDATED);
    SerializableDeltaGlobSerializer.serialize(output.getOutput(), globMultiMap);
    directAccountDataManager.updateUserData(output.getInput(), userId);

    String pathForUser = PATH + "/" + userId.toString();
    TestUtils.assertSetEquals(new String[]{"0000000000000000002.journal", "0000000000000000001.journal"},
                              new File(pathForUser).list());

    directAccountDataManager.takeSnapshot(userId);

    globMultiMap.clear();
    createDelta(globMultiMap, 2, "A", SerializedDeltaState.UPDATED);
    createDelta(globMultiMap, 3, "A", SerializedDeltaState.DELETED);
    SerializableDeltaGlobSerializer.serialize(output.getOutput(), globMultiMap);
    directAccountDataManager.updateUserData(output.getInput(), userId);

    PrevaylerDirectory directory = new PrevaylerDirectory(pathForUser);
    File permanent = directory.snapshotFile(3, "snapshot");
    checkSnapshot(directAccountDataManager, permanent);

    TestUtils.assertSetEquals(new String[]{"0000000000000000003.snapshot", "0000000000000000002.journal",
                                           "0000000000000000001.journal", "0000000000000000003.journal"},
                              new File(pathForUser).list());
    directAccountDataManager.takeSnapshot(userId);
    permanent = directory.snapshotFile(4, "snapshot");
    checkSnapshot(directAccountDataManager, permanent);
    TestUtils.assertSetEquals(new String[]{"0000000000000000004.snapshot", "0000000000000000003.snapshot",
                                           "0000000000000000003.journal"},
                              new File(pathForUser).list());
    directAccountDataManager.close();
    continueWriting(pathForUser);
  }

  /** Un snapshot illisible (en-tête inconnu) n'est pas proposé à la restauration, les autres si. */
  public void testSnapshotInfosSkipUnreadableSnapshot() throws Exception {
    directAccountDataManager = new DirectAccountDataManager(PATH, false);
    Integer userId = 123;
    File userDir = new File(PATH + "/" + userId);
    userDir.mkdirs();
    ReadOnlyAccountDataManager.writeSnapshot(new MapOfMaps<String, Integer, SerializedGlob>(),
                                             new File(userDir, "0000000000000000002.snapshot"), null, 156, 1000L);
    SerializedByteArrayOutput unknown = new SerializedByteArrayOutput();
    unknown.getOutput().writeJavaString("9");
    java.nio.file.Files.write(new File(userDir, "0000000000000000003.snapshot").toPath(), unknown.toByteArray());

    List<AccountDataManager.SnapshotInfo> infos = directAccountDataManager.getSnapshotInfos(userId);
    assertEquals(1, infos.size());
    assertEquals("0000000000000000002.snapshot", infos.get(0).fileName);
  }

  /** Journal d'avant 2009 (en-tête « Tr ») : refusé comme trop ancien. */
  public void testOldJournalHeaderIsTooOld() throws Exception {
    directAccountDataManager = new DirectAccountDataManager(PATH, false);
    Integer userId = 123;
    File userDir = new File(PATH + "/" + userId);
    userDir.mkdirs();
    SerializedByteArrayOutput journal = new SerializedByteArrayOutput();
    journal.getOutput().writeJavaString("Tr");
    journal.getOutput().write(1L);
    java.nio.file.Files.write(new File(userDir, "0000000000000000001.journal").toPath(), journal.toByteArray());
    try {
      directAccountDataManager.getUserData(new SerializedByteArrayOutput().getOutput(), userId);
      fail();
    }
    catch (UnsupportedDataVersion e) {
      assertTrue(e.isTooOld());
    }
  }

  public void testTakeSnapshotVersionIfNoJournal() throws Exception {
    directAccountDataManager = new DirectAccountDataManager(PATH, false);
    directAccountDataManager.setCountFileNotToDelete(3);
    Integer userId = 123;
    SerializedOutput initialOutput = SerializedInputOutputFactory.init(new ByteArrayOutputStream());
    directAccountDataManager.getUserData(initialOutput, userId);
    SerializedByteArrayOutput output = new SerializedByteArrayOutput();
    MultiMap<String, SerializedDelta> globMultiMap = new MultiMap<String, SerializedDelta>();
    createDelta(globMultiMap, 1, "A", SerializedDeltaState.CREATED);
    createDelta(globMultiMap, 2, "A", SerializedDeltaState.CREATED);
    SerializableDeltaGlobSerializer.serialize(output.getOutput(), globMultiMap);
    directAccountDataManager.updateUserData(output.getInput(), userId);
    directAccountDataManager.close();

    directAccountDataManager = new DirectAccountDataManager(PATH, false);
    directAccountDataManager.setCountFileNotToDelete(3);
    userId = 123;
    initialOutput = SerializedInputOutputFactory.init(new ByteArrayOutputStream());
    directAccountDataManager.getUserData(initialOutput, userId);
    output = new SerializedByteArrayOutput();
    globMultiMap = new MultiMap<String, SerializedDelta>();
    createDelta(globMultiMap, 3, "A", SerializedDeltaState.CREATED);
    createDelta(globMultiMap, 4, "A", SerializedDeltaState.CREATED);
    SerializableDeltaGlobSerializer.serialize(output.getOutput(), globMultiMap);
    directAccountDataManager.updateUserData(output.getInput(), userId);
    directAccountDataManager.takeSnapshot(userId);
    directAccountDataManager.close();

    assertTrue(new File(PATH + "/" + userId + "/0000000000000000002.journal").delete());

    directAccountDataManager = new DirectAccountDataManager(PATH, false);
    directAccountDataManager.setCountFileNotToDelete(3);
    userId = 123;
    initialOutput = SerializedInputOutputFactory.init(new ByteArrayOutputStream());
    directAccountDataManager.getUserData(initialOutput, userId);
    output = new SerializedByteArrayOutput();
    globMultiMap = new MultiMap<String, SerializedDelta>();
    createDelta(globMultiMap, 5, "A", SerializedDeltaState.CREATED);
    createDelta(globMultiMap, 6, "A", SerializedDeltaState.CREATED);
    SerializableDeltaGlobSerializer.serialize(output.getOutput(), globMultiMap);
    directAccountDataManager.updateUserData(output.getInput(), userId);
    assertTrue(new File(PATH + "/" + userId + "/0000000000000000003.journal").exists());

    directAccountDataManager.takeSnapshot(userId);
    assertTrue(new File(PATH + "/" + userId + "/0000000000000000004.snapshot").exists());
    
  }

  private void checkSnapshot(DirectAccountDataManager directAccountDataManager, File permanent) {
    assertNotNull(permanent);
    MapOfMaps<String, Integer, SerializedGlob> data = new MapOfMaps<String, Integer, SerializedGlob>();
    directAccountDataManager.readSnapshot(data, permanent);
    assertEquals(2, data.size());
    assertNotNull(data.get("A", 1));
    assertNotNull(data.get("A", 2));
  }

  private void continueWriting(String pathForUser) {
    directAccountDataManager = new DirectAccountDataManager(PATH, false);
    directAccountDataManager.setCountFileNotToDelete(2);
    Integer userId = 123;
    SerializedOutput initialOutput = SerializedInputOutputFactory.init(new ByteArrayOutputStream());
    directAccountDataManager.getUserData(initialOutput, userId);
    SerializableDeltaGlobSerializer serializableDeltaGlobSerializer = new SerializableDeltaGlobSerializer();
    SerializedByteArrayOutput output = new SerializedByteArrayOutput();
    MultiMap<String, SerializedDelta> globMultiMap = new MultiMap<String, SerializedDelta>();
    createDelta(globMultiMap, 3, "A", SerializedDeltaState.CREATED);
    createDelta(globMultiMap, 1, "B", SerializedDeltaState.CREATED);
    SerializableDeltaGlobSerializer.serialize(output.getOutput(), globMultiMap);
    directAccountDataManager.updateUserData(output.getInput(), userId);
    TestUtils.assertSetEquals(new String[]{"0000000000000000004.snapshot", "0000000000000000003.snapshot",
                                           "0000000000000000003.journal", "0000000000000000004.journal"},
                              new File(pathForUser).list());

    directAccountDataManager.takeSnapshot(userId);
    TestUtils.assertSetEquals(new String[]{"0000000000000000005.snapshot", "0000000000000000004.snapshot",
                                           "0000000000000000004.journal"},
                              new File(pathForUser).list());
    directAccountDataManager.getUserData(initialOutput, userId);
    output = new SerializedByteArrayOutput();
    globMultiMap = new MultiMap<String, SerializedDelta>();
    createDelta(globMultiMap, 3, "A", SerializedDeltaState.DELETED);
    createDelta(globMultiMap, 1, "B", SerializedDeltaState.UPDATED);
    SerializableDeltaGlobSerializer.serialize(output.getOutput(), globMultiMap);
    directAccountDataManager.updateUserData(output.getInput(), userId);
    directAccountDataManager.close();
    directAccountDataManager = new DirectAccountDataManager(PATH, false);
    directAccountDataManager.setCountFileNotToDelete(1);
    SerializedByteArrayOutput actualOutput = new SerializedByteArrayOutput();
    directAccountDataManager.getUserData(actualOutput.getOutput(), userId);
    GlobCollectionSerializer globCollectionSerializer = new GlobCollectionSerializer();
    MapOfMaps<String, Integer, SerializedGlob> data = new MapOfMaps<String, Integer, SerializedGlob>();
    GlobCollectionSerializer.deserialize(actualOutput.getInput(), data);
    assertEquals(1, data.get("B").size());
    assertEquals(1, data.get("B").get(1).getVersion());
  }

  private SerializedDelta createDelta(MultiMap<String, SerializedDelta> globMultiMap, int id,
                                      String globTypeName, SerializedDeltaState deltaState) {
    SerializedDelta deltaGlob = new SerializedDelta(id);
    deltaGlob.setState(deltaState);
    deltaGlob.setVersion(1);
    deltaGlob.setData("sdf".getBytes());
    globMultiMap.put(globTypeName, deltaGlob);
    return deltaGlob;
  }

}
