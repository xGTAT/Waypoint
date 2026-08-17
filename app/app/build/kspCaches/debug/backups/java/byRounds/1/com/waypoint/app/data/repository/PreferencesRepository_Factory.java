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
public final class PreferencesRepository_Factory implements Factory<PreferencesRepository> {
  private final Provider<WaypointApi> apiProvider;

  public PreferencesRepository_Factory(Provider<WaypointApi> apiProvider) {
    this.apiProvider = apiProvider;
  }

  @Override
  public PreferencesRepository get() {
    return newInstance(apiProvider.get());
  }

  public static PreferencesRepository_Factory create(Provider<WaypointApi> apiProvider) {
    return new PreferencesRepository_Factory(apiProvider);
  }

  public static PreferencesRepository newInstance(WaypointApi api) {
    return new PreferencesRepository(api);
  }
}
