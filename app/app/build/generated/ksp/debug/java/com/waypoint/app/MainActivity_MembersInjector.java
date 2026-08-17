package com.waypoint.app;

import com.waypoint.app.data.repository.AuthRepository;
import dagger.MembersInjector;
import dagger.internal.DaggerGenerated;
import dagger.internal.InjectedFieldSignature;
import dagger.internal.QualifierMetadata;
import io.github.jan.supabase.SupabaseClient;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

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
public final class MainActivity_MembersInjector implements MembersInjector<MainActivity> {
  private final Provider<AuthRepository> authRepositoryProvider;

  private final Provider<SupabaseClient> supabaseClientProvider;

  public MainActivity_MembersInjector(Provider<AuthRepository> authRepositoryProvider,
      Provider<SupabaseClient> supabaseClientProvider) {
    this.authRepositoryProvider = authRepositoryProvider;
    this.supabaseClientProvider = supabaseClientProvider;
  }

  public static MembersInjector<MainActivity> create(
      Provider<AuthRepository> authRepositoryProvider,
      Provider<SupabaseClient> supabaseClientProvider) {
    return new MainActivity_MembersInjector(authRepositoryProvider, supabaseClientProvider);
  }

  @Override
  public void injectMembers(MainActivity instance) {
    injectAuthRepository(instance, authRepositoryProvider.get());
    injectSupabaseClient(instance, supabaseClientProvider.get());
  }

  @InjectedFieldSignature("com.waypoint.app.MainActivity.authRepository")
  public static void injectAuthRepository(MainActivity instance, AuthRepository authRepository) {
    instance.authRepository = authRepository;
  }

  @InjectedFieldSignature("com.waypoint.app.MainActivity.supabaseClient")
  public static void injectSupabaseClient(MainActivity instance, SupabaseClient supabaseClient) {
    instance.supabaseClient = supabaseClient;
  }
}
