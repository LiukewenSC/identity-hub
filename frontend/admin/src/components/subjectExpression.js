// 主体表达式建构工具：类型打头语法，与后端 PermissionSubjectCodec 同一规则。
// USER/DEPT/RELATIONDEPT 只带自身 code；ROLE 为 类型:系统:角色；DEPT_ROLE 为 类型:部门:系统:角色。

/** 类型前缀常量（表达式第一段）：全前端唯一定义处，禁止 elsewhere 散写带冒号前缀。 */
export const SUBJECT_PREFIXES = {
  USER: 'USER:',
  DEPT: 'DEPT:',
  RELATIONDEPT: 'RELATIONDEPT:',
  ROLE: 'ROLE:',
  DEPT_ROLE: 'DEPT_ROLE:'
}

/**
 * 按选择建构主体表达式字符串；引用未选齐时返回空字符串。
 *
 * @param {object} selection - { subjectType, userId, deptId, roleId }（id 为字符串主键）
 * @param {object} options - { roles, users, departments, systemCode }
 * @returns {string} 主体表达式或空字符串
 */
export function buildSubjectExpression(selection, options) {
  if (!selection) return ''
  const roles = options?.roles || []
  const users = options?.users || []
  const departments = options?.departments || []
  const systemCode = options?.systemCode || ''
  const role = roles.find((item) => String(item.id) === String(selection.roleId || ''))
  const user = users.find((item) => String(item.id) === String(selection.userId || ''))
  const dept = departments.find((item) => String(item.id) === String(selection.deptId || ''))
  switch (selection.subjectType) {
    case 'USER':
      return user ? `${SUBJECT_PREFIXES.USER}${user.employeeNo}` : ''
    case 'DEPT':
      return dept ? `${SUBJECT_PREFIXES.DEPT}${dept.deptCode}` : ''
    case 'RELATIONDEPT':
      return dept ? `${SUBJECT_PREFIXES.RELATIONDEPT}${dept.deptCode}` : ''
    case 'ROLE':
      return role && systemCode ? `${SUBJECT_PREFIXES.ROLE}${systemCode}:${role.code}` : ''
    case 'DEPT_ROLE':
      return dept && role && systemCode
        ? `${SUBJECT_PREFIXES.DEPT_ROLE}${dept.deptCode}:${systemCode}:${role.code}`
        : ''
    default:
      return ''
  }
}

/** 从主体表达式取类型段（第一段恒为类型）。 */
export function subjectTypeOf(subject) {
  return String(subject || '').split(':')[0] || ''
}

/** 主体类型中文标签。 */
export function subjectTypeLabelOf(subject) {
  const type = subjectTypeOf(subject)
  return {
    USER: '用户',
    ROLE: '角色',
    DEPT: '机构',
    RELATIONDEPT: '上级机构',
    DEPT_ROLE: '机构 + 角色'
  }[type] || type || '—'
}
