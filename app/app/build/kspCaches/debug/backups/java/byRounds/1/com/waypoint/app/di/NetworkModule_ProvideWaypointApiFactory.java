package com.waypoint.app.di;

import com.waypoint.app.data.api.WaypointApi;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;
import retrofit2.Retrofit;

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
public final class NetworkModule_ProvideWaypointApiFactory implements Factory<WaypointApi> {
  private final Provider<Retrofit> retrofitProvider;

  public NetworkModule_ProvideWaypointApiFactory(Provider<Retrofit> retrofitProvider) {
    this.retrofitProvider = retrofitProvider;
  }

  @Override
  public WaypointApi get() {
    return provideWaypointApi(retrofitProvider.get());
  }

  public static NetworkModule_ProvideWaypointApiFactory create(
      Provider<Retrofit> retrofitProvider) {
    return new NetworkModule_ProvideWaypointApiFactory(retrofitProvider);
  }

  public static WaypointApi provideWaypointApi(Retrofit retrofit) {
    return Preconditions.checkNotNullFromProvides(NetworkModule.INSTANCE.provideWaypointApi(retrofit));
  }
}
