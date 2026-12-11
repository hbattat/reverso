# Keep manifest entrypoints explicitly for release R8 builds
-keep class com.antigravity.flipvideo.MainActivity
-keep class com.antigravity.flipvideo.ProjectionPermissionActivity
-keep class com.antigravity.flipvideo.ProjectionForegroundService
-keep class com.antigravity.flipvideo.FlipAccessibilityService
-keep class com.antigravity.flipvideo.FlipTileService

# Keep custom View classes instantiated programmatically
-keep public class * extends android.view.View {
    public <init>(android.content.Context);
}
