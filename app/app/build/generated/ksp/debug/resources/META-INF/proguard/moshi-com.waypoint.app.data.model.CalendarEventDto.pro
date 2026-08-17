-if class com.waypoint.app.data.model.CalendarEventDto
-keepnames class com.waypoint.app.data.model.CalendarEventDto
-if class com.waypoint.app.data.model.CalendarEventDto
-keep class com.waypoint.app.data.model.CalendarEventDtoJsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}
-if class com.waypoint.app.data.model.CalendarEventDto
-keepnames class kotlin.jvm.internal.DefaultConstructorMarker
-if class com.waypoint.app.data.model.CalendarEventDto
-keepclassmembers class com.waypoint.app.data.model.CalendarEventDto {
    public synthetic <init>(java.lang.String,java.lang.String,java.lang.String,java.lang.String,java.lang.String,java.lang.Double,java.lang.Double,java.lang.String,java.lang.Integer,java.lang.String,boolean,boolean,int,kotlin.jvm.internal.DefaultConstructorMarker);
}
