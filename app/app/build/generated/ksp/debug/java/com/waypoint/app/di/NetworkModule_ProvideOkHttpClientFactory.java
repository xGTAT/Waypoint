package com.waypoint.app.di;

import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import io.github.jan.supabase.SupabaseClient;
import javax.annotation.processing.Generated;
import javax.inject.Provider;
import okhttp3.OkHttpClient;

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
public final class NetworkModule_ProvideOkHttpClientFactory implements Factory<OkHttpClient> {
  private final Provider<SupabaseClient> supabaseProvider;

  public NetworkModule_ProvideOkHttpClientFactory(Provider<SupabaseClient> supabaseProvider) {
    this.supabaseProvider = supabaseProvider;
  }

  @Override
  public OkHttpClient get() {
    return provideOkHttpClient(supabaseProvider.get());
  }

  public static NetworkModule_ProvideOkHttpClientFactory create(
      Provider<SupabaseClient> supabaseProvider) {
    return new NetworkModule_ProvideOkHttpClientFactory(supabaseProvider);
  }

  public static OkHttpClient provideOkHttpClient(SupabaseClient supabase) {
    return Preconditions.checkNotNullFromProvides(NetworkModule.INSTANCE.provideOkHttpClient(supabase));
  }
}
