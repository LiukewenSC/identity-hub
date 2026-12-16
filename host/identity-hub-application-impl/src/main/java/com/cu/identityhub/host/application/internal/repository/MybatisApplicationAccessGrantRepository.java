package com.cu.identityhub.host.application.internal.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.identityhub.host.application.domain.ApplicationAccessGrantBo;
import com.cu.identityhub.host.application.internal.entity.ApplicationAccessGrantEntity;
import com.cu.identityhub.host.application.internal.repository.mybatis.mapper.ApplicationAccessGrantMapper;
import com.cu.identityhub.host.permission.PermissionSubject;
import com.cu.identityhub.host.permission.PermissionSubjectType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Repository;

/**
 * 应用准入行仓储的 MyBatis-Plus 实现：实体与领域模型在本类转换。
 *
 * @author kewen
 * @since 2026-12-11
 */
@Repository
public class MybatisApplicationAccessGrantRepository implements ApplicationAccessGrantRepository {

    /** ROLE 型表达式前缀（类型打头，由枚举名派生，禁止散写字面量）。 */
    private static final String ROLE_PREFIX = PermissionSubjectType.ROLE.name() + ":";

    /** DEPT_ROLE 型表达式前缀（类型打头，由枚举名派生，禁止散写字面量）。 */
    private static final String DEPT_ROLE_PREFIX = PermissionSubjectType.DEPT_ROLE.name() + ":";

    /** 准入行 Mapper。 */
    private final ApplicationAccessGrantMapper mapper;

    public MybatisApplicationAccessGrantRepository(ApplicationAccessGrantMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<ApplicationAccessGrantBo> listByInstanceId(String applicationPluginInstanceId) {
        return mapper.selectList(Wrappers.<ApplicationAccessGrantEntity>lambdaQuery()
                        .eq(ApplicationAccessGrantEntity::getApplicationPluginInstanceId, applicationPluginInstanceId)
                        .orderByAsc(ApplicationAccessGrantEntity::getSubject))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<ApplicationAccessGrantBo> listByInstanceIds(Collection<String> applicationPluginInstanceIds) {
        // 空集合短路不查库：与单查同一排序口径（实例内按表达式升序），服务层据此分组后逐行语义不变。
        if (applicationPluginInstanceIds == null || applicationPluginInstanceIds.isEmpty()) {
            return List.of();
        }
        return mapper.selectList(Wrappers.<ApplicationAccessGrantEntity>lambdaQuery()
                        .in(ApplicationAccessGrantEntity::getApplicationPluginInstanceId,
                                applicationPluginInstanceIds)
                        .orderByAsc(ApplicationAccessGrantEntity::getApplicationPluginInstanceId)
                        .orderByAsc(ApplicationAccessGrantEntity::getSubject))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public boolean existsByInstanceIdAndSubject(String applicationPluginInstanceId, String subject) {
        return mapper.exists(Wrappers.<ApplicationAccessGrantEntity>lambdaQuery()
                .eq(ApplicationAccessGrantEntity::getApplicationPluginInstanceId, applicationPluginInstanceId)
                .eq(ApplicationAccessGrantEntity::getSubject, subject));
    }

    @Override
    public long countRoleRowsByInstanceId(String applicationPluginInstanceId) {
        return mapper.selectCount(Wrappers.<ApplicationAccessGrantEntity>lambdaQuery()
                .eq(ApplicationAccessGrantEntity::getApplicationPluginInstanceId, applicationPluginInstanceId)
                .and(w -> w.likeRight(ApplicationAccessGrantEntity::getSubject, ROLE_PREFIX)
                        .or()
                        .likeRight(ApplicationAccessGrantEntity::getSubject, DEPT_ROLE_PREFIX)));
    }

    @Override
    public boolean existsRoleReference(String systemCode, String roleCode) {
        // ROLE 行精确相等（编解码格式化）；DEPT_ROLE 行以 :<system_code>:<role_code> 后缀（角色 code 不含冒号）且类型段限定，避免误配。
        String roleSubject = new PermissionSubject(systemCode, PermissionSubjectType.ROLE, List.of(roleCode)).value();
        return mapper.exists(Wrappers.<ApplicationAccessGrantEntity>lambdaQuery()
                .and(w -> w.eq(ApplicationAccessGrantEntity::getSubject, roleSubject)
                        .or()
                        .likeLeft(ApplicationAccessGrantEntity::getSubject, ":" + systemCode + ":" + roleCode)
                        .likeRight(ApplicationAccessGrantEntity::getSubject, DEPT_ROLE_PREFIX)));
    }

    @Override
    public void insert(ApplicationAccessGrantBo grant) {
        long now = Instant.now().toEpochMilli();
        ApplicationAccessGrantEntity entity = toEntity(grant);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        mapper.insert(entity);
        grant.setId(entity.getId());
    }

    @Override
    public void deleteById(String applicationPluginInstanceId, long grantId) {
        mapper.delete(Wrappers.<ApplicationAccessGrantEntity>lambdaQuery()
                .eq(ApplicationAccessGrantEntity::getApplicationPluginInstanceId, applicationPluginInstanceId)
                .eq(ApplicationAccessGrantEntity::getId, grantId));
    }

    @Override
    public void deleteByInstanceId(String applicationPluginInstanceId) {
        mapper.delete(Wrappers.<ApplicationAccessGrantEntity>lambdaQuery()
                .eq(ApplicationAccessGrantEntity::getApplicationPluginInstanceId, applicationPluginInstanceId));
    }

    private ApplicationAccessGrantBo toDomain(ApplicationAccessGrantEntity entity) {
        ApplicationAccessGrantBo grant = new ApplicationAccessGrantBo();
        grant.setId(entity.getId());
        grant.setApplicationPluginInstanceId(entity.getApplicationPluginInstanceId());
        grant.setSubject(entity.getSubject());
        return grant;
    }

    private ApplicationAccessGrantEntity toEntity(ApplicationAccessGrantBo grant) {
        ApplicationAccessGrantEntity entity = new ApplicationAccessGrantEntity();
        entity.setId(grant.getId());
        entity.setApplicationPluginInstanceId(grant.getApplicationPluginInstanceId());
        entity.setSubject(grant.getSubject());
        return entity;
    }
}
