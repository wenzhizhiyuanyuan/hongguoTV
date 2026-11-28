# 局域网上传更新

定制版本以手机遥控页面的「应用更新」替代上游在线更新。MainActivity 不再实例化 AppUpdater，也不展示检查更新、下载和代理线路选项。保留上游 AppUpdater / AppUpdates 源文件，避免删除整套上游实现造成同步冲突；同步后需确保入口仍为 LocalAppUpdater。

## 使用

同一局域网扫码，打开应用更新。已设置家长密码时先在家长设置验证；未设置时在电视允许本次上传，再点击上传并安装。只接收 50 MB 内 ZIP，其中需包含一个 APK（解压后不超过 200 MB），不支持直接上传 APK，包名、当前签名一致且 versionCode 更高。微信文件需先能被系统文件选择器访问。

32 KiB 分块通过现有带随机 URL、Origin 和请求头校验的遥控接口上传，逐块写私有缓存。支持同一分块重试、进度和取消，不提供跨页面恢复。一般请求仍限制 4 KiB，仅上传分块可到 64 KiB。上传任务绑定遥控连接并逐次检查管理授权；父母授权不解除儿童播放限制。

校验复用 UpdateApkSignatures，安装复用 UpdateInstallSession；不访问上游版本清单或安装包服务器，不改 Hongguo API。Android 24 及以上预查 minSdk，Android 23 由系统安装会话执行最低版本检查。系统可能要求未知来源权限及用户确认，不承诺静默安装。

ZIP 解压到固定私有 APK 路径，不按压缩包路径写文件；限制文件条目数量、解压大小并检查 CRC。解压成功或失败后删除 ZIP，上传取消和过期时也清理 ZIP。提交安装后不立即删除 APK。终态回调清理，成功覆盖的 MY_PACKAGE_REPLACED 广播与启动版本检查兜底；残留文件启动时按 24 小时过期清理。上传任务 10 分钟无操作在下次请求时回收。应用被系统关闭后手机连接可能失效，重新扫码查看版本；仅读取到目标版本才报告升级成功。

## 上游同步关注点

- MainActivity 仍创建 LocalAppUpdater，设置页无在线线路。
- PhoneConsole 保留 localUpdate 回调；PhoneControlPage 保留独立 LocalUpdatePage 插槽。
- UpdateInstallSession 保留本地缓存终态清理钩子。
- Manifest 保留替换广播接收器。

版本为 0.16.22 / 43。只检查 Kotlin 编译、组合网页脚本语法和 diff 格式，未打 APK，未运行全量测试、CI 或真机安装。


## 公共 Downloads 与过期清理

用户可见的更新文件位于公共 Downloads/hongguoTV，名称包含当前应用包名，避免正式版与调试版冲突。Android 6–9 使用存储运行时权限，Android 10+ 使用 MediaStore.Downloads，不申请所有文件访问权限。上传期间和安装校验仍使用私有暂存副本，上传完成后将 ZIP 发布到公共目录；解压结束删除 ZIP，验证通过后发布 APK，系统安装读取私有已验证副本，避免公共文件被替换影响安装。安装终态清理公共文件及私有副本。

系统 JobScheduler 每 6 小时安排清理，删除超过 24 小时的自有残留，并保留启动和升级回调清理。任务跨重启保留，实际执行受系统休眠/强制停止影响，不保证精确在第 24 小时删除。不扫描或删除 Downloads 中其他文件。
