#!/system/bin/sh
test "$(/system/bin/getprop ro.build.display.id)" = 'Thor_V1.0.0.377_20260206_165408_user' && /system/bin/setprop ctl.restart audioserver
