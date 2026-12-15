# Android 公开版

公开版使用 `com.nasdownload.app`，沿用 1.3.0 的签名。每个 Android 版本在主分支、版本标签和 GitHub Releases 中对应同一次提交。请选择发布页的 APK，源码 ZIP 不能直接安装。

## 3.1.5

- 新首页支持手动下拉刷新和等高双页切换。点下载器可进入该实例的任务列表。
- 独立模式读取自己的下载器及站点。首页最多显示两个进行中的任务、四个下载器和三个站点，汇总显示全部下载器。站点的启用状态不代表已签到。
- 旧独立服务不提供当天上传量。独立模式显示实时上下行速度、完成数、总数和正在下载数。已经拥有兼容移动后端时，可在高级模式查看该接口提供的今日上传等统计。
- 自动安装沿用 1.3.0 已公开的离线安装组件。升级手机应用无需更换 NAS 服务。
- 本版本不预置个人服务器、SSH 主机或账号。高级模式的服务会话与独立模式分开。公开版无法直接覆盖其他包名的自用客户端。

## 连接方式

**独立模式**适合首次使用。选择自动安装或连接已有服务，使用独立服务的管理员账号或配对码。独立接口位于 `/api/v1`。下载任务交给 NAS 后可关闭手机应用。已有手册中的下载任务页可从底部「下载」打开。

**高级连接**适合已有兼容服务的部署。首页点「下载」填写自己的 HTTPS 服务根地址。需要已部署移动 API、相应的站点和下载器配置，搜索模块需单独登录。此模式使用 `/mteam-mobile/v1`，不能用独立服务的地址或配对码代替。四个下载器按兼容后端约定映射到 ID 1、3、2、4。转存、签到、刷流和站点资料取决于后端组件及站点授权。普通的 NAS、qBittorrent 或未经扩展的服务不自动提供这些接口。

**SSH** 仅在用户主动配置和连接后使用。首次连接需自行核对主机指纹。请勿在问题反馈中附上凭据。

## 构建和同步

仓库已经包含公开版客户端的完整 Android 源文件。普通构建从 [构建说明](BUILDING.md) 开始，无需自用工程。用 `python deploy/package.py` 生成不含预制镜像的安装组件。要使用原公开发行版的离线组件，运行 `python deploy/prepare_installer.py <官方 1.3.0 APK 路径>`，脚本验证原版后只提取安装组件。

维护者更新 Android 客户端时，使用 `python deploy/import_mobile.py <Android 源目录>` 同步源文件并移除个人连接配置。代码集成层在 `android/app/src/main/java`，同步的界面与资源在 `android/app/src/suite`。同步不会上传任何文件，签名、内容检查和正式发布在发行流程中单独执行。源码不含签名密钥。

## Android public edition

Install the signed APK from Releases. Existing public installations can upgrade in place. The default mode supports the existing standalone 1.3.0 server and its original offline installer. The optional advanced mode requires an independently configured compatible HTTPS mobile gateway, not the standalone API. The launcher, server profiles and signing identity are independent of any personal edition.
