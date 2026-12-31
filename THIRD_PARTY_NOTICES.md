<!-- © 2026 kkkzheli — Codex for Android (kkkzheli) -->
# Third-Party Notices / 第三方声明

本项目（Codex Android，非官方个人项目）以 **GNU GPL v3.0 或更高版本** 发布（见 [LICENSE](LICENSE)）。APK 内嵌或使用了以下第三方组件，其版权与许可证归各自作者所有。许可证信息取自实际下载的包内文件与官方仓库（2026-12-26 核对）。

## 1. Debian GNU/Linux 13 (trixie) 精简 arm64 根文件系统

- 来源：Docker Hub 官方镜像 `library/debian:trixie-slim`（arm64），层 digest 锁定在 `scripts/runtime.lock.json`。
- 版权：Debian Project 及各软件包作者；Debian 主线软件包均遵循 Debian 自由软件准则（DFSG），多为 GPL/LGPL/BSD/MIT/MPL 等自由软件许可证。
- 该精简镜像包含 78 个软件包（`apt`、`base-files`、`base-passwd`、`bash`、`coreutils`、`dash`、`debconf`、`debian-archive-keyring`、`debianutils`、`diffutils`、`dpkg`、`findutils`、`gcc-14-base`、`grep`、`gzip`、`hostname`、`init-system-helpers`、`libacl1`、`libapt-pkg7.0`、`libattr1`、`libaudit-common`、`libaudit1`、`libblkid1`、`libbsd0`、`libbz2-1.0`、`libc-bin`、`libc6`、`libcap-ng0`、`libcap2`、`libcrypt1`、`libdb5.3t64`、`libdebconfclient0`、`libgcc-s1`、`libgmp10`、`libhogweed6t64`、`liblastlog2-2`、`liblz4-1`、`liblzma5`、`libmd0`、`libmount1`、`libnettle8t64`、`libpam-modules`、`libpam-modules-bin`、`libpam-runtime`、`libpam0g`、`libpcre2-8-0`、`libseccomp2`、`libselinux1`、`libsemanage-common`、`libsemanage2`、`libsepol2`、`libsmartcols1`、`libsqlite3-0`、`libssl3t64`、`libstdc++6`、`libsystemd0`、`libtinfo6`、`libudev1`、`libuuid1`、`libxxhash0`、`libzstd1`、`login`、`login.defs`、`mawk`、`mount`、`ncurses-base`、`ncurses-bin`、`openssl-provider-legacy`、`passwd`、`perl-base`、`sed`、`sqv`、`sysvinit-utils`、`tar`、`tzdata`、`util-linux`、`zlib1g`）。
- 自 0.2.0 起，在本镜像基础上通过 Debian 官方仓库追加安装了常用开发工具（`git`、`python3`、`curl`、`wget`、`openssl`、`nano`、`jq`、`less`、`file`、`procps`、`patch`、`bzip2`、`xz-utils`、`zip`、`unzip`、`ca-certificates` 及其依赖），各自许可证以 Debian 包声明为准（多为 GPL / BSD / MIT / Apache-2.0 / Artistic 等自由软件许可证），版权归各上游作者所有。
- 说明：slim 镜像已去除 `/usr/share/doc` 文档目录；完整版权与许可证原文可从 Debian 源码包或对应上游项目获取（<https://www.debian.org/legal/licenses/>）。Debian 源码可通过 <https://snapshot.debian.org/> 按对应版本获取。
- 许可证汇总：<https://www.debian.org/legal/licenses/>

## 2. PRoot 5.1.107.105（Termux aarch64 包）

- 来源：Termux 官方仓库 `proot_5.1.107.105_aarch64.deb`（SHA-256 锁定于 `scripts/runtime.lock.json`）；发行文件 `usr/bin/proot` 与 `usr/libexec/proot/loader` 在本项目中分别以 `libproot.so`、`libproot_loader.so` 形式打包。
- 许可证：**GPL-2.0**（包内 `usr/share/doc/proot/copyright` 指向 `LICENSES/GPL-2.0.txt`）。
- 上游项目：PRoot（<https://proot-me.github.io/>，源码 <https://github.com/proot-me/proot>）；Termux 打包：<https://github.com/termux/termux-packages>。
- 本项目未修改 PRoot 二进制；GPL-2.0 源码可从上述上游与 Termux 包仓库获取。

## 3. libtalloc 2.6.0（Termux aarch64 包）

- 来源：Termux 官方仓库 `libtalloc_2.6.0_aarch64.deb`；发行文件 `usr/lib/libtalloc.so.2.6.0` 以 `libtalloc_impl.so` 打包，运行时复制为 `libtalloc.so.2`。
- 许可证：**GPL-3.0**（包内 `usr/share/doc/libtalloc/copyright` 指向 `LICENSES/GPL-3.0.txt`；Samba talloc 上游可能采用 LGPL-3.0-or-later 或 GPL-3.0-or-later 双许可，以 Termux 包内声明为准）。
- 上游项目：<https://talloc.samba.org/>；Termux 打包：<https://github.com/termux/termux-packages>。

