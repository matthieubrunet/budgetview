package com.budgetview.model;

import junit.framework.TestCase;
import org.globsframework.model.Glob;
import org.globsframework.model.utils.GlobBuilder;
import org.globsframework.utils.serialization.SerializedByteArrayOutput;
import org.globsframework.utils.serialization.SerializedOutput;

/** Format de BankEntity : l'URL d'une agence créée par l'utilisateur survit au rechargement. */
public class BankEntitySerializerTest extends TestCase {

  private final BankEntity.Serializer serializer = new BankEntity.Serializer();

  public void testRoundTripKeepsUrl() throws Exception {
    Glob entity = GlobBuilder.init(BankEntity.TYPE)
      .set(BankEntity.ID, 12)
      .set(BankEntity.BANK, 7)
      .set(BankEntity.LABEL, "Mon agence")
      .set(BankEntity.URL, "https://banque.example")
      .get();

    assertEquals(3, serializer.getWriteVersion());
    Glob read = read(serializer.getWriteVersion(), serializer.serializeData(entity), 12);

    assertEquals(7, read.get(BankEntity.BANK).intValue());
    assertEquals("Mon agence", read.get(BankEntity.LABEL));
    assertEquals("https://banque.example", read.get(BankEntity.URL));
  }

  public void testVersion2WrittenWithUrl() throws Exception {
    // Écrit par la 5.0 à la 6.0.1 : version annoncée 2, URL présente
    SerializedByteArrayOutput bytes = new SerializedByteArrayOutput();
    SerializedOutput output = bytes.getOutput();
    output.writeInteger(7);
    output.writeUtf8String("Mon agence");
    output.writeUtf8String("https://banque.example");

    Glob read = read(2, bytes.toByteArray(), 12);
    assertEquals(7, read.get(BankEntity.BANK).intValue());
    assertEquals("Mon agence", read.get(BankEntity.LABEL));
    assertEquals("https://banque.example", read.get(BankEntity.URL));
  }

  public void testVersion2WrittenWithoutUrl() throws Exception {
    // Écrit avant l'ajout de l'URL (2011)
    SerializedByteArrayOutput bytes = new SerializedByteArrayOutput();
    SerializedOutput output = bytes.getOutput();
    output.writeInteger(7);
    output.writeUtf8String("Mon agence");

    Glob read = read(2, bytes.toByteArray(), 12);
    assertEquals(7, read.get(BankEntity.BANK).intValue());
    assertEquals("Mon agence", read.get(BankEntity.LABEL));
    assertNull(read.get(BankEntity.URL));
  }

  private Glob read(int version, byte[] data, int id) {
    GlobBuilder builder = GlobBuilder.init(BankEntity.TYPE).set(BankEntity.ID, id);
    serializer.deserializeData(version, data, id, builder);
    return builder.get();
  }
}
