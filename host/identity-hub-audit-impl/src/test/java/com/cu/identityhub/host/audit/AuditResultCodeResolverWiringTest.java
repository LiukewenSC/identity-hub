package com.cu.identityhub.host.audit;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.host.audit.internal.web.AuditResultCodeExceptionResolver;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.lang.reflect.Field;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * spike 验证：审计结果码解析器在 Boot 装配下排在默认解析器链之前，
 * 返回 null 放行后既有异常响应保持不变，且结果码已写入请求属性。
 *
 * @author kewen
 * @since 2026-12-15
 */
class AuditResultCodeResolverWiringTest {

    @Test
    void resolverRunsBeforeDefaultChainAndLeavesResponseUnchanged() throws Exception {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        WebMvcAutoConfiguration.class, DispatcherServletAutoConfiguration.class))
                .withUserConfiguration(SpikeWebConfiguration.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(AuditResultCodeExceptionResolver.class);
                    assertThat(context).hasSingleBean(DispatcherServlet.class);

                    DispatcherServlet dispatcherServlet = context.getBean(DispatcherServlet.class);
                    MockMvc mockMvc = MockMvcBuilders
                            .webAppContextSetup((WebApplicationContext) context)
                            .build();

                    mockMvc.perform(get("/spike"))
                            .andExpect(status().isBadRequest())
                            .andExpect(content().string("handled:BAD_REQUEST"))
                            .andExpect(request().attribute(
                                    AuditRequestAttributes.RESULT_CODE, "BAD_REQUEST"));

                    dispatcherServlet.init(new org.springframework.mock.web.MockServletConfig(
                            ((WebApplicationContext) context).getServletContext(), "dispatcherServlet"));
                    List<HandlerExceptionResolver> resolvers = handlerExceptionResolvers(dispatcherServlet);
                    int auditIndex = indexOf(resolvers, AuditResultCodeExceptionResolver.class);
                    assertThat(auditIndex).isGreaterThanOrEqualTo(0);
                    assertThat(indexOf(resolvers, org.springframework.web.servlet.handler.HandlerExceptionResolverComposite.class))
                            .isGreaterThan(auditIndex);
                });
    }

    private List<HandlerExceptionResolver> handlerExceptionResolvers(DispatcherServlet servlet) throws Exception {
        Field field = DispatcherServlet.class.getDeclaredField("handlerExceptionResolvers");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<HandlerExceptionResolver> resolvers = (List<HandlerExceptionResolver>) field.get(servlet);
        return resolvers;
    }

    private int indexOf(List<HandlerExceptionResolver> resolvers,
                        Class<? extends HandlerExceptionResolver> type) {
        for (int i = 0; i < resolvers.size(); i++) {
            if (type.isInstance(resolvers.get(i))) {
                return i;
            }
        }
        return -1;
    }

    /**
     * spike Web 装配。
     *
     * @author kewen
     * @since 2026-12-15
     */
    @Configuration(proxyBeanMethods = false)
    static class SpikeWebConfiguration {

        /**
         * 创建审计结果码解析器。
         *
         * @return 解析器
         */
        @Bean
        AuditResultCodeExceptionResolver auditResultCodeExceptionResolver() {
            return new AuditResultCodeExceptionResolver();
        }

        /**
         * 创建 spike 控制器。
         *
         * @return 控制器
         */
        @Bean
        SpikeController spikeController() {
            return new SpikeController();
        }

        /**
         * 创建模拟全局异常处理。
         *
         * @return 异常处理器
         */
        @Bean
        SpikeAdvice spikeAdvice() {
            return new SpikeAdvice();
        }
    }

    /**
     * spike 控制器。
     *
     * @author kewen
     * @since 2026-12-15
     */
    @RestController
    static class SpikeController {

        /**
         * 抛出业务异常。
         *
         * @return 不可达
         */
        @GetMapping("/spike")
        String spike() {
            throw new BusinessException(CommonErrors.BAD_REQUEST);
        }
    }

    /**
     * 模拟全局异常处理：保持既有响应语义。
     *
     * @author kewen
     * @since 2026-12-15
     */
    @RestControllerAdvice
    static class SpikeAdvice {

        /**
         * 业务异常响应。
         *
         * @param exception 业务异常
         * @return 400 响应
         */
        @ExceptionHandler(BusinessException.class)
        ResponseEntity<String> handle(BusinessException exception) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body("handled:" + exception.getCode());
        }
    }
}
