package com.budgetview.model;

import com.budgetview.utils.Lang;
import junit.framework.TestCase;
import org.globsframework.utils.Dates;
import org.globsframework.utils.TestUtils;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.TimeZone;

public class MonthTest extends TestCase {

  public void test() throws Exception {
    assertEquals(2006, Month.toYear(200601));
    assertEquals(1, Month.toMonth(200601));
  }

  public void testNext() throws Exception {
    assertEquals(200602, Month.next(200601));
    assertEquals(200512, Month.next(200511));
    assertEquals(200701, Month.next(200612));

    assertEquals(200703, Month.next(200610, 5));
    assertEquals(200712, Month.next(200612, 12));
    assertEquals(200901, Month.next(200612, 25));
    assertEquals(201612, Month.next(200612, 12 * 10));
    assertEquals(201701, Month.next(200612, 12 * 10 + 1));
  }

  public void testPrevious() throws Exception {
    assertEquals(200601, Month.previous(200602));
    assertEquals(200511, Month.previous(200512));
    assertEquals(200612, Month.previous(200701));

    assertEquals(200910, Month.previous(201001, 3));
    assertEquals(200810, Month.previous(201001, 15));
    assertEquals(200001, Month.previous(201001, 12 * 10));
    assertEquals(200002, Month.previous(201001, 12 * 10 - 1));
    assertEquals(199912, Month.previous(201001, 12 * 10 + 1));
  }

  public void testRange() throws Exception {
    Iterator<Integer> iter = Month.range(200611, 200702).iterator();
    assertEquals(200611, iter.next().intValue());
    assertEquals(200612, iter.next().intValue());
    assertEquals(200701, iter.next().intValue());
    assertEquals(200702, iter.next().intValue());
    assertFalse(iter.hasNext());
  }

  public void testRangeOutOfBonds() throws Exception {
    Iterator<Integer> iter = Month.range(200611, 200611).iterator();
    assertEquals(200611, iter.next().intValue());
    assertFalse(iter.hasNext());
    try {
      iter.next();
      fail();
    }
    catch (NoSuchElementException e) {
    }
  }

  public void testToInt() throws Exception {
    assertEquals(20080618, Month.toInt(200806, 18));
    assertEquals(200806, Month.intToMonthId(20080618));
    assertEquals(18, Month.intToDay(20080618));
  }

  public void testCreateMonth() throws Exception {
    TestUtils.assertEquals(Month.createMonths(200807, 200810), 200807, 200808, 200809, 200810);
  }

  public void testCreateMonthWithFirst() throws Exception {
    TestUtils.assertEquals(Month.createCountMonthsWithFirst(200807, 3), 200807, 200808, 200809, 200810);
  }

  public void testMonthDistance() throws Exception {
    assertEquals(4, Month.distance(200811, 200903));
    assertEquals(13, Month.distance(200811, 200912));
    assertEquals(-4, Month.distance(200903, 200811));
    assertEquals(-13, Month.distance(200912, 200811));
  }

  public void testDaysDistance() throws Exception {
    assertEquals(0, Month.distance(201205, 20, 201205, 20));

    assertEquals(4, Month.distance(201205, 20, 201205, 24));
    assertEquals(4, Month.distance(201205, 24, 201205, 20));

    assertEquals(1, Month.distance(201205, 31, 201206, 1));
    assertEquals(1, Month.distance(201206, 1, 201205, 31));

    assertEquals(11 + 5, Month.distance(201205, 20, 201206, 5));
    assertEquals(11 + 5, Month.distance(201206, 5, 201205, 20));

    assertEquals(11 + 30 + 5, Month.distance(201205, 20, 201207, 5));
    assertEquals(11 + 30 + 5, Month.distance(201207, 5, 201205, 20));
  }

  public void testAddMonthDuration() throws Exception {
    shift("2010/11/10", "2010/12/26");
    shift("2010/12/10", "2011/01/25");
  }

  /**
   * Lot E des tests unitaires (2026-11-22) : cas limites figés tels quels. Les défauts relevés au sondage
   * (décalage négatif de next et previous, tableau vide, débordement de toDate) sont sans effet en usage :
   * voir docs/tests-unitaires.md, « Dates ».
   */
  public void testOffset() throws Exception {
    assertEquals(200605, Month.offset(200605, 0));
    assertEquals(200606, Month.offset(200605, 1));
    assertEquals(200512, Month.offset(200601, -1));
    assertEquals(200701, Month.offset(200612, 1));
    assertEquals(200412, Month.offset(200601, -13));
    assertEquals(200801, Month.offset(200612, 13));
    assertEquals(192401, Month.offset(202401, -12 * 100));
    assertEquals(252402, Month.offset(202401, 12 * 500 + 1));
  }

