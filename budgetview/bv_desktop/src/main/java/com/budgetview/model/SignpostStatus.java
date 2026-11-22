package com.budgetview.model;

import com.budgetview.model.util.TypeLoader;
import com.budgetview.shared.utils.GlobSerializer;
import org.globsframework.metamodel.Field;
import org.globsframework.metamodel.GlobType;
import org.globsframework.metamodel.annotations.DefaultInteger;
import org.globsframework.metamodel.annotations.Key;
import org.globsframework.metamodel.annotations.NoObfuscation;
import org.globsframework.metamodel.annotations.Target;
import org.globsframework.metamodel.fields.BooleanField;
import org.globsframework.metamodel.fields.IntegerField;
import org.globsframework.metamodel.fields.LinkField;
import org.globsframework.model.FieldSetter;
import org.globsframework.model.FieldValues;
import org.globsframework.model.Glob;
import org.globsframework.model.GlobRepository;
import org.globsframework.model.format.GlobPrinter;
import org.globsframework.utils.serialization.SerializedByteArrayOutput;
import org.globsframework.utils.serialization.SerializedInput;
import org.globsframework.utils.serialization.SerializedInputOutputFactory;
import org.globsframework.utils.serialization.SerializedOutput;
import java.util.Objects;

public class SignpostStatus {

  public static final Integer SINGLETON_ID = 0;
  public static org.globsframework.model.Key KEY;

  public static GlobType TYPE;

  @Key
  public static IntegerField ID;

  public static BooleanField INIT_STARTED;
  public static BooleanField WELCOME_SHOWN;

  @NoObfuscation
  public static BooleanField IMPORT_STARTED;
  public static BooleanField GOTO_CATEGORIZATION_DONE;
  @NoObfuscation
  public static BooleanField CATEGORIZATION_SELECTION_DONE;
  @NoObfuscation
  public static BooleanField CATEGORIZATION_AREA_SELECTION_DONE;
  @NoObfuscation
  public static BooleanField FIRST_CATEGORIZATION_DONE;
  @NoObfuscation
  public static BooleanField CATEGORIZATION_SKIPPED;
  @NoObfuscation
  public static BooleanField GOTO_BUDGET_SHOWN;
  public static BooleanField GOTO_BUDGET_DONE;
  public static BooleanField SERIES_AMOUNT_SHOWN;
  public static BooleanField SERIES_AMOUNT_DONE;
  public static BooleanField FIRST_RECONCILIATION_SHOWN;
  public static BooleanField FIRST_RECONCILIATION_DONE;
  public static BooleanField CREATED_TRANSACTIONS_MANUALLY;

  @Target(SignpostSectionType.class)
  @DefaultInteger(0)
  public static LinkField CURRENT_SECTION;

  // Reference series for "edit amount" and "edit periodicity" steps
  public static IntegerField AMOUNT_SERIES;
  public static IntegerField PERIODICITY_SERIES;

  static {
    TypeLoader.init(SignpostStatus.class, "signpostStatus");
    KEY = org.globsframework.model.Key.create(TYPE, SINGLETON_ID);
  }

  public static void init(GlobRepository repository) {
    repository.startChangeSet();
    try {
      setCompleted(SignpostStatus.IMPORT_STARTED, repository, repository.contains(Transaction.TYPE));
      Glob status = repository.get(KEY);
      if (status.get(CURRENT_SECTION) == SignpostSectionType.NOT_STARTED.getId()) {
        repository.update(KEY, CURRENT_SECTION, SignpostSectionType.IMPORT.id);
      }
    }
    finally {
      repository.completeChangeSet();
    }
  }

  public static void print(GlobRepository repository) {
    Glob status = repository.find(SignpostStatus.KEY);
    if (status != null) {
      GlobPrinter.print(status);
    }
  }

  public static boolean isCompleted(BooleanField completionField, GlobRepository repository) {
    Glob status = repository.find(KEY);
    return (status != null) && status.isTrue(completionField);
  }

  public static SignpostSectionType getCurrentSection(GlobRepository repository) {
    return SignpostSectionType.getType(repository.get(KEY).get(CURRENT_SECTION));
  }
  
  public static void setCompleted(BooleanField completionField, GlobRepository repository) {
    setCompleted(completionField, repository, true);
  }

  public static void setCompleted(BooleanField completionField, GlobRepository repository, boolean value) {
    repository.findOrCreate(KEY);
    repository.update(KEY, completionField, value);
  }

  public static void setAllCompleted(GlobRepository repository) {
    repository.startChangeSet();
    try {
      repository.findOrCreate(KEY);
      for (Field field : TYPE.getFields()) {
        if (field instanceof BooleanField) {
          repository.update(KEY, field, Boolean.TRUE);
        }
      }
      setInitialGuidanceCompleted(repository);
    }
    finally {
      repository.completeChangeSet();
    }
  }

  public static void setAllBeforeBudgetCompleted(GlobRepository repository) {
    repository.startChangeSet();
    setCompleted(CATEGORIZATION_SELECTION_DONE, repository);
    setCompleted(CATEGORIZATION_AREA_SELECTION_DONE, repository);
    setCompleted(FIRST_CATEGORIZATION_DONE, repository);
    setCompleted(GOTO_CATEGORIZATION_DONE, repository);
    setCompleted(INIT_STARTED, repository);
    setCompleted(IMPORT_STARTED, repository);
    repository.completeChangeSet();
  }

  public static boolean isOnboardingCompleted(GlobRepository repository) {
    return isOnboardingCompleted(repository.find(KEY));
  }

