package com.budgetview.triggers;

import com.budgetview.model.*;
import com.budgetview.shared.utils.Amounts;
import org.globsframework.metamodel.fields.IntegerField;
import org.globsframework.model.*;
import org.globsframework.utils.collections.Pair;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.globsframework.model.FieldValue.value;

public class SeriesBudgetTrigger extends AbstractChangeSetListener {
  private GlobRepository parentRepository;

  public SeriesBudgetTrigger(GlobRepository parentRepository) {
    this.parentRepository = parentRepository;
  }

  public void globsChanged(ChangeSet changeSet, final GlobRepository repository) {
    changeSet.safeVisit(Series.TYPE, new ChangeSetVisitor() {
      public void visitCreation(Key key, FieldValues values) throws Exception {
        try {
          repository.startChangeSet();
          updateSeriesBudget(repository.get(key), repository);
        }
        finally {
          repository.completeChangeSet();
        }
      }

      public void visitUpdate(Key key, FieldValuesWithPrevious values) throws Exception {
        Glob series = repository.get(key);
        try {
          repository.startChangeSet();
          updateSeriesBudget(series, repository);
        }
        finally {
          repository.completeChangeSet();
        }
      }

      public void visitDeletion(Key key, FieldValues previousValues) throws Exception {
        GlobList seriesToBudget =
          repository.findByIndex(SeriesBudget.SERIES_INDEX, SeriesBudget.SERIES, key.get(Series.ID)).getGlobs();
        repository.delete(seriesToBudget);
      }
    });
  }

  public void updateSeriesBudget(Glob series, GlobRepository repository) {
    Integer seriesId = series.get(Series.ID);
    Map<Integer, Glob> monthWithBudget =
      toMap(repository.findByIndex(SeriesBudget.SERIES_INDEX, SeriesBudget.SERIES, seriesId).getGlobs(),
            SeriesBudget.MONTH);

    Integer[] monthIds = repository.getAll(Month.TYPE).getSortedArray(Month.ID);
    if (monthIds.length == 0) {
      return;
    }

    Pair<Integer, Integer> startEndValidMonth = Account.getValidMonth(series, repository);
    int fromIndex;
    Integer firstMonth = series.get(Series.FIRST_MONTH);
    Integer fromDate = firstMonth == null ? monthIds[0] : Math.max(firstMonth, monthIds[0]);
    fromIndex = Arrays.binarySearch(monthIds, fromDate);
    int toIndex;
    Integer lastMonth = series.get(Series.LAST_MONTH);
    Integer toDate = lastMonth == null ?
                     monthIds[monthIds.length - 1] :
                     Math.min(lastMonth, monthIds[monthIds.length - 1]);
    toIndex = Arrays.binarySearch(monthIds, toDate);
    Glob currentMonth = repository.get(CurrentMonth.KEY);
    boolean irregular = ProfileType.IRREGULAR.getId().equals(series.get(Series.PROFILE_TYPE));
    Set<Integer> monthsToFill = new HashSet<Integer>();
    if (fromIndex >= 0 && toIndex >= 0) {
      for (int i = fromIndex; i <= toIndex; i++) {
        int monthId = monthIds[i];
        boolean active = series.isTrue(Series.ACTIVE) &&
                         series.isTrue(Series.getMonthField(monthId)) &&
                         (monthId >= startEndValidMonth.getFirst() &&
                          monthId <= startEndValidMonth.getSecond());
        Glob seriesBudget = monthWithBudget.remove(monthId);
        if (seriesBudget == null) {
          Glob existingSeriesBudget =
            parentRepository.findByIndex(SeriesBudget.SERIES_INDEX, SeriesBudget.SERIES, seriesId)
              .findByIndex(SeriesBudget.MONTH, monthId).getGlobs().getFirst();

          FieldValue[] values = new FieldValue[]{
            value(SeriesBudget.SERIES, seriesId),
            value(SeriesBudget.PLANNED_AMOUNT, getInitialAmount(series, active)),
            value(SeriesBudget.MONTH, monthId),
            value(SeriesBudget.DAY, Month.getDay(series.get(Series.DAY), monthId)),
            value(SeriesBudget.ACTIVE, active)};
          if (existingSeriesBudget != null) {
            repository.create(existingSeriesBudget.getKey(), values);
          }
          else {
            repository.create(SeriesBudget.TYPE, values);
          }
          if (active && !irregular) {
            monthsToFill.add(monthId);
          }
        }
        else {
          if (!active) {
            if (seriesBudget.get(SeriesBudget.ACTUAL_AMOUNT) != null
                && seriesBudget.get(SeriesBudget.MONTH) <= currentMonth.get(CurrentMonth.LAST_TRANSACTION_MONTH)) {
              active = true;
            }
          }
          if (active && !irregular && !seriesBudget.isTrue(SeriesBudget.ACTIVE)
              && Amounts.isNullOrZero(seriesBudget.get(SeriesBudget.PLANNED_AMOUNT))) {
            // Mois recoché sans montant (décoché dès la création, le montant tapé ne lui est pas allé)
            monthsToFill.add(monthId);
          }
          repository.update(seriesBudget.getKey(),
                            value(SeriesBudget.DAY, Month.getDay(series.get(Series.DAY), monthId)),
                            value(SeriesBudget.ACTIVE, active));
        }
      }
    }
    for (Glob seriesBudget : monthWithBudget.values()) {
      repository.delete(seriesBudget);
    }
    copyNearestActiveAmount(seriesId, monthsToFill, repository);

    if (series.isTrue(Series.IS_AUTOMATIC)) {
      AutomaticSeriesBudgetTrigger.updateSeriesBudget(series.getKey(), repository);
    }
  }

