# 可选本地采集组件

用于已经具备管理员环境、但普通应用无法读取性能节点且没有可用 `su` 的设备。常规安装不需要此组件；应用优先直接读取，再使用已有的应用 Root 授权。本组件不为未 Root 的设备提供提权。

`python3 bridge/build.py` 复用项目现有 JDK/API28/D8，生成约 6 KiB 的 `collector.dex`，无新增 SDK/NDK。它由设备已有的 `app_process` 运行，Java 虚拟机仍有额外内存开销，实际开销取决于设备，不能用文件大小代替内存占用。

## 数据与权限

- 只读固定 `/proc/stat` 和 `GpuReader` 白名单中的真实 GPU 利用率节点；不使用频率模拟利用率。
- 由应用在自身私有目录建立 `files/stats-bridge/` 及三个交换文件，继承应用的 SELinux 标签，目录 0700、文件 0600。不能由 Root 进程直接创建这些文件，否则部分 ROM 缺少应用 MLS 类别，导致应用无法访问。
- 请求仅含随机序号及 CPU/GPU 两个布尔值。无任意路径、命令、网络端口或其他应用数据接口。
- 辅助进程访问交换文件时降为应用的有效 UID/GID；拒绝末级符号链接与非普通文件，不以 Root 权限写入应用可控路径。所有文件描述符显式关闭。
- 响应包含请求序号、开机时间戳和两项原始统计。客户端只接收对应序号、完整且新鲜的响应，CPU 在应用端计算相邻采样差值；第一份 CPU 样本显示“—”属正常预热。
- 使用 FileObserver 等待请求，闲置时不定时采集；最短请求间隔 900ms。应用关屏或关闭 CPU/GPU 指标后不再请求。未安装组件时，空 ready 文件使客户端立即返回，不等待超时。

## 管理员部署边界

先明确设备身份、ROM、当前槽位和 Root 环境，再按该 ROM 的机制部署。提供的 init 配置仅适合已经允许 `u:r:su:s0` 的管理员测试环境，不是适用于所有 Android 的通用安装器。不得为了使用它关闭 SELinux、扩大节点全局可读权限或修改签名校验。

提供的特定 ROM 示例使用以下文件：

- `/system/etc/glimstats/collector.dex`
- `/system/etc/glimstats/start.sh`
- `/system/etc/glimstats/boot-shell`（设备已有 `/system/bin/sh` 的独立副本，约 196 KiB）
- `/system/etc/init/glimstats-collector.rc`

它们归 root；目录 0755，脚本/dex/init 配置 0644，使用 system_file 标签；`boot-shell` 为 0700 和 adbd_exec 标签，只有 Root 可执行。应用不能改写可执行内容。该 ROM 禁止 init 直接进入 su，但允许已有的 init → adbd → su 启动路径：专用 shell 在 adbd 域运行第一条内置 echo，将自身转换为 su，再读取系统 packages.list 并启动固定 dex。没有启动新的 adbd、开放端口或修改 SELinux 策略；不修改原系统 shell/adbd 的文件或标签。此方案依赖管理员设备已有的域转换规则。

`start.sh` 从系统 packages.list 获取实际应用 UID，启动时不使用应用提供的代码。系统 boot_completed 后启动一次；普通应用的悬浮窗仍由系统恢复已授权无障碍服务。组件异常退出不循环重启，下次开机再次启动。

移除时先停止 `glimstats_collector`，只删除以上文件及该专用目录，然后恢复系统分区只读。应用仍可显示其余指标；受权限限制的 CPU/GPU 会回到“—”。卸载应用不会自动删除管理员安装的组件，应同时清理。应用清除数据后需重启组件，让它重新监听新建的交换目录。

这是可选管理员组件，源码随项目公开，但不作为通用 APK 的安装步骤。适配前应自行记录设备身份、系统状态及回退方法。构建可通过 JAVA_HOME、ANDROID_JAR、ANDROID_BUILD_TOOLS 指向已有工具。
