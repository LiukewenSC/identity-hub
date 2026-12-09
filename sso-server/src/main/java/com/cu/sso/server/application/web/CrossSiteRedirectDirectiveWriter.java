package com.cu.sso.server.application.web;

import com.cu.sso.application.core.model.CrossSiteRedirectDirective;
import com.cu.sso.application.core.model.KeyValue;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 在服务端执行应用插件生成的 CSRD：GET 直接 302 拼接 query，
 * POST 输出自动提交的隐藏表单。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class CrossSiteRedirectDirectiveWriter {

    /**
     * 按 CSRD 的 method 写回浏览器响应：GET 直接 302，POST 输出自动提交表单。
     * 空 action 视为无效指令，避免把用户送到未知地址。
     *
     * @throws IOException 写回响应失败时抛出
     */
    public static void write(HttpServletResponse response, CrossSiteRedirectDirective csrd) throws IOException {
        if (csrd == null || csrd.getAction() == null || csrd.getAction().isBlank()) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid cross-site redirect directive");
            return;
        }

        if (!"POST".equalsIgnoreCase(csrd.getMethod())) {
            writeGet(response, csrd);
            return;
        }

        response.setStatus(HttpServletResponse.SC_OK);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("text/html;charset=UTF-8");
        response.getWriter().write(renderPostForm(csrd));
    }

    /** 拼接 query 参数并 302 到 SP 回调地址。 */
    private static void writeGet(HttpServletResponse response, CrossSiteRedirectDirective csrd) throws IOException {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(csrd.getAction());
        List<KeyValue> parameters = csrd.getParameters();
        if (parameters != null) {
            for (KeyValue parameter : parameters) {
                if (hasValue(parameter)) {
                    builder.queryParam(parameter.getKey(), parameter.getValue());
                }
            }
        }
        response.sendRedirect(builder.build().encode().toUriString());
    }

    /** 渲染自动提交的隐藏表单，供 POST 绑定协议使用。 */
    private static String renderPostForm(CrossSiteRedirectDirective csrd) {
        StringBuilder html = new StringBuilder(256);
        html.append("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><title>Redirecting</title></head><body>");
        html.append("<form id=\"csrd-form\" method=\"post\" action=\"")
                .append(HtmlUtils.htmlEscape(csrd.getAction()))
                .append("\">");
        List<KeyValue> postParameters = csrd.getPostParameters();
        if (postParameters != null) {
            for (KeyValue parameter : postParameters) {
                if (hasValue(parameter)) {
                    html.append("<input type=\"hidden\" name=\"")
                            .append(HtmlUtils.htmlEscape(parameter.getKey()))
                            .append("\" value=\"")
                            .append(HtmlUtils.htmlEscape(parameter.getValue()))
                            .append("\">");
                }
            }
        }
        html.append("</form><script>document.getElementById('csrd-form').submit();</script></body></html>");
        return html.toString();
    }

    /** 过滤空参数，与前端 handleCsrdRedirect 的行为保持一致。 */
    private static boolean hasValue(KeyValue parameter) {
        return parameter != null
                && parameter.getKey() != null
                && !parameter.getKey().isBlank()
                && parameter.getValue() != null
                && !parameter.getValue().isEmpty();
    }
}
