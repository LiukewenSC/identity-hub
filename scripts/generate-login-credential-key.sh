#!/usr/bin/env bash
# 生成本地开发/示例环境使用的账号密码登录 SM2 密钥对，输出可直接 source/eval 的环境变量导出语句。
# 私钥只出现在标准输出中，请仅保存到本地被忽略的配置或当前 shell 环境；不要提交到仓库。

set -euo pipefail

if ! command -v openssl >/dev/null 2>&1; then
    echo "[identity-hub] ERROR: openssl 不可用；请安装 OpenSSL 3.x 后重试" >&2
    exit 1
fi

tmp_dir="$(mktemp -d)"
cleanup() {
    rm -rf "$tmp_dir"
}
trap cleanup EXIT

if ! openssl genpkey -algorithm EC -pkeyopt ec_paramgen_curve:SM2 -out "$tmp_dir/sm2.pem" >/dev/null 2>&1; then
    echo "[identity-hub] ERROR: 当前 openssl 不支持 SM2 曲线（需要 OpenSSL 3.x）" >&2
    exit 1
fi

private_key="$(openssl pkcs8 -topk8 -nocrypt -in "$tmp_dir/sm2.pem" -outform DER | openssl base64 -A)"
public_key="$(openssl pkey -in "$tmp_dir/sm2.pem" -pubout -outform DER | openssl base64 -A)"

cat <<EOF
# 账号密码登录 SM2 密钥（仅限本地开发/示例环境），执行：source <(scripts/generate-login-credential-key.sh)
export IDENTITY_HUB_CRYPTO_ASYMMETRIC_LOGIN_CREDENTIAL_V1_PRIVATE_KEY='$private_key'
export IDENTITY_HUB_CRYPTO_ASYMMETRIC_LOGIN_CREDENTIAL_V1_PUBLIC_KEY='$public_key'
EOF
