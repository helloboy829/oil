# Electron 打包踩坑记录

> 记录 2026-08-22 在 `oil-desktop` 目录用 electron-builder 打包油品销售管理系统桌面版时遇到的问题和排查过程。
>
> 状态：**打包产物已生成，但运行失败（electron 二进制异常），问题未解决，已暂停。**

---

## 一、背景

目标：把现有的 B/S 架构（Vue 前端 + Spring Boot 后端 + MySQL）打包成 Windows 桌面软件（Electron 壳），**不改动现有代码**，先做一个 demo 看效果。

架构：
```
[Electron 壳] → 启动本地 Spring Boot jar（内嵌 MySQL 连接）→ 加载 Vue 前端 dist
```

## 二、已完成的工作

1. **后端 jar**：`backend/oil-system-1.0.0.jar`（56MB），用 `JAVA_HOME="C:\Program Files\Java\jdk-11"` 打包
2. **前端 dist**：`frontend/dist/`（Vue 构建产物，含 index.html、assets）
3. **Electron 壳**：`main.js`（创建窗口 + 拉起后端 jar + 等待就绪）、`preload.js`、`icon.ico`
4. **electron-builder 配置**：`package.json` 的 `build` 字段（nsis 安装包）
5. **安装包已生成**：`release/油品销售管理系统 Setup 1.0.0.exe`（121MB）

## 三、踩的坑（按时间顺序）

### 坑 1：Java 版本不匹配导致后端编译失败

- **现象**：`mvn package` 报 `无效的目标发行版: 11`
- **原因**：系统 `JAVA_HOME` 指向 JDK 1.8，但项目要求 Java 11
- **解决**：打包时显式指定 `JAVA_HOME="C:\Program Files\Java\jdk-11"`

### 坑 2：npm install 下载 electron 二进制极慢/卡住

- **现象**：`npm install` 卡在下载 electron 二进制（从 GitHub 下载 ~100MB，国内网络极慢）
- **解决**：设置镜像源加速
  ```bash
  export ELECTRON_MIRROR="https://npmmirror.com/mirrors/electron/"
  ```
  手动运行 `node node_modules/electron/install.js` 触发下载

### 坑 3：electron 二进制版本与模块不匹配（核心问题，未解决）

- **现象**：
  - `electron --version` 显示 `v18.18.2`
  - 但 `node_modules/electron/package.json` 版本是 `28.3.3`
  - 运行 main.js 报 `TypeError: Cannot read properties of undefined (reading 'whenReady')`，即 `app` 是 undefined
- **排查过程**：
  1. 检查 `node_modules/electron/dist/version` 文件 → 显示 `28.3.3`（正确）
  2. 检查 `dist/electron.exe` → 176MB，但 `--version` 显示 `v18.18.2`
  3. 用 python 检查 zip 内 electron.exe 的字符串 → 同时包含 `28.3.3` 和 `v18.18.2`，还有 `Electron/28.3.3`
  4. 运行最小 main.js → `process.versions.electron` 是 `28.3.3`（二进制是 28.3.3），但 `require('electron')` 返回**数组**（keys 0-19），不是 API 对象，`app` 是 `undefined`
- **结论**：**npmmirror 镜像的 `electron-v28.3.3-win32-x64.zip` 内容被污染**——zip 里的 electron.exe 报告版本 28.3.3，但内置的 Electron 模块（`require('electron')` 返回的 API）没有正确加载，导致 `app` 为 undefined。electron-builder 打包时用的也是这个 zip，所以打包产物也是坏的。

### 坑 4：尝试降级 electron 版本失败

- **现象**：`npm install electron@18.18.2` 报 `ETARGET No matching version found`
- **原因**：npm registry 上**不存在** `18.18.2` 这个版本（之前 `--version` 显示的 v18.18.2 是二进制被污染后的假象）
- **教训**：不要根据 `electron --version` 的输出判断版本，要以 `node_modules/electron/package.json` 的 version 为准

### 坑 5：node_modules/electron 目录被占用（EBUSY）

- **现象**：`rm -rf node_modules/electron` 报 `Device or resource busy`，npm install 报 `EBUSY: resource busy or locked`
- **原因**：VSCode 的文件监视器或残留的 node 进程锁住了目录
- **解决**：杀掉相关 node 进程后，用 `cmd //c "rmdir /s /q ..."` 删除

### 坑 6：手动解压后缺 path.txt

- **现象**：手动解压 zip 到 dist 后，运行报 `Electron failed to install correctly`
- **原因**：electron 模块的 `index.js` 依赖 `path.txt` 文件（记录 electron.exe 路径），手动解压不会生成
- **解决**：手动创建 `echo "electron.exe" > node_modules/electron/path.txt`

## 四、当前状态

- ✅ 安装包已生成：`release/油品销售管理系统 Setup 1.0.0.exe`（121MB）
- ❌ **安装包运行失败**：因为打包用的 electron 二进制被污染（`app` 为 undefined），窗口无法创建
- ⏸️ **已暂停**：需要找到正确的 electron 28.3.3 二进制才能继续

## 五、下一步建议（如果继续）

1. **换一个可靠的 electron 二进制源**：
   - 官方 GitHub（慢但可靠）：`https://github.com/electron/electron/releases/download/v28.3.3/electron-v28.3.3-win32-x64.zip`
   - 其他国内镜像（华为云、腾讯云等）
   - 或换一个 npmmirror 上验证过内容正确的版本
2. **下载后校验**：用 `SHASUMS256.txt` 校验 zip 的 SHA256，确认内容完整
3. **验证二进制**：解压后运行最小 main.js，确认 `require('electron').app` 不是 undefined
4. **重新打包**：确认二进制正确后，重新 `npm run dist`

## 六、关键文件

| 文件 | 说明 |
|------|------|
| `main.js` | Electron 主进程（创建窗口 + 拉起后端 jar） |
| `preload.js` | 安全隔离层（contextBridge） |
| `package.json` | electron-builder 配置 |
| `backend/oil-system-1.0.0.jar` | 后端 jar（56MB） |
| `frontend/dist/` | 前端构建产物 |
| `release/油品销售管理系统 Setup 1.0.0.exe` | 生成的安装包（121MB，未验证可用） |