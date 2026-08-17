package com.waypoint.app.data.repository;

import com.waypoint.app.data.api.WaypointApi;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import io.github.jan.supabase.SupabaseClient;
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
public final class AuthRepository_Factory implements Factory<AuthRepository> {
  private final Provider<SupabaseClient> supabaseProvider;

  private final Provider<WaypointApi> apiProvider;

  public AuthRepository_Factory(Provider<SupabaseClient> supabaseProvider,
      Provider<WaypointApi> apiProvider) {
    this.supabaseProvider = supabaseProvider;
    this.apiProvider = apiProvider;
  }

  @Override
  public AuthRepository get() {
    return newInstance(supabaseProvider.get(), apiProvider.get());
  }

  public static AuthRepository_Factory create(Provider<SupabaseClient> supabaseProvider,
      Provider<WaypointApi> apiProvider) {
    return new AuthRepository_Factory(supabaseProvider, apiProvider);
  }

  public static AuthRepository newInstance(SupabaseClient supabase, WaypointApi api) {
    return new AuthRepository(supabase, api);
  }
}