  public void testNextAndPreviousOnTwelveMonthBoundaries() throws Exception {
    assertEquals(200712, Month.next(200701, 11));
    assertEquals(200801, Month.next(200701, 12));
    assertEquals(200811, Month.next(200712, 11));
    assertEquals(200701, Month.previous(200712, 11));
    assertEquals(200612, Month.previous(200712, 12));
    assertEquals(200602, Month.previous(200701, 11));
    assertEquals(200605, Month.next(200605, 0));
    assertEquals(200605, Month.previous(200605, 0));
  }

  /**
   * Défaut figé, sans effet : next et previous ne gèrent pas un décalage négatif et rendent un mois 0 ou 13.
   * Aucun appelant n'en passe (décalage de carte 0 à 3, plages des graphiques positives) ; offset, lui, les gère.
   */
  public void testNextAndPreviousWithNegativeCountGiveInvalidMonths() throws Exception {
    assertEquals(200600, Month.next(200601, -1));
    assertEquals(200613, Month.previous(200612, -1));
  }

  public void testConversions() throws Exception {
    assertEquals(202402, Month.toYyyyMm(2024, 2));
    assertEquals(202402, Month.toMonthId(2024, 2));
    assertEquals(20240229, Month.toFullDate(202402, 29));
    assertEquals(29, Month.getDayFromFullDate(20240229));
    assertEquals(202402, Month.getMonthIdFromFullDate(20240229));

    Date date = Dates.parse("2024/02/29");
    assertEquals(202402, Month.getMonthId(date));
    assertEquals(29, Month.getDay(date));
    assertEquals(20240229, Month.toFullDate(date));
    assertEquals(20240229, Month.getFullDate(date));

    Date newYearsEve = Dates.parse("2023/12/31");
    assertEquals(202312, Month.getMonthId(newYearsEve));
    assertEquals(31, Month.getDay(newYearsEve));
  }

  public void testToString() throws Exception {
    assertEquals("2006/01", Month.toString(200601));
    assertEquals("2006/12", Month.toString(200612));
    assertEquals("2006/01/05", Month.toString(200601, 5));
    assertEquals("2006/12/31", Month.toString(200612, 31));
    assertEquals("20060105", Month.toCompactString(200601, 5));
    assertEquals("20061231", Month.toCompactString(200612, 31));
    assertEquals("2006", Month.toYearString(200601));
  }

  public void testLastDayNumber() throws Exception {
    assertEquals(29, Month.getLastDayNumber(202402));
    assertEquals(28, Month.getLastDayNumber(202302));
    assertEquals(29, Month.getLastDayNumber(200002));
    assertEquals(28, Month.getLastDayNumber(190002));
    assertEquals(28, Month.getLastDayNumber(210002));
    assertEquals(30, Month.getLastDayNumber(202404));
    assertEquals(31, Month.getLastDayNumber(202412));
    assertEquals(31, Month.getLastDayNumber(202401));
  }

  /** Mois 0 et 13 débordent sur l'année voisine, comme le Calendar souple d'origine. */
  public void testLastDayNumberOfOutOfRangeMonths() throws Exception {
    assertEquals(31, Month.getLastDayNumber(202400));
    assertEquals(31, Month.getLastDayNumber(202413));
    assertEquals(29, Month.getLastDayNumber(202314)); // février 2024
  }

  /**
   * Jour d'une échéance (enveloppe, débit d'une carte) ramené dans le mois : le 31 tombe le 30 en avril, le 29 en
   * février 2024, le 28 en février 2023. Un jour absent, nul ou négatif donne le dernier jour du mois.
   */
  public void testDayKeptInsideMonth() throws Exception {
    assertEquals(15, Month.getDay(15, 202402).intValue());
    assertEquals(29, Month.getDay(29, 202402).intValue());
    assertEquals(29, Month.getDay(31, 202402).intValue());
    assertEquals(28, Month.getDay(29, 202302).intValue());
    assertEquals(28, Month.getDay(31, 202302).intValue());
    assertEquals(30, Month.getDay(30, 202404).intValue());
    assertEquals(30, Month.getDay(31, 202404).intValue());
    assertEquals(31, Month.getDay(31, 202412).intValue());
    assertEquals(30, Month.getDay(null, 202404).intValue());
    assertEquals(30, Month.getDay(0, 202404).intValue());
    assertEquals(30, Month.getDay(-3, 202404).intValue());
  }

  /** Débordement voulu (« comme le Calendar d'origine ») : le 31 février 2024 est le 2 mars, sans erreur. */
  public void testToDateOverflowsOnNextMonth() throws Exception {
    assertEquals(Dates.parse("2024/02/29"), Month.toDate(202402, 29));
    assertEquals(Dates.parse("2024/03/02"), Month.toDate(202402, 31));
    assertEquals(Dates.parse("2023/03/01"), Month.toDate(202302, 29));
    assertEquals(Dates.parse("2023/12/31"), Month.toDate(202401, 0));
    assertEquals(Dates.parse("2025/01/01"), Month.toDate(202413, 1));
  }

