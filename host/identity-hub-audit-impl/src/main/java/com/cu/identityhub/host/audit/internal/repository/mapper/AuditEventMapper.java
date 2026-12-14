package com.cu.identityhub.host.audit.internal.repository.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.identityhub.host.audit.internal.entity.AuditEventEntity;

/**
 * audit_event 表的 Mapper：基础 CRUD 由 MyBatis-Plus 提供，仓储在 BaseMapper 上组合条件构造器。
 *
 * @author kewen
 * @since 2026-12-14
 */
public interface AuditEventMapper extends BaseMapper<AuditEventEntity> {
}
