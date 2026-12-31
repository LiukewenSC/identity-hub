import smCrypto from 'sm-crypto'
import { encryptLoginCredential, extractSm2PublicKeyPoint } from '../src/utils/loginCrypto.js'

const { sm2 } = smCrypto

const SPKI_SM2_PREFIX = '3059301306072a8648ce3d020106082a811ccf5501822d034200'

function assert(condition, message) {
  if (!condition) {
    throw new Error(message)
  }
}

function hexToBytes(hex) {
  const bytes = new Uint8Array(hex.length / 2)
  for (let i = 0; i < bytes.length; i += 1) {
    bytes[i] = parseInt(hex.slice(i * 2, i * 2 + 2), 16)
  }
  return bytes
}

function base64UrlToHex(text) {
  const normalized = text.replace(/-/g, '+').replace(/_/g, '/')
  const padded = normalized + '='.repeat((4 - (normalized.length % 4)) % 4)
  return Buffer.from(padded, 'base64').toString('hex')
}

const { publicKey: publicKeyPoint, privateKey } = sm2.generateKeyPairHex()
const spkiBase64 = Buffer.from(SPKI_SM2_PREFIX + publicKeyPoint.toLowerCase(), 'hex').toString('base64')
assert(extractSm2PublicKeyPoint(spkiBase64) === publicKeyPoint.toLowerCase(),
  'SPKI DER 应解析出未压缩 SM2 公钥点')

const payload = {
  traceId: 'trace-login-1',
  username: 'admin',
  password: 'admin123'
}
const envelope = encryptLoginCredential(payload, {
  keyName: 'login-credential',
  keyId: 'login-v1',
  algorithm: 'SM2',
  publicKey: spkiBase64
})

const parts = envelope.split('.')
assert(parts.length === 5, 'iha1 信封必须为五段')
assert(parts[0] === 'iha1', '信封版本应为 iha1')
assert(parts[1] === 'SM2', '算法应为 SM2')
assert(parts[2] === 'login-credential', '逻辑密钥名应为 login-credential')
assert(parts[3] === 'login-v1', 'keyId 应匹配')
assert(/^[A-Za-z0-9_-]+$/.test(parts[4]), '载荷应为无填充 Base64URL')

const cipherHex = base64UrlToHex(parts[4])
assert(cipherHex.startsWith('04'), '密文载荷 C1 必须以未压缩点前缀 04 开头')
const viaJs = sm2.doDecrypt(cipherHex.slice(2), privateKey, 1)
assert(viaJs === JSON.stringify(payload), 'sm-crypto 解密应与原始 JSON 完全一致')

// 确保载荷长度大于单块 RSA-2048 上限时 SM2 仍可加密（验证无 190 字节限制依赖）。
const longPayload = {
  traceId: 'trace-' + 'x'.repeat(40),
  username: 'user-' + 'y'.repeat(40),
  password: 'p'.repeat(200)
}
const longEnvelope = encryptLoginCredential(longPayload, {
  keyName: 'login-credential',
  keyId: 'login-v1',
  algorithm: 'SM2',
  publicKey: spkiBase64
})
const longHex = base64UrlToHex(longEnvelope.split('.')[4])
assert(sm2.doDecrypt(longHex.slice(2), privateKey, 1) === JSON.stringify(longPayload),
  'SM2 应支持完整账号密码 JSON 载荷长度')

console.log('loginCrypto self-test passed: SM2 C1C3C2 with 04 prefix, iha1 envelope, base64url')
