# Giữ nguyên toàn bộ mã của app (widget, hiệu ứng kính, lịch...) để không bị cắt nhầm;
# chỉ thu gọn các thư viện bên ngoài (AppCompat, Material, ZXing).
-keep class com.example.clockweather.** { *; }
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
