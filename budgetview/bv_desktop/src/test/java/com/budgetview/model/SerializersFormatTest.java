package com.budgetview.model;

import com.budgetview.session.serialization.SerializationManager;
import com.budgetview.shared.model.Provider;
import com.budgetview.shared.utils.GlobSerializer;
import com.budgetview.utils.PicsouTestCase;
import org.globsframework.metamodel.Field;
import org.globsframework.metamodel.GlobType;
import org.globsframework.metamodel.fields.*;
import org.globsframework.model.Glob;
import org.globsframework.model.utils.GlobBuilder;
import org.globsframework.utils.serialization.SerializedByteArrayOutput;
import org.globsframework.utils.serialization.SerializedOutput;

import java.util.*;

/**
 * Format des données : aller-retour de chaque sérialiseur en version courante, et relecture des deux anciennes
 * versions gardées (RealAccount V2, TransactionImport V4), qu'aucune sauvegarde de test n'exerce.
 */
public class SerializersFormatTest extends PicsouTestCase {

  public void testEverySerializerRoundTripsInCurrentVersion() throws Exception {
    List<String> checked = new ArrayList<String>();
    for (GlobType type : model.getAll()) {
      GlobSerializer serializer = type.getProperty(SerializationManager.SERIALIZATION_PROPERTY, null);
      if (serializer == null) {
        continue;
      }
      Glob original = fill(type);
      byte[] written = serializer.serializeData(original);

      GlobBuilder builder = GlobBuilder.init(type);
      IntegerField key = (IntegerField)type.getKeyFields()[0];
      builder.set(key, original.get(key));
      serializer.deserializeData(serializer.getWriteVersion(), written, original.get(key), builder);
      Glob read = builder.get();

      // Tout ce qui est écrit est relu : réécrire la relecture redonne les mêmes octets
      assertTrue(type.getName(), Arrays.equals(written, serializer.serializeData(read)));
      // Et chaque champ relu a la valeur d'origine
      for (Field field : type.getFields()) {
        Object value = read.getValue(field);
        if (value != null && !(field instanceof BlobField)) {
          assertEquals(type.getName() + "." + field.getName(), original.getValue(field), value);
        }
      }
      checked.add(type.getName());
    }
    assertEquals(30, checked.size());
  }

  public void testRealAccountVersion2() throws Exception {
    // Format écrit avant la 5.0, encore présent dans les données de la 5.01
    SerializedByteArrayOutput bytes = new SerializedByteArrayOutput();
    SerializedOutput output = bytes.getOutput();
    output.writeInteger(4);                  // synchro, ignoré
    output.writeInteger(30);                 // banque
    output.writeUtf8String("bankId");        // ignoré
    output.writeInteger(31);                 // agence
    output.writeUtf8String("Agence centre");
    output.writeUtf8String("CHECKING");      // type OFX, ignoré
    output.writeUtf8String("http://url");    // ignoré
    output.writeUtf8String("org");           // ignoré
    output.writeUtf8String("fid");           // ignoré
    output.writeUtf8String("0123456");
    output.writeUtf8String("1234.56");
    output.writeDate(new Date(1400000000000L));
    output.writeUtf8String("Compte courant");
    output.writeInteger(1);                  // type de compte
    output.writeBoolean(false);              // épargne, ignoré
    output.writeInteger(12);                 // compte
    output.writeInteger(2);                  // carte
    output.writeInteger(345);                // opération
    output.writeBoolean(true);               // synchro, ignoré

    Glob read = read(RealAccount.TYPE, 2, bytes.toByteArray());
    assertEquals(30, read.get(RealAccount.BANK).intValue());
    assertEquals(31, read.get(RealAccount.BANK_ENTITY).intValue());
    assertEquals("Agence centre", read.get(RealAccount.BANK_ENTITY_LABEL));
    assertEquals("0123456", read.get(RealAccount.NUMBER));
    assertEquals("1234.56", read.get(RealAccount.POSITION));
    assertEquals(new Date(1400000000000L), read.get(RealAccount.POSITION_DATE));
    assertEquals("Compte courant", read.get(RealAccount.NAME));
    assertEquals(1, read.get(RealAccount.ACCOUNT_TYPE).intValue());
    assertEquals(12, read.get(RealAccount.ACCOUNT).intValue());
    assertEquals(2, read.get(RealAccount.CARD_TYPE).intValue());
    assertEquals(345, read.get(RealAccount.TRANSACTION_ID).intValue());
    assertEquals(Integer.valueOf(Provider.FILE_IMPORT.getId()), read.get(RealAccount.PROVIDER));
    assertNull(read.get(RealAccount.PROVIDER_ACCOUNT_ID));
  }

  public void testTransactionImportVersion4() throws Exception {
    SerializedByteArrayOutput bytes = new SerializedByteArrayOutput();
    SerializedOutput output = bytes.getOutput();
    output.writeUtf8String("releve.ofx");
    output.writeDate(new Date(1400000000000L));
    output.writeBytes(new byte[]{1, 2, 3});
    output.writeBoolean(true);

    Glob read = read(TransactionImport.TYPE, 4, bytes.toByteArray());
    assertEquals("releve.ofx", read.get(TransactionImport.SOURCE));
    assertEquals(new Date(1400000000000L), read.get(TransactionImport.IMPORT_DATE));
    assertTrue(Arrays.equals(new byte[]{1, 2, 3}, read.get(TransactionImport.FILE_CONTENT)));
    assertTrue(read.isTrue(TransactionImport.IS_WITH_SERIES));
    assertFalse(read.isTrue(TransactionImport.REPLACE_SERIES));
  }

  private Glob read(GlobType type, int version, byte[] data) {
    GlobSerializer serializer = type.getProperty(SerializationManager.SERIALIZATION_PROPERTY);
    assertTrue(serializer.canRead(version));
    GlobBuilder builder = GlobBuilder.init(type);
    IntegerField key = (IntegerField)type.getKeyFields()[0];
    builder.set(key, 7);
    serializer.deserializeData(version, data, 7, builder);
    return builder.get();
  }

  /** Une valeur non nulle et distincte par champ. */
  private static Glob fill(GlobType type) {
    GlobBuilder builder = GlobBuilder.init(type);
    int i = 1;
    for (Field field : type.getFields()) {
      i++;
      if (field instanceof IntegerField) {
        builder.set((IntegerField)field, 100 + i);
      }
      else if (field instanceof LinkField) {
        builder.set((LinkField)field, 100 + i);
      }
      else if (field instanceof StringField) {
        builder.set((StringField)field, "s" + i);
      }
      else if (field instanceof DoubleField) {
        builder.set((DoubleField)field, i + 0.25);
      }
      else if (field instanceof BooleanField) {
        builder.set((BooleanField)field, i % 2 == 0);
      }
      else if (field instanceof LongField) {
        builder.set((LongField)field, 1000L + i);
      }
      else if (field instanceof DateField) {
        builder.set((DateField)field, new Date(1400000000000L + i * 86400000L));
      }
      else if (field instanceof TimeStampField) {
        builder.set((TimeStampField)field, new Date(1400000000000L + i * 1000L));
      }
      else if (field instanceof BlobField) {
        builder.set((BlobField)field, new byte[]{(byte)i, 2, 3});
      }
      else {
        throw new AssertionError("field type not managed: " + field);
      }
    }
    return builder.get();
  }
}