  public static boolean isOnboardingCompleted(Glob status) {
    return (status != null) && Objects.equals(status.get(CURRENT_SECTION), SignpostSectionType.COMPLETED.getId());
  }

  public static void setInitialGuidanceCompleted(GlobRepository repository) {
    repository.findOrCreate(KEY);
    repository.update(KEY, CURRENT_SECTION, SignpostSectionType.COMPLETED.getId());
  }

  public static void setAmountSeriesKey(org.globsframework.model.Key seriesKey,
                                        GlobRepository repository) {
    repository.findOrCreate(KEY);
    repository.update(KEY, AMOUNT_SERIES, seriesKey.get(Series.ID));
  }

  public static void setPeriodicitySeriesKey(org.globsframework.model.Key seriesKey,
                                             GlobRepository repository) {
    repository.findOrCreate(KEY);
    repository.update(KEY, PERIODICITY_SERIES, seriesKey.get(Series.ID));
  }

  public static void setSection(SignpostSectionType section, GlobRepository repository) {
    repository.startChangeSet();
    try {
      repository.findOrCreate(KEY);
      repository.setTarget(SignpostStatus.KEY,
                           SignpostStatus.CURRENT_SECTION,
                           section.getKey());
    }
    finally {
      repository.completeChangeSet();
    }
  }

  public static boolean isSectionCompleted(SignpostSectionType type, GlobRepository repository) {
    Glob status = repository.find(KEY);
    if (status == null) {
      return false;
    }
    SignpostSectionType current = SignpostSectionType.getType(status.get(CURRENT_SECTION));
    return (current.id >= type.id);
  }

  public static class Serializer implements GlobSerializer {

    public int getWriteVersion() {
      return 10;
    }

    public boolean shouldBeSaved(GlobRepository repository, FieldValues fieldValues) {
      return true;
    }

    public void deserializeData(int version, byte[] data, Integer id, FieldSetter fieldSetter) {
      deserializeDataV10(fieldSetter, data);
    }

    public byte[] serializeData(FieldValues values) {
      SerializedByteArrayOutput serializedByteArrayOutput = new SerializedByteArrayOutput();
      SerializedOutput outputStream = serializedByteArrayOutput.getOutput();
      outputStream.writeBoolean(values.get(IMPORT_STARTED));
      outputStream.writeBoolean(values.get(WELCOME_SHOWN));
      outputStream.writeBoolean(values.get(INIT_STARTED));
      outputStream.writeBoolean(values.get(GOTO_CATEGORIZATION_DONE));
      outputStream.writeBoolean(values.get(CATEGORIZATION_SELECTION_DONE));
      outputStream.writeBoolean(values.get(CATEGORIZATION_AREA_SELECTION_DONE));
      outputStream.writeBoolean(values.get(GOTO_BUDGET_SHOWN));
      outputStream.writeBoolean(values.get(GOTO_BUDGET_DONE));
      outputStream.writeBoolean(values.get(SERIES_AMOUNT_SHOWN));
      outputStream.writeBoolean(values.get(SERIES_AMOUNT_DONE));
      outputStream.writeInteger(values.get(AMOUNT_SERIES));
      outputStream.writeInteger(values.get(PERIODICITY_SERIES));
      outputStream.writeBoolean(values.get(FIRST_CATEGORIZATION_DONE));
      outputStream.writeBoolean(values.get(CATEGORIZATION_SKIPPED));
      outputStream.writeInteger(values.get(CURRENT_SECTION));
      outputStream.writeBoolean(values.get(FIRST_RECONCILIATION_SHOWN));
      outputStream.writeBoolean(values.get(FIRST_RECONCILIATION_DONE));
      outputStream.writeBoolean(values.get(CREATED_TRANSACTIONS_MANUALLY));
      return serializedByteArrayOutput.toByteArray();
    }

    private void deserializeDataV10(FieldSetter fieldSetter, byte[] data) {
      SerializedInput input = SerializedInputOutputFactory.init(data);
      fieldSetter.set(IMPORT_STARTED, input.readBoolean());
      fieldSetter.set(WELCOME_SHOWN, input.readBoolean());
      fieldSetter.set(INIT_STARTED, input.readBoolean());
      fieldSetter.set(GOTO_CATEGORIZATION_DONE, input.readBoolean());
      fieldSetter.set(CATEGORIZATION_SELECTION_DONE, input.readBoolean());
      fieldSetter.set(CATEGORIZATION_AREA_SELECTION_DONE, input.readBoolean());
      fieldSetter.set(GOTO_BUDGET_SHOWN, input.readBoolean());
      fieldSetter.set(GOTO_BUDGET_DONE, input.readBoolean());
      fieldSetter.set(SERIES_AMOUNT_SHOWN, input.readBoolean());
      fieldSetter.set(SERIES_AMOUNT_DONE, input.readBoolean());
      fieldSetter.set(AMOUNT_SERIES, input.readInteger());
      fieldSetter.set(PERIODICITY_SERIES, input.readInteger());
      fieldSetter.set(FIRST_CATEGORIZATION_DONE, input.readBoolean());
      fieldSetter.set(CATEGORIZATION_SKIPPED, input.readBoolean());
      fieldSetter.set(CURRENT_SECTION, input.readInteger());
      fieldSetter.set(FIRST_RECONCILIATION_SHOWN, input.readBoolean());
      fieldSetter.set(FIRST_RECONCILIATION_DONE, input.readBoolean());
      fieldSetter.set(CREATED_TRANSACTIONS_MANUALLY, input.readBoolean());
    }
  }
}
