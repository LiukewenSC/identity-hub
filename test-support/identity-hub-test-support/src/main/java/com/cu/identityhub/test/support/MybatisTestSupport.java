package com.cu.identityhub.test.support;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;

/**
 * 共享测试用 MyBatis 上下文：在固定 MySQL 实例的独立 schema 上
 * 执行中央 schema/data，注册 Mapper，并提供与生产一致的 SqlSessionTemplate
 * 和事务管理器。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class MybatisTestSupport {

    private static final SnowflakeIdGenerator ID_GENERATOR = new SnowflakeIdGenerator(1, 1);

    private MybatisTestSupport() {
    }

    /**
     * 创建基于独立 MySQL schema 的 MyBatis 上下文。
     *
     * @param mapperTypes 需要注册的 Mapper 接口
     * @return 测试上下文
     * @throws IllegalStateException 创建 MyBatis 上下文失败时抛出
     */
    public static Context mysql(Class<?>... mapperTypes) {
        return mysql(MySqlTestSchema.create(), mapperTypes);
    }

    /**
     * 创建基于独立 MySQL schema 的 MyBatis 上下文，并加载基础与 sample 种子。
     *
     * @param mapperTypes 需要注册的 Mapper 接口
     * @return 测试上下文
     * @throws IllegalStateException 创建 MyBatis 上下文失败时抛出
     */
    public static Context mysqlWithSampleData(Class<?>... mapperTypes) {
        return mysql(MySqlTestSchema.createWithSampleData(), mapperTypes);
    }

    private static Context mysql(MySqlTestSchema schema, Class<?>... mapperTypes) {
        DataSource dataSource = schema.dataSource();
        JdbcClient jdbcClient = JdbcClient.create(dataSource);

        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        GlobalConfig globalConfig = new GlobalConfig();
        globalConfig.setBanner(false);
        GlobalConfig.DbConfig dbConfig = new GlobalConfig.DbConfig();
        dbConfig.setIdType(IdType.ASSIGN_ID);
        globalConfig.setDbConfig(dbConfig);
        globalConfig.setIdentifierGenerator(entity -> ID_GENERATOR.nextId());
        GlobalConfigUtils.setGlobalConfig(configuration, globalConfig);
        for (Class<?> mapperType : mapperTypes) {
            configuration.addMapper(mapperType);
        }

        try {
            MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
            factoryBean.setDataSource(dataSource);
            factoryBean.setConfiguration(configuration);
            factoryBean.setGlobalConfig(globalConfig);
            SqlSessionFactory sqlSessionFactory = factoryBean.getObject();
            return new Context(
                    dataSource,
                    jdbcClient,
                    new SqlSessionTemplate(sqlSessionFactory),
                    new DataSourceTransactionManager(dataSource));
        } catch (Exception e) {
            schema.close();
            throw new IllegalStateException("Unable to create MyBatis test context", e);
        }
    }

    /**
     * 测试上下文：DataSource、JdbcClient、Mapper 代理和事务管理器。
     *
     * @param dataSource         MySQL 数据源
     * @param jdbcClient         schema 初始化和断言查询使用
     * @param sqlSessionTemplate Mapper 代理入口
     * @param transactionManager 事务管理器
     * @author kewen
     * @since 2026-12-09
     */
    public record Context(DataSource dataSource, JdbcClient jdbcClient, SqlSessionTemplate sqlSessionTemplate,
                          PlatformTransactionManager transactionManager) {

        /**
         * 获取 Mapper 代理。
         *
         * @param type Mapper 接口
         * @return Mapper 代理
         */
        public <T> T mapper(Class<T> type) {
            return sqlSessionTemplate.getMapper(type);
        }

        /**
         * 创建编程式事务模板。
         *
         * @return 事务模板
         */
        public TransactionTemplate transactionTemplate() {
            return new TransactionTemplate(transactionManager);
        }
    }
}
