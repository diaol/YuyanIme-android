# 模糊音 prism 生成工具

`imesdk/src/main/assets/fuzzy_prism/*.prism.bin` 由本工具基于 `imesdk/src/main/assets/rime/build/*.prism.bin` 生成，
为 zh/z、ch/c、sh/s 模糊音在 Rime 预编译 prism 中补充模糊拼写（保留原 dict/schema 校验和，引擎直接加载不重建）。

- `fuzzy_prism.cpp`：生成逻辑
- `darts.h`：取自 [librime](https://github.com/rime/librime)（BSD-3-Clause），用于构建 prism 的 double-array trie
- 编译（任意 C++17 工具链，或 NDK 交叉编译到 Android 设备执行）：

```sh
clang++ -std=c++17 -O2 -o fuzzy_prism fuzzy_prism.cpp
# 或
aarch64-linux-android28-clang++ -std=c++17 -O2 -static-libstdc++ -o fuzzy_prism fuzzy_prism.cpp
```

- 生成（以 pinyin 为音节名参考）：

```sh
for s in pinyin t9_pinyin double_pinyin_flypy double_pinyin_natural double_pinyin_abc \
         double_pinyin_mspy double_pinyin_sogou double_pinyin_ziguang double_pinyin_ls17; do
  ./fuzzy_prism $s pinyin.prism.bin $s.prism.bin ../imesdk/src/main/assets/fuzzy_prism/$s.prism.bin
done
```
