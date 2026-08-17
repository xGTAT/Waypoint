-if class com.waypoint.app.data.model.CategoryCreateRequest
-keepnames class com.waypoint.app.data.model.CategoryCreateRequest
-if class com.waypoint.app.data.model.CategoryCreateRequest
-keep class com.waypoint.app.data.model.CategoryCreateRequestJsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}
-if class com.waypoint.app.data.model.CategoryCreateRequest
-keepnames class kotlin.jvm.internal.DefaultConstructorMarker
-if class com.waypoint.app.data.model.CategoryCreateRequest
-keepclassmembers class com.waypoint.app.data.model.CategoryCreateRequest {
    public synthetic <init>(java.lang.String,int,int,kotlin.jvm.internal.DefaultConstructorMarker);
}