  public void testAddDaysAcrossFebruaryAndYears() throws Exception {
    assertEquals(Dates.parse("2024/02/29"), Month.addDays(Dates.parse("2024/03/01"), -1));
    assertEquals(Dates.parse("2023/02/28"), Month.addDays(Dates.parse("2023/03/01"), -1));
    assertEquals(Dates.parse("2025/01/01"), Month.addDays(Dates.parse("2024/12/31"), 1));
    assertEquals(Dates.parse("2025/02/28"), Month.addDays(Dates.parse("2024/02/29"), 365));
    assertEquals(Dates.parse("2024/02/29"), Month.addDays(Dates.parse("2024/02/29"), 0));
  }

  public void testMonthDistanceAcrossYears() throws Exception {
    assertEquals(0, Month.distance(202401, 202401));
    assertEquals(1, Month.distance(202312, 202401));
    assertEquals(-1, Month.distance(202401, 202312));
    assertEquals(12, Month.distance(202301, 202401));
    assertEquals(288, Month.distance(200001, 202401));
    assertEquals(-288, Month.distance(202401, 200001));
  }

  public void testDaysDistanceAcrossFebruaryAndYears() throws Exception {
    assertEquals(2, Month.distance(202402, 28, 202403, 1));
    assertEquals(1, Month.distance(202402, 29, 202403, 1));
    assertEquals(1, Month.distance(202302, 28, 202303, 1));
    assertEquals(1, Month.distance(202312, 31, 202401, 1));
    assertEquals(365, Month.distance(202301, 1, 202401, 1));
    assertEquals(366, Month.distance(202401, 1, 202501, 1));
    assertEquals(366, Month.distance(202501, 1, 202401, 1));
  }

  public void testRangeAcrossYears() throws Exception {
    List<Integer> months = new ArrayList<Integer>();
    for (int month : Month.range(200611, 200802)) {
      months.add(month);
    }
    assertEquals(16, months.size());
    assertEquals(200611, months.get(0).intValue());
    assertEquals(200701, months.get(2).intValue());
    assertEquals(200712, months.get(13).intValue());
    assertEquals(200802, months.get(15).intValue());
  }

  public void testRangeWithMinAfterMaxIsEmpty() throws Exception {
    assertFalse(Month.range(200702, 200611).iterator().hasNext());
  }

  public void testRangeIteratorCannotRemove() throws Exception {
    try {
      Month.range(200611, 200612).iterator().remove();
      fail();
    }
    catch (UnsupportedOperationException e) {
    }
  }

  public void testYearRange() throws Exception {
    List<Integer> months = new ArrayList<Integer>();
    for (int month : Month.yearRange(200607)) {
      months.add(month);
    }
    assertEquals(12, months.size());
    assertEquals(200601, months.get(0).intValue());
    assertEquals(200612, months.get(11).intValue());

    assertEquals(200701, Month.yearRange(200712).iterator().next().intValue());
  }

  public void testCreateMonthsAcrossYearsAndSwapped() throws Exception {
    TestUtils.assertEquals(Month.createMonths(200811, 200902), 200811, 200812, 200901, 200902);
    TestUtils.assertEquals(Month.createMonths(200902, 200811), 200811, 200812, 200901, 200902);
    TestUtils.assertEquals(Month.createMonths(200811, 200811), 200811);
  }

  public void testCreateCountMonthsWithFirstAcrossYears() throws Exception {
    TestUtils.assertEquals(Month.createCountMonthsWithFirst(200811, 3), 200811, 200812, 200901, 200902);
    TestUtils.assertEquals(Month.createCountMonthsWithFirst(200811, 0), 200811);
  }

  public void testIsContinuousSequence() throws Exception {
    assertTrue(Month.isContinuousSequence(new int[]{200612}));
    assertTrue(Month.isContinuousSequence(new int[]{200611, 200612, 200701}));
    assertFalse(Month.isContinuousSequence(new int[]{200611, 200701}));
    assertFalse(Month.isContinuousSequence(new int[]{200612, 200611}));
    assertFalse(Month.isContinuousSequence(new int[]{200612, 200612}));
  }

  /** Défaut figé, sans effet : seul appelant, MonthListStringifier écarte la liste vide avant. */
  public void testIsContinuousSequenceFailsOnEmptyArray() throws Exception {
    try {
      Month.isContinuousSequence(new int[0]);
      fail();
    }
    catch (ArrayIndexOutOfBoundsException e) {
    }
  }

