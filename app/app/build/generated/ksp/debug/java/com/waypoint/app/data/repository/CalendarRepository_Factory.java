package com.waypoint.app.data.repository;

import com.waypoint.app.data.api.WaypointApi;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@ScopeMetadata("javax.inject.Singleton")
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
public final class CalendarRepository_Factory implements Factory<CalendarRepository> {
  private final Provider<WaypointApi> apiProvider;

  public CalendarRepository_Factory(Provider<WaypointApi> apiProvider) {
    this.apiProvider = apiProvider;
  }

  @Override
  public CalendarRepository get() {
    return newInstance(apiProvider.get());
  }

  public static CalendarRepository_Factory create(Provider<WaypointApi> apiProvider) {
    return new CalendarRepository_Factory(apiProvider);
  }

  public static CalendarRepository newInstance(WaypointApi api) {
    return new CalendarRepository(api);
  }
}
