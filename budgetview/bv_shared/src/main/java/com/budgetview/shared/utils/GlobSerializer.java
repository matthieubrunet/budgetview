package com.budgetview.shared.utils;

import org.globsframework.model.FieldSetter;
import org.globsframework.model.FieldValues;
import org.globsframework.model.GlobRepository;

public interface GlobSerializer {

  boolean shouldBeSaved(GlobRepository repository, FieldValues fieldValues);

  byte[] serializeData(FieldValues fieldValues);

  void deserializeData(int version, byte[] data, Integer id, FieldSetter fieldSetter);

  int getWriteVersion();

  /**
   * Versions que ce sérialiseur sait relire. Par défaut, la seule version écrite : celle de la 5.0 et de la 5.01,
   * restée la même depuis. Une version plus ancienne est antérieure à la 5.0 et refusée à la lecture.
   */
  default boolean canRead(int version) {
    return version == getWriteVersion();
  }
}
