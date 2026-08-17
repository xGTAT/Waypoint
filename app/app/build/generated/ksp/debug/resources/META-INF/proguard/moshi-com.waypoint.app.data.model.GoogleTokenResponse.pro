-if class com.waypoint.app.data.model.GoogleTokenResponse
-keepnames class com.waypoint.app.data.model.GoogleTokenResponse
-if class com.waypoint.app.data.model.GoogleTokenResponse
-keep class com.waypoint.app.data.model.GoogleTokenResponseJsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}
-if class com.waypoint.app.data.model.GoogleTokenResponse
-keepnames class kotlin.jvm.internal.DefaultConstructorMarker
-if class com.waypoint.app.data.model.GoogleTokenResponse
-keepclassmembers class com.waypoint.app.data.model.GoogleTokenResponse {
    public synthetic <init>(java.lang.String,int,kotlin.jvm.internal.DefaultConstructorMarker);
}
