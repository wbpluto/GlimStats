#!/system/bin/sh
# This ROM permits the existing adbd -> su dynamic transition, not init -> su.
# echo must be a shell builtin: transition before executing any other program.
echo -n u:r:su:s0 > /proc/self/attr/current || exit 1
# Resolve only the installed product UID; no app-controlled executable or arguments.
while read name uid rest; do
    if [ "$name" = "com.wbpluto.glimstats" ]; then
        case "$uid" in ''|*[!0-9]*) exit 1;; esac
        export CLASSPATH=/system/etc/glimstats/collector.dex
        exec /system/bin/app_process /system/bin com.wbpluto.glimstats.bridge.Collector "$uid"
    fi
done < /data/system/packages.list
exit 1
