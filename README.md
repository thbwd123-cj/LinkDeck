# 轻连 LinkDeck 0.22.0

Android 手机端电视助手，支持 Android 8.0 及以上。新增场景、桌面快捷方式和四个快捷设置开关。详见[功能、使用方法和升级注意事项](CHANGELOG-0.22.0.md)。

## 编译和检查

使用 Linux、Python 3.10+ 和 JDK 17 或更新版本。首次构建需下载工具链。源码包不含签名密钥。

```bash
LINKDECK_UNSIGNED_ONLY=1 python3 build.py --toolchain .toolchain
ANDROID_JAR=.toolchain/platform/android-36/android.jar JSON_JAR=/path/to/json.jar bash tests/regression_0210.sh
```

JSON_JAR 指向 org.json 的 JVM 实现。正式构建需由持有原密钥的维护者在本地设置 LINKDECK_STORE_PASSWORD 和 LINKDECK_KEY_PASSWORD，再运行以下命令。

```bash
python3 build.py --release-keystore /path/to/original.jks --release-alias linkdeck
python3 tests/widget_apk.py .toolchain/build-tools-36/android-16/aapt dist/LinkDeck-0.22.0.apk
```

本次版本以 0.21.0 正式发布附件为基线。执行 bash tests/ci22.sh 可完成无签名编译和回归检查。较早版本测试脚本保留供参考，部分历史测试需要另备测试证书及 QA_SIGN_PASSWORD。请勿将私钥提交到仓库。
