#!/bin/bash
# ============================================================
# Zvec Android 移植 - 子模块补丁应用脚本
# ============================================================
# 用法: 在 zvec 根目录执行
#   bash patches/apply_patches.sh
#
# 说明: 子模块(Arrow/antlr/glog)的源码修改无法直接提交到主仓库，
#       因此以 patch 文件保存，clone 后需要手动应用。
# ============================================================

set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
ZVEC_ROOT="$(dirname "$SCRIPT_DIR")"

echo "========================================"
echo "  应用 Zvec Android 子模块补丁"
echo "========================================"
echo "项目根目录: $ZVEC_ROOT"
echo ""

# 1. Arrow 补丁 (4 个文件)
echo "[1/3] 应用 Arrow 补丁..."
cd "$ZVEC_ROOT/thirdparty/arrow/apache-arrow-21.0.0"
if git diff --quiet HEAD 2>/dev/null; then
    git apply "$SCRIPT_DIR/arrow-android-fix.patch"
    echo "  ✅ Arrow 补丁已应用 (ThirdpartyToolchain.cmake, source_node.cc, visibility.h, tz.cpp)"
else
    echo "  ⏭️  Arrow 已有修改，跳过"
fi

# 2. antlr4 补丁 (2 个文件)
echo "[2/3] 应用 antlr4 补丁..."
cd "$ZVEC_ROOT/thirdparty/antlr/antlr4"
if git diff --quiet HEAD 2>/dev/null; then
    git apply "$SCRIPT_DIR/antlr-android-fix.patch"
    echo "  ✅ antlr4 补丁已应用 (CMakeLists.txt)"
else
    echo "  ⏭️  antlr4 已有修改，跳过"
fi

# 3. glog 补丁 (1 个文件)
echo "[3/3] 应用 glog 补丁..."
cd "$ZVEC_ROOT/thirdparty/glog/glog-0.5.0"
if git diff --quiet HEAD 2>/dev/null; then
    git apply "$SCRIPT_DIR/glog-android-fix.patch"
    echo "  ✅ glog 补丁已应用 (CMakeLists.txt)"
else
    echo "  ⏭️  glog 已有修改，跳过"
fi

echo ""
echo "========================================"
echo "  所有补丁已应用完成！"
echo "========================================"
