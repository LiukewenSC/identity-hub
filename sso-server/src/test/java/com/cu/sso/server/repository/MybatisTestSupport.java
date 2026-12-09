package com.cu.sso.server.repository;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.nio.file.Path;

/**
 * sso-server 测试用 MyBatis 上下文：在临时 SQLite 库上建表、注册 Mapper，
 * 并提供与生产一致的 SqlSessionTemplate 和事务管理器。
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class MybatisTestSupport {

    private MybatisTestSupport() {
    }

    /**
     * 创建基于临时 SQLite 文件的 MyBatis 上下文。
     *
     * @param database    临时数据库文件路径
     * @param mapperTypes 需要注册的 Mapper 接口
     * @return 测试上下文
     */
    public static Context sqlite(Path database, Class<?>... mapperTypes) {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        new ResourceDatabasePopulator(
                new ClassPathResource("db/schema.sql"),
                new ClassPathResource("db/data.sql")).execute(dataSource);

        JdbcClient jdbcClient = JdbcClient.create(dataSource);
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        GlobalConfig globalConfig = new GlobalConfig();
        globalConfig.setBanner(false);
        globalConfig.setDbConfig(new GlobalConfig.DbConfig());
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
            throw new IllegalStateException("Unable to create MyBatis test context", e);
        }
    }

    /**
     * 测试上下文：DataSource、JdbcClient、Mapper 代理和事务管理器。
     *
     * @param dataSource         SQLite 数据源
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