  public void testLabelsInEnglish() throws Exception {
    Locale initialDefault = Locale.getDefault();
    Locale initialLang = Lang.getLocale();
    try {
      Lang.setLocale(Lang.ROOT);
      assertEquals("February 2024", Month.getFullLabel(202402, true));
      assertEquals("February 2024", Month.getFullLabel(202402, false));
      assertEquals("", Month.getFullLabel(null, true));
      assertEquals("February", Month.getFullMonthLabel(202402, true));
      assertEquals("", Month.getFullMonthLabel(null, true));
      assertEquals("August 2024", Month.getFullMonthLabelWith4DigitYear(202408, false));
      assertEquals("Feb", Month.getShortMonthLabel(202402));
      assertEquals("", Month.getShortMonthLabel(null));
      assertEquals("Feb 2024", Month.getShortMonthLabelWithYear(202402));
      assertEquals("", Month.getShortMonthLabelWithYear(null));
      assertEquals("Feb 24", Month.getShortMonthLabelWithShortYear(202402));
      assertEquals("", Month.getShortMonthLabelWithShortYear(null));
      assertEquals("F", Month.getOneLetterMonthLabel(202402));
      assertEquals("D", Month.getOneLetterMonthLabel(202412));
    }
    finally {
      Lang.setLocale(initialLang);
      Locale.setDefault(initialDefault);
    }
  }

  /**
   * Défaut figé, sans effet aujourd'hui : l'année courte n'a pas de zéro initial (« Feb 5 » pour 2005). Seul lecteur,
   * l'en-tête des colonnes du budget imprimé, qui ne propose que l'année en cours ou les mois autour du mois courant.
   */
  public void testShortYearHasNoLeadingZero() throws Exception {
    Locale initialDefault = Locale.getDefault();
    Locale initialLang = Lang.getLocale();
    try {
      Lang.setLocale(Lang.ROOT);
      assertEquals("Feb 5", Month.getShortMonthLabelWithShortYear(200502));
      assertEquals("Jan 0", Month.getShortMonthLabelWithShortYear(200001));
    }
    finally {
      Lang.setLocale(initialLang);
      Locale.setDefault(initialDefault);
    }
  }

  /** En français, les noms de mois sont en minuscules quand on demande la casse de la langue. */
  public void testLabelsInFrench() throws Exception {
    Locale initialDefault = Locale.getDefault();
    Locale initialLang = Lang.getLocale();
    try {
      Lang.setLocale(Lang.FR);
      assertEquals("février 2024", Month.getFullLabel(202402, true));
      assertEquals("Février 2024", Month.getFullLabel(202402, false));
      assertEquals("août", Month.getFullMonthLabel(202408, true));
      assertEquals("Août 2024", Month.getFullMonthLabelWith4DigitYear(202408, false));
      assertEquals("Fev", Month.getShortMonthLabel(202402));
      assertEquals("Aou 24", Month.getShortMonthLabelWithShortYear(202408));
      assertEquals("M", Month.getOneLetterMonthLabel(202405));
    }
    finally {
      Lang.setLocale(initialLang);
      Locale.setDefault(initialDefault);
    }
  }

  private void shift(final String from, final String to) {
    Date date = Month.addDays(Dates.parse(from), 46);
    assertEquals(Dates.parse(to), date);
  }

  /**
   * Month calculait avec un Calendar souple (lenient) jusqu'à l'audit 3f : java.time doit donner les mêmes résultats,
   * jours hors du mois compris, y compris là où le passage à l'heure d'été tombait à minuit (São Paulo).
   */
  public void testSameResultsAsLenientCalendar() throws Exception {
    TimeZone initial = TimeZone.getDefault();
    try {
      for (String zone : new String[]{"Europe/Paris", "America/Sao_Paulo", "UTC"}) {
        TimeZone.setDefault(TimeZone.getTimeZone(zone));
        for (int year = 1995; year <= 2040; year++) {
          for (int month = 1; month <= 12; month++) {
            int monthId = Month.toYyyyMm(year, month);
            Calendar calendar = new GregorianCalendar();
            calendar.clear();
            calendar.set(year, month - 1, 1);
            assertEquals(zone + " " + monthId, calendar.getActualMaximum(Calendar.DAY_OF_MONTH),
                         Month.getLastDayNumber(monthId));
            for (int day = -1; day <= 33; day++) {
              calendar.clear();
              calendar.set(year, month - 1, day);
              Date expected = calendar.getTime();
              String context = zone + " " + monthId + "/" + day;
              Date date = Month.toDate(monthId, day);
              assertEquals(context, expected, date);
              assertEquals(context, Month.toYyyyMm(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1),
                           Month.getMonthId(date));
              assertEquals(context, calendar.get(Calendar.DAY_OF_MONTH), Month.getDay(date));
              calendar.add(Calendar.DAY_OF_MONTH, 46);
              assertEquals(context, calendar.getTime(), Month.addDays(date, 46));
            }
          }
        }
      }
    }
    finally {
      TimeZone.setDefault(initial);
    }
  }
}
