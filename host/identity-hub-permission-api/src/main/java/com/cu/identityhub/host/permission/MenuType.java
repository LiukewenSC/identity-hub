package com.cu.identityhub.host.permission;

/**
 * 菜单类型。
 *
 * @author kewen
 * @since 2026-12-10
 */
public enum MenuType {

    /** 目录：只做分组，不关联功能。 */
    DIRECTORY,
    /** 菜单/页面。 */
    MENU,
    /** 按钮。 */
    BUTTON,
    /** 外部链接。 */
    EXTERNAL
}