## 4. libandroid-shmem 0.7（Termux aarch64 包）

- 来源：Termux 官方仓库 `libandroid-shmem_0.7_aarch64.deb`；发行文件 `usr/lib/libandroid-shmem.so` 以 `libandroid_shmem.so` 打包，运行时复制为 `libandroid-shmem.so`。
- 许可证：**BSD-3-Clause**（包内 `usr/share/doc/libandroid-shmem/copyright`：Copyright (c) 2013, Sergii Pylypenko；Copyright (c) 2017, Fredrik Fornwall；All rights reserved）。
- 上游项目：<https://github.com/termux/libandroid-shmem>。

## 5. OpenAI Codex CLI 0.180.0（`@openai/codex` linux-arm64）

- 来源：npm registry `@openai/codex/-/codex-0.180.0-linux-arm64.tgz`（SHA-256 锁定于 `scripts/runtime.lock.json`）。
- 许可证：**Apache-2.0**（包内 `package/package.json` 中 `"license": "Apache-2.0"`）。
- 上游项目：<https://github.com/openai/codex>（Copyright OpenAI）。
- 包内附带 `codex-resources/voice/NOTICE.md` 及 `codex-resources/voice/licenses/` 下的第三方许可证：PCRE2、libffi、Opus、proxy-libintl、sljit、zlib、LGPL-2.1 等；这些声明随 Codex 发行包一并保留在 APK 内的 rootfs 中（`/usr/local/lib/codex/vendor/aarch64-unknown-linux-musl/codex-resources/voice/`）。
- 自 0.2.4 起，APK 的 `app/src/main/assets/model_catalog/` 内嵌同一版本 Codex 上游仓库的模型目录（`codex-models-0.180.0.json`，来自上游 `models.json`）与基础指令（`base-instructions-0.180.0.md`，来自上游 `prompt.md`），用于在本地生成自定义厂商模型的离线静态目录（`model_catalog_json`）。同样适用 **Apache-2.0** 许可，Copyright OpenAI；未修改其内容。

## 6. Mozilla CA 证书包（cacert.pem）

- 来源：<https://curl.se/ca/cacert.pem>（从 Mozilla 根证书库导出的 CA 证书包，2026-12-03 版；SHA-256 锁定于 `scripts/runtime.lock.json`）。
- 许可证：**Mozilla Public License 2.0**（证书包文件头声明）；<https://mozilla.org/MPL/2.0/>。
- 用途：写入 Debian rootfs 的 `/etc/ssl/certs/ca-certificates.crt`，供 Codex 引擎进行标准 HTTPS 请求时的证书校验。

## 7. KaTeX 0.19.2（内嵌于 `app/src/main/assets/katex/`）

- 来源：KaTeX 官方 npm 发行包 `katex@0.19.2`（`dist/katex.min.js`、`dist/katex.min.css`、`dist/fonts/*.woff2` 共 20 个字体文件及 `LICENSE`），随 APK 打包并在本地 WebView 中渲染 LaTeX 公式，不访问网络。
- 许可证：**MIT**（版权归 Khan Academy 及 KaTeX 贡献者所有；完整原文见 `app/src/main/assets/katex/LICENSE`）。
- 上游项目：<https://github.com/KaTeX/KaTeX>。

## 8. OpenAI 名称与图标（商标）

- OpenAI、OpenAI 结形标志、Codex 名称与图标为 **OpenAI 的商标**。
- 本项目的启动图标由官方 Codex Windows 应用包内的白色 OpenAI 结形图标素材生成（`scripts/make_icons.py`），用于该**非官方个人应用**的图标展示，不表示 OpenAI 的赞助、认可或关联。
- 本项目在 README 与关于信息中明确声明：**非官方应用，与 OpenAI 无关联；OpenAI、Codex 名称与图标归 OpenAI 所有。** OpenAI 品牌规范（<https://openai.com/policies/brand-guidelines/>）。

## 9. 主要构建与运行依赖（未内嵌源码，随 APK 引入的目标代码）

| 组件 | 版本 | 许可证 |
|---|---|---|
| Kotlin / kotlinx.coroutines / kotlinx.serialization | 2.0.21 / 1.8.1 / 1.7.3 | Apache-2.0 |
| Jetpack Compose（BOM）、Material 3、Activity Compose、Lifecycle、Core KTX | BOM 2024.09.02 等 | Apache-2.0 |
| Android Gradle Plugin / Gradle | 8.5.2 / 8.9 | Apache-2.0 |
| KaTeX（assets/katex，见第 7 节） | 0.19.2 | MIT |
| JUnit | 4.13.2 | EPL-1.0 |

## 10. 模型价格表与 DeepSeek 峰谷计价数据

- 内置价格表中的部分模型定价数据来自 <https://github.com/farion1231/cc-switch>。
- 许可证：**MIT**
- 版权声明与许可原文：

```text
MIT License

Copyright (c) 2025 Jason Young

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
