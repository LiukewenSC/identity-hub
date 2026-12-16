/**
 * Handle CSRD (Cross-Site Redirect Directive) from fetch_result.
 * Replicates EO's handleCsrdRedirect behavior.
 *
 * method=GET: build URL with query params and window.location.href
 * method=POST: create hidden form and submit
 *
 * Note: EO's `if (param.key && param.value)` silently drops params with empty value.
 * We replicate this behavior intentionally.
 */
// 仅允许 http/https（含相对路径的同源解析结果）；javascript:/data: 等协议一律拒绝，
// 防止服务端字段被污染时把脚本 URL 写进 location 或表单 action。
function isSafeAction(action) {
  try {
    const u = new URL(action, window.location.origin)
    return u.protocol === 'http:' || u.protocol === 'https:'
  } catch {
    return false
  }
}

export function handleCsrdRedirect(csrd) {
  if (!csrd?.action || !isSafeAction(csrd.action)) {
    return
  }
  if (csrd.method === 'GET' || !csrd.method) {
    const url = new URL(csrd.action, window.location.origin)
    if (csrd.parameters) {
      csrd.parameters.forEach(param => {
        if (param.key && param.value) { // intentional: skip empty values (EO compat)
          url.searchParams.append(param.key, param.value)
        }
      })
    }
    window.location.href = url.toString()
  } else if (csrd.method === 'POST') {
    const form = document.createElement('form')
    form.method = 'POST'
    form.action = csrd.action
    if (csrd.postParameters) {
      csrd.postParameters.forEach(param => {
        if (param.key && param.value) {
          const input = document.createElement('input')
          input.type = 'hidden'
          input.name = param.key
          input.value = param.value
          form.appendChild(input)
        }
      })
    }
    document.body.appendChild(form)
    form.submit()
  }
}
