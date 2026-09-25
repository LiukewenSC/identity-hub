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
export function handleCsrdRedirect(csrd) {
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
