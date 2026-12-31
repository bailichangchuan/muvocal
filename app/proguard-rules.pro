# 安卓发布版混淆与资源压缩规则。
# 清单组件由 AGP 自动保留；这里只做必要兜底，避免误删入口、播放服务与桌面歌词小组件。
-keep class com.muvocal.app.MainActivity { *; }
-keep class com.muvocal.app.playback.PlaybackService { *; }
-keep class com.muvocal.app.widget.LyricWidgetProvider { *; }
