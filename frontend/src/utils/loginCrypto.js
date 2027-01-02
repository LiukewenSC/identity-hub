import smCrypto from 'sm-crypto'

const { sm2 } = smCrypto

/**
 * 将 Base64 文本解码为字节数组；支持标准 Base64 与空白。
 */
function base64ToBytes(text) {
  // 服务端下发的公钥可能带换行（MIME 风格 Base64），atob 不接受空白，先剥掉再解码。
  const normalized = String(text || '').replace(/\s+/g, '')
  if (!normalized) {
    throw new Error('public key is empty')
  }
  const binary = atob(normalized)
  const bytes = new Uint8Array(binary.length)
  for (let i = 0; i < binary.length; i += 1) {
    bytes[i] = binary.charCodeAt(i)
  }
  return bytes
}

/**
 * 将字节数组编码为无填充 Base64URL。
 */
function bytesToBase64Url(bytes) {
  let binary = ''
  for (let i = 0; i < bytes.length; i += 1) {
    binary += String.fromCharCode(bytes[i])
  }
  // 与后端 CryptoTokenFormat 对齐无填充 Base64URL：'+' '/' 与 '=' 在 URL 中不安全且后端字符集不接受填充。
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/g, '')
}

/**
 * 将十六进制文本转换为字节数组。
 */
function hexToBytes(hex) {
  if (typeof hex !== 'string' || hex.length === 0 || hex.length % 2 !== 0 || !/^[0-9a-fA-F]+$/.test(hex)) {
    throw new Error('invalid ciphertext hex')
  }
  const bytes = new Uint8Array(hex.length / 2)
  for (let i = 0; i < bytes.length; i += 1) {
    bytes[i] = parseInt(hex.slice(i * 2, i * 2 + 2), 16)
  }
  return bytes
}

/**
 * 将字节数组编码为小写十六进制文本。
 */
function bytesToHex(bytes) {
  let hex = ''
  for (let i = 0; i < bytes.length; i += 1) {
    hex += bytes[i].toString(16).padStart(2, '0')
  }
  return hex
}

/**
 * 读取一个最小 DER TLV 元素，仅用于解析 X.509 SubjectPublicKeyInfo。
 */
function readDerElement(bytes, offset) {
  if (offset + 2 > bytes.length) {
    throw new Error('invalid public key DER')
  }
  const tag = bytes[offset]
  let length = bytes[offset + 1]
  let headerLength = 2
  if ((length & 0x80) !== 0) {
    const lengthBytes = length & 0x7f
    // 长形式长度上限 4 字节且不得越界：伪造的超长长度头在此被截断拒绝，不把越界偏移带进后续解析。
    if (lengthBytes === 0 || lengthBytes > 4 || offset + 2 + lengthBytes > bytes.length) {
      throw new Error('invalid public key DER length')
    }
    length = 0
    for (let i = 0; i < lengthBytes; i += 1) {
      length = (length << 8) | bytes[offset + 2 + i]
    }
    headerLength = 2 + lengthBytes
  }
  const contentStart = offset + headerLength
  const end = contentStart + length
  if (end > bytes.length) {
    throw new Error('truncated public key DER')
  }
  return { tag, contentStart, end, length }
}

/**
 * 从 X.509 SPKI DER Base64 公钥中提取 SM2 未压缩公钥点（04||X||Y，130 位十六进制）。
 */
export function extractSm2PublicKeyPoint(publicKeyBase64) {
  const bytes = base64ToBytes(publicKeyBase64)
  const outer = readDerElement(bytes, 0)
  if (outer.tag !== 0x30 || outer.end !== bytes.length) {
    throw new Error('invalid public key DER sequence')
  }
  const algorithm = readDerElement(bytes, outer.contentStart)
  if (algorithm.tag !== 0x30) {
    throw new Error('invalid public key algorithm identifier')
  }
  const bitString = readDerElement(bytes, algorithm.end)
  if (bitString.tag !== 0x03 || bitString.end !== outer.end) {
    throw new Error('invalid public key bit string')
  }
  if (bitString.length < 2 || bytes[bitString.contentStart] !== 0) {
    throw new Error('invalid public key unused bits')
  }
  const pointStart = bitString.contentStart + 1
  const pointLength = bitString.length - 1
  // 只接受 sm2p256v1 的未压缩点（0x04||X||Y 共 65 字节）：压缩点/异曲线点喂给 sm-crypto 只会解出乱码，
  // 在此明确拒绝而不是产出一封后端永远解不开的凭据信封。
  if (pointLength !== 65 || bytes[pointStart] !== 0x04) {
    throw new Error('unsupported SM2 public key point')
  }
  return bytesToHex(bytes.slice(pointStart, pointStart + pointLength))
}

/**
 * 使用服务端下发的 active SM2 公钥加密账号密码登录载荷并拼装 iha1 信封。
 *
 * @param payload  { traceId, username, password }
 * @param keyInfo  { keyName, keyId, algorithm, publicKey }
 * @returns iha1.SM2.<keyName>.<keyId>.<base64url(C1||C3||C2)>
 */
export function encryptLoginCredential(payload, keyInfo) {
  if (!payload || typeof payload.traceId !== 'string' || !payload.traceId
      || typeof payload.username !== 'string' || !payload.username
      || typeof payload.password !== 'string' || !payload.password) {
    throw new Error('invalid login credential payload')
  }
  // keyInfo 必须来自服务端 /credential-key 的 active 下发结果：算法不是 SM2 或缺 keyId 时在此失败，
  // 不用上一版本缓存的公钥凑合加密——轮转后旧公钥加密的信封会被后端按新 keyId 拒绝，错误定位反而更难。
  if (!keyInfo || keyInfo.algorithm !== 'SM2'
      || typeof keyInfo.keyName !== 'string' || !keyInfo.keyName
      || typeof keyInfo.keyId !== 'string' || !keyInfo.keyId
      || typeof keyInfo.publicKey !== 'string' || !keyInfo.publicKey) {
    throw new Error('invalid login credential key')
  }
  const publicKeyPoint = extractSm2PublicKeyPoint(keyInfo.publicKey)
  const plaintext = JSON.stringify({
    traceId: payload.traceId,
    username: payload.username,
    password: payload.password
  })
  // sm-crypto 的 C1C3C2 输出不含 04 前缀，而后端 BouncyCastle SM2Engine 要求 C1 为未压缩点，故手动补 04；
  // mode 参数 1 即 C1C3C2，与后端 SM2Engine.Mode.C1C3C2 布局逐字节对位，改任一侧模式都要同步改另一侧。
  const cipherHex = `04${sm2.doEncrypt(plaintext, publicKeyPoint, 1)}`
  const ciphertext = hexToBytes(cipherHex)
  // 信封头用服务端下发的 keyName/keyId（当前 active 版本）拼装而非写死：轮转后前端自动跟随，
  // 写死旧 keyId 会使后端按已下线版本查不到私钥而失败关闭。
  return `iha1.SM2.${keyInfo.keyName}.${keyInfo.keyId}.${bytesToBase64Url(ciphertext)}`
}