  /**
   * Mois rendus à une enveloppe existante (période prolongée, mois recoché sans montant) : montant du mois actif précédent, ou à défaut du premier
   * mois actif suivant, comme pour un mois ajouté (MonthsToSeriesBudgetTrigger). Sans autre mois actif (enveloppe
   * nouvelle), le montant initial reste.
   */
  private void copyNearestActiveAmount(Integer seriesId, Set<Integer> months, GlobRepository repository) {
    if (months.isEmpty()) {
      return;
    }
    GlobList budgets =
      repository.findByIndex(SeriesBudget.SERIES_INDEX, SeriesBudget.SERIES, seriesId).getGlobs().sort(SeriesBudget.MONTH);
    Glob firstReference = null;
    for (Glob budget : budgets) {
      if (budget.isTrue(SeriesBudget.ACTIVE) && !months.contains(budget.get(SeriesBudget.MONTH))) {
        firstReference = budget;
        break;
      }
    }
    if (firstReference == null) {
      return;
    }
    Double previous = firstReference.get(SeriesBudget.PLANNED_AMOUNT);
    for (Glob budget : budgets) {
      if (!budget.isTrue(SeriesBudget.ACTIVE)) {
        continue;
      }
      if (months.contains(budget.get(SeriesBudget.MONTH))) {
        repository.update(budget.getKey(), SeriesBudget.PLANNED_AMOUNT, previous);
      }
      else {
        previous = budget.get(SeriesBudget.PLANNED_AMOUNT);
      }
    }
  }

  private Double getInitialAmount(Glob series, Boolean active) {
    if (active && !series.get(Series.PROFILE_TYPE).equals(ProfileType.IRREGULAR.getId())) {
      return series.get(Series.INITIAL_AMOUNT);
    }
    else {
      return null;
    }
  }

  private Map<Integer, Glob> toMap(GlobList globs, IntegerField field) {
    Map<Integer, Glob> globMap = new HashMap<Integer, Glob>();
    for (Glob glob : globs) {
      globMap.put(glob.get(field), glob);
    }
    return globMap;
  }
}
