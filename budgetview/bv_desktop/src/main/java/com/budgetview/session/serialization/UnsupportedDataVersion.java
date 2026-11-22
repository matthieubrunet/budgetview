package com.budgetview.session.serialization;

import com.budgetview.utils.Lang;
import org.globsframework.utils.exceptions.InvalidState;

/**
 * Données dans un format que cette version ne lit pas : antérieur à la 5.0 (jar 155), ou inconnu (version plus
 * récente, données endommagées). Le message est celui montré à l'utilisateur ; le détail technique va au log.
 */
public class UnsupportedDataVersion extends InvalidState {

  private final boolean tooOld;
  private final String detail;

  private UnsupportedDataVersion(boolean tooOld, String detail) {
    super(Lang.get(tooOld ? "data.load.error.tooOld" : "data.load.error.unknownVersion"));
    this.tooOld = tooOld;
    this.detail = detail;
  }

  public static UnsupportedDataVersion tooOld(String detail) {
    return new UnsupportedDataVersion(true, detail);
  }

  public static UnsupportedDataVersion unknown(String detail) {
    return new UnsupportedDataVersion(false, detail);
  }

  /** Vrai si les données viennent d'une version antérieure à la 5.0, que la 5.01 sait encore lire. */
  public boolean isTooOld() {
    return tooOld;
  }

  public String getDetail() {
    return detail;
  }

  public String toString() {
    return getClass().getName() + ": " + (tooOld ? "too old" : "unknown") + " - " + detail;
  }
}
