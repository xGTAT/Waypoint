-if class com.waypoint.app.data.model.GoogleTokenRequest
-keepnames class com.waypoint.app.data.model.GoogleTokenRequest
-if class com.waypoint.app.data.model.GoogleTokenRequest
-keep class com.waypoint.app.data.model.GoogleTokenRequestJsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}
