package com.carwash.constant;

public enum AdminRole {
    /** 總部：可看全部分店 */
    ADMIN,
    /** 店長：只能管理自己的分店 */
    MANAGER,
    STAFF,
    /** 一般員工：只能登入查看總班表 */
    EMPLOYEE
}
