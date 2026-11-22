package com.budgetview.model.deprecated;

import com.budgetview.model.util.TypeLoader;
import org.globsframework.metamodel.GlobType;
import org.globsframework.metamodel.annotations.DefaultDouble;
import org.globsframework.metamodel.annotations.Key;
import org.globsframework.metamodel.fields.DoubleField;
import org.globsframework.metamodel.fields.IntegerField;
import org.globsframework.model.Glob;
import org.globsframework.model.GlobRepository;

/**
 * @deprecated Type retiré ; gardé tant que UpgradeTrigger.deleteDeprecatedGlobs le cite
 * (partie B du chantier « Formats et migrations d'avant la 5.0 »). Plus sérialisé : ignoré à la lecture.
 */
@Deprecated
public class AccountPositionThreshold {
  public static final Integer SINGLETON_ID = 0;
  public static org.globsframework.model.Key KEY;

  public static GlobType TYPE;

  @Key
  public static IntegerField ID;

  @DefaultDouble(0.0)
  public static DoubleField THRESHOLD;

  @DefaultDouble(50.0)
  public static DoubleField THRESHOLD_FOR_WARN;

  static {
    TypeLoader.init(AccountPositionThreshold.class, "accountBalanceLimit");
    KEY = org.globsframework.model.Key.create(TYPE, SINGLETON_ID);
  }

  public static Double getValue(GlobRepository repository) {
    Glob limit = repository.find(KEY);
    if (limit == null) {
      return null;
    }
    Double value = limit.get(THRESHOLD);
    if (value == null) {
      return 0.0;
    }
    return value;
  }

}
