package com.waypoint.app.ui.screens.home;

import com.waypoint.app.data.repository.CalendarRepository;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@ScopeMetadata
@QualifierMetadata
@DaggerGenerated
@Generated(
    value = "dagger.internal.codegen.ComponentProcessor",
    comments = "https://dagger.dev"
)
@SuppressWarnings({
    "unchecked",
    "rawtypes",
    "KotlinInternal",
    "KotlinInternalInJava",
    "cast",
    "deprecation",
    "nullness:initialization.field.uninitialized"
})
public final class HomeViewModel_Factory implements Factory<HomeViewModel> {
  private final Provider<CalendarRepository> calendarRepositoryProvider;

  public HomeViewModel_Factory(Provider<CalendarRepository> calendarRepositoryProvider) {
    this.calendarRepositoryProvider = calendarRepositoryProvider;
  }

  @Override
  public HomeViewModel get() {
    return newInstance(calendarRepositoryProvider.get());
  }

  public static HomeViewModel_Factory create(
      Provider<CalendarRepository> calendarRepositoryProvider) {
    return new HomeViewModel_Factory(calendarRepositoryProvider);
  }

  public static HomeViewModel newInstance(CalendarRepository calendarRepository) {
    return new HomeViewModel(calendarRepository);
  }
}
