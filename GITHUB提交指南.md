# 提交代码到 GitHub · 操作上下文（可复用）

> 本文记录本机环境下把代码推送到 GitHub 的完整流程与关键配置，供其他项目照同样方式提交。
> 针对本机特性：**github.com 无法直连**，需走 `ghproxy.net` 代理；代理要求 GitHub PAT 认证。

---

## 一、本机环境关键事实（前置）

1. **github.com 被屏蔽**：`git push` 直连 github.com 会超时（`Failed to connect to github.com port 443`）。
2. **已配 ghproxy 代理**：全局 git 配置有 `insteadOf` 规则，自动把 `https://github.com/` 改写为 `https://ghproxy.net/https://github.com/`。**fetch（拉取）可用，push（推送）需 PAT**。
   - 查看：`git config --global --get-regexp "url\..*\.insteadof"`
3. **凭证助手**：`credential.helper = manager`（Git Credential Manager，GCM）。
4. **GitHub 不支持密码**：必须用**个人访问令牌（PAT）**，不能用登录密码。

---

## 二、完整流程

### 第 1 步：生成 GitHub PAT

在**能访问 github.com 的设备/浏览器**上：
1. 打开 https://github.com/settings/tokens
2. **Generate new token (classic)**
3. 勾选 `repo` 权限（推送必需）
4. 生成后立即复制（形如 `ghp_xxxxxxxxxxxx`，只显示一次）

> PAT 等同于密码，妥善保管；用完可随时在该页面撤销。

### 第 2 步：把 PAT 存入凭据管理器

在项目目录下运行（替换 `<你的PAT>` 和 GitHub 用户名）：

```bash
printf "protocol=https\nhost=ghproxy.net\nusername=<你的GitHub用户名>\npassword=<你的PAT>\n\n" | git credential approve
```

- `host=ghproxy.net`（**不是 github.com**）——因为本机走代理推送，凭证要挂在代理域名下
- `username` = GitHub 用户名
- `password` = PAT
- 验证能否解析（token 脱敏）：
  ```bash
  printf "protocol=https\nhost=ghproxy.net\n" | git credential fill | sed -E 's/^password=.*/password=***RESOLVED***/'
  ```

### 第 3 步：提交代码

```bash
# 初始化（若还不是 git 仓库）
git init
git branch -M main

# 配置用户（全局已配可跳过）
git config user.name "你的名字"
git config user.email "你的邮箱"

# 添加远程
git remote add origin https://github.com/<用户名>/<仓库名>.git

# 暂存 + 提交
git add -A
git commit -m "提交说明"
```

### 第 4 步：推送

```bash
git push -u origin main
```

会自动走 ghproxy 代理 + 第 2 步存的 PAT。首次推送若远程仓库为空，直接成功。

---

## 三、提交前必做：安全检查

### 1. 不要提交凭据/密码

提交前确认密码不在可提交文件里：
```bash
# 替换 <密码关键词> 为你的实际密码片段
grep -rn "<密码关键词>" . --include="*.yml" --include="*.md" --include="*.bat" --include="*.sh" --include="*.java" --include="*.js" | grep -vE "node_modules|/target/|\.git/"
```

含密码的文件应：
- 加入 `.gitignore`（如 `application.yml`、`*.env`、`run-local.bat`）
- 另提供脱敏模板（如 `application.yml.example`、`.env.example`）

### 2. 不要提交生成物 / 大文件

`.gitignore` 至少包含：
```gitignore
# 构建产物
target/
build/
*.class
*.war
*.jar

# 依赖
node_modules/

# 压缩包 / 大文件
*.zip
*.rar
*.tar.gz
*.7z

# 二进制数据 / 图片
*.png
*.jpg
*.shp
*.shx
*.dbf

# 本地配置 / 凭据
*.env
application.yml

# IDE / 系统
.idea/
*.iml
.vscode/
.DS_Store
Thumbs.db

# 日志
*.log
```

### 3. 确认密码不进 git 历史

**关键**：如果密码曾被提交过，单纯删除文件再提交，密码仍留在历史里。
最干净的做法（远程为空 / 仅 1 个提交时）：**amend 成单一干净提交**：
```bash
git add -A
git commit --amend -m "提交说明"
# 核验全历史无密码
git log --all -p | grep -c "<密码关键词>"   # 应为 0
```

若已多次提交、远程已有历史，需用 `git filter-repo` 或 BFG 清理历史（较复杂，建议在首次推送前就处理好）。

### 4. 预览将提交的文件

```bash
git add -A
git diff --cached --name-only           # 文件清单
git diff --cached --name-only | wc -l    # 文件数
git check-ignore <某文件>                # 确认某文件被排除
```

---

## 四、常见问题排查

### Q1: `fatal: Authentication failed ... Password authentication is not supported`
→ 用了密码而非 PAT。按第 1、2 步生成 PAT 并存入凭据管理器。

### Q2: `Failed to connect to github.com port 443`
→ 直连了 github.com。确认全局 `insteadOf` 代理规则在；`git remote get-url origin` 应显示 `ghproxy.net/...github.com`。

### Q3: `Cannot prompt because user interactivity is disabled`
→ 凭证未存进凭据管理器，且交互被禁用。回到第 2 步用 `git credential approve` 存好 PAT。

### Q4: 推送代理走错（如 `-c` 绕过没生效）
→ `-c 'url.....insteadof='` 设空值绕不过。用环境变量方式彻底忽略全局配置：
```bash
GIT_CONFIG_GLOBAL=/dev/null GIT_CONFIG_SYSTEM=/dev/null git -c credential.helper=manager <命令>
```
（这会绕过代理直连 github.com——但本机直连不通，仅用于测试，正常推送应保留代理。）

### Q5: PAT 泄露了
→ 立即到 https://github.com/settings/tokens **Revoke** 该 token，再生成新的。

---

## 五、本机一次性配置（已配好，仅供参考）

以下配置本机已完成，新项目无需重复：

```bash
# 全局代理改写（ghproxy）
git config --global url."https://ghproxy.net/https://github.com/".insteadOf "https://github.com/"

# 凭证助手
git config --global credential.helper manager

# ghproxy 用通用认证（generic）
git config --global credential.https://ghproxy.net.provider generic
```

---

## 六、备忘：本次推送的实际命令序列

```bash
# 1. 存 PAT（host=ghproxy.net）
printf "protocol=https\nhost=ghproxy.net\nusername=TUTU-1378\npassword=<PAT>\n\n" | git credential approve

# 2. 配远程
git remote add origin https://github.com/TUTU-1378/air-monitor-ns.git

# 3. 提交（amend 成单一干净提交，确保密码不进历史）
git add -A
git commit --amend -m "Initial commit: ..."

# 4. 推送
git push -u origin main
```
