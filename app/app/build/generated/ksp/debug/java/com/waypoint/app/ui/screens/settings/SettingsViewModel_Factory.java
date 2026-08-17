package com.waypoint.app.ui.screens.settings;

import com.waypoint.app.data.repository.AuthRepository;
import com.waypoint.app.data.repository.PreferencesRepository;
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
public final class SettingsViewModel_Factory implements Factory<SettingsViewModel> {
  private final Provider<PreferencesRepository> preferencesRepoProvider;

  private final Provider<AuthRepository> authRepoProvider;

  public SettingsViewModel_Factory(Provider<PreferencesRepository> preferencesRepoProvider,
      Provider<AuthRepository> authRepoProvider) {
    this.preferencesRepoProvider = preferencesRepoProvider;
    this.authRepoProvider = authRepoProvider;
  }

  @Override
  public SettingsViewModel get() {
    return newInstance(preferencesRepoProvider.get(), authRepoProvider.get());
  }

  public static SettingsViewModel_Factory create(
      Provider<PreferencesRepository> preferencesRepoProvider,
      Provider<AuthRepository> authRepoProvider) {
    return new SettingsViewModel_Factory(preferencesRepoProvider, authRepoProvider);
  }

  public static SettingsViewModel newInstance(PreferencesRepository preferencesRepo,
      AuthRepository authRepo) {
    return new SettingsViewModel(preferencesRepo, authRepo);
  }
}
