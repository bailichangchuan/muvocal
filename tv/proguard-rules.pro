# TV 端发布版混淆与资源压缩规则。
# 清单组件由 AGP 自动保留；这里只做必要兜底，避免误删入口与媒体服务。
-keep class com.muvocal.tv.MainActivity { *; }
-keep class com.muvocal.app.playback.PlaybackService { *; }
