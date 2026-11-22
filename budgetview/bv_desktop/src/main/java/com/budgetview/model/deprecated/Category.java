package com.budgetview.model.deprecated;

import com.budgetview.model.util.TypeLoader;
import com.budgetview.utils.Lang;
import org.globsframework.metamodel.GlobType;
import org.globsframework.metamodel.annotations.Key;
import org.globsframework.metamodel.annotations.NamingField;
import org.globsframework.metamodel.annotations.Target;
import org.globsframework.metamodel.fields.BooleanField;
import org.globsframework.metamodel.fields.IntegerField;
import org.globsframework.metamodel.fields.LinkField;
import org.globsframework.metamodel.fields.StringField;
import org.globsframework.model.Glob;
import org.globsframework.model.GlobRepository;

/**
 * @deprecated Type retiré ; gardé tant que UpgradeTrigger.deleteDeprecatedGlobs le cite
 * (partie B du chantier « Formats et migrations d'avant la 5.0 »). Plus sérialisé : ignoré à la lecture.
 */
@Deprecated
public class Category {

  public static GlobType TYPE;

  @Key
  public static IntegerField ID;

  public static StringField NAME;

  @NamingField
  public static StringField INNER_NAME;

  @Target(Category.class)
  public static LinkField MASTER;

  public static BooleanField SYSTEM;

  static {
    TypeLoader.init(Category.class, "category");
  }

  public static String getName(Integer categoryId, GlobRepository repository) {
    Glob category = repository.get(org.globsframework.model.Key.create(TYPE, categoryId));
    String name = category.get(NAME);
    if (name != null) {
      return name;
    }

    String innerName = category.get(Category.INNER_NAME);
    String translation = Lang.find("category." + innerName);
    if (translation != null) {
      return translation;
    }

    return innerName;
  }

}
