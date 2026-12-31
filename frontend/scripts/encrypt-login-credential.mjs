import { encryptLoginCredential } from '../src/utils/loginCrypto.js'

/**
 * 命令行辅助：从 stdin 读取 { payload, keyInfo } JSON，输出 iha1 信封到 stdout。
 * 供本地联调脚本（PowerShell/Python）在拿到公钥端点响应后复用与浏览器一致的 SM2 加密逻辑。
 */
async function readStdin() {
  const chunks = []
  for await (const chunk of process.stdin) {
    chunks.push(Buffer.from(chunk))
  }
  return Buffer.concat(chunks).toString('utf8')
}

try {
  const input = JSON.parse(await readStdin())
  process.stdout.write(encryptLoginCredential(input.payload, input.keyInfo))
} catch (error) {
  process.stderr.write(`encrypt-login-credential failed: ${error.message}\n`)
  process.exit(1)
}
