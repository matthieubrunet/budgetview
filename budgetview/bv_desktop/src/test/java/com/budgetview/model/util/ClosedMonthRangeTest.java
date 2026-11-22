package com.budgetview.model.util;

import junit.framework.Assert;
import junit.framework.TestCase;

import java.security.InvalidParameterException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ClosedMonthRangeTest extends TestCase {
  public void test() throws Exception {
    ClosedMonthRange range1 = new ClosedMonthRange(201106, 201206);

    check(new ClosedMonthRange(201108, 201206),
          range1.intersection(new ClosedMonthRange(201108, 201206)));

    check(new ClosedMonthRange(201106, 201206),
          range1.intersection(new ClosedMonthRange(201104, 201208)));

    check(new ClosedMonthRange(201108, 201204),
          range1.intersection(new ClosedMonthRange(201108, 201204)));

    check(new ClosedMonthRange(201112, 201112),
          range1.intersection(new ClosedMonthRange(201112, 201112)));
  }

  public void testMonthsAcrossYears() throws Exception {
    ClosedMonthRange range = new ClosedMonthRange(201111, 201202);
    assertEquals(Arrays.asList(201111, 201112, 201201, 201202), range.asList());

    List<Integer> iterated = new ArrayList<Integer>();
    for (int month : range) {
      iterated.add(month);
    }
    assertEquals(range.asList(), iterated);

    assertEquals(Arrays.asList(201112), new ClosedMonthRange(201112, 201112).asList());
  }

  public void testMinAfterMaxIsRefused() throws Exception {
    try {
      new ClosedMonthRange(201202, 201111);
      fail();
    }
    catch (InvalidParameterException e) {
    }
  }

  /**
   * Figé : deux plages disjointes lèvent une exception. Seul appelant, l'impression du budget croise l'année ou les
   * mois autour du mois courant avec la table des mois, qui les contient toujours.
   */
  public void testDisjointIntersectionIsRefused() throws Exception {
    try {
      new ClosedMonthRange(201101, 201106).intersection(new ClosedMonthRange(201201, 201206));
      fail();
    }
    catch (InvalidParameterException e) {
    }
  }

  /**
   * Défaut figé, sans effet : length() est l'écart entre les bornes, sans le dernier mois (3 pour 4 mois). Il n'a
   * plus d'appelant depuis la suppression de la migration 4.0, qui en avait souffert (lot F3b, 734be1f73).
   */
  public void testLengthDoesNotCountLastMonth() throws Exception {
    assertEquals(3, new ClosedMonthRange(201111, 201202).length());
    assertEquals(0, new ClosedMonthRange(201112, 201112).length());
  }

  private void check(ClosedMonthRange expected, ClosedMonthRange actual) {
    if (!expected.equals(actual)) {
      Assert.fail("Actual: " + actual);
    }
  }

}
