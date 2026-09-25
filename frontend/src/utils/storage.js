const LOGIN_STATE_KEY = 'loginStateId'

export function saveLoginStateId(id) {
  sessionStorage.setItem(LOGIN_STATE_KEY, id)
}

export function getLoginStateId() {
  return sessionStorage.getItem(LOGIN_STATE_KEY)
}

export function clearLoginStateId() {
  sessionStorage.removeItem(LOGIN_STATE_KEY)
}
