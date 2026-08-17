-if class com.waypoint.app.data.model.SyncResponse
-keepnames class com.waypoint.app.data.model.SyncResponse
-if class com.waypoint.app.data.model.SyncResponse
-keep class com.waypoint.app.data.model.SyncResponseJsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}
